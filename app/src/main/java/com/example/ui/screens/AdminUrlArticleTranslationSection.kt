package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.model.CurrentAffair
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.model.WebUrlContentModel
import com.example.util.MultilingualExamManager
import com.example.util.UniversalCurrentAffairsManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch

private sealed class AdminUrlListEntry(val stableKey: String) {
    data class SyllabusUrl(val model: WebUrlContentModel) : AdminUrlListEntry("syl_${model.id}")
    data class UniversalCaUrl(val model: WebUrlContentModel) : AdminUrlListEntry("univ_${model.id}")
    data class CaExternal(val article: CurrentAffair) : AdminUrlListEntry("ca_${article.id}")
}

@Composable
fun AdminUrlArticleTranslationSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps = SampleData.appsListState
    val syllabusRevision = SampleData.subjectUpdateRevision.intValue
    val activeAppId by SampleData.currentActiveAppId

    var filterKind by remember { mutableIntStateOf(0) } // 0=All, 1=Syllabus, 2=CA Articles, 3=Central CA
    var filterAppId by remember { mutableStateOf("ALL") }
    var isBulkTranslating by remember { mutableStateOf(false) }
    var bulkProgressText by remember { mutableStateOf<String?>(null) }
    var reviewingTarget by remember { mutableStateOf<UrlReviewTarget?>(null) }
    var showGuidedStudio by remember { mutableStateOf(false) }

    val entries = remember(
        filterKind,
        filterAppId,
        syllabusRevision,
        SampleData.webUrlContentsState.size,
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.size,
        SampleData.currentAffairsState.size
    ) {
        buildList {
            if (filterKind == 0 || filterKind == 1) {
                SampleData.webUrlContentsState
                    .filter { filterAppId == "ALL" || it.appId.equals(filterAppId, ignoreCase = true) }
                    .forEach { add(AdminUrlListEntry.SyllabusUrl(it)) }
            }
            if (filterKind == 0 || filterKind == 2) {
                SampleData.currentAffairsState
                    .filter { it.isExternalArticle }
                    .filter {
                        filterAppId == "ALL" ||
                            it.appId.equals(filterAppId, ignoreCase = true) ||
                            it.mappedAppIds.any { m -> m.equals(filterAppId, ignoreCase = true) }
                    }
                    .forEach { add(AdminUrlListEntry.CaExternal(it)) }
            }
            if (filterKind == 0 || filterKind == 3) {
                UniversalCurrentAffairsManager.currentAffairsWebUrlsState
                    .filter {
                        filterAppId == "ALL" ||
                            it.appId.equals("ALL", ignoreCase = true) ||
                            it.appId.equals(filterAppId, ignoreCase = true)
                    }
                    .forEach { add(AdminUrlListEntry.UniversalCaUrl(it)) }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_url_article_translation_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF3F0FF),
                border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "URL Article 2-Language Studio",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1E1B4B)
                            )
                            Text(
                                text = "Fetch full formatted URL articles, translate into English + Exam Secondary Language, verify/approve, and control student visibility.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF475569)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                        ) {
                            Text(
                                text = "${entries.size} URL(s)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1D4ED8),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Kind Filter
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val kinds = listOf("All URLs", "Syllabus URLs", "CA Articles", "Central CA URLs")
                        items(kinds.indices.toList()) { idx ->
                            FilterChip(
                                selected = filterKind == idx,
                                onClick = { filterKind = idx },
                                label = { Text(kinds[idx], fontSize = 11.sp) },
                                modifier = Modifier.testTag("url_studio_kind_$idx")
                            )
                        }
                    }

                    // App Filter
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = filterAppId == "ALL",
                                onClick = { filterAppId = "ALL" },
                                label = { Text("All Exam Apps", fontSize = 11.sp) }
                            )
                        }
                        items(apps, key = { it.id }) { app ->
                            FilterChip(
                                selected = filterAppId.equals(app.id, ignoreCase = true),
                                onClick = { filterAppId = app.id },
                                label = { Text(app.shortName.ifBlank { app.name }, fontSize = 11.sp) }
                            )
                        }
                    }

                    Button(
                        onClick = { showGuidedStudio = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("url_studio_open_guided_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Mobile Guided Studio (8-Step Workflow)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }

                    Button(
                        enabled = !isBulkTranslating && entries.isNotEmpty(),
                        onClick = {
                            isBulkTranslating = true
                            scope.launch {
                                var processed = 0
                                entries.forEachIndexed { index, entry ->
                                    bulkProgressText = "Preparing ${index + 1}/${entries.size}..."
                                    val targetLangs = when (entry) {
                                        is AdminUrlListEntry.SyllabusUrl -> MultilingualExamManager.getReaderLanguagesForExam(
                                            entry.model.appId.ifBlank { activeAppId },
                                            respectStudentVisibility = false
                                        ).map { it.code }
                                        is AdminUrlListEntry.UniversalCaUrl -> MultilingualExamManager.getReaderLanguagesForExam(
                                            activeAppId,
                                            respectStudentVisibility = false
                                        ).map { it.code }
                                        is AdminUrlListEntry.CaExternal -> MultilingualExamManager.getReaderLanguagesForExam(
                                            entry.article.appId.ifBlank { activeAppId },
                                            respectStudentVisibility = false
                                        ).map { it.code }
                                    }
                                    when (entry) {
                                        is AdminUrlListEntry.SyllabusUrl ->
                                            UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                                                context = context,
                                                urlModel = entry.model,
                                                targetLanguageCodes = targetLangs,
                                                isUniversalCa = false
                                            )
                                        is AdminUrlListEntry.UniversalCaUrl ->
                                            UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                                                context = context,
                                                urlModel = entry.model,
                                                targetLanguageCodes = targetLangs,
                                                isUniversalCa = true
                                            )
                                        is AdminUrlListEntry.CaExternal ->
                                            UrlArticleContentEngine.fetchAndPrepareTranslationsForCurrentAffair(
                                                context = context,
                                                article = entry.article,
                                                targetLanguageCodes = targetLangs
                                            )
                                    }
                                    processed++
                                }
                                bulkProgressText = null
                                isBulkTranslating = false
                                Toast.makeText(context, "Prepared $processed URL article(s) in 2 languages.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("url_studio_bulk_prepare_btn")
                    ) {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = bulkProgressText ?: "Fetch & Prepare Visible Articles (2 Langs)",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF6F9FC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No URL articles found for this filter. Add Website URLs in Unified Upload, External CA Articles, or Central CA.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(entries, key = { it.stableKey }) { entry ->
                AdminUrlArticleSummaryCard(
                    entry = entry,
                    onReviewClick = {
                        reviewingTarget = when (entry) {
                            is AdminUrlListEntry.SyllabusUrl -> UrlReviewTarget.WebUrl(entry.model, isUniversalCa = false)
                            is AdminUrlListEntry.UniversalCaUrl -> UrlReviewTarget.WebUrl(entry.model, isUniversalCa = true)
                            is AdminUrlListEntry.CaExternal -> UrlReviewTarget.ExternalCa(entry.article)
                        }
                    },
                    onToggleTranslationVisible = { show ->
                        when (entry) {
                            is AdminUrlListEntry.SyllabusUrl -> UrlArticleContentEngine.setWebUrlTranslationVisibility(
                                context = context,
                                urlModel = entry.model,
                                translationHidden = !show,
                                isUniversalCa = false
                            )
                            is AdminUrlListEntry.UniversalCaUrl -> UrlArticleContentEngine.setWebUrlTranslationVisibility(
                                context = context,
                                urlModel = entry.model,
                                translationHidden = !show,
                                isUniversalCa = true
                            )
                            is AdminUrlListEntry.CaExternal -> UrlArticleContentEngine.setCurrentAffairTranslationVisibility(
                                article = entry.article,
                                translationHidden = !show
                            )
                        }
                    }
                )
            }
        }
    }

    reviewingTarget?.let { target ->
        AdminUrlArticleTranslationDialog(
            initialTarget = target,
            onDismiss = { reviewingTarget = null },
            onUpdated = {}
        )
    }

    if (showGuidedStudio) {
        GuidedMobileContentStudioDialog(
            initialMode = GuidedStudioMode.SYLLABUS_THEORY,
            initialAppId = activeAppId,
            onDismiss = { showGuidedStudio = false }
        )
    }
}

@Composable
private fun AdminUrlArticleSummaryCard(
    entry: AdminUrlListEntry,
    onReviewClick: () -> Unit,
    onToggleTranslationVisible: (Boolean) -> Unit
) {
    val activeAppId by SampleData.currentActiveAppId
    val (title, host, badgeLabel, appLabel, hasBody, isShown, langs) = when (entry) {
        is AdminUrlListEntry.SyllabusUrl -> {
            val m = entry.model
            val lvl = when {
                m.isTopicLevel -> "TOPIC URL"
                m.isUnitLevel -> "UNIT URL"
                else -> "SUBJECT URL"
            }
            val langList = MultilingualExamManager.getReaderLanguagesForExam(m.appId.ifBlank { activeAppId }, false)
                .map { lang -> lang.code to m.resolvedTranslationStatus(lang.code) }
            Septuple(
                m.title,
                m.sourceHost.ifBlank { m.url },
                lvl,
                m.appId,
                m.content.isNotBlank(),
                !m.translationHidden,
                langList
            )
        }
        is AdminUrlListEntry.UniversalCaUrl -> {
            val m = entry.model
            val langList = MultilingualExamManager.getReaderLanguagesForExam(activeAppId, false)
                .map { lang -> lang.code to m.resolvedTranslationStatus(lang.code) }
            Septuple(
                m.title,
                m.sourceHost.ifBlank { m.url },
                "CENTRAL CA URL",
                m.appId,
                m.content.isNotBlank(),
                !m.translationHidden,
                langList
            )
        }
        is AdminUrlListEntry.CaExternal -> {
            val a = entry.article
            val langList = MultilingualExamManager.getReaderLanguagesForExam(a.appId.ifBlank { activeAppId }, false)
                .map { lang -> lang.code to a.resolvedTranslationStatus(lang.code) }
            Septuple(
                a.title,
                a.sourceWebsiteName.ifBlank { a.externalUrl },
                "CA EXTERNAL",
                a.appId,
                a.content.isNotBlank(),
                !a.translationHidden,
                langList
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF6F9FC),
        border = BorderStroke(1.dp, Color(0xFFDBEAFE)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEFF6FF)) {
                        Text(
                            text = badgeLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF1D4ED8),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (hasBody) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                    ) {
                        Text(
                            text = if (hasBody) "Body Fetched" else "Metadata Only",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasBody) Color(0xFF15803D) else Color(0xFFB45309),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        appLabel,
                        fontSize = 10.5.sp,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isShown) "Shown" else "Hidden",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isShown) Color(0xFF059669) else Color(0xFFDC2626),
                        maxLines = 1,
                        softWrap = false
                    )
                    Switch(
                        checked = isShown,
                        onCheckedChange = onToggleTranslationVisible,
                        modifier = Modifier.testTag("url_article_vis_switch_${entry.stableKey}")
                    )
                }
            }

            Text(
                text = title.ifBlank { "Untitled URL Article" },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = host,
                fontSize = 11.sp,
                color = Color(0xFF475569),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                langs.forEach { (code, status) ->
                    val meta = SupportedLanguageCatalog.findByCode(code)
                    val (bg, fg, _) = translationStatusBadgeColors(status)
                    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
                        Text(
                            text = "${meta.code.uppercase()}: ${status.label}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Button(
                onClick = onReviewClick,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("url_article_review_${entry.stableKey}")
            ) {
                Icon(Icons.Default.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Preview, Translate & Approve (2 Langs)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Main URL -> Internal Sub-Links Discovery & Management (Subjects, Units, Topics & Central CA)
            val webUrlModel = when (entry) {
                is AdminUrlListEntry.SyllabusUrl -> entry.model
                is AdminUrlListEntry.UniversalCaUrl -> entry.model
                else -> null
            }
            if (webUrlModel != null && !webUrlModel.isSubLink) {
                val context = LocalContext.current
                val cardScope = rememberCoroutineScope()
                var showSubLinksPanel by remember(webUrlModel.id) { mutableStateOf(false) }
                var discoveringSubLinks by remember(webUrlModel.id) { mutableStateOf(false) }
                var localSubLinks by remember(webUrlModel.id, webUrlModel.discoveredSubLinks) {
                    mutableStateOf(webUrlModel.discoveredSubLinks)
                }

                OutlinedButton(
                    onClick = {
                        if (!showSubLinksPanel && localSubLinks.isEmpty()) {
                            discoveringSubLinks = true
                            showSubLinksPanel = true
                            cardScope.launch {
                                val res = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(
                                    context = context,
                                    rawUrl = webUrlModel.url,
                                    forceRefresh = true
                                )
                                discoveringSubLinks = false
                                res.onSuccess { snap ->
                                    localSubLinks = snap.internalSubLinks
                                    val updatedDoc = webUrlModel.copy(
                                        discoveredSubLinks = snap.internalSubLinks,
                                        title = webUrlModel.title.ifBlank { snap.title },
                                        summary = webUrlModel.summary.ifBlank { snap.summary },
                                        content = webUrlModel.content.ifBlank { snap.markdownContent }
                                    )
                                    if (entry is AdminUrlListEntry.UniversalCaUrl) {
                                        com.example.util.UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(
                                            context = context,
                                            updated = updatedDoc,
                                            syncToCloud = true
                                        )
                                    } else {
                                        SampleData.updateWebUrlContentInPlace(updatedDoc)
                                    }
                                    if (snap.internalSubLinks.isEmpty()) {
                                        Toast.makeText(context, "No internal sub-links found on this page.", Toast.LENGTH_SHORT).show()
                                    }
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Unable to discover sub-links.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } else {
                            showSubLinksPanel = !showSubLinksPanel
                        }
                    },
                    enabled = !discoveringSubLinks,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            discoveringSubLinks -> "Discovering internal sub-links..."
                            showSubLinksPanel -> "Hide Sub-Links (${localSubLinks.size})"
                            localSubLinks.isNotEmpty() -> "Manage Sub-Links (${localSubLinks.size})"
                            else -> "Discover & Manage Sub-Links"
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (showSubLinksPanel && localSubLinks.isNotEmpty()) {
                    com.example.ui.components.SubLinksManagerCard(
                        activeAppId = webUrlModel.appId.ifBlank { activeAppId },
                        parentId = webUrlModel.id,
                        parentUrl = webUrlModel.normalizedUrl.ifBlank { webUrlModel.url },
                        subjectId = webUrlModel.subjectId,
                        unitId = webUrlModel.unitId,
                        topicId = webUrlModel.topicId,
                        subLinks = localSubLinks,
                        enableNestedTheoryMode = (entry is AdminUrlListEntry.SyllabusUrl),
                        onSubLinksChanged = { updatedLinks ->
                            localSubLinks = updatedLinks
                            val updatedDoc = webUrlModel.copy(discoveredSubLinks = updatedLinks)
                            if (entry is AdminUrlListEntry.UniversalCaUrl) {
                                com.example.util.UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(
                                    context = context,
                                    updated = updatedDoc,
                                    syncToCloud = true
                                )
                            } else {
                                SampleData.updateWebUrlContentInPlace(updatedDoc)
                            }
                        }
                    )
                }
            }
        }
    }
}

private data class Septuple<A, B, C, D, E, F, G>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
    val f: F,
    val g: G
)
