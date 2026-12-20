package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.parseHexColor
import com.example.util.AdminSessionManager
import com.example.util.ArticleFormatter
import com.example.util.ContentDesignStudioManager
import com.example.util.ContentDesignStudioState
import com.example.util.ContentDesignTheme
import com.example.util.TenantAuthManager
import kotlinx.coroutines.launch

@Composable
fun AdminContentDesignStudioTab() {
    val context = LocalContext.current
    val activeApp = SampleData.getActiveApp()
    val apps = SampleData.appsListState.toList()
    val scope = rememberCoroutineScope()
    var module by remember { mutableStateOf("SUBJECTS") }
    var appScope by remember { mutableStateOf("CURRENT") }
    var selectedAppIds by remember(activeApp.id) { mutableStateOf(setOf(activeApp.id)) }
    var showAppsDialog by remember { mutableStateOf(false) }
    var showThemesMenu by remember { mutableStateOf(false) }
    var previewDevice by remember { mutableStateOf("Mobile") }
    var previewLanguage by remember { mutableStateOf("English") }
    var selectedPreviewId by remember(activeApp.id, module) { mutableStateOf("") }
    var previewArticleMenu by remember { mutableStateOf(false) }
    var selectedLibraryThemeName by remember(activeApp.id, module) { mutableStateOf("") }
    var previewVisible by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(activeApp.id) {
        ContentDesignStudioManager.refresh(activeApp.id)
    }

    val state = ContentDesignStudioManager.stateFor(activeApp.id)
    val appContent = SampleData.webUrlContentsState.filter {
        TenantAuthManager.normalizeInternalAppId(it.appId) == TenantAuthManager.normalizeInternalAppId(activeApp.id) &&
            it.contentLevel.name.equals(module.removeSuffix("S"), ignoreCase = true)
    }
    val previewArticle = appContent.firstOrNull { it.id == selectedPreviewId } ?: appContent.firstOrNull()
    var draft by remember(activeApp.id, module, state) {
        mutableStateOf(
            state.drafts[module]
                ?: state.published[module]
                ?: ContentDesignStudioManager.defaultForModule(module)
        )
    }

    suspend fun persist(updated: ContentDesignStudioState, successMessage: String) {
        if (!AdminSessionManager.isAdminLoggedIn(context) || AdminSessionManager.isReviewerSession(context)) {
            statusMessage = "Only an authenticated Administrator can publish content designs."
            return
        }
        val colorValues = listOf(
            draft.screenBackgroundHex, draft.titleBackgroundHex, draft.sectionBackgroundHex,
            draft.subheadingBackgroundHex, draft.contentBackgroundHex, draft.importantBackgroundHex,
            draft.definitionBackgroundHex, draft.exampleBackgroundHex, draft.takeawayBackgroundHex,
            draft.borderHex, draft.primaryTextHex, draft.secondaryTextHex, draft.titleTextHex,
            draft.sectionTextHex, draft.subheadingTextHex, draft.contentTextHex
        )
        if (colorValues.any { !it.matches(Regex("^#(?:[A-Fa-f0-9]{6}|[A-Fa-f0-9]{8})$")) }) {
            statusMessage = "Invalid color value. Use #RRGGBB or #AARRGGBB."
            return
        }
        val targets = when (appScope) {
            "ALL" -> listOf("global") + apps.map { it.id }
            "SELECTED" -> selectedAppIds.toList()
            else -> listOf(activeApp.id)
        }.distinct()
        if (targets.isEmpty()) {
            statusMessage = "Select at least one app."
            return
        }
        isSaving = true
        statusMessage = "Saving design settings..."
        val result = ContentDesignStudioManager.save(targets, updated.copy(updatedAt = System.currentTimeMillis()))
        isSaving = false
        statusMessage = result.fold(
            onSuccess = { successMessage },
            onFailure = { "Save failed: ${it.message ?: "Unexpected error"}" }
        )
        if (result.isSuccess) Toast.makeText(context, successMessage, Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFF8F0))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Content Design Studio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Configure Subject, Unit and Topic reading layouts independently. Drafts are preview-only until published.",
            color = Color(0xFF667085)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContentDesignStudioManager.modules.forEach { item ->
                OutlinedButton(onClick = { module = item }) {
                    Text(if (module == item) "✓ ${item.lowercase().replaceFirstChar(Char::uppercase)}" else item.lowercase().replaceFirstChar(Char::uppercase))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Apply to", fontWeight = FontWeight.SemiBold)
            var scopeMenu by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { scopeMenu = true }) {
                    Text(
                        when (appScope) {
                            "ALL" -> "All apps"
                            "SELECTED" -> "Selected apps (${selectedAppIds.size})"
                            else -> activeApp.name
                        }
                    )
                }
                DropdownMenu(expanded = scopeMenu, onDismissRequest = { scopeMenu = false }) {
                    DropdownMenuItem(text = { Text("Current app") }, onClick = {
                        appScope = "CURRENT"; scopeMenu = false
                    })
                    DropdownMenuItem(text = { Text("Selected apps") }, onClick = {
                        appScope = "SELECTED"; scopeMenu = false; showAppsDialog = true
                    })
                    DropdownMenuItem(text = { Text("All apps") }, onClick = {
                        appScope = "ALL"; scopeMenu = false
                    })
                }
            }
            Text(
                "Preview / edit: ${activeApp.name}",
                color = Color(0xFF667085),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Preset", fontWeight = FontWeight.SemiBold)
            Box {
                OutlinedButton(onClick = { showThemesMenu = true }) { Text(draft.themeName) }
                DropdownMenu(expanded = showThemesMenu, onDismissRequest = { showThemesMenu = false }) {
                    ContentDesignStudioManager.presetNames.forEach { preset ->
                        DropdownMenuItem(text = { Text(preset) }, onClick = {
                            draft = ContentDesignStudioManager.preset(preset)
                            selectedLibraryThemeName = ""
                            showThemesMenu = false
                        })
                    }
                    state.namedThemes[module].orEmpty().forEach { (name, theme) ->
                        DropdownMenuItem(text = { Text(name) }, onClick = {
                            draft = theme
                            selectedLibraryThemeName = name
                            showThemesMenu = false
                        })
                    }
                }
            }
            TextButton(onClick = { previewVisible = !previewVisible }) {
                Text(if (previewVisible) "Hide Preview" else "Preview Changes")
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F2E8)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Theme management", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = draft.themeName,
                    onValueChange = { draft = draft.copy(themeName = it) },
                    label = { Text("Theme name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Active for ${module.lowercase()}", modifier = Modifier.weight(1f))
                    Switch(
                        checked = state.active[module] != false,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                persist(state.copy(active = state.active + (module to enabled)), "Theme activation updated.")
                            }
                        }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val renamed = draft.themeName.trim().ifBlank { "Custom ${module.lowercase()}" }
                        val library = (state.namedThemes[module].orEmpty() - selectedLibraryThemeName) +
                            (renamed to draft.copy(themeName = renamed))
                        selectedLibraryThemeName = renamed
                        scope.launch {
                            persist(state.copy(
                                drafts = state.drafts + (module to draft.copy(themeName = renamed)),
                                namedThemes = state.namedThemes + (module to library)
                            ), "Theme saved to the design library.")
                        }
                    }) { Text("Save / Rename Theme") }
                    OutlinedButton(onClick = {
                        val duplicateName = "${draft.themeName.trim().ifBlank { "Custom" }} Copy"
                        val library = state.namedThemes[module].orEmpty() + (duplicateName to draft.copy(themeName = duplicateName))
                        scope.launch {
                            persist(state.copy(namedThemes = state.namedThemes + (module to library)), "Theme duplicated.")
                        }
                    }) { Text("Duplicate Theme") }
                }
            }
        }

        if (previewVisible) {
            ContentDesignPreview(
                theme = draft,
                device = previewDevice,
                language = previewLanguage,
                onDeviceChange = { previewDevice = it },
                onLanguageChange = { previewLanguage = it }
            )
        }

        Text("Imported content preview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (appContent.isNotEmpty()) {
            Box {
                OutlinedButton(onClick = { previewArticleMenu = true }) {
                    Text(previewArticle?.title?.ifBlank { "Select article" } ?: "Select article")
                }
                DropdownMenu(expanded = previewArticleMenu, onDismissRequest = { previewArticleMenu = false }) {
                    appContent.forEach { article ->
                        DropdownMenuItem(
                            text = { Text(article.title.ifBlank { "Untitled article" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = { selectedPreviewId = article.id; previewArticleMenu = false }
                        )
                    }
                }
            }
            previewArticle?.let { article ->
                val languageCode = when (previewLanguage) {
                    "Telugu" -> "te"
                    "Hindi" -> "hi"
                    "Tamil" -> "ta"
                    "Kannada" -> "kn"
                    "Malayalam" -> "ml"
                    else -> "en"
                }
                val sourceText = article.resolveLocalizedContent(languageCode, enforceApproval = false)
                Card(
                    colors = CardDefaults.cardColors(containerColor = parseHexColor(draft.contentBackgroundHex, Color(0xFFFFF1D6))),
                    shape = RoundedCornerShape(draft.borderRadiusDp.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(draft.cardPaddingDp.dp),
                        verticalArrangement = Arrangement.spacedBy(draft.paragraphSpacingDp.dp)
                    ) {
                        Text(
                            text = ArticleFormatter.sanitizeForStudent(article.resolveLocalizedTitle(languageCode, enforceApproval = false)),
                            fontSize = draft.titleFontSizeSp.sp,
                            color = parseHexColor(draft.titleTextHex, Color(0xFF344054)),
                            fontWeight = draft.titleFontWeight.toStudioFontWeight()
                        )
                        RichFormattedText(
                            rawText = ArticleFormatter.formatEducationalContent(sourceText),
                            baseColor = parseHexColor(draft.contentTextHex, Color(0xFF344054)),
                            languageCode = languageCode,
                            designTheme = draft
                        )
                    }
                }
            }
        } else {
            Text(
                "No URL-imported content is available for this app and module yet.",
                color = Color(0xFF667085)
            )
        }

        Text("Colors", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        ColorEditor("Main screen background", draft.screenBackgroundHex) { draft = draft.copy(screenBackgroundHex = it) }
        ColorEditor("Main title background", draft.titleBackgroundHex) { draft = draft.copy(titleBackgroundHex = it) }
        ColorEditor("Section heading background", draft.sectionBackgroundHex) { draft = draft.copy(sectionBackgroundHex = it) }
        ColorEditor("Subheading background", draft.subheadingBackgroundHex) { draft = draft.copy(subheadingBackgroundHex = it) }
        ColorEditor("Main content background", draft.contentBackgroundHex) { draft = draft.copy(contentBackgroundHex = it) }
        ColorEditor("Important information background", draft.importantBackgroundHex) { draft = draft.copy(importantBackgroundHex = it) }
        ColorEditor("Definition background", draft.definitionBackgroundHex) { draft = draft.copy(definitionBackgroundHex = it) }
        ColorEditor("Example background", draft.exampleBackgroundHex) { draft = draft.copy(exampleBackgroundHex = it) }
        ColorEditor("Key takeaway background", draft.takeawayBackgroundHex) { draft = draft.copy(takeawayBackgroundHex = it) }
        ColorEditor("Borders and dividers", draft.borderHex) { draft = draft.copy(borderHex = it) }
        ColorEditor("Main text", draft.primaryTextHex) { draft = draft.copy(primaryTextHex = it) }
        ColorEditor("Secondary text", draft.secondaryTextHex) { draft = draft.copy(secondaryTextHex = it) }
        ColorEditor("Title text", draft.titleTextHex) { draft = draft.copy(titleTextHex = it) }
        ColorEditor("Section heading text", draft.sectionTextHex) { draft = draft.copy(sectionTextHex = it) }
        ColorEditor("Subheading text", draft.subheadingTextHex) { draft = draft.copy(subheadingTextHex = it) }
        ColorEditor("Main content text", draft.contentTextHex) { draft = draft.copy(contentTextHex = it) }

        Text("Typography and layout", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FontFamilyEditor("Title font family", draft.titleFontFamily) { draft = draft.copy(titleFontFamily = it) }
        FontFamilyEditor("Section heading font family", draft.sectionFontFamily) { draft = draft.copy(sectionFontFamily = it) }
        FontFamilyEditor("Subheading font family", draft.subheadingFontFamily) { draft = draft.copy(subheadingFontFamily = it) }
        FontFamilyEditor("Body font family", draft.bodyFontFamily) { draft = draft.copy(bodyFontFamily = it) }
        DesignSlider("Title size", draft.titleFontSizeSp, 18f..32f, "sp") { draft = draft.copy(titleFontSizeSp = it) }
        DesignSlider("Title weight", draft.titleFontWeight.toFloat(), 400f..900f, "weight") { draft = draft.copy(titleFontWeight = it.toInt()) }
        DesignSlider("Section heading size", draft.sectionFontSizeSp, 14f..26f, "sp") { draft = draft.copy(sectionFontSizeSp = it) }
        DesignSlider("Section heading weight", draft.sectionFontWeight.toFloat(), 400f..900f, "weight") { draft = draft.copy(sectionFontWeight = it.toInt()) }
        DesignSlider("Subheading size", draft.subheadingFontSizeSp, 12f..22f, "sp") { draft = draft.copy(subheadingFontSizeSp = it) }
        DesignSlider("Subheading weight", draft.subheadingFontWeight.toFloat(), 400f..900f, "weight") { draft = draft.copy(subheadingFontWeight = it.toInt()) }
        DesignSlider("Body size", draft.bodyFontSizeSp, 12f..24f, "sp") { draft = draft.copy(bodyFontSizeSp = it) }
        DesignSlider("Body weight", draft.bodyFontWeight.toFloat(), 300f..800f, "weight") { draft = draft.copy(bodyFontWeight = it.toInt()) }
        DesignSlider("Title line height", draft.titleLineHeightMultiplier, 1.1f..1.8f, "x") { draft = draft.copy(titleLineHeightMultiplier = it) }
        DesignSlider("Section line height", draft.sectionLineHeightMultiplier, 1.1f..1.8f, "x") { draft = draft.copy(sectionLineHeightMultiplier = it) }
        DesignSlider("Subheading line height", draft.subheadingLineHeightMultiplier, 1.1f..1.8f, "x") { draft = draft.copy(subheadingLineHeightMultiplier = it) }
        DesignSlider("Body line height", draft.bodyLineHeightMultiplier, 1.2f..2.2f, "x") { draft = draft.copy(bodyLineHeightMultiplier = it) }
        DesignSlider("Title letter spacing", draft.titleLetterSpacingSp, 0f..2f, "sp") { draft = draft.copy(titleLetterSpacingSp = it) }
        DesignSlider("Section letter spacing", draft.sectionLetterSpacingSp, 0f..2f, "sp") { draft = draft.copy(sectionLetterSpacingSp = it) }
        DesignSlider("Subheading letter spacing", draft.subheadingLetterSpacingSp, 0f..2f, "sp") { draft = draft.copy(subheadingLetterSpacingSp = it) }
        DesignSlider("Body letter spacing", draft.bodyLetterSpacingSp, 0f..2f, "sp") { draft = draft.copy(bodyLetterSpacingSp = it) }
        DesignSlider("Paragraph spacing", draft.paragraphSpacingDp, 4f..32f, "dp") { draft = draft.copy(paragraphSpacingDp = it) }
        DesignChoice("Heading alignment", draft.headingAlignment, listOf("START", "CENTER", "END")) {
            draft = draft.copy(headingAlignment = it)
        }
        DesignChoice("Body text alignment", draft.textAlignment, listOf("START", "CENTER", "END", "JUSTIFY")) {
            draft = draft.copy(textAlignment = it)
        }
        DesignSlider("Content width", draft.contentWidthDp, 320f..1200f, "dp") { draft = draft.copy(contentWidthDp = it) }
        DesignSlider("Card padding", draft.cardPaddingDp, 8f..36f, "dp") { draft = draft.copy(cardPaddingDp = it) }
        DesignSlider("Card margins", draft.cardMarginDp, 0f..24f, "dp") { draft = draft.copy(cardMarginDp = it) }
        DesignSlider("Border radius", draft.borderRadiusDp, 0f..32f, "dp") { draft = draft.copy(borderRadiusDp = it) }
        DesignSlider("Border thickness", draft.borderThicknessDp, 0f..4f, "dp") { draft = draft.copy(borderThicknessDp = it) }
        DesignSlider("Shadow intensity", draft.shadowIntensity, 0f..8f, "dp") { draft = draft.copy(shadowIntensity = it) }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !isSaving, onClick = {
                val savedDraft = state.copy(
                    drafts = state.drafts + (module to draft),
                    updatedAt = System.currentTimeMillis()
                )
                scope.launch { persist(savedDraft, "Draft saved.") }
            }) { Text("Save Draft") }
            Button(enabled = !isSaving, onClick = {
                val updated = state.copy(
                    published = state.published + (module to draft),
                    drafts = state.drafts + (module to draft),
                    previous = state.previous + (module to (state.published[module] ?: ContentDesignStudioManager.defaultForModule(module))),
                    active = state.active + (module to true),
                    updatedAt = System.currentTimeMillis()
                )
                scope.launch { persist(updated, "Design published.") }
            }) { Text("Publish Design") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !isSaving, onClick = {
                val previous = state.previous[module] ?: ContentDesignStudioManager.defaultForModule(module)
                val updated = state.copy(
                    published = state.published + (module to previous),
                    drafts = state.drafts + (module to previous),
                    updatedAt = System.currentTimeMillis()
                )
                draft = previous
                scope.launch { persist(updated, "Previous design restored.") }
            }) { Text("Restore Previous Design") }
            OutlinedButton(enabled = !isSaving, onClick = {
                val defaults = ContentDesignStudioManager.defaultForModule(module)
                val updated = state.copy(
                    published = state.published + (module to defaults),
                    drafts = state.drafts + (module to defaults),
                    active = state.active + (module to true),
                    updatedAt = System.currentTimeMillis()
                )
                draft = defaults
                scope.launch { persist(updated, "Design reset to default.") }
            }) { Text("Reset to Default") }
        }
        if (statusMessage.isNotBlank()) {
            Text(statusMessage, color = if (statusMessage.contains("failed", true)) Color(0xFFB54745) else Color(0xFF31705B))
        }
        Text(
            "Changes apply only to Subjects, Units and Topics. Original imported content and admin source metadata are not modified.",
            color = Color(0xFF667085),
            fontSize = 12.sp
        )
    }

    if (showAppsDialog) {
        AlertDialog(
            onDismissRequest = { showAppsDialog = false },
            title = { Text("Select exam apps") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(apps, key = { it.id }) { app ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = app.id in selectedAppIds,
                                onCheckedChange = { checked ->
                                    selectedAppIds = if (checked) selectedAppIds + app.id else selectedAppIds - app.id
                                }
                            )
                            Text(app.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppsDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun ColorEditor(label: String, value: String, onChange: (String) -> Unit) {
    val previewColor = parseHexColor(value, Color(0xFFE8E4F8))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .background(previewColor, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) { Text("  ") }
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FontFamilyEditor(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("$label (Inter, Manrope, Noto Sans Telugu, etc.)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun DesignSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, suffix: String, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${"%.1f".format(value)} $suffix", fontWeight = FontWeight.Medium)
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun DesignChoice(label: String, selected: String, options: List<String>, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }) { Text(selected.lowercase().replaceFirstChar(Char::uppercase)) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.lowercase().replaceFirstChar(Char::uppercase)) },
                        onClick = { onSelected(option); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContentDesignPreview(
    theme: ContentDesignTheme,
    device: String,
    language: String,
    onDeviceChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit
) {
    val maxWidth = when (device) {
        "Tablet" -> 620.dp
        "Desktop" -> 920.dp
        else -> 360.dp
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Mobile", "Tablet", "Desktop").forEach {
                OutlinedButton(onClick = { onDeviceChange(it) }) { Text(it) }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("English", "Telugu", "Hindi", "Tamil", "Kannada", "Malayalam")) {
                OutlinedButton(onClick = { onLanguageChange(it) }) { Text(it) }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = parseHexColor(theme.screenBackgroundHex, Color(0xFFFFF8F0))),
            shape = RoundedCornerShape(theme.borderRadiusDp.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = maxWidth)
                    .padding(theme.cardMarginDp.dp)
                    .background(parseHexColor(theme.contentBackgroundHex, Color(0xFFFFF1D6)), RoundedCornerShape(theme.borderRadiusDp.dp))
                    .padding(theme.cardPaddingDp.dp),
                verticalArrangement = Arrangement.spacedBy(theme.paragraphSpacingDp.dp)
            ) {
                Text(
                    text = when (language) {
                        "Telugu" -> "అధ్యయన అంశం"
                        "Hindi" -> "अध्ययन विषय"
                        "Tamil" -> "கற்றல் தலைப்பு"
                        "Kannada" -> "ಅಧ್ಯಯನ ವಿಷಯ"
                        "Malayalam" -> "പഠന വിഷയം"
                        else -> "Learning Topic"
                    },
                    fontSize = theme.titleFontSizeSp.sp,
                    fontWeight = theme.titleFontWeight.toStudioFontWeight(),
                    fontFamily = theme.titleFontFamily.toStudioFontFamily(),
                    lineHeight = (theme.titleFontSizeSp * theme.titleLineHeightMultiplier).sp,
                    letterSpacing = theme.titleLetterSpacingSp.sp,
                    textAlign = designTextAlign(theme.headingAlignment),
                    color = parseHexColor(theme.titleTextHex, Color(0xFF344054)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(parseHexColor(theme.titleBackgroundHex, Color(0xFFE8E4F8)), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                )
                Text(
                    text = when (language) {
                        "Telugu" -> "ముఖ్య భావనలు"
                        "Hindi" -> "मुख्य अवधारणाएँ"
                        "Tamil" -> "முக்கிய கருத்துகள்"
                        "Kannada" -> "ಪ್ರಮುಖ ಪರಿಕಲ್ಪನೆಗಳು"
                        "Malayalam" -> "പ്രധാന ആശയങ്ങൾ"
                        else -> "Key Concepts"
                    },
                    fontSize = theme.sectionFontSizeSp.sp,
                    fontWeight = theme.sectionFontWeight.toStudioFontWeight(),
                    fontFamily = theme.sectionFontFamily.toStudioFontFamily(),
                    lineHeight = (theme.sectionFontSizeSp * theme.sectionLineHeightMultiplier).sp,
                    letterSpacing = theme.sectionLetterSpacingSp.sp,
                    textAlign = designTextAlign(theme.headingAlignment),
                    color = parseHexColor(theme.sectionTextHex, Color(0xFF344054)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(parseHexColor(theme.sectionBackgroundHex, Color(0xFFE2F2E8)), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                )
                Text(
                    text = if (language == "Telugu") "ఉపశీర్షిక" else "Subheading",
                    fontSize = theme.subheadingFontSizeSp.sp,
                    fontWeight = theme.subheadingFontWeight.toStudioFontWeight(),
                    fontFamily = theme.subheadingFontFamily.toStudioFontFamily(),
                    lineHeight = (theme.subheadingFontSizeSp * theme.subheadingLineHeightMultiplier).sp,
                    letterSpacing = theme.subheadingLetterSpacingSp.sp,
                    textAlign = designTextAlign(theme.headingAlignment),
                    color = parseHexColor(theme.subheadingTextHex, Color(0xFF344054)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(parseHexColor(theme.subheadingBackgroundHex, Color(0xFFFCE8D8)), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                )
                Text(
                    text = when (language) {
                        "Telugu" -> "ఇది ప్రివ్యూ నమూనా. అసలు కంటెంట్ దాని భాషలోనే ఇక్కడ చూపబడుతుంది."
                        "Hindi" -> "यह एक पूर्वावलोकन है। मूल सामग्री अपनी भाषा में दिखाई जाएगी।"
                        "Tamil" -> "இது ஒரு முன்னோட்டம். அசல் உள்ளடக்கம் அதன் மொழியில் காட்டப்படும்."
                        "Kannada" -> "ಇದು ಪೂರ್ವವೀಕ್ಷಣೆ. ಮೂಲ ವಿಷಯವು ಅದರ ಭಾಷೆಯಲ್ಲೇ ಕಾಣಿಸುತ್ತದೆ."
                        "Malayalam" -> "ഇത് ഒരു പ്രിവ്യൂ ആണ്. യഥാർത്ഥ ഉള്ളടക്കം അതിന്റെ ഭാഷയിൽ കാണിക്കും."
                        else -> "This is a sample preview. Original content appears here in its existing language."
                    },
                    fontSize = theme.bodyFontSizeSp.sp,
                    fontWeight = theme.bodyFontWeight.toStudioFontWeight(),
                    fontFamily = theme.bodyFontFamily.toStudioFontFamily(),
                    lineHeight = (theme.bodyFontSizeSp * theme.bodyLineHeightMultiplier).sp,
                    letterSpacing = theme.bodyLetterSpacingSp.sp,
                    textAlign = designTextAlign(theme.textAlignment),
                    color = parseHexColor(theme.contentTextHex, Color(0xFF344054))
                )
            }
        }

    }
}

private fun designTextAlign(value: String): TextAlign = when (value.uppercase()) {
    "CENTER" -> TextAlign.Center
    "END" -> TextAlign.End
    "JUSTIFY" -> TextAlign.Justify
    else -> TextAlign.Start
}

private fun Int.toStudioFontWeight(): FontWeight = when {
    this >= 800 -> FontWeight.ExtraBold
    this >= 700 -> FontWeight.Bold
    this >= 600 -> FontWeight.SemiBold
    this >= 500 -> FontWeight.Medium
    else -> FontWeight.Normal
}

private fun String.toStudioFontFamily(): FontFamily = when {
    contains("serif", ignoreCase = true) && !contains("sans", ignoreCase = true) -> FontFamily.Serif
    contains("mono", ignoreCase = true) -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}
