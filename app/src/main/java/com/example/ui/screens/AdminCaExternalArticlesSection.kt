package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.ArticleImageItem
import com.example.model.CurrentAffair
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.ui.components.AppFhdImage
import com.example.ui.components.ArticleLocalImageManagerCard
import com.example.ui.components.ArticleUrlImportCard
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.EducationalTranslationEngine
import com.example.util.ExternalArticleUtils
import com.example.util.FirebaseSyncManager
import com.example.util.LanguagePolicyEngine
import com.example.util.MultilingualExamManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Manual External Article URL Management CMS for Current Affairs Admin Panel.
 *
 * Strictly manual curation:
 * - Admin enters individual article URLs and metadata manually.
 * - Zero automated scraping or copying of third-party article content.
 * - Enforces app/tenant isolation and per-tenant duplicate URL prevention.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCaExternalArticlesSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId
    val config = SampleData.getCurrentAffairsDepartmentConfig(activeAppId)

    val externalArticles = SampleData.currentAffairsState.filter { art ->
        art.isExternalArticle &&
            (art.appId == activeAppId || art.mappedAppIds.contains(activeAppId))
    }

    val categoryOptions = remember(config.categories, externalArticles.size) {
        val merged = LinkedHashSet<String>()
        ExternalArticleUtils.DEFAULT_EXTERNAL_CATEGORIES.forEach { merged.add(it) }
        config.categories.map { it.trim() }.filter { it.isNotBlank() }.forEach { merged.add(it) }
        externalArticles.map { it.category.trim() }.filter { it.isNotBlank() }.forEach { merged.add(it) }
        merged.toList()
    }

    val months = CurrentAffairsDepartmentEngine.MONTHS_LIST
    val years = remember { listOf("2024", "2025", "2026", "2027", "2028") }

    // Form State
    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var externalUrl by remember { mutableStateOf("") }
    var sourceWebsiteName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(categoryOptions.firstOrNull() ?: "Ancient History") }
    var customCategory by remember { mutableStateOf("") }
    var thumbnailUrl by remember { mutableStateOf("") }
    var inlineImageItems by remember { mutableStateOf<List<ArticleImageItem>>(emptyList()) }
    var summary by remember { mutableStateOf("") }
    var extractedContent by remember { mutableStateOf("") }
    var authorName by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("English") }
    var publicationMonth by remember { mutableStateOf("November") }
    var publicationYear by remember { mutableStateOf("2026") }
    var publishedDate by remember { mutableStateOf(CurrentAffairsDepartmentEngine.currentDateStr()) }
    var status by remember { mutableStateOf("PUBLISHED") }
    var importedSourceContentHash by remember { mutableStateOf("") }
    var importedFetchedAt by remember { mutableLongStateOf(0L) }
    var discoveredSubLinks by remember { mutableStateOf<List<com.example.model.DiscoveredSubLink>>(emptyList()) }

    var isUploadingThumb by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var isSaving by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    // Search & Filter State
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var translationStatusFilter by remember { mutableStateOf("ALL") } // ALL, PENDING, APPROVED, REJECTED, FAILED
    var categoryFilter by remember { mutableStateOf("ALL") }
    var languageFilter by remember { mutableStateOf("ALL") }
    var monthFilter by remember { mutableStateOf("ALL") }
    var isBulkProcessingTranslation by remember { mutableStateOf(false) }
    var bulkTranslationStatusMessage by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTarget by remember { mutableStateOf<CurrentAffair?>(null) }
    var fullReviewArticle by remember { mutableStateOf<CurrentAffair?>(null) }
    var showGuidedStudio by remember { mutableStateOf(false) }

    val motherLang = remember(activeAppId) {
        val code = LanguagePolicyEngine.resolveSecondaryLanguageCode(activeAppId)
        SupportedLanguageCatalog.findByCode(code)
    }

    val duplicateReport = remember(externalUrl, activeAppId, externalArticles, editingId) {
        ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = externalUrl,
            appId = activeAppId,
            existingArticles = externalArticles,
            excludeArticleId = editingId
        )
    }

    val urlIsNonBlankInvalid = remember(externalUrl) {
        externalUrl.isNotBlank() && !ExternalArticleUtils.isValidHttpUrl(externalUrl)
    }

    // Zero-permission Android Photo Picker for optional thumbnail image
    val thumbnailPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isUploadingThumb = true
            uploadProgress = 12f
            formError = null
            scope.launch {
                val res = FirebaseSyncManager.uploadCurrentAffairsImageAndAwait(
                    appId = activeAppId,
                    imageUri = uri,
                    folderSegment = "external_articles",
                    fileName = "ext_thumb.jpg",
                    onProgress = { uploadProgress = it }
                )
                isUploadingThumb = false
                if (res.isSuccess) {
                    thumbnailUrl = res.getOrThrow().downloadUrl
                    Toast.makeText(context, "Thumbnail image uploaded.", Toast.LENGTH_SHORT).show()
                } else {
                    formError = res.exceptionOrNull()?.message ?: "Thumbnail upload failed."
                }
            }
        }
    }

    fun clearForm() {
        editingId = null
        title = ""
        externalUrl = ""
        sourceWebsiteName = ""
        customCategory = ""
        thumbnailUrl = ""
        inlineImageItems = emptyList()
        summary = ""
        extractedContent = ""
        authorName = ""
        language = "English"
        publicationMonth = "November"
        publicationYear = "2026"
        publishedDate = CurrentAffairsDepartmentEngine.currentDateStr()
        status = "PUBLISHED"
        importedSourceContentHash = ""
        importedFetchedAt = 0L
        discoveredSubLinks = emptyList()
        formError = null
    }

    val availableFilterMonths = remember(externalArticles) {
        val pairs = externalArticles
            .map { "${it.month.trim()} ${it.year.trim()}".trim() }
            .filter { it.isNotBlank() }
            .distinct()
        listOf("ALL") + pairs
    }

    val availableFilterLanguages = remember(externalArticles) {
        val langs = externalArticles
            .map { it.language.trim().ifBlank { "English" } }
            .distinct()
        listOf("ALL") + langs
    }

    val availableFilterCategories = remember(externalArticles) {
        val cats = externalArticles
            .map { it.category.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        listOf("ALL") + cats
    }

    val filteredExternalArticles = remember(
        externalArticles,
        searchQuery,
        statusFilter,
        translationStatusFilter,
        categoryFilter,
        languageFilter,
        monthFilter,
        motherLang.code
    ) {
        val q = searchQuery.trim()
        externalArticles.filter { art ->
            val statusOk = when (statusFilter) {
                "PUBLISHED" -> !art.isArchived && art.status.equals("PUBLISHED", ignoreCase = true)
                "DRAFT" -> !art.isArchived && art.status.equals("DRAFT", ignoreCase = true)
                else -> true
            }
            val secStatus = art.resolvedTranslationStatus(motherLang.code)
            val transOk = when (translationStatusFilter) {
                "APPROVED" -> secStatus == TranslationWorkflowStatus.APPROVED && art.hasLocalizedText(motherLang.code)
                "PENDING" -> secStatus == TranslationWorkflowStatus.PENDING
                "REJECTED" -> secStatus == TranslationWorkflowStatus.REJECTED
                "FAILED" -> secStatus == TranslationWorkflowStatus.FAILED
                "INCOMPLETE" -> secStatus == TranslationWorkflowStatus.INCOMPLETE
                else -> true
            }
            val catOk = categoryFilter == "ALL" || art.category.equals(categoryFilter, ignoreCase = true)
            val langOk = languageFilter == "ALL" || art.language.equals(languageFilter, ignoreCase = true)
            val monthOk = monthFilter == "ALL" || "${art.month.trim()} ${art.year.trim()}".equals(monthFilter, ignoreCase = true)
            val searchOk = q.isBlank() ||
                art.title.contains(q, ignoreCase = true) ||
                art.sourceWebsiteName.contains(q, ignoreCase = true) ||
                art.externalUrl.contains(q, ignoreCase = true) ||
                art.category.contains(q, ignoreCase = true) ||
                art.summary.contains(q, ignoreCase = true) ||
                art.language.contains(q, ignoreCase = true)
            statusOk && transOk && catOk && langOk && monthOk && searchOk
        }.sortedWith(
            compareByDescending<CurrentAffair> { it.updatedAt }
                .thenByDescending { it.publishedDate }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_external_articles_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showGuidedStudio) {
            GuidedMobileContentStudioDialog(
                initialMode = GuidedStudioMode.CURRENT_AFFAIRS,
                initialAppId = activeAppId,
                onDismiss = { showGuidedStudio = false }
            )
        }
        Button(
            onClick = { showGuidedStudio = true },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .testTag("ca_open_guided_studio_btn")
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open Mobile Guided Current Affairs Studio", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        }
        // Compliance & Tenant Scope Banner
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFEEF2FF),
            border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Public,
                    contentDescription = null,
                    tint = Color(0xFF3730A3),
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Centralized URL Article Extraction & 264-App Publishing",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = Color(0xFF1E1B4B)
                    )
                    Text(
                        text = "English source published centrally to all 264 apps with per-app 2-language translation isolation. Original URL & attribution are preserved; access restrictions are respected.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF4338CA),
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // ADD / EDIT EXTERNAL ARTICLE FORM CARD
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingId != null) "Edit External Article" else "Add External Article URL",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                    if (editingId != null) {
                        TextButton(onClick = { clearForm() }) {
                            Text("Cancel Edit", fontSize = 12.sp, color = Color(0xFFDC2626))
                        }
                    }
                }

                // URL-Based Secure Article Fetch & Extraction
                ArticleUrlImportCard(
                    activeAppId = activeAppId,
                    existingArticles = externalArticles,
                    editingArticleId = editingId,
                    initialUrl = externalUrl,
                    onApplyExtracted = { importedUrl, importedTitle, _, importedSummary, importedBody, importedCover, importedInline, importedAuthor, importedPubDate, importedSource ->
                        externalUrl = importedUrl
                        if (importedTitle.isNotBlank()) title = importedTitle
                        if (importedSummary.isNotBlank()) summary = importedSummary
                        if (importedBody.isNotBlank()) extractedContent = importedBody
                        if (!importedCover.isNullOrBlank()) thumbnailUrl = importedCover
                        if (importedInline.isNotEmpty()) inlineImageItems = importedInline
                        if (importedAuthor.isNotBlank()) authorName = importedAuthor
                        if (importedPubDate.isNotBlank()) publishedDate = importedPubDate
                        if (importedSource.isNotBlank()) sourceWebsiteName = importedSource
                        formError = null
                    },
                    onApplyImportMetadata = { fetchedAt, contentHash ->
                        importedFetchedAt = fetchedAt
                        importedSourceContentHash = contentHash
                    },
                    onApplySubLinks = { subLinks ->
                        if (subLinks.isNotEmpty()) {
                            val merged = LinkedHashMap<String, com.example.model.DiscoveredSubLink>()
                            (discoveredSubLinks + subLinks).forEach { link ->
                                val key = link.normalizedUrl.ifBlank { link.url }.lowercase()
                                if (key.isNotBlank() && !merged.containsKey(key)) {
                                    merged[key] = link
                                }
                            }
                            discoveredSubLinks = merged.values.toList()
                        }
                    }
                )

                if (discoveredSubLinks.isNotEmpty()) {
                    com.example.ui.components.SubLinksManagerCard(
                        activeAppId = activeAppId,
                        parentId = editingId.orEmpty(),
                        parentUrl = externalUrl,
                        subLinks = discoveredSubLinks,
                        onSubLinksChanged = { discoveredSubLinks = it }
                    )
                }

                // 1. Article Title
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        formError = null
                    },
                    label = { Text("Article Title *") },
                    placeholder = { Text("e.g., Mauryan Empire Administration & Key Reforms", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ext_article_title_input")
                )

                // 2. External Article URL
                OutlinedTextField(
                    value = externalUrl,
                    onValueChange = {
                        externalUrl = it
                        formError = null
                    },
                    label = { Text("External Article URL *") },
                    placeholder = { Text("https://www.clearias.com/...", fontSize = 12.sp) },
                    isError = urlIsNonBlankInvalid || duplicateReport.hasDuplicates,
                    singleLine = true,
                    trailingIcon = {
                        if (externalUrl.isNotEmpty()) {
                            IconButton(onClick = { externalUrl = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear URL", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ext_article_url_input")
                )

                if (urlIsNonBlankInvalid) {
                    Text(
                        text = "URL must start with https:// or http:// and contain a valid domain.",
                        fontSize = 11.5.sp,
                        color = Color(0xFFDC2626)
                    )
                }

                if (duplicateReport.hasDuplicates) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_ext_article_duplicate_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = duplicateReport.message,
                                fontSize = 12.sp,
                                color = Color(0xFF991B1B),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // 3. Source Website Name
                OutlinedTextField(
                    value = sourceWebsiteName,
                    onValueChange = {
                        sourceWebsiteName = it
                        formError = null
                    },
                    label = { Text("Source Website Name *") },
                    placeholder = { Text("e.g., ClearIAS, PIB, PRS India", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ext_article_source_input")
                )

                // 4. Category Selector
                Text(
                    text = "Category *",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF334155)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categoryOptions.forEach { cat ->
                        FilterChip(
                            selected = customCategory.isBlank() && category.equals(cat, ignoreCase = true),
                            onClick = {
                                category = cat
                                customCategory = ""
                            },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customCategory,
                    onValueChange = { customCategory = it },
                    label = { Text("Or Custom Category (optional)") },
                    placeholder = { Text("Leave blank to use selected chip above", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 5. Language Selector
                Text(
                    text = "Language *",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF334155)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExternalArticleUtils.SUPPORTED_LANGUAGES.forEach { lang ->
                        FilterChip(
                            selected = language.equals(lang, ignoreCase = true),
                            onClick = { language = lang },
                            label = { Text(lang, fontSize = 11.sp) }
                        )
                    }
                }

                // 6. Publication Month & Year
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    var monthExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = monthExpanded,
                        onExpandedChange = { monthExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = publicationMonth,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Publication Month *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = monthExpanded,
                            onDismissRequest = { monthExpanded = false },
                            containerColor = Color.White
                        ) {
                            months.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m) },
                                    onClick = {
                                        publicationMonth = m
                                        monthExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    var yearExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = yearExpanded,
                        onExpandedChange = { yearExpanded = it },
                        modifier = Modifier.width(116.dp)
                    ) {
                        OutlinedTextField(
                            value = publicationYear,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Year *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = yearExpanded,
                            onDismissRequest = { yearExpanded = false },
                            containerColor = Color.White
                        ) {
                            years.forEach { y ->
                                DropdownMenuItem(
                                    text = { Text(y) },
                                    onClick = {
                                        publicationYear = y
                                        yearExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = publishedDate,
                    onValueChange = { publishedDate = it },
                    label = { Text("Publication Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 7. Author, Summary & Editable Extracted Content
                OutlinedTextField(
                    value = authorName,
                    onValueChange = { authorName = it },
                    label = { Text("Author / Editorial Desk (optional)") },
                    placeholder = { Text("e.g., Editorial Board or Original Author", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ext_article_author_input")
                )

                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Description / Short Summary (optional)") },
                    placeholder = { Text("Brief note about why this article is useful...", fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ext_article_summary_input")
                )

                var showFullScreenEditor by remember { mutableStateOf(false) }
                var publishToAll264Apps by remember { mutableStateOf(true) }
                val bodyWordCount = remember(extractedContent) {
                    extractedContent.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                }

                // Dedicated Full-Screen Article Editor trigger card (replaces cramped 4-12 line box)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF5F3FF),
                    border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Article Body (English Source)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF1E1B4B)
                                )
                                Text(
                                    text = if (extractedContent.isBlank()) {
                                        "No extracted body yet — import a URL or write manually."
                                    } else {
                                        "$bodyWordCount words • ${extractedContent.length} chars • ${inlineImageItems.size} inline image(s)"
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFF4338CA)
                                )
                            }
                            Button(
                                onClick = { showFullScreenEditor = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                                modifier = Modifier.testTag("admin_ext_article_open_editor_btn")
                            ) {
                                Icon(Icons.Default.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Editor", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (extractedContent.isNotBlank()) {
                            Text(
                                text = extractedContent.take(260) + if (extractedContent.length > 260) "…" else "",
                                fontSize = 11.5.sp,
                                color = Color(0xFF334155),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Publish English source centrally to all 264 apps",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E1B4B),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = publishToAll264Apps,
                        onCheckedChange = { publishToAll264Apps = it }
                    )
                }

                if (showFullScreenEditor) {
                    FullScreenArticleEditorDialog(
                        initialTitle = title,
                        initialSummary = summary,
                        initialContent = extractedContent,
                        sourceUrl = externalUrl,
                        sourceWebsiteName = sourceWebsiteName,
                        authorName = authorName,
                        publishedDate = publishedDate,
                        onDismiss = { showFullScreenEditor = false },
                        onSaveDraft = { edTitle, edSummary, edBody ->
                            title = edTitle
                            summary = edSummary
                            extractedContent = edBody
                            status = "DRAFT"
                            showFullScreenEditor = false
                            Toast.makeText(context, "Draft updated. Tap Save to sync to Firestore.", Toast.LENGTH_SHORT).show()
                        },
                        onPublish = { edTitle, edSummary, edBody ->
                            title = edTitle
                            summary = edSummary
                            extractedContent = edBody
                            status = "PUBLISHED"
                            showFullScreenEditor = false
                            Toast.makeText(context, "Ready to publish. Tap Save External Article to distribute.", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                // 8. Local Image Picker & Inline Media Manager (Gallery + Files + Crop + Captions + Reorder)
                ArticleLocalImageManagerCard(
                    activeAppId = activeAppId,
                    coverImageUrl = thumbnailUrl,
                    onCoverImageChanged = { thumbnailUrl = it },
                    inlineImages = inlineImageItems,
                    onInlineImagesChanged = { inlineImageItems = it },
                    onInsertImageMarkdown = { md ->
                        extractedContent = if (extractedContent.isBlank()) md else "$extractedContent\n\n$md"
                    }
                )

                if (isUploadingThumb) {
                    LinearProgressIndicator(
                        progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 9. Publish / Draft Status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Status:",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155)
                    )
                    FilterChip(
                        selected = status == "PUBLISHED",
                        onClick = { status = "PUBLISHED" },
                        label = { Text("Publish", fontSize = 12.sp) },
                        leadingIcon = if (status == "PUBLISHED") {
                            { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("admin_ext_status_publish_chip")
                    )
                    FilterChip(
                        selected = status == "DRAFT",
                        onClick = { status = "DRAFT" },
                        label = { Text("Draft", fontSize = 12.sp) },
                        leadingIcon = if (status == "DRAFT") {
                            { Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("admin_ext_status_draft_chip")
                    )
                }

                if (formError != null) {
                    Text(
                        text = formError!!,
                        fontSize = 12.sp,
                        color = Color(0xFFDC2626),
                        fontWeight = FontWeight.Medium
                    )
                }

                // Submit Actions
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isSaving && !isUploadingThumb && !duplicateReport.hasDuplicates,
                        onClick = {
                            val resolvedCategory = customCategory.trim().ifBlank { category.trim() }
                            val existingArticle = editingId?.let { id -> externalArticles.find { it.id == id } }
                            val rawBody = extractedContent.ifBlank { existingArticle?.content.orEmpty() }
                            // Preserve Markdown inline links [label](url) at their original positions while stripping unsafe HTML
                            val sanitizedBody = if (rawBody.contains("<script", ignoreCase = true) ||
                                rawBody.contains("<iframe", ignoreCase = true) ||
                                rawBody.contains("onerror=", ignoreCase = true) ||
                                rawBody.contains("onload=", ignoreCase = true)
                            ) {
                                UrlArticleContentEngine.sanitizeRichArticleHtml(rawBody)
                            } else {
                                rawBody.trim()
                            }
                            val resolvedFetchedAt = when {
                                importedFetchedAt > 0L -> importedFetchedAt
                                (existingArticle?.fetchedAt ?: 0L) > 0L -> existingArticle!!.fetchedAt
                                sanitizedBody.isNotBlank() && ExternalArticleUtils.isValidHttpUrl(externalUrl) -> System.currentTimeMillis()
                                else -> 0L
                            }
                            val resolvedHash = importedSourceContentHash.ifBlank {
                                existingArticle?.sourceContentHash.orEmpty()
                            }.ifBlank {
                                if (sanitizedBody.isNotBlank() && ExternalArticleUtils.isValidHttpUrl(externalUrl)) {
                                    java.security.MessageDigest.getInstance("SHA-256")
                                        .digest("${externalUrl.trim()}|$sanitizedBody".toByteArray(Charsets.UTF_8))
                                        .joinToString("") { "%02x".format(it) }
                                        .take(32)
                                } else ""
                            }
                            val candidate = ExternalArticleUtils.buildExternalArticleRecord(
                                id = editingId ?: "ext-${UUID.randomUUID().toString().take(10)}",
                                appId = activeAppId,
                                title = title,
                                externalUrl = externalUrl,
                                sourceWebsiteName = sourceWebsiteName,
                                category = resolvedCategory,
                                language = language,
                                month = publicationMonth,
                                year = publicationYear,
                                publishedDate = publishedDate,
                                status = status,
                                summary = summary,
                                content = sanitizedBody,
                                thumbnailUrl = thumbnailUrl,
                                localizedTitles = existingArticle?.localizedTitles.orEmpty(),
                                localizedSummaries = existingArticle?.localizedSummaries.orEmpty(),
                                localizedContents = existingArticle?.localizedContents.orEmpty(),
                                approvedLanguages = existingArticle?.approvedLanguages?.takeIf { it.isNotEmpty() }
                                    ?: mapOf("en" to true),
                                translationStatuses = existingArticle?.translationStatuses.orEmpty(),
                                translationErrors = existingArticle?.translationErrors.orEmpty(),
                                translationRejectionNotes = existingArticle?.translationRejectionNotes.orEmpty(),
                                articleImages = inlineImageItems.map { it.url }.ifEmpty { existingArticle?.articleImages.orEmpty() }.distinct(),
                                translationHidden = existingArticle?.translationHidden ?: false,
                                hiddenAppIdsForTranslation = existingArticle?.hiddenAppIdsForTranslation.orEmpty(),
                                sourceContentHash = resolvedHash,
                                fetchedAt = resolvedFetchedAt,
                                publishedTranslationsAt = existingArticle?.publishedTranslationsAt.orEmpty()
                            ).copy(
                                authorName = authorName.trim(),
                                articleImageItems = inlineImageItems,
                                discoveredSubLinks = discoveredSubLinks,
                                appId = if (publishToAll264Apps) "ALL" else (existingArticle?.appId?.ifBlank { activeAppId } ?: activeAppId),
                                mappedAppIds = if (publishToAll264Apps) listOf("ALL") else (existingArticle?.mappedAppIds?.ifEmpty { listOf(activeAppId) } ?: listOf(activeAppId))
                            )
                            val check = ExternalArticleUtils.validateExternalArticle(candidate)
                            if (!check.isValid) {
                                formError = check.errors.joinToString("\n")
                                return@Button
                            }
                            isSaving = true
                            formError = null
                            val isCentralPublish = publishToAll264Apps && status.equals("PUBLISHED", ignoreCase = true)
                            scope.launch {
                                val res = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
                                    article = candidate,
                                    auditAction = if (editingId != null) "UPDATE_EXTERNAL_ARTICLE" else "CREATE_EXTERNAL_ARTICLE"
                                )
                                var publishNote = ""
                                if (res.isSuccess && isCentralPublish) {
                                    val targetIds = com.example.data.ExamAppsData.allExams.map { it.id }.distinct()
                                    val distRes = runCatching {
                                        com.example.util.AdminContentLifecycleService.publishMultiAppContent(
                                            contentType = "CURRENT_AFFAIRS_URL",
                                            resourceId = candidate.id,
                                            targetAppIds = targetIds,
                                            payload = mapOf(
                                                "title" to candidate.title,
                                                "summary" to candidate.summary,
                                                "externalUrl" to candidate.externalUrl,
                                                "sourceWebsiteName" to candidate.sourceWebsiteName,
                                                "authorName" to candidate.authorName,
                                                "status" to candidate.status,
                                                "language" to "en"
                                            ),
                                            action = "UPSERT"
                                        )
                                    }
                                    publishNote = distRes.fold(
                                        onSuccess = { published -> " Distributed to ${published.size}/${targetIds.size} app(s)." },
                                        onFailure = { err -> " Central save done; 264-app sync pending: ${err.message}" }
                                    )
                                }
                                isSaving = false
                                if (res.isSuccess) {
                                    val wasEdit = editingId != null
                                    clearForm()
                                    Toast.makeText(
                                        context,
                                        (if (wasEdit) "External article updated." else "External article saved.") + publishNote,
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    formError = res.exceptionOrNull()?.message ?: "Cloud save failed. Please retry."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_ext_article_save_button")
                    ) {
                        if (isSaving) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 20.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Saving external article"
                            )
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (editingId != null) "Update External Article" else "Save External Article",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (editingId != null) {
                        OutlinedButton(
                            onClick = { clearForm() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        // SEARCH, FILTER & MANAGE EXTERNAL ARTICLES CARD
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Manage External Articles (${filteredExternalArticles.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    if (searchQuery.isNotBlank() || statusFilter != "ALL" || translationStatusFilter != "ALL" || categoryFilter != "ALL" || languageFilter != "ALL" || monthFilter != "ALL") {
                        TextButton(onClick = {
                            searchQuery = ""
                            statusFilter = "ALL"
                            translationStatusFilter = "ALL"
                            categoryFilter = "ALL"
                            languageFilter = "ALL"
                            monthFilter = "ALL"
                        }) {
                            Text("Reset Filters", fontSize = 11.5.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search title, source website, URL, category...", fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ext_article_search_input")
                )

                // Status Filter Row
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ALL", "PUBLISHED", "DRAFT").forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                            label = { Text(st, fontSize = 11.sp) }
                        )
                    }
                }

                // Target Language Translation Workflow Status Filter + Bulk Actions
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${motherLang.englishName}:", fontSize = 11.sp, color = Color(0xFF6B21A8), fontWeight = FontWeight.Bold)
                    listOf(
                        "ALL" to "All",
                        "PENDING" to "Pending",
                        "APPROVED" to "Approved",
                        "INCOMPLETE" to "Incomplete",
                        "REJECTED" to "Rejected",
                        "FAILED" to "Failed"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = translationStatusFilter == key,
                            onClick = { translationStatusFilter = key },
                            label = { Text(label, fontSize = 11.sp) },
                            modifier = Modifier.testTag("admin_ext_trans_filter_$key")
                        )
                    }
                }

                if (filteredExternalArticles.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            enabled = !isBulkProcessingTranslation,
                            onClick = {
                                isBulkProcessingTranslation = true
                                bulkTranslationStatusMessage = null
                                scope.launch {
                                    var ok = 0
                                    var failed = 0
                                    val targetCode = motherLang.code
                                    val targets = filteredExternalArticles.filter { art ->
                                        val st = art.resolvedTranslationStatus(targetCode)
                                        st != TranslationWorkflowStatus.APPROVED || !art.hasLocalizedText(targetCode)
                                    }
                                    targets.forEach { art ->
                                        val (updated, outcome) =
                                            com.example.util.UrlArticleContentEngine.fetchAndPrepareTranslationsForCurrentAffair(
                                                context = context,
                                                article = art,
                                                targetLanguageCodes = listOf(targetCode)
                                            )
                                        if (!updated.localizedContents[targetCode].isNullOrBlank() &&
                                            outcome.persistenceError == null &&
                                            outcome.failedLanguages[targetCode] == null
                                        ) {
                                            ok++
                                        } else {
                                            failed++
                                        }
                                    }
                                    isBulkProcessingTranslation = false
                                    bulkTranslationStatusMessage =
                                        "Prepared $ok complete ${motherLang.englishName} article translation(s)" +
                                            if (failed > 0) " ($failed could not fetch, translate, or save a complete body)" else ""
                                }
                            },
                            modifier = Modifier.height(36.dp).testTag("admin_ext_bulk_translate_btn")
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isBulkProcessingTranslation) "Translating..." else "Auto-Translate ${motherLang.englishName}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            enabled = !isBulkProcessingTranslation,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            onClick = {
                                isBulkProcessingTranslation = true
                                bulkTranslationStatusMessage = null
                                scope.launch {
                                    var approved = 0
                                    var blocked = 0
                                    val targetCode = motherLang.code
                                    filteredExternalArticles.forEach { art ->
                                        val (_, validation) =
                                            com.example.util.UrlArticleContentEngine.verifyAndApproveCurrentAffairTranslation(
                                                article = art,
                                                languageCode = targetCode,
                                                cloudWriter = { updated ->
                                                    CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
                                                        article = updated,
                                                        auditAction = "BULK_APPROVE_EXTERNAL_SECONDARY"
                                                    )
                                                }
                                            )
                                        if (validation.isValid) {
                                            approved++
                                        } else {
                                            blocked++
                                        }
                                    }
                                    isBulkProcessingTranslation = false
                                    bulkTranslationStatusMessage = "Approved $approved ${motherLang.englishName} translation(s)" + if (blocked > 0) ", blocked $blocked invalid" else ""
                                }
                            },
                            modifier = Modifier.height(36.dp).testTag("admin_ext_bulk_approve_btn")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Bulk Approve ${motherLang.englishName}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    bulkTranslationStatusMessage?.let { msg ->
                        Text(msg, fontSize = 11.5.sp, color = Color(0xFF1E40AF), fontWeight = FontWeight.SemiBold)
                    }
                }

                // Category Filter Row (shown when external articles exist)
                if (availableFilterCategories.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Category:", fontSize = 11.sp, color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                        availableFilterCategories.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = cat },
                                label = { Text(if (cat == "ALL") "All" else cat, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Language & Month Filter Rows
                if (availableFilterLanguages.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Language:", fontSize = 11.sp, color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                        availableFilterLanguages.forEach { lang ->
                            FilterChip(
                                selected = languageFilter == lang,
                                onClick = { languageFilter = lang },
                                label = { Text(if (lang == "ALL") "All" else lang, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                if (availableFilterMonths.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Month:", fontSize = 11.sp, color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                        availableFilterMonths.forEach { m ->
                            FilterChip(
                                selected = monthFilter == m,
                                onClick = { monthFilter = m },
                                label = { Text(if (m == "ALL") "All" else m, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                if (filteredExternalArticles.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = if (externalArticles.isEmpty()) "No external articles added yet" else "No external articles match your filters",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                } else {
                    filteredExternalArticles.forEach { art ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (!art.imageUrl.isNullOrBlank()) {
                                        AppFhdImage(
                                            imageUrl = art.imageUrl,
                                            contentDescription = art.title,
                                            contentScale = ContentScale.Fit,
                                            preserveAspectRatio = true,
                                            cacheBustKey = "admin_ext_list_${art.id}_${art.imageUrl.hashCode()}",
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFF8FAFC))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFEEF2FF)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Link,
                                                contentDescription = null,
                                                tint = Color(0xFF4338CA),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFEEF2FF)
                                            ) {
                                                Text(
                                                    text = art.sourceWebsiteName.ifBlank { "External" },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF3730A3),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "${art.category} • ${art.language}",
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF64748B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = art.title,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = art.externalUrl,
                                            fontSize = 11.sp,
                                            color = Color(0xFF2563EB),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${art.month} ${art.year} • ${art.publishedDate}",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }

                                    AdminCaStatusPill(
                                        text = if (art.status.equals("PUBLISHED", ignoreCase = true)) "PUBLISHED" else "DRAFT",
                                        color = if (art.status.equals("PUBLISHED", ignoreCase = true)) Color(0xFF059669) else Color(0xFFD97706)
                                    )
                                }

                                if (art.summary.isNotBlank()) {
                                    Text(
                                        text = art.summary,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF475569),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                val motherStatus = art.resolvedTranslationStatus(motherLang.code)
                                val motherErrorMsg = art.resolvedTranslationError(motherLang.code)
                                val motherRejectionMsg = art.resolvedRejectionNote(motherLang.code)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AdminCaStatusPill(text = "EN: Published", color = Color(0xFF059669))
                                    AdminCaStatusPill(
                                        text = "${motherLang.code.uppercase()}: ${motherStatus.label}",
                                        color = when (motherStatus) {
                                            TranslationWorkflowStatus.APPROVED -> Color(0xFF0284C7)
                                            TranslationWorkflowStatus.REJECTED -> Color(0xFFDC2626)
                                            TranslationWorkflowStatus.FAILED -> Color(0xFFB91C1C)
                                            TranslationWorkflowStatus.INCOMPLETE -> Color(0xFFB45309)
                                            TranslationWorkflowStatus.PENDING -> Color(0xFFD97706)
                                            else -> Color(0xFFD97706)
                                        }
                                    )
                                }
                                if ((motherStatus == TranslationWorkflowStatus.FAILED ||
                                        motherStatus == TranslationWorkflowStatus.INCOMPLETE) &&
                                    motherErrorMsg.isNotBlank()
                                ) {
                                    Text(
                                        text = "${motherLang.englishName} Translation Issue: $motherErrorMsg",
                                        fontSize = 11.sp,
                                        color = Color(0xFFB45309),
                                        fontWeight = FontWeight.Medium
                                    )
                                } else if (motherStatus == TranslationWorkflowStatus.REJECTED && motherRejectionMsg.isNotBlank()) {
                                    Text(
                                        text = "${motherLang.englishName} Rejected: $motherRejectionMsg",
                                        fontSize = 11.sp,
                                        color = Color(0xFFDC2626),
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (!art.translationHidden) "Translations Shown to Students" else "Translations Hidden (English Only)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (!art.translationHidden) Color(0xFF059669) else Color(0xFFDC2626)
                                    )
                                    Switch(
                                        checked = !art.translationHidden,
                                        onCheckedChange = { show ->
                                            scope.launch {
                                                com.example.util.UrlArticleContentEngine.setCurrentAffairTranslationVisibility(
                                                    article = art,
                                                    translationHidden = !show
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("admin_ext_vis_switch_${art.id}")
                                    )
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { fullReviewArticle = art },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("admin_ext_review_${art.id}")
                                    ) {
                                        Icon(Icons.Default.RateReview, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Review", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { fullReviewArticle = art },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("admin_ext_full_review_${art.id}")
                                    ) {
                                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("2-Lang Full", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }

                                    TextButton(onClick = {
                                        editingId = art.id
                                        title = art.title
                                        externalUrl = art.externalUrl
                                        sourceWebsiteName = art.sourceWebsiteName
                                        discoveredSubLinks = art.discoveredSubLinks
                                        if (categoryOptions.any { it.equals(art.category, ignoreCase = true) }) {
                                            category = categoryOptions.first { it.equals(art.category, ignoreCase = true) }
                                            customCategory = ""
                                        } else {
                                            customCategory = art.category
                                        }
                                        thumbnailUrl = art.imageUrl.orEmpty()
                                        inlineImageItems = art.resolveImageItems()
                                        summary = art.summary
                                        extractedContent = art.content
                                        authorName = art.authorName
                                        language = art.language.ifBlank { "English" }
                                        publicationMonth = art.month.ifBlank { "November" }
                                        publicationYear = art.year.ifBlank { "2026" }
                                        publishedDate = art.publishedDate
                                        status = if (art.status.equals("DRAFT", ignoreCase = true)) "DRAFT" else "PUBLISHED"
                                        importedSourceContentHash = art.sourceContentHash
                                        importedFetchedAt = art.fetchedAt
                                        formError = null
                                    }, modifier = Modifier.testTag("admin_ext_edit_${art.id}")) { Text("Edit", fontSize = 11.5.sp) }

                                    val isPublished = art.status.equals("PUBLISHED", ignoreCase = true)
                                    TextButton(onClick = {
                                        val nextStatus = if (isPublished) "DRAFT" else "PUBLISHED"
                                        scope.launch {
                                            val res = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
                                                article = art.copy(status = nextStatus, isArchived = false),
                                                auditAction = if (nextStatus == "PUBLISHED") "PUBLISH_EXTERNAL_ARTICLE" else "UNPUBLISH_EXTERNAL_ARTICLE"
                                            )
                                            Toast.makeText(
                                                context,
                                                if (res.isSuccess) {
                                                    if (nextStatus == "PUBLISHED") "External article published." else "Moved to Draft."
                                                } else {
                                                    res.exceptionOrNull()?.message ?: "Status update failed."
                                                },
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }) {
                                        Text(
                                            text = if (isPublished) "Unpublish" else "Publish",
                                            fontSize = 11.5.sp,
                                            color = if (isPublished) Color(0xFFD97706) else Color(0xFF059669)
                                        )
                                    }

                                    TextButton(onClick = { fullReviewArticle = art }) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Review Inside", fontSize = 11.5.sp)
                                    }

                                    TextButton(onClick = { pendingDeleteTarget = art }) {
                                        Text("Delete", fontSize = 11.5.sp, color = Color(0xFFDC2626))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    if (pendingDeleteTarget != null) {
        val target = pendingDeleteTarget!!
        AlertDialog(
            onDismissRequest = { pendingDeleteTarget = null },
            title = { Text("Delete External Article", fontWeight = FontWeight.Bold) },
            text = {
                Text("Permanently remove \"${target.title}\" (${target.sourceWebsiteName}) from this app?")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        pendingDeleteTarget = null
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.deleteExternalArticleConfirmed(target)
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "External article deleted." else (res.exceptionOrNull()?.message ?: "Delete failed."),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    fullReviewArticle?.let { targetArticle ->
        AdminUrlArticleTranslationDialog(
            initialTarget = UrlReviewTarget.ExternalCa(targetArticle),
            onDismiss = { fullReviewArticle = null },
            onUpdated = {}
        )
    }
}

@Composable
private fun ExternalArticleTranslationReviewDialog(
    article: CurrentAffair,
    motherLang: com.example.model.SupportedLanguage,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var motherTitle by remember(article.id) {
        mutableStateOf(article.localizedTitles?.get(motherLang.code).orEmpty())
    }
    var motherSummary by remember(article.id) {
        mutableStateOf(article.localizedSummaries?.get(motherLang.code).orEmpty())
    }
    var motherStatus by remember(article.id) {
        mutableStateOf(article.resolvedTranslationStatus(motherLang.code))
    }
    var motherError by remember(article.id) {
        mutableStateOf(article.resolvedTranslationError(motherLang.code))
    }
    var motherRejectionNote by remember(article.id) {
        mutableStateOf(article.resolvedRejectionNote(motherLang.code))
    }

    var isTranslating by remember { mutableStateOf(false) }
    var isSavingReview by remember { mutableStateOf(false) }
    var reviewError by remember { mutableStateOf<String?>(null) }

    fun persistExternalTranslationUpdate(auditAction: String) {
        val translatedBody = (article.localizedContents as Map<String, String>?)?.get(motherLang.code).orEmpty()
        if (motherStatus == TranslationWorkflowStatus.APPROVED && translatedBody.isBlank()) {
            motherStatus = TranslationWorkflowStatus.PENDING
            reviewError = "Translate and review the full URL article body in 2-Lang Full before approving."
            return
        }
        val nextTitles = (article.localizedTitles ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put("en", article.title)
                if (motherTitle.isNotBlank()) put(motherLang.code, motherTitle.trim()) else remove(motherLang.code)
            }
        val nextSummaries = (article.localizedSummaries ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                if (article.summary.isNotBlank()) put("en", article.summary)
                if (motherSummary.isNotBlank()) put(motherLang.code, motherSummary.trim()) else remove(motherLang.code)
            }
        val nextApprovals = (article.approvedLanguages ?: mapOf("en" to true))
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put("en", true)
                put(
                    motherLang.code,
                    motherStatus == TranslationWorkflowStatus.APPROVED &&
                        motherTitle.isNotBlank() &&
                        translatedBody.isNotBlank()
                )
            }
        val nextStatuses = (article.translationStatuses ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put(motherLang.code, motherStatus.code)
            }
        val nextErrors = (article.translationErrors ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                if (motherError.isNotBlank()) put(motherLang.code, motherError) else remove(motherLang.code)
            }
        val nextRejections = (article.translationRejectionNotes ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                if (motherRejectionNote.isNotBlank() && motherStatus == TranslationWorkflowStatus.REJECTED) {
                    put(motherLang.code, motherRejectionNote.trim())
                } else {
                    remove(motherLang.code)
                }
            }
        val updated = article.copy(
            content = article.content,
            navigationTarget = "EXTERNAL_READER",
            localizedTitles = nextTitles,
            localizedSummaries = nextSummaries,
            approvedLanguages = nextApprovals,
            translationStatuses = nextStatuses,
            translationErrors = nextErrors,
            translationRejectionNotes = nextRejections,
            updatedAt = System.currentTimeMillis()
        )
        isSavingReview = true
        reviewError = null
        scope.launch {
            val res = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
                article = updated,
                auditAction = auditAction
            )
            isSavingReview = false
            if (res.isSuccess) {
                Toast.makeText(context, "Translations & verification status saved.", Toast.LENGTH_SHORT).show()
                onSaved()
            } else {
                reviewError = res.exceptionOrNull()?.message ?: "Save failed."
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSavingReview) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFF6F9FC),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 680.dp)
                .fillMaxHeight(0.92f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFEDE9FE))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Review & Verify Translations",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1E1B4B)
                        )
                        Text(
                            text = "Unified Two-Language Review: English (Default) + ${motherLang.englishName} (${motherLang.nativeLabel}).",
                            fontSize = 11.sp,
                            color = Color(0xFF4338CA)
                        )
                    }
                    IconButton(onClick = onDismiss, enabled = !isSavingReview, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF1E1B4B))
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEEF2FF),
                        border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "ENGLISH (DEFAULT • PUBLISHED)",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF3730A3)
                            )
                            Text(article.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            if (article.summary.isNotBlank()) {
                                Text(article.summary, fontSize = 12.sp, color = Color(0xFF334155))
                            }
                        }
                    }

                    OutlinedButton(
                        enabled = !isTranslating && !isSavingReview,
                        onClick = {
                            isTranslating = true
                            reviewError = null
                            scope.launch {
                                val motherOut = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                                    title = article.title,
                                    summary = article.summary,
                                    content = "",
                                    targetLanguageCode = motherLang.code
                                )
                                if (motherOut.isSuccess) {
                                    motherTitle = motherOut.title
                                    motherSummary = motherOut.summary
                                    motherStatus = TranslationWorkflowStatus.PENDING
                                    motherError = ""
                                } else {
                                    motherStatus = TranslationWorkflowStatus.FAILED
                                    motherError = motherOut.errorMessage
                                    reviewError = motherOut.errorMessage
                                }
                                isTranslating = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_ext_auto_translate_btn")
                    ) {
                        if (isTranslating) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 16.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Translating article"
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Translating...", fontSize = 12.sp)
                        } else {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Translate / Retry ${motherLang.englishName}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFEAF7F1),
                        border = BorderStroke(1.dp, Color(0xFFB7E4CF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${motherLang.englishName} (${motherLang.nativeLabel})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF166534)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = motherStatus.label,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (motherStatus == TranslationWorkflowStatus.APPROVED) Color(0xFF059669) else Color(0xFFD97706)
                                    )
                                    Switch(
                                        checked = motherStatus == TranslationWorkflowStatus.APPROVED,
                                        onCheckedChange = { checked ->
                                            if (checked && motherTitle.isBlank()) {
                                                Toast.makeText(context, "Enter ${motherLang.englishName} title before approving.", Toast.LENGTH_SHORT).show()
                                            } else if (checked &&
                                                (article.localizedContents as Map<String, String>?)?.get(motherLang.code).isNullOrBlank()
                                            ) {
                                                Toast.makeText(
                                                    context,
                                                    "Translate the full article body in 2-Lang Full before approving.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                motherStatus = if (checked) TranslationWorkflowStatus.APPROVED else TranslationWorkflowStatus.PENDING
                                                if (checked) motherError = ""
                                            }
                                        },
                                        modifier = Modifier.testTag("admin_ext_approve_mother_switch")
                                    )
                                }
                            }
                            if (motherError.isNotBlank()) {
                                Text(motherError, fontSize = 11.sp, color = Color(0xFFB91C1C))
                            }
                            OutlinedTextField(
                                value = motherTitle,
                                onValueChange = { motherTitle = it },
                                label = { Text("${motherLang.englishName} Title") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = motherSummary,
                                onValueChange = { motherSummary = it },
                                label = { Text("${motherLang.englishName} Summary") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = motherRejectionNote,
                                onValueChange = { motherRejectionNote = it },
                                label = { Text("Rejection Note (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    enabled = !isSavingReview,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                    onClick = {
                                        motherStatus = TranslationWorkflowStatus.REJECTED
                                        motherError = ""
                                        if (motherRejectionNote.isBlank()) {
                                            motherRejectionNote = "Needs ${motherLang.englishName} correction"
                                        }
                                        persistExternalTranslationUpdate("REJECT_EXTERNAL_ARTICLE_TRANSLATION")
                                    },
                                    modifier = Modifier.weight(1f).testTag("admin_ext_reject_secondary_btn")
                                ) {
                                    Icon(Icons.Default.ThumbDown, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reject", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    enabled = !isSavingReview,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    onClick = {
                                        val titleCheck = EducationalTranslationEngine.validateTranslationOutput(motherLang.code, motherTitle, article.title)
                                        val sumCheck = if (motherSummary.isNotBlank()) {
                                            EducationalTranslationEngine.validateTranslationOutput(motherLang.code, motherSummary, article.summary)
                                        } else null
                                        if (!titleCheck.isValid) {
                                            motherStatus = TranslationWorkflowStatus.FAILED
                                            motherError = titleCheck.errorMessage
                                            reviewError = titleCheck.errorMessage
                                        } else if (sumCheck != null && !sumCheck.isValid) {
                                            motherStatus = TranslationWorkflowStatus.FAILED
                                            motherError = sumCheck.errorMessage
                                            reviewError = sumCheck.errorMessage
                                        } else {
                                            motherStatus = TranslationWorkflowStatus.APPROVED
                                            motherError = ""
                                            motherRejectionNote = ""
                                            reviewError = null
                                            persistExternalTranslationUpdate("APPROVE_EXTERNAL_ARTICLE_TRANSLATION")
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("admin_ext_approve_secondary_btn")
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Approve", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (reviewError != null) {
                        Text(reviewError!!, fontSize = 12.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.SemiBold)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFEDE9FE))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSavingReview,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = !isSavingReview,
                        onClick = {
                            if (motherStatus == TranslationWorkflowStatus.APPROVED) {
                                if ((article.localizedContents as Map<String, String>?)?.get(motherLang.code).isNullOrBlank()) {
                                    motherStatus = TranslationWorkflowStatus.PENDING
                                    reviewError = "Translate and review the full URL article body in 2-Lang Full before approving."
                                    return@Button
                                }
                                val titleCheck = EducationalTranslationEngine.validateTranslationOutput(motherLang.code, motherTitle, article.title)
                                if (!titleCheck.isValid) {
                                    motherStatus = TranslationWorkflowStatus.FAILED
                                    motherError = titleCheck.errorMessage
                                    reviewError = titleCheck.errorMessage
                                    return@Button
                                }
                            }
                            persistExternalTranslationUpdate("REVIEW_EXTERNAL_ARTICLE_TRANSLATIONS")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_ext_save_review_button")
                    ) {
                        if (isSavingReview) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Saving review"
                            )
                        } else {
                            Text("Save Review", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
