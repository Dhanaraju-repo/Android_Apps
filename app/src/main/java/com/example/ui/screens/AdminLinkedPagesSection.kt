package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.SupportedLanguageCatalog
import com.example.model.WebUrlContentModel
import com.example.util.AdminSessionManager
import com.example.util.LanguagePolicyEngine
import java.util.UUID

@Composable
fun AdminLinkedPagesSection() {
    val context = LocalContext.current
    val activeAppId by SampleData.currentActiveAppId
    val motherLang = remember(activeAppId) {
        SupportedLanguageCatalog.findByCode(
            LanguagePolicyEngine.resolveSecondaryLanguageCode(activeAppId)
        )
    }
    val linkedPages = remember(activeAppId, SampleData.webUrlContentsState.size) {
        SampleData.webUrlContentsState.filter {
            it.id.startsWith("linked_page_", ignoreCase = true) &&
                it.appId.equals(activeAppId, ignoreCase = true)
        }.sortedByDescending { it.updatedAt }
    }
    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var motherTitle by remember { mutableStateOf("") }
    var motherSummary by remember { mutableStateOf("") }
    var motherContent by remember { mutableStateOf("") }
    var reviewStatus by remember { mutableStateOf("DRAFT") }
    var isPublished by remember { mutableStateOf(false) }
    var isVisible by remember { mutableStateOf(true) }
    var previewDoc by remember { mutableStateOf<WebUrlContentModel?>(null) }
    var historyDoc by remember { mutableStateOf<WebUrlContentModel?>(null) }
    var pendingDelete by remember { mutableStateOf<WebUrlContentModel?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }

    fun clearForm() {
        editingId = null
        title = ""
        summary = ""
        content = ""
        motherTitle = ""
        motherSummary = ""
        motherContent = ""
        reviewStatus = "DRAFT"
        isPublished = false
        isVisible = true
    }

    fun savePage(nextReviewStatus: String, publish: Boolean) {
        if (!AdminSessionManager.checkPermissionOrNotify(context, "Save Website URL")) return
        if (title.trim().isBlank() || content.trim().isBlank()) {
            Toast.makeText(context, "Title and rich-text content are required.", Toast.LENGTH_SHORT).show()
            return
        }
        val id = editingId ?: "linked_page_${UUID.randomUUID()}"
        val approved = nextReviewStatus.equals("APPROVED", ignoreCase = true)
        val motherCode = motherLang.code
        val existingDoc = editingId?.let { id ->
            SampleData.webUrlContentsState.firstOrNull { it.id == id }
        }
        val hiddenAppIds = existingDoc?.hiddenFromAppIds.orEmpty()
            .filterNot { it.equals(activeAppId, ignoreCase = true) }
            .toMutableList()
            .apply {
                if (!isVisible) add(activeAppId)
            }
        val doc = WebUrlContentModel(
            id = id,
            appId = activeAppId,
            title = title.trim(),
            url = "https://learning.local/linked-pages/$id",
            normalizedUrl = "https://learning.local/linked-pages/$id",
            sourceHost = "learning.local",
            summary = summary.trim(),
            content = content.trim(),
            isPublished = publish,
            publicationStatus = if (publish) "PUBLISHED" else "DRAFT",
            reviewStatus = nextReviewStatus,
            localizedTitles = mapOf("en" to title.trim()) +
                if (motherTitle.isNotBlank()) mapOf(motherCode to motherTitle.trim()) else emptyMap(),
            localizedSummaries = mapOf("en" to summary.trim()) +
                if (motherSummary.isNotBlank()) mapOf(motherCode to motherSummary.trim()) else emptyMap(),
            localizedContents = mapOf("en" to content.trim()) +
                if (motherContent.isNotBlank()) mapOf(motherCode to motherContent.trim()) else emptyMap(),
            approvedLanguages = mapOf("en" to true, motherCode to (approved && motherContent.isNotBlank())),
            translationStatuses = mapOf(
                "en" to "APPROVED",
                motherCode to if (approved && motherContent.isNotBlank()) "APPROVED" else "PENDING"
            ),
            hiddenFromAppIds = hiddenAppIds.distinct()
        )
        val saved = SampleData.saveLinkedPageContent(doc)
        editingId = saved.id
        reviewStatus = saved.reviewStatus
        isPublished = saved.isPublished
        Toast.makeText(context, "Linked page saved and synchronized.", Toast.LENGTH_SHORT).show()
    }

    fun startEdit(doc: WebUrlContentModel) {
        editingId = doc.id
        title = doc.title
        summary = doc.summary
        content = doc.content
        motherTitle = doc.localizedTitles[motherLang.code].orEmpty()
        motherSummary = doc.localizedSummaries[motherLang.code].orEmpty()
        motherContent = doc.localizedContents[motherLang.code].orEmpty()
        reviewStatus = doc.reviewStatus
        isPublished = doc.isPublished
        isVisible = !doc.hiddenFromAppIds.any { it.equals(activeAppId, ignoreCase = true) }
    }

    fun insertMarkdown(markdown: String) {
        content = if (content.isBlank()) markdown else "$content\n\n$markdown"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFEFF6FF),
            border = BorderStroke(1.dp, Color(0xFFBFDBFE))
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Linked Page Management", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Create app-isolated linked pages, review and approve them, then publish without reinstalling the app.",
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (editingId == null) "Create Linked Page" else "Edit Linked Page",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("English title") })
                OutlinedTextField(summary, { summary = it }, Modifier.fillMaxWidth(), label = { Text("English summary") })
                OutlinedTextField(
                    content,
                    { content = it },
                    Modifier.fillMaxWidth().heightIn(min = 180.dp),
                    label = { Text("Rich text / Markdown") },
                    minLines = 8
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AssistChip(onClick = { insertMarkdown("[Link label](https://example.com)") }, label = { Text("Link") })
                    AssistChip(onClick = { insertMarkdown("![Image caption](https://app-cdn.learning-academy.in/image.jpg)") }, label = { Text("Image") })
                    AssistChip(onClick = { insertMarkdown("| Column A | Column B |\n|---|---|\n| Value | Value |") }, label = { Text("Table") })
                }
                Box {
                    OutlinedButton(onClick = { pickerOpen = true }) {
                        Icon(Icons.Default.Link, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Link existing article")
                    }
                    DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
                        SampleData.currentAffairsState.filter { !it.isArchived }.forEach { article ->
                            DropdownMenuItem(
                                text = { Text(article.title.ifBlank { article.id }, maxLines = 1) },
                                onClick = {
                                    val source = article.externalUrl.ifBlank {
                                        article.sourceUrl.orEmpty().ifBlank { article.id }
                                    }
                                    insertMarkdown("[${article.title.ifBlank { "Existing Article" }}](learning://article/${sha256LinkedPageId(source)})")
                                    pickerOpen = false
                                }
                            )
                        }
                    }
                }
                HorizontalDivider()
                Text("${motherLang.englishName} translation", fontWeight = FontWeight.Bold)
                OutlinedTextField(motherTitle, { motherTitle = it }, Modifier.fillMaxWidth(), label = { Text("${motherLang.englishName} title") })
                OutlinedTextField(motherSummary, { motherSummary = it }, Modifier.fillMaxWidth(), label = { Text("${motherLang.englishName} summary") })
                OutlinedTextField(
                    motherContent,
                    { motherContent = it },
                    Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    label = { Text("${motherLang.englishName} rich text") },
                    minLines = 6
                )
                Text("Status: $reviewStatus • ${if (isPublished) "PUBLISHED" else "UNPUBLISHED"}", fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Visible in $activeAppId", modifier = Modifier.weight(1f), fontSize = 12.sp)
                    Switch(checked = isVisible, onCheckedChange = { isVisible = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { savePage("DRAFT", false) }) { Text("Save Draft") }
                    OutlinedButton(onClick = { savePage("PENDING_REVIEW", false) }) { Text("Submit Review") }
                    OutlinedButton(onClick = {
                        if (AdminSessionManager.checkPermissionOrNotify(context, "Toggle App Approval")) {
                            savePage("APPROVED", isPublished)
                        }
                    }) { Text("Approve") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = {
                        if (AdminSessionManager.checkPermissionOrNotify(context, "Publish Website URL")) {
                            savePage("APPROVED", true)
                        }
                    }) { Text("Publish") }
                    OutlinedButton(onClick = {
                        if (AdminSessionManager.checkPermissionOrNotify(context, "Publish Website URL")) {
                            savePage("APPROVED", false)
                        }
                    }) { Text("Unpublish") }
                    TextButton(onClick = { clearForm() }) { Text("Clear") }
                }
            }
        }

        Text("Linked Pages (${linkedPages.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        linkedPages.forEach { doc ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(doc.title, fontWeight = FontWeight.Bold)
                    Text("${doc.reviewStatus} • ${if (doc.isPublished) "PUBLISHED" else "UNPUBLISHED"}", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { startEdit(doc) }) { Text("Edit") }
                        TextButton(onClick = { previewDoc = doc }) { Text("Preview") }
                        TextButton(onClick = { historyDoc = doc }) { Text("History (${doc.versionHistory.size})") }
                        TextButton(onClick = {
                            if (AdminSessionManager.checkPermissionOrNotify(context, "Remove Website URL")) {
                                pendingDelete = doc
                            }
                        }) { Text("Delete", color = Color(0xFFB91C1C)) }
                    }
                }
            }
        }
    }

    previewDoc?.let { doc ->
        Dialog(onDismissRequest = { previewDoc = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.92f), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Preview", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { previewDoc = null }) { Icon(Icons.Default.Close, null) }
                    }
                    Text(doc.title, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    if (doc.summary.isNotBlank()) Text(doc.summary, color = Color(0xFF475569))
                    RichFormattedText(doc.content, languageCode = "en")
                }
            }
        }
    }

    historyDoc?.let { doc ->
        Dialog(onDismissRequest = { historyDoc = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.92f), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Version History", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { historyDoc = null }) { Icon(Icons.Default.Close, null) }
                    }
                    if (doc.versionHistory.isEmpty()) Text("No saved versions yet.")
                    doc.versionHistory.reversed().forEach { version ->
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(version.title.ifBlank { "Untitled version" }, fontWeight = FontWeight.Bold)
                                Text("Saved ${java.text.SimpleDateFormat("dd MMM yyyy HH:mm").format(version.savedAt)}", fontSize = 11.sp)
                                TextButton(onClick = {
                                    val restored = doc.copy(
                                        title = version.title,
                                        summary = version.summary,
                                        content = version.content,
                                        localizedTitles = version.localizedTitles,
                                        localizedSummaries = version.localizedSummaries,
                                        localizedContents = version.localizedContents,
                                        articleImages = version.articleImages,
                                        reviewStatus = "DRAFT",
                                        isPublished = false,
                                        publicationStatus = "DRAFT"
                                    )
                                    SampleData.saveLinkedPageContent(restored)
                                    historyDoc = null
                                    startEdit(restored)
                                    Toast.makeText(context, "Version restored as draft.", Toast.LENGTH_SHORT).show()
                                }) { Text("Restore as draft") }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete linked page?") },
            text = { Text("This permanently removes \"${doc.title}\" from this app.") },
            confirmButton = {
                TextButton(onClick = {
                    SampleData.deleteWebUrlContent(doc.id)
                    pendingDelete = null
                    if (editingId == doc.id) clearForm()
                }) { Text("Delete", color = Color(0xFFB91C1C)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

private fun sha256LinkedPageId(value: String): String =
    java.security.MessageDigest.getInstance("SHA-256")
        .digest(value.trim().toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
        .take(16)
