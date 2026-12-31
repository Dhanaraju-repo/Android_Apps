package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.DiscoveredSubLink
import com.example.model.SupportedLanguageCatalog
import com.example.model.WebUrlContentModel
import com.example.ui.screens.FullScreenArticleEditorDialog
import com.example.util.LanguagePolicyEngine
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch

/**
 * Reusable Admin Panel component for managing discovered internal sub-links under a Main URL
 * (Current Affairs, Subjects, Units, and Topics).
 *
 * Supports:
 * - Batch or single sub-link fetching with SSRF & same-host validation
 * - Independent Edit (full-screen editor), Save Draft, Preview, Publish/Unpublish, Translate, Delete
 * - Strict parent-child relationship preservation & app-wise isolation
 */
@Composable
fun SubLinksManagerCard(
    activeAppId: String,
    parentId: String,
    parentUrl: String,
    subjectId: String = "",
    unitId: String = "",
    topicId: String = "",
    subLinks: List<DiscoveredSubLink>,
    onSubLinksChanged: (List<DiscoveredSubLink>) -> Unit,
    onPreviewSubLink: ((WebUrlContentModel) -> Unit)? = null,
    enableNestedTheoryMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val revision = SampleData.subjectUpdateRevision.intValue
    val motherLang = remember(activeAppId) {
        SupportedLanguageCatalog.findByCode(LanguagePolicyEngine.resolveSecondaryLanguageCode(activeAppId))
    }

    var isBatchFetching by remember { mutableStateOf(false) }
    var isBatchTranslating by remember { mutableStateOf(false) }
    var editingSubLinkDoc by remember { mutableStateOf<WebUrlContentModel?>(null) }
    var translatingEditDoc by remember { mutableStateOf<WebUrlContentModel?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var translatingSubLinkId by remember { mutableStateOf<String?>(null) }

    val childDocsByUrl = remember(activeAppId, parentId, revision, SampleData.webUrlContentsState.size) {
        SampleData.getChildSubLinksForParent(activeAppId, parentId, includeUnpublished = true)
            .associateBy { it.normalizedUrl.lowercase() }
    }

    fun updateSingleLink(targetNormUrl: String, transform: (DiscoveredSubLink) -> DiscoveredSubLink) {
        onSubLinksChanged(
            subLinks.map { link ->
                val key = link.normalizedUrl.ifBlank { link.url }
                if (key.equals(targetNormUrl, ignoreCase = true)) transform(link) else link
            }
        )
    }

    fun fetchSubLinkBatch(targets: List<DiscoveredSubLink>, publishAfterFetch: Boolean = false) {
        if (targets.isEmpty() || parentUrl.isBlank()) return
        isBatchFetching = true
        statusBanner = "Extracting ${targets.size} sub-link(s) safely..."
        scope.launch {
            var succeeded = 0
            var failed = 0
            val working = subLinks.toMutableList()
            for (link in targets) {
                val idx = working.indexOfFirst {
                    it.normalizedUrl.equals(link.normalizedUrl, ignoreCase = true)
                }
                if (idx >= 0) {
                    working[idx] = working[idx].copy(extractionStatus = "FETCHING", errorMessage = "")
                    onSubLinksChanged(working.toList())
                }
                val res = UrlArticleContentEngine.extractSingleSubLink(
                    context = context,
                    parentUrl = parentUrl,
                    subLink = link
                )
                if (res.isSuccess) {
                    val snap = res.getOrThrow()
                    val savedChild = SampleData.saveSubLinkArticle(
                        appId = activeAppId,
                        parentId = parentId,
                        parentUrl = parentUrl,
                        subjectId = subjectId,
                        unitId = unitId,
                        topicId = topicId,
                        snapshot = snap,
                        isPublished = publishAfterFetch,
                        depth = link.depth.coerceAtLeast(1),
                        discoveredFromUrl = link.discoveredFromUrl.ifBlank { parentUrl },
                        discoveredFromTitle = link.discoveredFromTitle
                    )
                    if (idx >= 0) {
                        working[idx] = working[idx].copy(
                            title = savedChild.title.ifBlank { working[idx].title },
                            linkedArticleId = savedChild.id,
                            extractionStatus = if (publishAfterFetch) "PUBLISHED" else "DRAFT",
                            errorMessage = if (snap.isPartialExtraction) snap.extractionWarning else ""
                        )
                    }
                    succeeded++
                } else {
                    if (idx >= 0) {
                        working[idx] = working[idx].copy(
                            extractionStatus = "FAILED",
                            errorMessage = res.exceptionOrNull()?.message ?: "Extraction failed"
                        )
                    }
                    failed++
                }
                onSubLinksChanged(working.toList())
            }
            isBatchFetching = false
            statusBanner = "Done: $succeeded extracted, $failed failed."
            Toast.makeText(context, statusBanner, Toast.LENGTH_SHORT).show()
        }
    }

    if (subLinks.isEmpty()) return

    val selectedLinks = subLinks.filter { it.isSelected }
    val failedLinks = subLinks.filter { it.extractionStatus == "FAILED" }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF0F9FF),
        border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
        modifier = modifier.fillMaxWidth().testTag("admin_sublinks_manager_card")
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                    Text(
                        text = "Discovered Internal Sub-Links (${subLinks.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0C4A6E)
                    )
                }
                Text(
                    text = "${selectedLinks.size} selected",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0369A1)
                )
            }

            if (!statusBanner.isNullOrBlank()) {
                Text(statusBanner.orEmpty(), fontSize = 11.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.Medium)
            }

            // Action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { fetchSubLinkBatch(selectedLinks, publishAfterFetch = false) },
                    enabled = !isBatchFetching && selectedLinks.isNotEmpty() && parentId.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    if (isBatchFetching) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Fetch Selected (${selectedLinks.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        // Publish already-extracted selected sub-links immediately; fetch any unextracted ones first
                        val alreadySaved = selectedLinks.mapNotNull { link ->
                            childDocsByUrl[link.normalizedUrl.lowercase()]
                        }
                        alreadySaved.forEach { doc ->
                            SampleData.updateWebUrlContentInPlace(
                                doc.copy(isPublished = true, publicationStatus = "PUBLISHED", reviewStatus = "APPROVED")
                            )
                        }
                        val unfetched = selectedLinks.filter { link ->
                            !childDocsByUrl.containsKey(link.normalizedUrl.lowercase())
                        }
                        if (unfetched.isNotEmpty()) {
                            fetchSubLinkBatch(unfetched, publishAfterFetch = true)
                        } else {
                            onSubLinksChanged(
                                subLinks.map { link ->
                                    if (link.isSelected && childDocsByUrl.containsKey(link.normalizedUrl.lowercase())) {
                                        link.copy(extractionStatus = "PUBLISHED")
                                    } else link
                                }
                            )
                            Toast.makeText(context, "Published ${alreadySaved.size} sub-link(s).", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isBatchFetching && selectedLinks.isNotEmpty() && parentId.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Publish Selected", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                if (enableNestedTheoryMode) {
                    Button(
                        onClick = {
                            if (parentId.isBlank() || parentUrl.isBlank()) return@Button
                            isBatchFetching = true
                            statusBanner = "Crawling nested/inherited theory links (depth 2)..."
                            scope.launch {
                                val res = UrlArticleContentEngine.extractTheoryUrlWithInheritedSubLinks(
                                    context = context,
                                    mainUrl = parentUrl,
                                    existingSeedSubLinks = subLinks,
                                    maxDepth = 2,
                                    onProgress = { msg -> statusBanner = msg }
                                )
                                if (res.isSuccess) {
                                    val report = res.getOrThrow()
                                    val updatedLinks = report.discoveredLinks.map { discovered ->
                                        val normKey = discovered.normalizedUrl.lowercase()
                                        val snap = report.extractedSnapshotsByNormUrl[normKey]
                                        if (snap != null) {
                                            val saved = SampleData.saveSubLinkArticle(
                                                appId = activeAppId,
                                                parentId = parentId,
                                                parentUrl = parentUrl,
                                                subjectId = subjectId,
                                                unitId = unitId,
                                                topicId = topicId,
                                                snapshot = snap,
                                                isPublished = false,
                                                depth = discovered.depth,
                                                discoveredFromUrl = discovered.discoveredFromUrl,
                                                discoveredFromTitle = discovered.discoveredFromTitle
                                            )
                                            discovered.copy(
                                                title = saved.title.ifBlank { discovered.title },
                                                linkedArticleId = saved.id,
                                                extractionStatus = if (saved.isPublished) "PUBLISHED" else "DRAFT"
                                            )
                                        } else discovered
                                    }
                                    onSubLinksChanged(updatedLinks)
                                    val d2Count = updatedLinks.count { it.depth >= 2 }
                                    statusBanner = "Crawled ${report.extractedSnapshotsByNormUrl.size} link(s) ($d2Count nested), ${report.failedLinkErrors.size} failed."
                                } else {
                                    statusBanner = "Nested crawl failed: ${res.exceptionOrNull()?.message}"
                                }
                                isBatchFetching = false
                                Toast.makeText(context, statusBanner, Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = !isBatchFetching && !isBatchTranslating && parentId.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 36.dp).testTag("theory_crawl_nested_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Crawl Nested (D2)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val docsToTranslate = childDocsByUrl.values.toList()
                            if (docsToTranslate.isEmpty()) {
                                Toast.makeText(context, "Extract sub-links first before translating.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isBatchTranslating = true
                            scope.launch {
                                var okCount = 0
                                var failCount = 0
                                docsToTranslate.forEachIndexed { i, doc ->
                                    statusBanner = "Translating ${i + 1}/${docsToTranslate.size} into ${motherLang.englishName}..."
                                    val (_, outcome) = UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                                        context = context,
                                        urlModel = doc,
                                        targetLanguageCodes = listOf(motherLang.code),
                                        isUniversalCa = false
                                    )
                                    if (outcome.failedLanguages.isEmpty()) okCount++ else failCount++
                                }
                                isBatchTranslating = false
                                statusBanner = "Translated $okCount/${docsToTranslate.size} sub-link(s) into ${motherLang.englishName}. ($failCount failed — English retained)"
                                Toast.makeText(context, statusBanner, Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = !isBatchFetching && !isBatchTranslating && childDocsByUrl.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 36.dp).testTag("theory_translate_all_sublinks_btn")
                    ) {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isBatchTranslating) "Translating..." else "Translate All (${motherLang.code.uppercase()})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (failedLinks.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { fetchSubLinkBatch(failedLinks, publishAfterFetch = false) },
                        enabled = !isBatchFetching,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry Failed (${failedLinks.size})", fontSize = 11.sp)
                    }
                }

                TextButton(
                    onClick = {
                        val allSelected = selectedLinks.size == subLinks.size
                        onSubLinksChanged(subLinks.map { it.copy(isSelected = !allSelected) })
                    }
                ) {
                    Text(if (selectedLinks.size == subLinks.size) "Clear All" else "Select All", fontSize = 11.sp)
                }
            }

            if (parentId.isBlank()) {
                Text(
                    text = "Save or publish the Main URL article first to attach extracted sub-links under it.",
                    fontSize = 11.sp,
                    color = Color(0xFFB45309)
                )
            }

            // Sub-link rows
            subLinks.forEachIndexed { idx, link ->
                val normKey = link.normalizedUrl.ifBlank { link.url }.lowercase()
                val savedDoc = childDocsByUrl[normKey]
                val effectiveStatus = when {
                    savedDoc?.isPublished == true -> "PUBLISHED"
                    savedDoc != null -> "DRAFT"
                    else -> link.extractionStatus
                }
                val (statusBg, statusFg) = when (effectiveStatus) {
                    "PUBLISHED" -> Color(0xFFDCFCE7) to Color(0xFF166534)
                    "DRAFT", "EXTRACTED" -> Color(0xFFFEF3C7) to Color(0xFF92400E)
                    "FETCHING" -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8)
                    "FAILED" -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
                    else -> Color(0xFFE2E8F0) to Color(0xFF334155)
                }

                val isNested = enableNestedTheoryMode && link.depth >= 2
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, if (isNested) Color(0xFFDDD6FE) else Color(0xFFE0F2FE)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (isNested) 18.dp else 0.dp)
                        .testTag("admin_sublink_row_$idx")
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = link.isSelected,
                                onCheckedChange = { checked ->
                                    updateSingleLink(link.normalizedUrl.ifBlank { link.url }) {
                                        it.copy(isSelected = checked)
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                                if (enableNestedTheoryMode) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (isNested) Color(0xFFEDE9FE) else Color(0xFFE0F2FE)
                                        ) {
                                            Text(
                                                text = if (isNested) "D${link.depth} NESTED" else "D1 DIRECT",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isNested) Color(0xFF6D28D9) else Color(0xFF0369A1),
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        if (isNested && link.discoveredFromTitle.isNotBlank()) {
                                            Text(
                                                text = "From: ${link.discoveredFromTitle}",
                                                fontSize = 9.sp,
                                                color = Color(0xFF64748B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val langStatus = savedDoc?.translationStatuses?.get(motherLang.code).orEmpty()
                                        if (langStatus.isNotBlank()) {
                                            Text(
                                                text = "${motherLang.code.uppercase()}:$langStatus",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (langStatus.contains("FAIL", true)) Color(0xFFB91C1C) else Color(0xFF0F766E)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = savedDoc?.title?.ifBlank { link.title } ?: link.title.ifBlank { link.path },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = link.path.ifBlank { link.url },
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(shape = RoundedCornerShape(50), color = statusBg) {
                                Text(
                                    text = effectiveStatus,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (link.errorMessage.isNotBlank()) {
                            Text(
                                text = link.errorMessage,
                                fontSize = 10.sp,
                                color = if (effectiveStatus == "FAILED") Color(0xFFB91C1C) else Color(0xFFB45309),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 36.dp)
                            )
                        }

                        // Independent item controls: Edit, Preview, Publish/Draft, Translate, Delete
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (savedDoc == null) {
                                TextButton(
                                    onClick = { fetchSubLinkBatch(listOf(link), publishAfterFetch = false) },
                                    enabled = !isBatchFetching && parentId.isNotBlank(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Extract", fontSize = 10.5.sp)
                                }
                            } else {
                                TextButton(
                                    onClick = { editingSubLinkDoc = savedDoc },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Edit", fontSize = 10.5.sp)
                                }
                                if (onPreviewSubLink != null) {
                                    TextButton(
                                        onClick = { onPreviewSubLink(savedDoc) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Preview", fontSize = 10.5.sp)
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val nextPublish = !savedDoc.isPublished
                                        SampleData.updateWebUrlContentInPlace(
                                            savedDoc.copy(
                                                isPublished = nextPublish,
                                                publicationStatus = if (nextPublish) "PUBLISHED" else "DRAFT",
                                                reviewStatus = if (nextPublish) "APPROVED" else "DRAFT"
                                            )
                                        )
                                        updateSingleLink(link.normalizedUrl.ifBlank { link.url }) {
                                            it.copy(extractionStatus = if (nextPublish) "PUBLISHED" else "DRAFT")
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(if (savedDoc.isPublished) "Unpublish" else "Publish", fontSize = 10.5.sp)
                                }
                                TextButton(
                                    onClick = {
                                        translatingSubLinkId = savedDoc.id
                                        scope.launch {
                                            val (_, outcome) = UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                                                context = context,
                                                urlModel = savedDoc,
                                                targetLanguageCodes = listOf(motherLang.code),
                                                isUniversalCa = false
                                            )
                                            translatingSubLinkId = null
                                            val msg = if (outcome.failedLanguages.isEmpty()) {
                                                "Translated into ${motherLang.englishName} (EN + ${motherLang.code.uppercase()})."
                                            } else {
                                                "Translation failed; English retained. (${outcome.failedLanguages.values.firstOrNull()})"
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = translatingSubLinkId != savedDoc.id,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        if (translatingSubLinkId == savedDoc.id) "Translating..." else "EN+${motherLang.code.uppercase()}",
                                        fontSize = 10.5.sp
                                    )
                                }
                                if (enableNestedTheoryMode) {
                                    TextButton(
                                        onClick = { translatingEditDoc = savedDoc },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Edit ${motherLang.code.uppercase()}", fontSize = 10.5.sp)
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (savedDoc != null) {
                                        SampleData.deleteSubLinkArticle(savedDoc.id, parentId)
                                    }
                                    onSubLinksChanged(
                                        subLinks.filterNot {
                                            it.normalizedUrl.equals(link.normalizedUrl, ignoreCase = true)
                                        }
                                    )
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete sub-link",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingSubLinkDoc?.let { doc ->
        FullScreenArticleEditorDialog(
            initialTitle = doc.title,
            initialSummary = doc.summary,
            initialContent = doc.content,
            sourceUrl = doc.url,
            sourceWebsiteName = doc.sourceWebsiteName,
            authorName = doc.authorName,
            publishedDate = doc.publishedDate,
            onDismiss = { editingSubLinkDoc = null },
            onSaveDraft = { newTitle, newSummary, newContent ->
                SampleData.updateWebUrlContentInPlace(
                    doc.copy(
                        title = newTitle.trim(),
                        summary = newSummary.trim(),
                        content = newContent.trim(),
                        isPublished = false,
                        publicationStatus = "DRAFT",
                        reviewStatus = "DRAFT",
                        localizedTitles = doc.localizedTitles + mapOf("en" to newTitle.trim()),
                        localizedSummaries = doc.localizedSummaries + mapOf("en" to newSummary.trim()),
                        localizedContents = doc.localizedContents + mapOf("en" to newContent.trim())
                    )
                )
                editingSubLinkDoc = null
                Toast.makeText(context, "Sub-link draft saved.", Toast.LENGTH_SHORT).show()
            },
            onPublish = { newTitle, newSummary, newContent ->
                SampleData.updateWebUrlContentInPlace(
                    doc.copy(
                        title = newTitle.trim(),
                        summary = newSummary.trim(),
                        content = newContent.trim(),
                        isPublished = true,
                        publicationStatus = "PUBLISHED",
                        reviewStatus = "APPROVED",
                        localizedTitles = doc.localizedTitles + mapOf("en" to newTitle.trim()),
                        localizedSummaries = doc.localizedSummaries + mapOf("en" to newSummary.trim()),
                        localizedContents = doc.localizedContents + mapOf("en" to newContent.trim())
                    )
                )
                editingSubLinkDoc = null
                Toast.makeText(context, "Sub-link published.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    translatingEditDoc?.let { doc ->
        var manualTitle by remember(doc.id) { mutableStateOf(doc.localizedTitles[motherLang.code].orEmpty()) }
        var manualSummary by remember(doc.id) { mutableStateOf(doc.localizedSummaries[motherLang.code].orEmpty()) }
        var manualContent by remember(doc.id) { mutableStateOf(doc.localizedContents[motherLang.code].orEmpty()) }
        AlertDialog(
            onDismissRequest = { translatingEditDoc = null },
            title = {
                Text(
                    "Manual Translation (${motherLang.englishName})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "App: $activeAppId • Source: ${doc.title}",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )
                    OutlinedTextField(
                        value = manualTitle,
                        onValueChange = { manualTitle = it },
                        label = { Text("Translated Title (${motherLang.code.uppercase()})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualSummary,
                        onValueChange = { manualSummary = it },
                        label = { Text("Translated Summary") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualContent,
                        onValueChange = { manualContent = it },
                        label = { Text("Translated Body") },
                        modifier = Modifier.fillMaxWidth().height(160.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        SampleData.updateWebUrlContentInPlace(
                            doc.copy(
                                appId = activeAppId,
                                localizedTitles = doc.localizedTitles + (motherLang.code to manualTitle.trim()),
                                localizedSummaries = doc.localizedSummaries + (motherLang.code to manualSummary.trim()),
                                localizedContents = doc.localizedContents + (motherLang.code to manualContent.trim()),
                                approvedLanguages = doc.approvedLanguages + (motherLang.code to true),
                                translationStatuses = doc.translationStatuses + (motherLang.code to "APPROVED"),
                                translationErrors = doc.translationErrors - motherLang.code,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        translatingEditDoc = null
                        Toast.makeText(context, "Saved manual ${motherLang.englishName} translation for $activeAppId.", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Save & Approve")
                }
            },
            dismissButton = {
                TextButton(onClick = { translatingEditDoc = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
