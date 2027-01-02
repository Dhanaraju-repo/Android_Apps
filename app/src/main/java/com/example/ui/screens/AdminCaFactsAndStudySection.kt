package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.ImportantFactItem
import com.example.util.CurrentAffairsDepartmentEngine
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Advanced Month-Wise Important Facts Manager:
 * - Structured facts (title, text, details, category, highlight badge, source, order, status)
 * - Bulk import (lines, pipe-delimited, or JSON array) with automatic duplicate detection
 * - Multi-select actions (Highlight, Publish, Archive, Delete with confirmation)
 * - Cloud-confirmed persistence
 */
@Composable
fun AdminCaImportantFactsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId
    val config = SampleData.getCurrentAffairsDepartmentConfig(activeAppId)

    val editions = SampleData.monthlyCurrentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }.sortedByDescending { CurrentAffairsDepartmentEngine.monthSortKey(it.month, it.year) }

    var selectedEditionId by remember(editions.size) { mutableStateOf(editions.firstOrNull()?.id ?: "") }
    val edition = editions.find { it.id == selectedEditionId } ?: editions.firstOrNull()
    val existingFacts = remember(edition) {
        edition?.let { CurrentAffairsDepartmentEngine.resolveFactsForEdition(it, onlyPublishedForUsers = false) } ?: emptyList()
    }

    var editingFactId by remember { mutableStateOf<String?>(null) }
    var factTitle by remember { mutableStateOf("") }
    var factText by remember { mutableStateOf("") }
    var factDetails by remember { mutableStateOf("") }
    var factCategory by remember { mutableStateOf(config.categories.firstOrNull() ?: "National") }
    var factSource by remember { mutableStateOf("") }
    var factHighlighted by remember { mutableStateOf(false) }
    var factStatus by remember { mutableStateOf("PUBLISHED") }
    var formError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var showBulkDialog by remember { mutableStateOf(false) }
    var bulkRawInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val dupReport = remember(factText, existingFacts, editingFactId) {
        CurrentAffairsDepartmentEngine.findDuplicateFacts(factText, existingFacts, editingFactId.orEmpty())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_facts_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (edition == null) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Text(
                    text = "Create a Monthly Edition in Dashboard first to manage its Important Facts.",
                    fontSize = 13.sp,
                    color = Color(0xFF475569),
                    modifier = Modifier.padding(16.dp)
                )
            }
            return
        }

        // Month selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            editions.forEach { ed ->
                FilterChip(
                    selected = ed.id == edition.id,
                    onClick = {
                        selectedEditionId = ed.id
                        selectedIds = emptySet()
                    },
                    label = { Text("${ed.month} ${ed.year}", fontSize = 12.sp) }
                )
            }
        }

        // Fact Composer
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingFactId != null) "Edit Important Fact" else "Add Important Fact",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    OutlinedButton(onClick = { showBulkDialog = true }) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bulk Import", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = factTitle,
                    onValueChange = { factTitle = it },
                    label = { Text("Short Heading (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = factText,
                    onValueChange = { factText = it },
                    label = { Text("Core Fact Statement *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (dupReport.hasDuplicates) {
                    Text("⚠ ${dupReport.message}", fontSize = 12.sp, color = Color(0xFFC2410C))
                }
                OutlinedTextField(
                    value = factDetails,
                    onValueChange = { factDetails = it },
                    label = { Text("Detailed Explanation / Exam Context") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    config.categories.forEach { cat ->
                        FilterChip(
                            selected = factCategory == cat,
                            onClick = { factCategory = cat },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = factSource,
                    onValueChange = { factSource = it },
                    label = { Text("Source (PIB / Official Gazette / Report)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = factHighlighted, onCheckedChange = { factHighlighted = it })
                        Text("High-Yield Highlight", fontSize = 12.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PUBLISHED", "DRAFT", "ARCHIVED").forEach { st ->
                            FilterChip(selected = factStatus == st, onClick = { factStatus = st }, label = { Text(st, fontSize = 10.5.sp) })
                        }
                    }
                }

                if (formError != null) {
                    Text(formError!!, fontSize = 12.sp, color = Color(0xFFDC2626))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isSaving,
                        onClick = {
                            val item = ImportantFactItem(
                                id = editingFactId ?: "fact-${UUID.randomUUID().toString().take(10)}",
                                title = factTitle.trim(),
                                text = factText.trim(),
                                details = factDetails.trim(),
                                category = factCategory,
                                isHighlighted = factHighlighted,
                                source = factSource.trim(),
                                month = edition.month,
                                year = edition.year,
                                displayOrder = if (editingFactId != null) {
                                    existingFacts.find { it.id == editingFactId }?.displayOrder ?: existingFacts.size
                                } else existingFacts.size,
                                status = factStatus,
                                updatedAt = System.currentTimeMillis()
                            )
                            val check = CurrentAffairsDepartmentEngine.validateFact(item)
                            if (!check.isValid) {
                                formError = check.errors.joinToString("\n")
                                return@Button
                            }
                            isSaving = true
                            formError = null
                            val updatedFacts = existingFacts.filterNot { it.id == item.id } + item
                            scope.launch {
                                val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                    edition = edition.copy(factItems = updatedFacts.sortedBy { it.displayOrder }),
                                    auditAction = if (editingFactId != null) "UPDATE_FACT" else "ADD_FACT",
                                    targetType = "FACT",
                                    details = item.title.ifBlank { item.text.take(40) }
                                )
                                isSaving = false
                                if (res.isSuccess) {
                                    editingFactId = null
                                    factTitle = ""
                                    factText = ""
                                    factDetails = ""
                                    factSource = ""
                                    factHighlighted = false
                                    Toast.makeText(context, "Fact synced to cloud.", Toast.LENGTH_SHORT).show()
                                } else {
                                    formError = res.exceptionOrNull()?.message ?: "Cloud save failed. Please retry."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (editingFactId != null) "Update & Sync Fact" else "Add & Sync Fact", fontWeight = FontWeight.Bold)
                    }
                    if (editingFactId != null) {
                        OutlinedButton(onClick = {
                            editingFactId = null
                            factTitle = ""
                            factText = ""
                            factDetails = ""
                        }) { Text("Cancel") }
                    }
                }
            }
        }

        // Manage Existing Facts List
        val filteredFacts = existingFacts.filter {
            searchQuery.isBlank() ||
                it.title.contains(searchQuery, true) ||
                it.text.contains(searchQuery, true) ||
                it.category.contains(searchQuery, true)
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${edition.month} ${edition.year} Facts (${filteredFacts.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter facts...", fontSize = 12.5.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedIds.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(onClick = {
                            val updated = existingFacts.map {
                                if (selectedIds.contains(it.id)) it.copy(status = "PUBLISHED") else it
                            }
                            scope.launch {
                                val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                    edition.copy(factItems = updated),
                                    auditAction = "BULK_PUBLISH_FACTS",
                                    targetType = "FACT"
                                )
                                if (res.isSuccess) selectedIds = emptySet()
                            }
                        }) { Text("Publish (${selectedIds.size})", fontSize = 11.sp) }
                        OutlinedButton(onClick = {
                            val updated = existingFacts.map {
                                if (selectedIds.contains(it.id)) it.copy(isHighlighted = true) else it
                            }
                            scope.launch {
                                val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                    edition.copy(factItems = updated),
                                    auditAction = "BULK_HIGHLIGHT_FACTS",
                                    targetType = "FACT"
                                )
                                if (res.isSuccess) selectedIds = emptySet()
                            }
                        }) { Text("Star", fontSize = 11.sp) }
                        OutlinedButton(onClick = { pendingDeleteIds = selectedIds }) {
                            Text("Delete", fontSize = 11.sp, color = Color(0xFFDC2626))
                        }
                    }
                }

                filteredFacts.forEachIndexed { idx, fact ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = selectedIds.contains(fact.id),
                                onCheckedChange = { c -> selectedIds = if (c) selectedIds + fact.id else selectedIds - fact.id }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = fact.title.ifBlank { fact.text },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (fact.isHighlighted) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                                    }
                                    AdminCaStatusPill(fact.status, if (fact.status == "PUBLISHED") Color(0xFF059669) else Color(0xFFD97706))
                                }
                                Text(fact.text, fontSize = 11.5.sp, color = Color(0xFF475569), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = {
                                editingFactId = fact.id
                                factTitle = fact.title
                                factText = fact.text
                                factDetails = fact.details
                                factCategory = fact.category
                                factSource = fact.source
                                factHighlighted = fact.isHighlighted
                                factStatus = fact.status
                            }) { Icon(Icons.Default.Edit, contentDescription = "Edit fact", modifier = Modifier.size(18.dp)) }
                            IconButton(onClick = { pendingDeleteIds = setOf(fact.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete fact", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBulkDialog && edition != null) {
        AlertDialog(
            onDismissRequest = { showBulkDialog = false },
            title = { Text("Bulk Import Important Facts", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste one fact per line (optional format: Title | Fact | Details | Category) or a JSON array. Duplicates are automatically skipped.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = bulkRawInput,
                        onValueChange = { bulkRawInput = it },
                        minLines = 6,
                        placeholder = { Text("Title | Fact text | Details\nor JSON array [{\"title\":\"...\",\"text\":\"...\"}]") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val (parsed, skipped) = CurrentAffairsDepartmentEngine.parseBulkFacts(
                        rawInput = bulkRawInput,
                        month = edition.month,
                        year = edition.year,
                        defaultCategory = factCategory,
                        existingFacts = existingFacts
                    )
                    if (parsed.isEmpty()) {
                        Toast.makeText(context, "No new unique facts found ($skipped duplicates skipped).", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    showBulkDialog = false
                    scope.launch {
                        val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                            edition = edition.copy(factItems = existingFacts + parsed),
                            auditAction = "BULK_IMPORT_FACTS",
                            targetType = "FACT",
                            details = "Imported ${parsed.size} facts ($skipped duplicates skipped)"
                        )
                        if (res.isSuccess) {
                            bulkRawInput = ""
                            Toast.makeText(context, "Imported ${parsed.size} facts ($skipped duplicates skipped).", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(context, "Import failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Import & Sync") }
            },
            dismissButton = { TextButton(onClick = { showBulkDialog = false }) { Text("Cancel") } }
        )
    }

    if (pendingDeleteIds.isNotEmpty() && edition != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = emptySet() },
            title = { Text("Delete ${pendingDeleteIds.size} Fact(s)?", fontWeight = FontWeight.Bold) },
            text = { Text("Confirm permanent removal of the selected important fact(s) from Firestore.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        val removeSet = pendingDeleteIds
                        pendingDeleteIds = emptySet()
                        val remaining = existingFacts.filterNot { removeSet.contains(it.id) }
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = edition.copy(factItems = remaining),
                                auditAction = "DELETE_FACTS",
                                targetType = "FACT",
                                details = "Deleted ${removeSet.size} fact(s)"
                            )
                            if (res.isSuccess) {
                                selectedIds = selectedIds - removeSet
                                Toast.makeText(context, "Deleted from cloud.", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Delete failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteIds = emptySet() }) { Text("Cancel") } }
        )
    }
}

/**
 * Advanced Quick Study Manager:
 * Month-wise executive summary & high-yield revision pointers with publish/draft/archive & preview.
 */
@Composable
fun AdminCaQuickStudySection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId

    val editions = SampleData.monthlyCurrentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }.sortedByDescending { CurrentAffairsDepartmentEngine.monthSortKey(it.month, it.year) }

    var selectedEditionId by remember(editions.size) { mutableStateOf(editions.firstOrNull()?.id ?: "") }
    val edition = editions.find { it.id == selectedEditionId } ?: editions.firstOrNull()

    var summary by remember(edition?.id) { mutableStateOf(edition?.quickStudySummary ?: "") }
    var notesRaw by remember(edition?.id) { mutableStateOf(edition?.quickStudyNotes?.joinToString("\n") ?: "") }
    var qsStatus by remember(edition?.id) { mutableStateOf(edition?.quickStudyStatus ?: "PUBLISHED") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showPreview by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_quick_study_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (edition == null) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Text("Create a Monthly Edition in Dashboard first.", fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            editions.forEach { ed ->
                FilterChip(
                    selected = ed.id == edition.id,
                    onClick = { selectedEditionId = ed.id },
                    label = { Text("${ed.month} ${ed.year}", fontSize = 12.sp) }
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${edition.month} ${edition.year} Quick Study", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                    TextButton(onClick = { showPreview = true }) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Preview", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Executive Revision Summary (supports ## Heading, **Bold**)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notesRaw,
                    onValueChange = { notesRaw = it },
                    label = { Text("High-Yield Revision Pointers (one per line)") },
                    minLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("PUBLISHED", "DRAFT", "ARCHIVED").forEach { st ->
                        FilterChip(selected = qsStatus == st, onClick = { qsStatus = st }, label = { Text(st, fontSize = 11.sp) })
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, fontSize = 12.sp, color = Color(0xFFDC2626))
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        isSaving = true
                        errorMsg = null
                        val parsedNotes = notesRaw.lines().map { it.trim() }.filter { it.isNotBlank() }
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = edition.copy(
                                    quickStudySummary = summary.trim(),
                                    quickStudyNotes = parsedNotes,
                                    quickStudyStatus = qsStatus
                                ),
                                auditAction = "SAVE_QUICK_STUDY",
                                targetType = "QUICK_STUDY",
                                details = "${parsedNotes.size} pointers ($qsStatus)"
                            )
                            isSaving = false
                            if (res.isSuccess) {
                                Toast.makeText(context, "Quick Study synced to cloud.", Toast.LENGTH_SHORT).show()
                            } else {
                                errorMsg = res.exceptionOrNull()?.message ?: "Cloud save failed. Please retry."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSaving) {
                        com.example.ui.components.PremiumRainbowLoader(
                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                            customDiameter = 18.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Saving quick study"
                        )
                    } else {
                        Text("Save & Sync Quick Study", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showPreview && edition != null) {
        val previewEdition = edition.copy(
            quickStudySummary = summary.trim(),
            quickStudyNotes = notesRaw.lines().map { it.trim() }.filter { it.isNotBlank() },
            quickStudyStatus = "PUBLISHED",
            isActive = true,
            isArchived = false
        )
        Dialog(
            onDismissRequest = { showPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            CurrentAffairsQuickStudyScreen(
                editions = listOf(previewEdition),
                initialEditionId = previewEdition.id,
                onBack = { showPreview = false },
                onHome = { showPreview = false }
            )
        }
    }
}
