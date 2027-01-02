package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.onFocusEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Dedicated full-screen editor for extracted or manually written English articles.
 * Supports Edit + Preview modes, formatting toolbar, long articles without truncation,
 * Save Draft, Publish, and Cancel/Close with unsaved-changes confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FullScreenArticleEditorDialog(
    initialTitle: String,
    initialSummary: String,
    initialContent: String,
    sourceUrl: String,
    sourceWebsiteName: String,
    authorName: String,
    publishedDate: String,
    onDismiss: () -> Unit,
    onSaveDraft: (title: String, summary: String, content: String) -> Unit,
    onPublish: (title: String, summary: String, content: String) -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Edit, 1 = Preview
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var summary by remember(initialSummary) { mutableStateOf(initialSummary) }
    var contentField by remember(initialContent) { mutableStateOf(TextFieldValue(initialContent)) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val isDirty = title != initialTitle ||
        summary != initialSummary ||
        contentField.text != initialContent

    val wordCount = remember(contentField.text) {
        contentField.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }
    val readTimeMin = ((wordCount / 200) + 1).coerceAtLeast(1)

    fun applySnippet(prefix: String, suffix: String = "", placeholder: String = "text") {
        val raw = contentField.text
        val start = contentField.selection.start.coerceIn(0, raw.length)
        val end = contentField.selection.end.coerceIn(0, raw.length)
        val lo = minOf(start, end)
        val hi = maxOf(start, end)
        val selected = raw.substring(lo, hi).ifBlank { placeholder }
        val replacement = "$prefix$selected$suffix"
        val updated = raw.replaceRange(lo, hi, replacement)
        contentField = TextFieldValue(
            text = updated,
            selection = TextRange(lo + replacement.length)
        )
    }

    fun requestClose() {
        if (isDirty) showDiscardConfirm = true else onDismiss()
    }

    val editorScope = rememberCoroutineScope()
    val editorScrollState = rememberScrollState()
    val titleBringIntoView = remember { BringIntoViewRequester() }
    val summaryBringIntoView = remember { BringIntoViewRequester() }
    val bodyBringIntoView = remember { BringIntoViewRequester() }

    Dialog(
        onDismissRequest = ::requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            containerColor = Color(0xFFFFFCF8),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFFF3EEFE),
                        titleContentColor = Color(0xFF1E1B4B)
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = ::requestClose,
                            modifier = Modifier.testTag("full_article_editor_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close editor")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "Full-Screen Article Editor",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$wordCount words • ${contentField.text.length} chars • ~$readTimeMin min read" +
                                    if (isDirty) " • Unsaved" else "",
                                fontSize = 10.5.sp,
                                color = if (isDirty) Color(0xFFB45309) else Color(0xFF5B21B6),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { onSaveDraft(title.trim(), summary.trim(), contentField.text) },
                            modifier = Modifier.testTag("full_article_editor_save_draft_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Draft", fontWeight = FontWeight.Bold, color = Color(0xFF3730A3))
                        }
                    }
                )
            },
            bottomBar = {
                Surface(
                    color = Color(0xFFF8F7FF),
                    border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = ::requestClose,
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text("Cancel")
                        }
                        OutlinedButton(
                            onClick = { onSaveDraft(title.trim(), summary.trim(), contentField.text) },
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text("Save Draft")
                        }
                        Button(
                            onClick = { onPublish(title.trim(), summary.trim(), contentField.text) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("full_article_editor_publish_btn")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Publish", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Edit / Preview switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { mode = 0 },
                        shape = RoundedCornerShape(10.dp),
                        color = if (mode == 0) Color(0xFF4F46E5) else Color(0xFFF3F0FF),
                        border = BorderStroke(1.dp, if (mode == 0) Color(0xFF4338CA) else Color(0xFFDDD6FE)),
                        modifier = Modifier.weight(1f).testTag("full_article_editor_mode_edit")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                tint = if (mode == 0) Color.White else Color(0xFF312E81),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "Edit",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (mode == 0) Color.White else Color(0xFF312E81)
                            )
                        }
                    }
                    Surface(
                        onClick = { mode = 1 },
                        shape = RoundedCornerShape(10.dp),
                        color = if (mode == 1) Color(0xFF047857) else Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, if (mode == 1) Color(0xFF065F46) else Color(0xFFA7F3D0)),
                        modifier = Modifier.weight(1f).testTag("full_article_editor_mode_preview")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Visibility,
                                contentDescription = null,
                                tint = if (mode == 1) Color.White else Color(0xFF065F46),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "Preview",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (mode == 1) Color.White else Color(0xFF065F46)
                            )
                        }
                    }
                }

                if (mode == 0) {
                    // Formatting toolbar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val tools = listOf(
                            "H2" to { applySnippet("\n## ", "\n", "Heading") },
                            "B" to { applySnippet("**", "**", "bold") },
                            "I" to { applySnippet("*", "*", "italic") },
                            "• List" to { applySnippet("\n• ", "", "list item") },
                            "1. List" to { applySnippet("\n1. ", "", "step") },
                            "Quote" to { applySnippet("\n> ", "\n", "quote") },
                            "Link" to { applySnippet("[", "](https://)", "label") },
                            "Table" to {
                                applySnippet(
                                    "\n| Column 1 | Column 2 |\n| --- | --- |\n| Value 1 | Value 2 |\n",
                                    "",
                                    ""
                                )
                            }
                        )
                        tools.forEach { (label, action) ->
                            Surface(
                                onClick = action,
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF5F3FF),
                                border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF312E81),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(editorScrollState),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Article Title (English Source)") },
                            singleLine = false,
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(titleBringIntoView)
                                .onFocusEvent { focus ->
                                    if (focus.isFocused) {
                                        editorScope.launch {
                                            delay(200)
                                            titleBringIntoView.bringIntoView()
                                        }
                                    }
                                }
                        )
                        OutlinedTextField(
                            value = summary,
                            onValueChange = { summary = it },
                            label = { Text("Short Summary / Exam Relevance") },
                            minLines = 2,
                            maxLines = 5,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(summaryBringIntoView)
                                .onFocusEvent { focus ->
                                    if (focus.isFocused) {
                                        editorScope.launch {
                                            delay(200)
                                            summaryBringIntoView.bringIntoView()
                                        }
                                    }
                                }
                        )
                        OutlinedTextField(
                            value = contentField,
                            onValueChange = { contentField = it },
                            label = { Text("Full Article Body (Markdown & Long Text Supported)") },
                            minLines = 14,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 280.dp)
                                .bringIntoViewRequester(bodyBringIntoView)
                                .onFocusEvent { focus ->
                                    if (focus.isFocused) {
                                        editorScope.launch {
                                            delay(200)
                                            bodyBringIntoView.bringIntoView()
                                        }
                                    }
                                }
                                .testTag("full_article_editor_body_input")
                        )
                        // Extra scroll clearance so the user can always scroll above the soft keyboard
                        Spacer(Modifier.height(140.dp))
                    }
                } else {
                    // Rendered Preview mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(PaddingValues(16.dp)),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = title.ifBlank { "(Untitled Article)" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = listOfNotNull(
                                    sourceWebsiteName.takeIf { it.isNotBlank() },
                                    authorName.takeIf { it.isNotBlank() },
                                    publishedDate.takeIf { it.isNotBlank() }
                                ).joinToString(" • ").ifBlank { "Central English Source" },
                                fontSize = 11.5.sp,
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.SemiBold
                            )
                            if (sourceUrl.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFEEF2FF),
                                    border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                                ) {
                                    Text(
                                        text = "Source: $sourceUrl",
                                        fontSize = 11.sp,
                                        color = Color(0xFF3730A3),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (summary.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFECFDF5),
                                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = summary,
                                        fontSize = 13.sp,
                                        color = Color(0xFF064E3B),
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFFDF2F8), RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = contentField.text.ifBlank { "(No article body yet.)" },
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    color = Color(0xFF1E293B)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Discard unsaved changes?", fontWeight = FontWeight.Bold) },
            text = { Text("You have unsaved edits in this article. Closing without saving will discard those changes.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        showDiscardConfirm = false
                        onDismiss()
                    }
                ) { Text("Discard Changes") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) { Text("Keep Editing") }
            }
        )
    }
}
