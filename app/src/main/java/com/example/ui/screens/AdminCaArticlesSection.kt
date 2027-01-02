package com.example.ui.screens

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
import com.example.model.ArticleAttachment
import com.example.model.ArticleImageItem
import com.example.model.CurrentAffair
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.model.normalizeTranslationLanguageCode
import com.example.ui.components.AdminArticleGridCard
import com.example.ui.components.ArticleLocalImageManagerCard
import com.example.ui.components.ArticleUrlImportCard
import com.example.ui.theme.applyLanguageTypography
import com.example.util.ArticleImageUploadHelper
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.EducationalTranslationEngine
import com.example.util.FirebaseSyncManager
import com.example.util.LanguagePolicyEngine
import com.example.util.MultilingualExamManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Advanced Articles Management CMS:
 * - Rich-text formatting toolbar (H2, Bold, Bullet, Quote)
 * - Zero-permission Photo Picker cover image upload & PDF attachments with progress/retry
 * - Autosave draft recovery, validation, duplicate title detection
 * - Draft / Scheduled / Published / Archived lifecycle
 * - Version history with 1-click restore, in-app user preview
 * - Search, filter, sort, multi-select bulk actions, delete confirmation
 */
@Composable
fun AdminCaArticlesSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId
    val config = SampleData.getCurrentAffairsDepartmentConfig(activeAppId)

    val allArticles = SampleData.currentAffairsState.filter {
        !it.isExternalArticle &&
            (it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL"))
    }

    // Editor form state
    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(config.categories.firstOrNull() ?: "AP Current Affairs") }
    var month by remember { mutableStateOf("November") }
    var year by remember { mutableStateOf("2026") }
    var publishedDate by remember { mutableStateOf(CurrentAffairsDepartmentEngine.currentDateStr()) }
    var tagsCsv by remember { mutableStateOf("") }
    var keyPointsRaw by remember { mutableStateOf("") }
    var sourceUrl by remember { mutableStateOf("") }
    var sourceWebsiteName by remember { mutableStateOf("") }
    var authorName by remember { mutableStateOf("") }
    var imageUrl by remember { mutableStateOf("") }
    var inlineImageItems by remember { mutableStateOf<List<ArticleImageItem>>(emptyList()) }
    var seoTitle by remember { mutableStateOf("") }
    var seoDescription by remember { mutableStateOf("") }
    var slug by remember { mutableStateOf("") }
    var showSeoFields by remember { mutableStateOf(false) }
    var autoPrepareTranslationOnSave by remember { mutableStateOf(true) }
    var attachments by remember { mutableStateOf<List<ArticleAttachment>>(emptyList()) }
    var status by remember { mutableStateOf("PUBLISHED") }
    var scheduledDate by remember { mutableStateOf("") }
    var scheduledTime by remember { mutableStateOf("09:00") }
    var isFeatured by remember { mutableStateOf(false) }

    var isUploadingMedia by remember { mutableStateOf(false) }
    var mediaProgress by remember { mutableFloatStateOf(0f) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    // Autosave draft recovery
    var autosaveAvailable by remember(activeAppId) {
        mutableStateOf(CurrentAffairsDepartmentEngine.loadArticleAutosaveDraft(context, activeAppId))
    }

    LaunchedEffect(title, summary, content, category, tagsCsv, keyPointsRaw) {
        if (editingId == null && (title.isNotBlank() || content.isNotBlank())) {
            CurrentAffairsDepartmentEngine.saveArticleAutosaveDraft(
                context = context,
                appId = activeAppId,
                title = title,
                summary = summary,
                content = content,
                category = category,
                tagsCsv = tagsCsv,
                keyPointsRaw = keyPointsRaw
            )
        }
    }

    // List filters, search, sort, pagination & multi-select
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var categoryFilter by remember { mutableStateOf("ALL") }
    var translationFilter by remember { mutableStateOf("ALL") } // ALL, APPROVED, PENDING, NOT_TRANSLATED
    var onlyFeaturedFilter by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf("Newest") }
    var visibleCount by remember(searchQuery, statusFilter, categoryFilter, translationFilter, onlyFeaturedFilter, sortMode) {
        mutableIntStateOf(12)
    }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Dialogs
    var previewArticle by remember { mutableStateOf<CurrentAffair?>(null) }
    var historyArticle by remember { mutableStateOf<CurrentAffair?>(null) }
    var reviewingTranslationsArticle by remember { mutableStateOf<CurrentAffair?>(null) }
    var pendingDeleteTargets by remember { mutableStateOf<List<CurrentAffair>>(emptyList()) }
    val motherLangCode = remember(activeAppId) {
        LanguagePolicyEngine.resolveSecondaryLanguageCode(activeAppId)
    }
    val motherLangSpec = remember(motherLangCode) {
        SupportedLanguageCatalog.findByCode(motherLangCode)
    }

    val duplicateReport = remember(title, allArticles, editingId) {
        CurrentAffairsDepartmentEngine.findDuplicateArticles(
            candidate = CurrentAffair(
                id = editingId ?: "__new__",
                month = month,
                year = year,
                title = title,
                content = content,
                publishedDate = CurrentAffairsDepartmentEngine.currentDateStr()
            ),
            existing = allArticles
        )
    }

    // Zero-permission Photo Picker for cover image
    val coverImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isUploadingMedia = true
            mediaProgress = 10f
            editorError = null
            scope.launch {
                val res = FirebaseSyncManager.uploadCurrentAffairsImageAndAwait(
                    appId = activeAppId,
                    imageUri = uri,
                    folderSegment = "articles",
                    fileName = "article_cover.jpg",
                    onProgress = { mediaProgress = it }
                )
                isUploadingMedia = false
                if (res.isSuccess) {
                    imageUrl = res.getOrThrow().downloadUrl
                    Toast.makeText(context, "Cover image uploaded.", Toast.LENGTH_SHORT).show()
                } else {
                    editorError = res.exceptionOrNull()?.message ?: "Cover image upload failed."
                }
            }
        }
    }

    // Zero-permission SAF picker for PDF attachments
    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isUploadingMedia = true
            mediaProgress = 10f
            editorError = null
            scope.launch {
                val res = FirebaseSyncManager.uploadCurrentAffairsModulePdfAndAwait(
                    context = context,
                    appId = activeAppId,
                    month = month,
                    year = year,
                    pdfUri = uri,
                    folderSegment = "attachments",
                    onProgress = { mediaProgress = it }
                )
                isUploadingMedia = false
                if (res.isSuccess) {
                    val uploaded = res.getOrThrow()
                    attachments = attachments + ArticleAttachment(
                        name = "${title.ifBlank { "Article" }.take(28)}.pdf",
                        url = uploaded.downloadUrl,
                        storagePath = uploaded.storagePath,
                        sizeBytes = uploaded.verifiedSizeBytes
                    )
                    Toast.makeText(context, "Attachment uploaded.", Toast.LENGTH_SHORT).show()
                } else {
                    editorError = res.exceptionOrNull()?.message ?: "Attachment upload failed."
                }
            }
        }
    }

    fun clearEditor() {
        editingId = null
        title = ""
        subtitle = ""
        summary = ""
        content = ""
        publishedDate = CurrentAffairsDepartmentEngine.currentDateStr()
        tagsCsv = ""
        keyPointsRaw = ""
        sourceUrl = ""
        sourceWebsiteName = ""
        authorName = ""
        imageUrl = ""
        inlineImageItems = emptyList()
        seoTitle = ""
        seoDescription = ""
        slug = ""
        attachments = emptyList()
        status = "PUBLISHED"
        scheduledDate = ""
        isFeatured = false
        editorError = null
    }

    fun buildCandidateArticle(): CurrentAffair {
        val existing = editingId?.let { id -> allArticles.find { it.id == id } }
        val words = content.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        val readMinutes = (words / 180).coerceAtLeast(1)
        val resolvedPublishedDate = publishedDate.trim().ifBlank {
            existing?.publishedDate ?: CurrentAffairsDepartmentEngine.currentDateStr()
        }
        val normalizedKeyPoints = keyPointsRaw.lines().map { it.trim() }.filter { it.isNotBlank() }
        val sourceChanged = existing != null && (
            existing.title != title.trim() ||
                existing.summary != summary.trim() ||
                existing.content != content.trim() ||
                existing.keyPoints != normalizedKeyPoints
            )
        val approvals = existing?.approvedLanguages.orEmpty().toMutableMap().apply { put("en", true) }
        val statuses = existing?.translationStatuses.orEmpty().toMutableMap()
        val errors = existing?.translationErrors.orEmpty().toMutableMap()
        if (sourceChanged) {
            val secondaryLanguages = existing?.let { article ->
                article.approvedLanguages.orEmpty().keys +
                    article.translationStatuses.orEmpty().keys +
                    article.localizedTitles.orEmpty().keys +
                    article.localizedSummaries.orEmpty().keys +
                    article.localizedContents.orEmpty().keys +
                    article.localizedKeyPoints.orEmpty().keys
            }.orEmpty().map(::normalizeTranslationLanguageCode)
                .filter { it.isNotBlank() && it != "en" && !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
                .distinct()
            secondaryLanguages.forEach { language ->
                approvals[language] = false
                statuses[language] = TranslationWorkflowStatus.INCOMPLETE.code
                errors[language] = "English article content changed; translate and review this language again."
            }
        }
        val normalizedSlug = slug.trim().ifBlank { UrlArticleContentEngine.generateSeoSlug(title) }
        val normalizedInlineImages = inlineImageItems.mapIndexed { idx, img -> img.copy(displayOrder = idx) }
        return CurrentAffair(
            id = editingId ?: "art-${UUID.randomUUID().toString().take(10)}",
            appId = activeAppId,
            mappedAppIds = listOf(activeAppId),
            month = month.trim(),
            year = year.trim(),
            category = category.trim().ifBlank { "AP Current Affairs" },
            title = title.trim(),
            subtitle = subtitle.trim(),
            summary = summary.trim(),
            content = UrlArticleContentEngine.sanitizeRichArticleHtml(content.trim()),
            keyPoints = normalizedKeyPoints,
            explanation = existing?.explanation,
            tags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() },
            attachments = attachments,
            sourceUrl = sourceUrl.trim().takeIf { it.isNotBlank() },
            sourceWebsiteName = sourceWebsiteName.trim(),
            imageUrl = imageUrl.trim().takeIf { it.isNotBlank() },
            articleImages = normalizedInlineImages.map { it.url }.distinct(),
            articleImageItems = normalizedInlineImages,
            publishedDate = resolvedPublishedDate,
            readTimeMinutes = readMinutes,
            status = status,
            isFeatured = isFeatured,
            isArchived = status.equals("ARCHIVED", ignoreCase = true),
            scheduledDate = scheduledDate.trim(),
            scheduledTime = scheduledTime.trim().ifBlank { "09:00" },
            authorName = authorName.trim(),
            seoTitle = seoTitle.trim().ifBlank { title.trim().take(70) },
            seoDescription = seoDescription.trim().ifBlank { summary.trim().take(160) },
            slug = normalizedSlug,
            localizedTitles = existing?.localizedTitles.orEmpty().toMutableMap().apply {
                put("en", title.trim())
            },
            localizedSubtitles = existing?.localizedSubtitles.orEmpty().toMutableMap().apply {
                if (subtitle.isNotBlank()) put("en", subtitle.trim())
            },
            localizedSummaries = existing?.localizedSummaries.orEmpty().toMutableMap().apply {
                put("en", summary.trim())
            },
            localizedContents = existing?.localizedContents.orEmpty().toMutableMap().apply {
                put("en", UrlArticleContentEngine.sanitizeRichArticleHtml(content.trim()))
            },
            localizedKeyPoints = existing?.localizedKeyPoints.orEmpty().toMutableMap().apply {
                put("en", normalizedKeyPoints)
            },
            localizedExplanations = existing?.localizedExplanations.orEmpty().toMutableMap().apply {
                existing?.explanation?.takeIf { it.isNotBlank() }?.let { put("en", it) }
            },
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationErrors = errors,
            translationRejectionNotes = existing?.translationRejectionNotes.orEmpty(),
            versionHistory = existing?.versionHistory ?: emptyList(),
            updatedAt = System.currentTimeMillis(),
            isSampleContent = existing?.isSampleContent ?: false
        )
    }

    val filteredArticles = remember(
        allArticles,
        searchQuery,
        statusFilter,
        categoryFilter,
        translationFilter,
        onlyFeaturedFilter,
        sortMode,
        motherLangCode
    ) {
        val q = searchQuery.trim()
        allArticles.filter { art ->
            val stOk = when (statusFilter) {
                "PUBLISHED" -> !art.isArchived && art.status.equals("PUBLISHED", true)
                "DRAFT" -> !art.isArchived && art.status.equals("DRAFT", true)
                "SCHEDULED" -> !art.isArchived && art.status.equals("SCHEDULED", true)
                "ARCHIVED" -> art.isArchived || art.status.equals("ARCHIVED", true)
                else -> true
            }
            val catOk = categoryFilter == "ALL" || art.category.equals(categoryFilter, ignoreCase = true)
            val featOk = !onlyFeaturedFilter || art.isFeatured
            val trStatus = art.resolvedTranslationStatus(motherLangCode)
            val trOk = when (translationFilter) {
                "APPROVED" -> trStatus == TranslationWorkflowStatus.APPROVED
                "PENDING" -> trStatus == TranslationWorkflowStatus.PENDING || trStatus == TranslationWorkflowStatus.PENDING_VERIFICATION
                "NOT_TRANSLATED" -> trStatus != TranslationWorkflowStatus.APPROVED && trStatus != TranslationWorkflowStatus.PENDING && trStatus != TranslationWorkflowStatus.PENDING_VERIFICATION
                else -> true
            }
            val searchOk = q.isBlank() ||
                art.title.contains(q, true) ||
                art.subtitle.contains(q, true) ||
                art.category.contains(q, true) ||
                art.authorName.contains(q, true) ||
                art.tags.any { it.contains(q, true) }
            stOk && catOk && featOk && trOk && searchOk
        }.let { list ->
            when (sortMode) {
                "Title A-Z" -> list.sortedBy { it.title.lowercase() }
                "Featured" -> list.sortedWith(compareByDescending<CurrentAffair> { it.isFeatured }.thenByDescending { it.publishedDate })
                else -> list.sortedWith(compareByDescending<CurrentAffair> { it.updatedAt }.thenByDescending { it.publishedDate })
            }
        }
    }
    val paginatedArticles = remember(filteredArticles, visibleCount) {
        filteredArticles.take(visibleCount)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_articles_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Autosave Recovery Banner
        if (autosaveAvailable != null && editingId == null && title.isBlank() && content.isBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFFBEB),
                border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Autosaved Draft Available", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                        Text(autosaveAvailable!!.title.ifBlank { "Untitled draft" }, fontSize = 11.5.sp, color = Color(0xFF78350F), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = {
                        val d = autosaveAvailable!!
                        title = d.title
                        summary = d.summary
                        content = d.content
                        category = d.category
                        tagsCsv = d.tagsCsv
                        keyPointsRaw = d.keyPointsRaw
                        autosaveAvailable = null
                    }) { Text("Restore", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = {
                        CurrentAffairsDepartmentEngine.clearArticleAutosaveDraft(context, activeAppId)
                        autosaveAvailable = null
                    }) { Text("Discard", color = Color(0xFFDC2626)) }
                }
            }
        }

        // ARTICLE EDITOR CARD
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF7F2)),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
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
                        text = if (editingId != null) "Edit Article" else "Compose New Article",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                    TextButton(
                        onClick = { previewArticle = buildCandidateArticle() },
                        enabled = title.isNotBlank() || content.isNotBlank()
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Preview", fontSize = 12.sp)
                    }
                }

                // URL-Based Article Import Card
                ArticleUrlImportCard(
                    activeAppId = activeAppId,
                    existingArticles = SampleData.currentAffairsState.filter {
                        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId)
                    },
                    editingArticleId = editingId,
                    initialUrl = sourceUrl,
                    onApplyExtracted = { importedUrl, importedTitle, importedSubtitle, importedSummary, importedMd, coverUrl, extractedImages, importedAuthor, importedDate, importedSite ->
                        sourceUrl = importedUrl
                        if (importedTitle.isNotBlank()) {
                            title = importedTitle
                            if (slug.isBlank()) slug = UrlArticleContentEngine.generateSeoSlug(importedTitle)
                        }
                        if (importedSubtitle.isNotBlank()) subtitle = importedSubtitle
                        if (importedSummary.isNotBlank()) summary = importedSummary
                        if (importedMd.isNotBlank()) content = importedMd
                        if (!coverUrl.isNullOrBlank()) imageUrl = coverUrl
                        if (extractedImages.isNotEmpty()) inlineImageItems = extractedImages
                        if (importedAuthor.isNotBlank()) authorName = importedAuthor
                        if (importedDate.isNotBlank()) publishedDate = importedDate
                        if (importedSite.isNotBlank()) sourceWebsiteName = importedSite
                    }
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (editingId == null && slug.isBlank()) {
                            slug = UrlArticleContentEngine.generateSeoSlug(it)
                        }
                    },
                    label = { Text("Article Title *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ca_article_title_input")
                )

                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("Article Subtitle (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ca_article_subtitle_input")
                )

                if (duplicateReport.hasDuplicates) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFF7ED),
                        border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "⚠ ${duplicateReport.message}",
                            fontSize = 12.sp,
                            color = Color(0xFFC2410C),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Description / Brief Digest (1–2 lines)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // Expanded Rich-Text Formatting Toolbar (H1-H4, Bold, Italic, Lists, Quote, Link, Table)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(onClick = { content = "$content\n# Heading 1\n" }, label = { Text("H1", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content\n## Heading 2\n" }, label = { Text("H2", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content\n### Heading 3\n" }, label = { Text("H3", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content\n#### Heading 4\n" }, label = { Text("H4", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content **Bold** " }, label = { Text("Bold", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content *Italic* " }, label = { Text("Italic", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content\n- Bullet item" }, label = { Text("• Bullet", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content\n1. Numbered item" }, label = { Text("1. List", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content\n> Key quote" }, label = { Text("Quote", fontSize = 11.sp) })
                    AssistChip(onClick = { content = "$content [Link text](https://example.org) " }, label = { Text("Link", fontSize = 11.sp) })
                    AssistChip(
                        onClick = {
                            content = "$content\n| Parameter | Details |\n| --- | --- |\n| Key | Value |\n"
                        },
                        label = { Text("Table", fontSize = 11.sp) }
                    )
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Article Body (Rich Text) *") },
                    minLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ca_article_body_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = month,
                        onValueChange = { month = it },
                        label = { Text("Month") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Year") },
                        singleLine = true,
                        modifier = Modifier.width(100.dp)
                    )
                }

                OutlinedTextField(
                    value = publishedDate,
                    onValueChange = { publishedDate = it },
                    label = { Text("Publication Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ca_article_published_date_input")
                )

                // Category Chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    config.categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = keyPointsRaw,
                    onValueChange = { keyPointsRaw = it },
                    label = { Text("Key Exam Takeaways (one per line)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tagsCsv,
                        onValueChange = { tagsCsv = it },
                        label = { Text("Tags (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = authorName,
                        onValueChange = { authorName = it },
                        label = { Text("Author") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = sourceUrl,
                    onValueChange = { sourceUrl = it },
                    label = { Text("Official Source URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Local Image Picker (Gallery + Crop + Device Files) & Multi-Image Inline Gallery
                ArticleLocalImageManagerCard(
                    activeAppId = activeAppId,
                    coverImageUrl = imageUrl,
                    onCoverImageChanged = { imageUrl = it },
                    inlineImages = inlineImageItems,
                    onInlineImagesChanged = { inlineImageItems = it },
                    onInsertImageMarkdown = { md -> content = "$content$md" }
                )

                // PDF Attachments
                OutlinedButton(
                    enabled = !isUploadingMedia,
                    onClick = { attachmentPicker.launch(arrayOf("application/pdf", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Attach PDF Document (${attachments.size})", fontSize = 12.sp)
                }
                if (isUploadingMedia) {
                    LinearProgressIndicator(
                        progress = { (mediaProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Collapsible SEO Metadata & URL Slug
                OutlinedButton(
                    onClick = { showSeoFields = !showSeoFields },
                    modifier = Modifier.fillMaxWidth().testTag("admin_ca_toggle_seo_btn")
                ) {
                    Icon(
                        imageVector = if (showSeoFields) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SEO Title, Description & URL Slug", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (showSeoFields) {
                    OutlinedTextField(
                        value = seoTitle,
                        onValueChange = { seoTitle = it },
                        label = { Text("SEO Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_ca_seo_title_input")
                    )
                    OutlinedTextField(
                        value = seoDescription,
                        onValueChange = { seoDescription = it },
                        label = { Text("SEO Meta Description") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("admin_ca_seo_desc_input")
                    )
                    OutlinedTextField(
                        value = slug,
                        onValueChange = { slug = UrlArticleContentEngine.generateSeoSlug(it) },
                        label = { Text("URL Slug") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_ca_seo_slug_input")
                    )
                }

                // Publication Status & Featured Toggle
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED").forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st, fontSize = 11.sp) }
                        )
                    }
                }
                if (status == "SCHEDULED") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = scheduledDate,
                            onValueChange = { scheduledDate = it },
                            label = { Text("Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = scheduledTime,
                            onValueChange = { scheduledTime = it },
                            label = { Text("Time (HH:mm)") },
                            singleLine = true,
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isFeatured, onCheckedChange = { isFeatured = it })
                    Text("Pin as Featured in Latest Articles (Top 20)", fontSize = 12.5.sp)
                }

                if (motherLangCode != "en") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = autoPrepareTranslationOnSave,
                            onCheckedChange = { autoPrepareTranslationOnSave = it }
                        )
                        Text(
                            "Auto-prepare ${motherLangSpec.englishName} draft translation for review (remains unpublished until approved)",
                            fontSize = 12.sp
                        )
                    }
                }

                if (editorError != null) {
                    Text(editorError!!, fontSize = 12.sp, color = Color(0xFFDC2626))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isSaving && !isUploadingMedia,
                        onClick = {
                            val candidate = buildCandidateArticle()
                            val check = CurrentAffairsDepartmentEngine.validateArticle(candidate)
                            if (!check.isValid) {
                                editorError = check.errors.joinToString("\n")
                                return@Button
                            }
                            isSaving = true
                            editorError = null
                            scope.launch {
                                val res = CurrentAffairsDepartmentEngine.saveArticleConfirmed(
                                    article = candidate,
                                    auditAction = if (editingId != null) "UPDATE_ARTICLE" else "CREATE_ARTICLE"
                                )
                                if (res.isSuccess && autoPrepareTranslationOnSave && motherLangCode != "en") {
                                    runCatching {
                                        UrlArticleContentEngine.fetchAndPrepareTranslationsForCurrentAffair(
                                            context = context,
                                            article = candidate,
                                            targetLanguageCodes = listOf(motherLangCode),
                                            forceRefresh = false,
                                            persistToStore = true
                                        )
                                    }
                                }
                                isSaving = false
                                if (res.isSuccess) {
                                    CurrentAffairsDepartmentEngine.clearArticleAutosaveDraft(context, activeAppId)
                                    clearEditor()
                                    Toast.makeText(
                                        context,
                                        if (autoPrepareTranslationOnSave && motherLangCode != "en") {
                                            "Article synced & ${motherLangSpec.englishName} draft prepared for review."
                                        } else {
                                            "Article synced to cloud."
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    editorError = res.exceptionOrNull()?.message ?: "Cloud save failed. Please retry."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_ca_save_article_button")
                    ) {
                        if (isSaving) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Syncing article"
                            )
                        } else {
                            Text(if (editingId != null) "Update & Sync Article" else "Save & Sync Article", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (editingId != null) {
                        OutlinedButton(onClick = { clearEditor() }) { Text("Cancel") }
                    }
                }
            }
        }

        // SEARCH, FILTER & MULTI-SELECT BULK MANAGEMENT
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF3EEFE)),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Manage Articles (${filteredArticles.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by title, category, or tag...", fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ALL", "PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED").forEach { f ->
                        FilterChip(
                            selected = statusFilter == f,
                            onClick = { statusFilter = f },
                            label = { Text(f, fontSize = 11.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = onlyFeaturedFilter,
                        onClick = { onlyFeaturedFilter = !onlyFeaturedFilter },
                        label = { Text("★ Featured", fontSize = 11.sp) }
                    )
                    listOf("ALL" to "All Translations", "APPROVED" to "${motherLangSpec.englishName} Approved", "PENDING" to "Pending Review", "NOT_TRANSLATED" to "Not Translated").forEach { (key, lbl) ->
                        FilterChip(
                            selected = translationFilter == key,
                            onClick = { translationFilter = key },
                            label = { Text(lbl, fontSize = 11.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (listOf("ALL") + config.categories).distinct().forEach { cat ->
                        FilterChip(
                            selected = categoryFilter.equals(cat, ignoreCase = true),
                            onClick = { categoryFilter = cat },
                            label = { Text(if (cat == "ALL") "All Categories" else cat, fontSize = 11.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sort:", fontSize = 11.5.sp, color = Color(0xFF64748B))
                    listOf("Newest", "Title A-Z", "Featured").forEach { s ->
                        AssistChip(onClick = { sortMode = s }, label = { Text(s, fontSize = 11.sp) })
                    }
                }

                // Multi-Select Bulk Action Bar
                if (selectedIds.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEEF2FF),
                        border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${selectedIds.size} selected", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3730A3))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                fun applyBulkStatus(targetStatus: String, archived: Boolean) {
                                    val targets = allArticles.filter { selectedIds.contains(it.id) }
                                    scope.launch {
                                        var okCount = 0
                                        targets.forEach { art ->
                                            val res = CurrentAffairsDepartmentEngine.saveArticleConfirmed(
                                                article = art.copy(status = targetStatus, isArchived = archived),
                                                auditAction = "BULK_$targetStatus"
                                            )
                                            if (res.isSuccess) okCount++
                                        }
                                        selectedIds = emptySet()
                                        Toast.makeText(context, "$okCount/${targets.size} articles updated in cloud.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                Button(onClick = { applyBulkStatus("PUBLISHED", false) }) { Text("Publish", fontSize = 11.sp) }
                                OutlinedButton(onClick = { applyBulkStatus("DRAFT", false) }) { Text("Unpublish", fontSize = 11.sp) }
                                OutlinedButton(onClick = { applyBulkStatus("ARCHIVED", true) }) { Text("Archive", fontSize = 11.sp) }
                                val targetLangMeta = SupportedLanguageCatalog.findByCode(motherLangCode)
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                                    onClick = {
                                        val targets = allArticles.filter { selectedIds.contains(it.id) }
                                        scope.launch {
                                            var approved = 0
                                            var blocked = 0
                                            targets.forEach { art ->
                                                val check = UrlArticleContentEngine.validateCurrentAffairTranslationAccuracy(
                                                    art,
                                                    motherLangCode
                                                )
                                                val nextStatuses = (art.translationStatuses ?: emptyMap()).toMutableMap()
                                                val nextErrors = (art.translationErrors ?: emptyMap()).toMutableMap()
                                                val nextNotes = (art.translationRejectionNotes ?: emptyMap()).toMutableMap()
                                                val nextApprovals = (art.approvedLanguages ?: mapOf("en" to true)).toMutableMap()
                                                if (check.isValid) {
                                                    nextApprovals[motherLangCode] = true
                                                    nextStatuses[motherLangCode] = TranslationWorkflowStatus.APPROVED.code
                                                    nextErrors.remove(motherLangCode)
                                                    nextNotes.remove(motherLangCode)
                                                    approved++
                                                } else {
                                                    nextApprovals[motherLangCode] = false
                                                    nextStatuses[motherLangCode] = TranslationWorkflowStatus.INCOMPLETE.code
                                                    nextErrors[motherLangCode] = check.errorMessage.ifBlank {
                                                        "Translation incomplete for ${targetLangMeta.englishName}."
                                                    }
                                                    blocked++
                                                }
                                                CurrentAffairsDepartmentEngine.saveArticleConfirmed(
                                                    article = art.copy(
                                                        approvedLanguages = nextApprovals,
                                                        translationStatuses = nextStatuses,
                                                        translationErrors = nextErrors,
                                                        translationRejectionNotes = nextNotes,
                                                        updatedAt = System.currentTimeMillis()
                                                    ),
                                                    auditAction = "BULK_APPROVE_SECONDARY_ARTICLES"
                                                )
                                            }
                                            selectedIds = emptySet()
                                            Toast.makeText(
                                                context,
                                                "Approved $approved ${targetLangMeta.englishName} article(s)" + if (blocked > 0) ", $blocked blocked/failed" else "",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("admin_ca_bulk_approve_secondary_btn")
                                ) { Text("Approve Valid ${targetLangMeta.englishName}", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    pendingDeleteTargets = allArticles.filter { selectedIds.contains(it.id) }
                                }) { Text("Delete", fontSize = 11.sp, color = Color(0xFFDC2626)) }
                            }
                        }
                    }
                }

                // Responsive 1 / 2 / 3-Column Grid Layout (Zero Nested Scrolling)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = when {
                        maxWidth >= 960.dp -> 3
                        maxWidth >= 600.dp -> 2
                        else -> 1
                    }
                    val rows = paginatedArticles.chunked(columns)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { art ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        AdminArticleGridCard(
                                            article = art,
                                            secondaryLanguage = if (motherLangCode != "en") motherLangSpec else null,
                                            isSelected = selectedIds.contains(art.id),
                                            onToggleSelect = {
                                                selectedIds = if (selectedIds.contains(art.id)) {
                                                    selectedIds - art.id
                                                } else {
                                                    selectedIds + art.id
                                                }
                                            },
                                            onEdit = {
                                                editingId = art.id
                                                title = art.title
                                                subtitle = art.subtitle
                                                summary = art.summary
                                                content = art.content
                                                category = art.category
                                                month = art.month
                                                year = art.year
                                                publishedDate = art.publishedDate
                                                tagsCsv = art.tags.joinToString(", ")
                                                keyPointsRaw = art.keyPoints.joinToString("\n")
                                                sourceUrl = art.sourceUrl.orEmpty()
                                                sourceWebsiteName = art.sourceWebsiteName
                                                authorName = art.authorName
                                                imageUrl = art.imageUrl.orEmpty()
                                                inlineImageItems = art.resolveImageItems()
                                                seoTitle = art.seoTitle
                                                seoDescription = art.seoDescription
                                                slug = art.slug
                                                attachments = art.attachments
                                                status = art.status
                                                scheduledDate = art.scheduledDate
                                                scheduledTime = art.scheduledTime
                                                isFeatured = art.isFeatured
                                            },
                                            onPreview = { previewArticle = art },
                                            onOpenTranslations = { reviewingTranslationsArticle = art },
                                            onTogglePublish = {
                                                val isCurrentlyPublished = !art.isArchived && art.status.equals("PUBLISHED", true)
                                                val nextStatus = if (isCurrentlyPublished) "DRAFT" else "PUBLISHED"
                                                scope.launch {
                                                    val res = CurrentAffairsDepartmentEngine.saveArticleConfirmed(
                                                        article = art.copy(status = nextStatus, isArchived = false),
                                                        auditAction = if (nextStatus == "PUBLISHED") "PUBLISH_ARTICLE" else "UNPUBLISH_ARTICLE"
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        if (res.isSuccess) {
                                                            if (nextStatus == "PUBLISHED") "Article published live." else "Article moved to Draft."
                                                        } else "Status update failed.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            onDelete = { pendingDeleteTargets = listOf(art) }
                                        )
                                    }
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (filteredArticles.size > paginatedArticles.size) {
                    OutlinedButton(
                        onClick = { visibleCount += 12 },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_ca_load_more_btn")
                    ) {
                        Text(
                            "Load More Articles (${filteredArticles.size - paginatedArticles.size} remaining)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // Version History Modal
    if (historyArticle != null) {
        val target = historyArticle!!
        val fmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US) }
        AlertDialog(
            onDismissRequest = { historyArticle = null },
            title = { Text("Version History", fontWeight = FontWeight.Bold) },
            text = {
                if (target.versionHistory.isEmpty()) {
                    Text("No prior revisions recorded yet. Future edits automatically create restore points.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        target.versionHistory.forEach { snap ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("v${snap.versionNumber} • ${snap.title}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${snap.savedBy} • ${if (snap.savedAt > 0L) fmt.format(Date(snap.savedAt)) else ""}", fontSize = 11.sp, color = Color(0xFF64748B))
                                    }
                                    TextButton(onClick = {
                                        val restored = CurrentAffairsDepartmentEngine.restoreArticleVersion(target, snap)
                                        historyArticle = null
                                        scope.launch {
                                            val res = CurrentAffairsDepartmentEngine.saveArticleConfirmed(
                                                article = restored,
                                                auditAction = "RESTORE_ARTICLE_VERSION",
                                                details = "Restored version v${snap.versionNumber}"
                                            )
                                            Toast.makeText(
                                                context,
                                                if (res.isSuccess) "Restored v${snap.versionNumber} & synced." else "Restore failed.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }) { Text("Restore", fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyArticle = null }) { Text("Close") } }
        )
    }

    // Delete Confirmation Dialog
    if (pendingDeleteTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteTargets = emptyList() },
            title = { Text("Confirm Article Deletion", fontWeight = FontWeight.Bold) },
            text = {
                Text("Permanently delete ${pendingDeleteTargets.size} article(s) from Firestore? This cannot be undone.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        val toDelete = pendingDeleteTargets
                        pendingDeleteTargets = emptyList()
                        scope.launch {
                            var ok = 0
                            toDelete.forEach { art ->
                                val res = CurrentAffairsDepartmentEngine.deleteArticleConfirmed(art)
                                if (res.isSuccess) {
                                    ok++
                                    art.resolveImageItems().forEach { img ->
                                        ArticleImageUploadHelper.deleteArticleImageFromStorage(context, img)
                                    }
                                    UrlArticleContentEngine.clearCachedArticleAndTranslations(
                                        context = context,
                                        rawUrl = art.externalUrl.ifBlank { art.sourceUrl.orEmpty() },
                                        contentHash = art.sourceContentHash
                                    )
                                }
                            }
                            selectedIds = emptySet()
                            Toast.makeText(context, "Deleted $ok/${toDelete.size} article(s) from cloud.", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTargets = emptyList() }) { Text("Cancel") }
            }
        )
    }

    // Live User Article Reader Preview
    if (previewArticle != null) {
        Dialog(
            onDismissRequest = { previewArticle = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            CurrentAffairsArticleDetailScreen(
                article = previewArticle!!,
                onBack = { previewArticle = null },
                onHome = { previewArticle = null },
                onOpenAttachmentPdf = { _, _ -> }
            )
        }
    }

    // Internal Article Translation Review & Approval Dialog (Unified Two-Language Policy)
    reviewingTranslationsArticle?.let { target ->
        InternalArticleTranslationReviewDialog(
            article = target,
            motherLangCode = motherLangCode,
            onDismiss = { reviewingTranslationsArticle = null },
            onSave = { updated ->
                scope.launch {
                    val res = CurrentAffairsDepartmentEngine.saveArticleConfirmed(
                        article = updated,
                        auditAction = "APPROVE_ARTICLE_TRANSLATIONS",
                        details = "Updated translations & approvals for ${updated.id}"
                    )
                    Toast.makeText(
                        context,
                        if (res.isSuccess) "Translations & approvals synced!" else "Sync failed.",
                        Toast.LENGTH_SHORT
                    ).show()
                    reviewingTranslationsArticle = null
                }
            }
        )
    }
}

@Composable
private fun InternalArticleTranslationReviewDialog(
    article: CurrentAffair,
    motherLangCode: String,
    onDismiss: () -> Unit,
    onSave: (CurrentAffair) -> Unit
) {
    val motherLang = remember(motherLangCode) { SupportedLanguageCatalog.findByCode(motherLangCode) }
    var isDrafting by remember { mutableStateOf(false) }
    var reviewError by remember { mutableStateOf<String?>(null) }

    var motherTitle by remember(article.id) { mutableStateOf(article.localizedTitles?.get(motherLangCode).orEmpty()) }
    var motherSubtitle by remember(article.id) { mutableStateOf(article.localizedSubtitles?.get(motherLangCode).orEmpty()) }
    var motherSummary by remember(article.id) { mutableStateOf(article.localizedSummaries?.get(motherLangCode).orEmpty()) }
    var motherContent by remember(article.id) { mutableStateOf(article.localizedContents?.get(motherLangCode).orEmpty()) }
    var motherKeyPoints by remember(article.id) {
        mutableStateOf(article.localizedKeyPoints?.get(motherLangCode).orEmpty().joinToString("\n"))
    }
    var motherExplanation by remember(article.id) {
        mutableStateOf(article.localizedExplanations?.get(motherLangCode).orEmpty())
    }
    val resolvedImages = remember(article.id) { article.resolveImageItems() }
    val motherImageCaptions = remember(article.id) {
        mutableStateMapOf<String, String>().apply {
            resolvedImages.forEach { img ->
                put(img.id, img.localizedCaptions[motherLangCode].orEmpty())
            }
        }
    }
    var motherStatus by remember(article.id) { mutableStateOf(article.resolvedTranslationStatus(motherLangCode)) }
    var motherError by remember(article.id) { mutableStateOf(article.resolvedTranslationError(motherLangCode)) }
    var motherRejectionNote by remember(article.id) { mutableStateOf(article.resolvedRejectionNote(motherLangCode)) }

    // Completion percentage indicator
    val requiredFieldsCount = 2 +
        (if (article.subtitle.isNotBlank()) 1 else 0) +
        (if (article.summary.isNotBlank()) 1 else 0) +
        (if (article.keyPoints.isNotEmpty()) 1 else 0) +
        (if (!article.explanation.isNullOrBlank()) 1 else 0) +
        resolvedImages.count { it.caption.isNotBlank() }
    val completedFieldsCount = (if (motherTitle.isNotBlank()) 1 else 0) +
        (if (motherContent.isNotBlank()) 1 else 0) +
        (if (article.subtitle.isNotBlank() && motherSubtitle.isNotBlank()) 1 else 0) +
        (if (article.summary.isNotBlank() && motherSummary.isNotBlank()) 1 else 0) +
        (if (article.keyPoints.isNotEmpty() && motherKeyPoints.isNotBlank()) 1 else 0) +
        (if (!article.explanation.isNullOrBlank() && motherExplanation.isNotBlank()) 1 else 0) +
        resolvedImages.count { it.caption.isNotBlank() && !motherImageCaptions[it.id].isNullOrBlank() }
    val completionPct = if (requiredFieldsCount > 0) ((completedFieldsCount * 100) / requiredFieldsCount).coerceIn(0, 100) else 100

    val scope = rememberCoroutineScope()

    fun buildUpdatedArticle(): CurrentAffair {
        val updatedTitles = (article.localizedTitles ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put("en", article.title)
                if (motherTitle.isNotBlank()) put(motherLangCode, motherTitle.trim()) else remove(motherLangCode)
            }
        val updatedSubtitles = (article.localizedSubtitles ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                if (article.subtitle.isNotBlank()) put("en", article.subtitle)
                if (motherSubtitle.isNotBlank()) put(motherLangCode, motherSubtitle.trim()) else remove(motherLangCode)
            }
        val updatedSummaries = (article.localizedSummaries ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put("en", article.summary)
                if (motherSummary.isNotBlank()) put(motherLangCode, motherSummary.trim()) else remove(motherLangCode)
            }
        val updatedContents = (article.localizedContents ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put("en", article.content)
                if (motherContent.isNotBlank()) put(motherLangCode, motherContent.trim()) else remove(motherLangCode)
            }
        val updatedKeyPoints = (article.localizedKeyPoints ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put("en", article.keyPoints)
                val translatedPoints = motherKeyPoints.lines().map { it.trim() }.filter { it.isNotBlank() }
                if (translatedPoints.isNotEmpty()) put(motherLangCode, translatedPoints) else remove(motherLangCode)
            }
        val updatedExplanations = (article.localizedExplanations ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                article.explanation?.takeIf { it.isNotBlank() }?.let { put("en", it) }
                if (motherExplanation.isNotBlank()) put(motherLangCode, motherExplanation.trim())
                else remove(motherLangCode)
            }
        // Preserve image URLs & storagePaths untouched; only update localized captions
        val updatedImages = resolvedImages.map { img ->
            val cap = motherImageCaptions[img.id]?.trim().orEmpty()
            val capsMap = img.localizedCaptions.toMutableMap().apply {
                if (img.caption.isNotBlank()) put("en", img.caption)
                if (cap.isNotBlank()) put(motherLangCode, cap) else remove(motherLangCode)
            }
            img.copy(localizedCaptions = capsMap)
        }
        val draft = article.copy(
            articleImageItems = updatedImages,
            localizedTitles = updatedTitles,
            localizedSubtitles = updatedSubtitles,
            localizedSummaries = updatedSummaries,
            localizedContents = updatedContents,
            localizedKeyPoints = updatedKeyPoints,
            localizedExplanations = updatedExplanations
        )
        val missing = draft.missingLocalizedFields(motherLangCode)
        val effectiveStatus = if (motherStatus == TranslationWorkflowStatus.APPROVED && missing.isNotEmpty()) {
            TranslationWorkflowStatus.INCOMPLETE
        } else {
            motherStatus
        }
        val updatedApprovals = (article.approvedLanguages ?: mapOf("en" to true))
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put("en", true)
                put(motherLangCode, effectiveStatus == TranslationWorkflowStatus.APPROVED && draft.hasLocalizedText(motherLangCode))
            }
        val updatedStatuses = (article.translationStatuses ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                put(motherLangCode, effectiveStatus.code)
            }
        val updatedErrors = (article.translationErrors ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                val error = motherError.ifBlank {
                    if (effectiveStatus == TranslationWorkflowStatus.INCOMPLETE) {
                        "Translation incomplete. Missing translated ${missing.joinToString(", ")}."
                    } else ""
                }
                if (error.isNotBlank()) put(motherLangCode, error) else remove(motherLangCode)
            }
        val updatedNotes = (article.translationRejectionNotes ?: emptyMap())
            .filterKeys { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toMutableMap().apply {
                if (motherStatus == TranslationWorkflowStatus.REJECTED && motherRejectionNote.isNotBlank()) {
                    put(motherLangCode, motherRejectionNote.trim())
                } else {
                    remove(motherLangCode)
                }
            }
        return article.copy(
            articleImageItems = updatedImages,
            localizedTitles = updatedTitles,
            localizedSubtitles = updatedSubtitles,
            localizedSummaries = updatedSummaries,
            localizedContents = updatedContents,
            localizedKeyPoints = updatedKeyPoints,
            localizedExplanations = updatedExplanations,
            approvedLanguages = updatedApprovals,
            translationStatuses = updatedStatuses,
            translationErrors = updatedErrors,
            translationRejectionNotes = updatedNotes,
            updatedAt = System.currentTimeMillis()
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF6F9FC)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Surface(color = Color(0xFFEDE9FE), border = BorderStroke(1.dp, Color(0xFFD8D0FA))) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Translation Studio • ${motherLang.englishName} (${motherLang.nativeLabel})", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1E1B4B))
                            Text(article.title, fontSize = 11.sp, color = Color(0xFF4338CA), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (completionPct == 100) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = "$completionPct% ($completedFieldsCount/$requiredFieldsCount)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (completionPct == 100) Color(0xFF166534) else Color(0xFF92400E),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val sideBySide = maxWidth >= 720.dp
                    val originalPane: @Composable () -> Unit = {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFEAF7F1),
                            border = BorderStroke(1.dp, Color(0xFFB7E4CF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("ORIGINAL ENGLISH (PUBLISHED BY DEFAULT)", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF065F46))
                                Text(article.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                if (article.subtitle.isNotBlank()) {
                                    Text(article.subtitle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                                }
                                if (article.summary.isNotBlank()) {
                                    Text(article.summary, fontSize = 11.5.sp, color = Color(0xFF334155))
                                }
                                Text(article.content, fontSize = 11.5.sp, color = Color(0xFF1E293B))
                                if (resolvedImages.isNotEmpty()) {
                                    Text("Image URLs (locked & preserved): ${resolvedImages.size}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF065F46))
                                }
                            }
                        }
                    }
                    val translatedPane: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${motherLang.englishName} (${motherLang.nativeLabel}) • ${motherStatus.label}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = translationStatusBadgeColors(motherStatus).second
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (!isDrafting) {
                                            isDrafting = true
                                            reviewError = null
                                            scope.launch {
                                                val outcome = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                                                    title = article.title,
                                                    summary = article.summary,
                                                    content = article.content,
                                                    keyPoints = article.keyPoints,
                                                    targetLanguageCode = motherLangCode,
                                                    explanation = article.explanation.orEmpty()
                                                )
                                                motherTitle = outcome.title
                                                motherSummary = outcome.summary
                                                motherContent = outcome.content
                                                motherKeyPoints = outcome.keyPoints.joinToString("\n")
                                                motherExplanation = outcome.explanation
                                                if (article.subtitle.isNotBlank()) {
                                                    val subOut = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                                                        title = article.subtitle,
                                                        summary = "",
                                                        content = "",
                                                        targetLanguageCode = motherLangCode
                                                    )
                                                    if (subOut.title.isNotBlank()) motherSubtitle = subOut.title
                                                }
                                                resolvedImages.forEach { img ->
                                                    if (img.caption.isNotBlank()) {
                                                        val capOut = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                                                            title = img.caption,
                                                            summary = "",
                                                            content = "",
                                                            targetLanguageCode = motherLangCode
                                                        )
                                                        if (capOut.title.isNotBlank()) motherImageCaptions[img.id] = capOut.title
                                                    }
                                                }
                                                if (outcome.isSuccess) {
                                                    motherStatus = TranslationWorkflowStatus.PENDING_VERIFICATION
                                                    motherError = ""
                                                } else {
                                                    motherStatus = TranslationWorkflowStatus.FAILED
                                                    motherError = outcome.errorMessage
                                                    reviewError = outcome.errorMessage
                                                }
                                                isDrafting = false
                                            }
                                        }
                                    },
                                    enabled = !isDrafting,
                                    modifier = Modifier.testTag("admin_ca_translate_retry_btn")
                                ) {
                                    if (isDrafting) com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 16.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Translating article"
                                    ) else Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Auto-Translate / Retry", fontSize = 11.5.sp)
                                }
                            }

                            if (motherError.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(motherError, fontSize = 11.5.sp, color = Color(0xFF991B1B), modifier = Modifier.padding(8.dp))
                                }
                            }

                            OutlinedTextField(
                                value = motherTitle,
                                onValueChange = { motherTitle = it },
                                label = { Text("Translated Title (${motherLang.nativeLabel})") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (article.subtitle.isNotBlank() || motherSubtitle.isNotBlank()) {
                                OutlinedTextField(
                                    value = motherSubtitle,
                                    onValueChange = { motherSubtitle = it },
                                    label = { Text("Translated Subtitle (${motherLang.nativeLabel})") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OutlinedTextField(
                                value = motherSummary,
                                onValueChange = { motherSummary = it },
                                label = { Text("Translated Summary") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = motherContent,
                                onValueChange = { motherContent = it },
                                label = { Text("Translated Body") },
                                minLines = 5,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (article.keyPoints.isNotEmpty()) {
                                OutlinedTextField(
                                    value = motherKeyPoints,
                                    onValueChange = { motherKeyPoints = it },
                                    label = { Text("Translated Key Points (one per line)") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (!article.explanation.isNullOrBlank()) {
                                OutlinedTextField(
                                    value = motherExplanation,
                                    onValueChange = { motherExplanation = it },
                                    label = { Text("Translated Exam Relevance") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            resolvedImages.forEachIndexed { idx, img ->
                                if (img.caption.isNotBlank() || !motherImageCaptions[img.id].isNullOrBlank()) {
                                    OutlinedTextField(
                                        value = motherImageCaptions[img.id].orEmpty(),
                                        onValueChange = { motherImageCaptions[img.id] = it },
                                        label = { Text("Image #${idx + 1} Caption (${motherLang.nativeLabel}) — EN: ${img.caption.take(32)}") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = motherRejectionNote,
                                onValueChange = { motherRejectionNote = it },
                                label = { Text("Rejection Note (if rejecting)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (sideBySide) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(0.45f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) { originalPane() }
                            Column(
                                modifier = Modifier.weight(0.55f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) { translatedPane() }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            originalPane()
                            translatedPane()
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Approve & Publish ${motherLang.englishName}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Switch(
                            checked = motherStatus == TranslationWorkflowStatus.APPROVED,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    val check = UrlArticleContentEngine.validateCurrentAffairTranslationAccuracy(
                                        buildUpdatedArticle(),
                                        motherLangCode
                                    )
                                    if (!check.isValid) {
                                        motherStatus = TranslationWorkflowStatus.INCOMPLETE
                                        motherError = check.errorMessage
                                        reviewError = check.errorMessage
                                    } else {
                                        motherStatus = TranslationWorkflowStatus.APPROVED
                                        motherError = ""
                                        motherRejectionNote = ""
                                        reviewError = null
                                    }
                                } else {
                                    motherStatus = TranslationWorkflowStatus.PENDING_VERIFICATION
                                    motherError = ""
                                    motherRejectionNote = ""
                                    reviewError = null
                                }
                            },
                            modifier = Modifier.testTag("admin_ca_approve_toggle")
                        )
                    }

                    if (reviewError != null) {
                        Text(reviewError!!, fontSize = 12.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(color = Color(0xFFEDE9FE), border = BorderStroke(1.dp, Color(0xFFD8D0FA))) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(0.9f)) { Text("Cancel") }
                        OutlinedButton(
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                            onClick = {
                                motherStatus = TranslationWorkflowStatus.REJECTED
                                motherError = ""
                                if (motherRejectionNote.isBlank()) motherRejectionNote = "Needs ${motherLang.englishName} correction"
                                onSave(buildUpdatedArticle())
                            },
                            modifier = Modifier.weight(1f).testTag("admin_ca_reject_secondary_btn")
                        ) { Text("Reject") }
                        Button(
                            onClick = {
                                if (motherStatus == TranslationWorkflowStatus.APPROVED) {
                                    val check = UrlArticleContentEngine.validateCurrentAffairTranslationAccuracy(
                                        buildUpdatedArticle(),
                                        motherLangCode
                                    )
                                    if (!check.isValid) {
                                        motherStatus = TranslationWorkflowStatus.INCOMPLETE
                                        motherError = check.errorMessage
                                        reviewError = check.errorMessage
                                        return@Button
                                    }
                                }
                                onSave(buildUpdatedArticle())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            modifier = Modifier.weight(1.1f).testTag("admin_ca_save_translations_btn")
                        ) {
                            Text("Save & Sync", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
