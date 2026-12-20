package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.AdminContentLifecycleService
import com.example.util.AdminTrashEntry
import com.example.util.PdfUploadMetricsCalculator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminContentTrashSection(
    appId: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var search by remember(appId) { mutableStateOf("") }
    var typeFilter by remember(appId) { mutableStateOf("ALL") }
    var entries by remember(appId) { mutableStateOf<List<AdminTrashEntry>>(emptyList()) }
    var cursorStack by remember(appId) { mutableStateOf(listOf<String?>(null)) }
    var pageIndex by remember(appId) { mutableStateOf(0) }
    var nextCursor by remember(appId) { mutableStateOf<String?>(null) }
    var selectedIds by remember(appId) { mutableStateOf(emptySet<String>()) }
    var isLoading by remember(appId) { mutableStateOf(false) }
    var busyId by remember(appId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(appId) { mutableStateOf<String?>(null) }
    var itemToDelete by remember { mutableStateOf<AdminTrashEntry?>(null) }
    var confirmationText by remember { mutableStateOf("") }

    val cursor = cursorStack.getOrNull(pageIndex)
    LaunchedEffect(appId, search, cursor) {
        delay(if (search.isBlank()) 0L else 300L)
        isLoading = true
        errorMessage = null
        try {
            val page = AdminContentLifecycleService.listTrash(
                appId = appId,
                search = search,
                cursor = cursor
            )
            entries = page.entries
            nextCursor = page.nextCursor
            selectedIds = emptySet()
        } catch (error: Exception) {
            errorMessage = error.message ?: "Trash could not be loaded."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(appId, search) {
        cursorStack = listOf(null)
        pageIndex = 0
        selectedIds = emptySet()
    }
    LaunchedEffect(typeFilter) {
        selectedIds = emptySet()
    }

    val visibleEntries = entries.filter { typeFilter == "ALL" || it.fileType == typeFilter }

    fun restoreItems(ids: List<String>) {
        if (busyId != null || ids.isEmpty()) return
        scope.launch {
            var restored = 0
            val failures = mutableListOf<String>()
            ids.forEach { id ->
                busyId = id
                try {
                    AdminContentLifecycleService.restoreFromTrash(appId, id)
                    restored++
                    entries = entries.filterNot { it.id == id }
                    selectedIds = selectedIds - id
                } catch (error: Exception) {
                    failures += error.message ?: "Restore failed for $id."
                }
            }
            busyId = null
            when {
                failures.isEmpty() -> Toast.makeText(context, "Restored $restored file(s).", Toast.LENGTH_SHORT).show()
                restored > 0 -> Toast.makeText(context, "Restored $restored file(s); ${failures.size} failed.", Toast.LENGTH_LONG).show()
                else -> Toast.makeText(context, failures.first(), Toast.LENGTH_LONG).show()
            }
            if (failures.isNotEmpty()) errorMessage = failures.joinToString("\n")
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Trash", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                Text(
                    "Deleted JSON and PDF files for this app",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
            TextButton(
                enabled = !isLoading && busyId == null,
                onClick = {
                    scope.launch {
                        isLoading = true
                        errorMessage = null
                        try {
                            val page = AdminContentLifecycleService.listTrash(appId, search, cursor)
                            entries = page.entries
                            nextCursor = page.nextCursor
                            selectedIds = emptySet()
                        } catch (error: Exception) {
                            errorMessage = error.message ?: "Trash refresh failed."
                        } finally {
                            isLoading = false
                        }
                    }
                },
                modifier = Modifier.testTag("admin_trash_refresh")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Refresh")
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_trash_search"),
            label = { Text("Search filename") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All", "PDF" to "PDF", "JSON" to "JSON").forEach { (type, label) ->
                FilterChip(
                    selected = typeFilter == type,
                    onClick = { typeFilter = type },
                    label = { Text(label) }
                )
            }
        }

        if (selectedIds.isNotEmpty()) {
            Button(
                onClick = { restoreItems(selectedIds.toList()) },
                enabled = busyId == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_trash_bulk_restore")
            ) {
                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Restore ${selectedIds.size} selected")
            }
        }

        if (isLoading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                com.example.ui.components.PremiumRainbowLoader(
                    size = com.example.ui.components.RainbowLoaderSize.MEDIUM,
                    contentDesc = "Loading trash items"
                )
            }
        }

        errorMessage?.let { message ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    message,
                    color = Color(0xFFB91C1C),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (!isLoading && visibleEntries.isEmpty()) {
            Text(
                if (search.isNotBlank()) "No matching files on this page." else "Trash is empty.",
                color = Color(0xFF64748B),
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }

        visibleEntries.forEach { entry ->
            AdminTrashEntryCard(
                entry = entry,
                selected = entry.id in selectedIds,
                busy = busyId == entry.id || (busyId != null && selectedIds.contains(entry.id)),
                onSelect = { checked ->
                    selectedIds = if (checked) selectedIds + entry.id else selectedIds - entry.id
                },
                onRestore = { restoreItems(listOf(entry.id)) },
                onPermanentlyDelete = {
                    confirmationText = ""
                    itemToDelete = entry
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                enabled = pageIndex > 0 && busyId == null,
                onClick = {
                    if (pageIndex > 0) pageIndex--
                }
            ) {
                Text("Previous")
            }
            Text("Page ${pageIndex + 1}", fontSize = 12.sp, color = Color(0xFF64748B))
            TextButton(
                enabled = nextCursor != null && busyId == null,
                onClick = {
                    nextCursor?.let { next ->
                        cursorStack = cursorStack.take(pageIndex + 1) + next
                        pageIndex++
                    }
                }
            ) {
                Text("Next")
            }
        }
    }

    itemToDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = {
                if (busyId == null) {
                    itemToDelete = null
                    confirmationText = ""
                }
            },
            title = { Text("Permanently delete file?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This permanently removes '${entry.fileName}' from Storage and cannot be undone.")
                    OutlinedTextField(
                        value = confirmationText,
                        onValueChange = { confirmationText = it },
                        label = { Text("Type DELETE to confirm") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = busyId == null && confirmationText == "DELETE",
                    onClick = {
                        scope.launch {
                            busyId = entry.id
                            try {
                                AdminContentLifecycleService.permanentlyDeleteFromTrash(
                                    appId = appId,
                                    trashId = entry.id,
                                    confirmationText = confirmationText
                                )
                                entries = entries.filterNot { it.id == entry.id }
                                selectedIds = selectedIds - entry.id
                                Toast.makeText(context, "Permanently deleted '${entry.fileName}'.", Toast.LENGTH_SHORT).show()
                                itemToDelete = null
                                confirmationText = ""
                            } catch (error: Exception) {
                                val message = error.message ?: "Permanent deletion failed."
                                errorMessage = message
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            } finally {
                                busyId = null
                            }
                        }
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C))
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete permanently")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = busyId == null,
                    onClick = {
                        itemToDelete = null
                        confirmationText = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AdminTrashEntryCard(
    entry: AdminTrashEntry,
    selected: Boolean,
    busy: Boolean,
    onSelect: (Boolean) -> Unit,
    onRestore: () -> Unit,
    onPermanentlyDelete: () -> Unit
) {
    val deletedAt = remember(entry.deletedAtMs) {
        if (entry.deletedAtMs <= 0L) "Unknown date"
        else SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(entry.deletedAtMs))
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = selected, onCheckedChange = onSelect, enabled = !busy)
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.fileName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    Text(
                        "${entry.fileType} • ${PdfUploadMetricsCalculator.formatByteSize(entry.fileSizeBytes)} • $deletedAt",
                        fontSize = 10.5.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }
            Text(
                entry.destinationLabel.ifBlank { entry.subjectId.ifBlank { "Unknown destination" } },
                fontSize = 11.sp,
                color = Color(0xFF475569),
                modifier = Modifier.padding(start = 12.dp)
            )
            if (entry.cleanupPending) {
                Text(
                    "Storage cleanup pending; retry permanent deletion if needed.",
                    fontSize = 10.5.sp,
                    color = Color(0xFFB45309),
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onRestore, enabled = !busy) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (busy) "Working..." else "Restore")
                }
                TextButton(onClick = onPermanentlyDelete, enabled = !busy) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFB91C1C))
                    Spacer(Modifier.width(3.dp))
                    Text("Delete", color = Color(0xFFB91C1C))
                }
            }
        }
    }
}
