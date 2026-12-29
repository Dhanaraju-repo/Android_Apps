package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.util.AdminSessionManager
import com.example.util.ContentVisibilityResolver
import com.example.util.LearningContentFormat
import com.example.util.ResolvedEntityContentVisibility

/**
 * Admin Panel → Content Management → Content Visibility Settings
 *
 * Decouples three independent axes for every Subject, Unit, and Topic:
 * 1. Content Availability (uploaded MCQs, Theory URL/notes, PDFs)
 * 2. Publishing Status (Draft vs Published per format)
 * 3. Student Visibility (Show MCQ / Show Theory / Show PDF — all 8 combinations)
 */
@Composable
fun AdminContentVisibilityTab() {
    val context = LocalContext.current
    val apps = SampleData.appsListState
    var selectedAppId by remember { mutableStateOf(SampleData.currentActiveAppId.value) }
    var appSearchQuery by remember { mutableStateOf("") }
    var appPage by remember { mutableIntStateOf(0) }
    var appPageSize by remember { mutableIntStateOf(20) }
    val filteredApps = remember(apps.size, appSearchQuery) {
        val q = appSearchQuery.trim()
        if (q.isEmpty()) apps.toList()
        else apps.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.shortName.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true) ||
                it.id.contains(q, ignoreCase = true) ||
                it.region.contains(q, ignoreCase = true)
        }
    }
    val totalAppPages = ((filteredApps.size + appPageSize - 1) / appPageSize).coerceAtLeast(1)
    val safeAppPage = appPage.coerceIn(0, totalAppPages - 1)
    val pagedApps = remember(filteredApps, safeAppPage, appPageSize) {
        filteredApps.drop(safeAppPage * appPageSize).take(appPageSize)
    }
    val revision = SampleData.subjectUpdateRevision.intValue
    val questionSig = SampleData.activeQuestionSignature()
    val pdfSize = SampleData.pdfDocumentsState.size
    val urlSize = SampleData.webUrlContentsState.size

    val appSubjects = remember(selectedAppId, revision, SampleData.subjectsState.size) {
        SampleData.getSubjectsForApp(selectedAppId).sortedBy { it.displayOrder }
    }
    var selectedSubjectId by remember(selectedAppId, appSubjects) {
        mutableStateOf(appSubjects.firstOrNull()?.id.orEmpty())
    }
    val selectedSubject = remember(appSubjects, selectedSubjectId) {
        appSubjects.find { it.id == selectedSubjectId } ?: appSubjects.firstOrNull()
    }
    val selectedSubjectMcqs = remember(selectedSubject?.id, selectedAppId, questionSig) {
        selectedSubject?.let { SampleData.getQuestionsCountForSubject(it.id, selectedAppId) } ?: 0
    }
    val selectedSubjectPdfs = remember(selectedSubject?.id, selectedAppId, pdfSize) {
        selectedSubject?.let { SampleData.getPdfsForSubject(selectedAppId, it.id, includeUnpublished = true).size } ?: 0
    }
    val selectedSubjectUrls = remember(selectedSubject?.id, selectedAppId, urlSize) {
        selectedSubject?.let { SampleData.getUrlsForSubject(selectedAppId, it.id, includeUnpublished = true).size } ?: 0
    }
    var showPreviewMatrix by remember { mutableStateOf(false) }
    var theoryEditTarget by remember { mutableStateOf<TheoryEditorTarget?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC)),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Card
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Content Visibility Settings",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF1E3A8A)
                            )
                            Text(
                                text = "Independently toggle visibility & publishing for MCQs, Theory, and PDFs without deleting data.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF1D4ED8)
                            )
                        }
                        OutlinedButton(
                            onClick = { showPreviewMatrix = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("visibility_preview_matrix_button")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = "Preview 8 combinations", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("8 Modes", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Exam App Selector (all 264 apps with search & pagination)
                    if (apps.size > 1) {
                        OutlinedTextField(
                            value = appSearchQuery,
                            onValueChange = {
                                appSearchQuery = it
                                appPage = 0
                            },
                            placeholder = { Text("Search all ${apps.size} apps by name, package, or state...", fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val startIdx = if (filteredApps.isEmpty()) 0 else safeAppPage * appPageSize + 1
                        val endIdx = minOf((safeAppPage + 1) * appPageSize, filteredApps.size)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Showing $startIdx–$endIdx of ${filteredApps.size} matching apps (Total: ${apps.size})",
                                fontSize = 11.sp,
                                color = Color(0xFF1E40AF),
                                fontWeight = FontWeight.Medium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(20, 25, 50, 100).forEach { sizeOption ->
                                    FilterChip(
                                        selected = appPageSize == sizeOption,
                                        onClick = {
                                            appPageSize = sizeOption
                                            appPage = 0
                                        },
                                        label = { Text("$sizeOption", fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(pagedApps, key = { it.id }) { app ->
                                FilterChip(
                                    selected = selectedAppId.equals(app.id, ignoreCase = true),
                                    onClick = { selectedAppId = app.id },
                                    label = { Text(app.shortName.ifBlank { app.name }, fontSize = 11.sp, maxLines = 1) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        if (totalAppPages > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { if (safeAppPage > 0) appPage = safeAppPage - 1 },
                                    enabled = safeAppPage > 0
                                ) { Text("← Prev") }
                                Text(
                                    text = "Page ${safeAppPage + 1} / $totalAppPages",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E3A8A)
                                )
                                TextButton(
                                    onClick = { if (safeAppPage < totalAppPages - 1) appPage = safeAppPage + 1 },
                                    enabled = safeAppPage < totalAppPages - 1
                                ) { Text("Next →") }
                            }
                        }
                    }
                }
            }
        }

        // Subject Picker
        if (appSubjects.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No subjects found for this exam app yet. Create a subject in Syllabus & MCQs first.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(appSubjects, key = { it.id }) { subj ->
                        FilterChip(
                            selected = selectedSubject?.id == subj.id,
                            onClick = { selectedSubjectId = subj.id },
                            label = { Text(subj.name, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("visibility_subject_chip_${subj.id}")
                        )
                    }
                }
            }

            selectedSubject?.let { subject ->
                val subjVisibility = ContentVisibilityResolver.resolveForSubject(
                    subject,
                    selectedSubjectMcqs,
                    selectedSubjectUrls,
                    selectedSubjectPdfs
                )

                item(key = "subj_vis_${subject.id}") {
                    FormatVisibilityControlCard(
                        levelBadge = "SUBJECT",
                        title = subject.name,
                        subtitle = "Categories: ${subject.displayCategoryLabel}",
                        visibility = subjVisibility,
                        accentColor = Color(0xFF1D4ED8),
                        tagPrefix = "vis_subject_${subject.id}",
                        onToggleVisibility = { format, enabled ->
                            if (!AdminSessionManager.checkPermissionOrNotify(context, "Update Subject Visibility")) return@FormatVisibilityControlCard
                            val updated = when (format) {
                                LearningContentFormat.MCQ -> subject.copy(showMcq = enabled)
                                LearningContentFormat.THEORY -> subject.copy(showTheory = enabled)
                                LearningContentFormat.PDF -> subject.copy(showPdf = enabled)
                            }
                            SampleData.updateSubject(updated)
                        },
                        onTogglePublish = { format, published ->
                            if (!AdminSessionManager.checkPermissionOrNotify(context, "Update Subject Publish Status")) return@FormatVisibilityControlCard
                            val updated = when (format) {
                                LearningContentFormat.MCQ -> subject.copy(mcqPublished = published)
                                LearningContentFormat.THEORY -> subject.copy(theoryPublished = published)
                                LearningContentFormat.PDF -> subject.copy(pdfPublished = published)
                            }
                            SampleData.updateSubject(updated)
                        },
                        onEditTheory = {
                            theoryEditTarget = TheoryEditorTarget.ForSubject(subject)
                        }
                    )
                }

                // Units & Topics under selected Subject
                val sortedUnits = subject.units.sortedBy { it.displayOrder }
                sortedUnits.forEach { unit ->
                    val unitMcqs = SampleData.getQuestionsCountForUnit(subject.id, unit.id, selectedAppId)
                    val unitPdfs = SampleData.getPdfsForUnit(selectedAppId, subject.id, unit.id, includeUnpublished = true).size
                    val unitUrls = SampleData.getUrlsForUnit(selectedAppId, subject.id, unit.id, includeUnpublished = true).size
                    val unitVisibility = ContentVisibilityResolver.resolveForUnit(subject, unit, unitMcqs, unitUrls, unitPdfs)

                    item(key = "unit_vis_${unit.id}") {
                        FormatVisibilityControlCard(
                            levelBadge = "UNIT ${unit.unitNumber}",
                            title = unit.name,
                            subtitle = if (!subject.showMcq || !subject.showTheory || !subject.showPdf) {
                                "Inherits hidden Subject-level switches"
                            } else {
                                "${unit.topics.size} topics"
                            },
                            visibility = unitVisibility,
                            accentColor = Color(0xFF047857),
                            tagPrefix = "vis_unit_${unit.id}",
                            onToggleVisibility = { format, enabled ->
                                if (!AdminSessionManager.checkPermissionOrNotify(context, "Update Unit Visibility")) return@FormatVisibilityControlCard
                                val updatedUnit = when (format) {
                                    LearningContentFormat.MCQ -> unit.copy(showMcq = enabled)
                                    LearningContentFormat.THEORY -> unit.copy(showTheory = enabled)
                                    LearningContentFormat.PDF -> unit.copy(showPdf = enabled)
                                }
                                SampleData.updateUnitInSubject(subject.id, updatedUnit)
                            },
                            onTogglePublish = { format, published ->
                                if (!AdminSessionManager.checkPermissionOrNotify(context, "Update Unit Publish Status")) return@FormatVisibilityControlCard
                                val updatedUnit = when (format) {
                                    LearningContentFormat.MCQ -> unit.copy(mcqPublished = published)
                                    LearningContentFormat.THEORY -> unit.copy(theoryPublished = published)
                                    LearningContentFormat.PDF -> unit.copy(pdfPublished = published)
                                }
                                SampleData.updateUnitInSubject(subject.id, updatedUnit)
                            },
                            onEditTheory = {
                                theoryEditTarget = TheoryEditorTarget.ForUnit(subject, unit)
                            }
                        )
                    }

                    val sortedTopics = unit.topics.sortedBy { it.displayOrder }
                    items(sortedTopics, key = { "topic_vis_${unit.id}_${it.id}" }) { topic ->
                        val topicMcqs = SampleData.getQuestionsCountForTopic(subject.id, unit.id, topic.id, selectedAppId)
                        val topicPdfs = SampleData.getPdfsForTopic(selectedAppId, subject.id, unit.id, topic.id, includeUnpublished = true).size
                        val topicUrls = SampleData.getUrlsForTopic(selectedAppId, subject.id, unit.id, topic.id, includeUnpublished = true).size
                        val topicVisibility = ContentVisibilityResolver.resolveForTopic(subject, unit, topic, topicMcqs, topicUrls, topicPdfs)

                        Box(modifier = Modifier.padding(start = 12.dp)) {
                            FormatVisibilityControlCard(
                                levelBadge = "TOPIC",
                                title = topic.name,
                                subtitle = "Student Tabs: ${topicVisibility.visibleTabs(topic.subtopics.isNotEmpty()).joinToString(", ").ifBlank { "None (Unavailable State)" }}",
                                visibility = topicVisibility,
                                accentColor = Color(0xFF7C3AED),
                                tagPrefix = "vis_topic_${topic.id}",
                                onToggleVisibility = { format, enabled ->
                                    if (!AdminSessionManager.checkPermissionOrNotify(context, "Update Topic Visibility")) return@FormatVisibilityControlCard
                                    val updatedTopic = when (format) {
                                        LearningContentFormat.MCQ -> topic.copy(showMcq = enabled)
                                        LearningContentFormat.THEORY -> topic.copy(showTheory = enabled)
                                        LearningContentFormat.PDF -> topic.copy(showPdf = enabled)
                                    }
                                    SampleData.updateTopicInUnit(subject.id, unit.id, updatedTopic)
                                },
                                onTogglePublish = { format, published ->
                                    if (!AdminSessionManager.checkPermissionOrNotify(context, "Update Topic Publish Status")) return@FormatVisibilityControlCard
                                    val updatedTopic = when (format) {
                                        LearningContentFormat.MCQ -> topic.copy(mcqPublished = published)
                                        LearningContentFormat.THEORY -> topic.copy(theoryPublished = published)
                                        LearningContentFormat.PDF -> topic.copy(pdfPublished = published)
                                    }
                                    SampleData.updateTopicInUnit(subject.id, unit.id, updatedTopic)
                                },
                                onEditTheory = {
                                    theoryEditTarget = TheoryEditorTarget.ForTopic(subject, unit, topic)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPreviewMatrix) {
        AlertDialog(
            onDismissRequest = { showPreviewMatrix = false },
            containerColor = Color.White,
            title = { Text("All 8 Visibility Combinations", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Student screens display only formats that are Enabled AND Published AND Available.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF475569)
                    )
                    ContentVisibilityResolver.allEightCombinations.forEach { (m, t, p) ->
                        val resolved = ContentVisibilityResolver.resolve(
                            showMcq = m, showTheory = t, showPdf = p,
                            mcqPublished = true, theoryPublished = true, pdfPublished = true,
                            mcqCount = 10, theoryCount = 1, pdfCount = 1
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(resolved.combinationLabel(), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                Text(
                                    text = "Tabs shown: ${resolved.visibleTabs(hasSubtopics = true).joinToString(" • ").ifBlank { "Unavailable message (no empty tabs)" }}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showPreviewMatrix = false }) { Text("Close") }
            }
        )
    }

    theoryEditTarget?.let { target ->
        ManualTheoryQuickEditDialog(
            target = target,
            onDismiss = { theoryEditTarget = null },
            onSave = { title, url, content, publishTheory ->
                if (!AdminSessionManager.checkPermissionOrNotify(context, "Save Theory Content")) return@ManualTheoryQuickEditDialog
                when (target) {
                    is TheoryEditorTarget.ForSubject -> {
                        SampleData.updateSubject(
                            target.subject.copy(
                                theoryTitle = title,
                                theoryUrl = url,
                                theoryContent = content,
                                theoryPublished = publishTheory
                                // Intentionally does NOT alter showTheory, showMcq, showPdf, MCQs, or PDFs!
                            )
                        )
                    }
                    is TheoryEditorTarget.ForUnit -> {
                        SampleData.updateUnitInSubject(
                            target.subject.id,
                            target.unit.copy(
                                theoryTitle = title,
                                theoryUrl = url,
                                theoryContent = content,
                                theoryPublished = publishTheory
                            )
                        )
                    }
                    is TheoryEditorTarget.ForTopic -> {
                        SampleData.updateTopicInUnit(
                            target.subject.id,
                            target.unit.id,
                            target.topic.copy(
                                theoryTitle = title,
                                theoryUrl = url,
                                theoryContent = content,
                                theoryPublished = publishTheory
                            )
                        )
                    }
                }
                Toast.makeText(context, "Theory content saved without changing visibility toggles.", Toast.LENGTH_SHORT).show()
                theoryEditTarget = null
            }
        )
    }
}

private sealed interface TheoryEditorTarget {
    val label: String
    val initialTitle: String
    val initialUrl: String
    val initialContent: String
    val initialPublished: Boolean

    data class ForSubject(val subject: Subject) : TheoryEditorTarget {
        override val label = "Subject: ${subject.name}"
        override val initialTitle = subject.theoryTitle
        override val initialUrl = subject.theoryUrl
        override val initialContent = subject.theoryContent
        override val initialPublished = subject.theoryPublished
    }
    data class ForUnit(val subject: Subject, val unit: UnitModel) : TheoryEditorTarget {
        override val label = "Unit ${unit.unitNumber}: ${unit.name}"
        override val initialTitle = unit.theoryTitle
        override val initialUrl = unit.theoryUrl
        override val initialContent = unit.theoryContent
        override val initialPublished = unit.theoryPublished
    }
    data class ForTopic(val subject: Subject, val unit: UnitModel, val topic: TopicModel) : TheoryEditorTarget {
        override val label = "Topic: ${topic.name}"
        override val initialTitle = topic.theoryTitle
        override val initialUrl = topic.theoryUrl
        override val initialContent = topic.theoryContent
        override val initialPublished = topic.theoryPublished
    }
}

@Composable
private fun ManualTheoryQuickEditDialog(
    target: TheoryEditorTarget,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, content: String, published: Boolean) -> Unit
) {
    var title by remember { mutableStateOf(target.initialTitle) }
    var url by remember { mutableStateOf(target.initialUrl) }
    var content by remember { mutableStateOf(target.initialContent) }
    var published by remember { mutableStateOf(target.initialPublished) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Edit Theory Content", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(target.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF047857))
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Theory Heading / Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Educational Website URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Structured Notes, Definitions & Examples") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Published (independent of visibility)", fontSize = 12.sp, color = Color(0xFF334155))
                    Switch(checked = published, onCheckedChange = { published = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title.trim(), url.trim(), content.trim(), published) }) {
                Text("Save Theory")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun FormatVisibilityControlCard(
    levelBadge: String,
    title: String,
    subtitle: String,
    visibility: ResolvedEntityContentVisibility,
    accentColor: Color,
    tagPrefix: String,
    onToggleVisibility: (LearningContentFormat, Boolean) -> Unit,
    onTogglePublish: (LearningContentFormat, Boolean) -> Unit,
    onEditTheory: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(4.dp), color = accentColor.copy(alpha = 0.12f)) {
                            Text(levelBadge, fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = accentColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFF1F5F9)) {
                            Text(visibility.combinationLabel(), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, fontSize = 10.5.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = onEditTheory,
                    modifier = Modifier.testTag("${tagPrefix}_edit_theory")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Theory Content", tint = Color(0xFF047857), modifier = Modifier.size(18.dp))
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0))

            FormatControlRow(
                label = "Show MCQ Practice",
                icon = Icons.Default.Layers,
                countText = "${visibility.mcq.itemCount} MCQs",
                isEnabled = visibility.mcq.isEnabled,
                isPublished = visibility.mcq.isPublished,
                isVisibleToStudents = visibility.mcq.isVisibleToStudents,
                tagPrefix = "${tagPrefix}_mcq",
                onToggleEnabled = { onToggleVisibility(LearningContentFormat.MCQ, it) },
                onTogglePublished = { onTogglePublish(LearningContentFormat.MCQ, it) }
            )
            FormatControlRow(
                label = "Show Theory Content",
                icon = Icons.Default.MenuBook,
                countText = "${visibility.theory.itemCount} items",
                isEnabled = visibility.theory.isEnabled,
                isPublished = visibility.theory.isPublished,
                isVisibleToStudents = visibility.theory.isVisibleToStudents,
                tagPrefix = "${tagPrefix}_theory",
                onToggleEnabled = { onToggleVisibility(LearningContentFormat.THEORY, it) },
                onTogglePublished = { onTogglePublish(LearningContentFormat.THEORY, it) }
            )
            FormatControlRow(
                label = "Show PDF Documents",
                icon = Icons.Default.PictureAsPdf,
                countText = "${visibility.pdf.itemCount} PDFs",
                isEnabled = visibility.pdf.isEnabled,
                isPublished = visibility.pdf.isPublished,
                isVisibleToStudents = visibility.pdf.isVisibleToStudents,
                tagPrefix = "${tagPrefix}_pdf",
                onToggleEnabled = { onToggleVisibility(LearningContentFormat.PDF, it) },
                onTogglePublished = { onTogglePublish(LearningContentFormat.PDF, it) }
            )
        }
    }
}

@Composable
private fun FormatControlRow(
    label: String,
    icon: ImageVector,
    countText: String,
    isEnabled: Boolean,
    isPublished: Boolean,
    isVisibleToStudents: Boolean,
    tagPrefix: String,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePublished: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (isVisibleToStudents) Color(0xFF047857) else Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
            val statusText = when {
                isVisibleToStudents -> "$countText • Live"
                !isEnabled -> "$countText • Hidden"
                !isPublished -> "$countText • Draft"
                else -> "Empty"
            }
            Text(statusText, fontSize = 10.sp, color = if (isVisibleToStudents) Color(0xFF15803D) else Color(0xFF64748B))
        }
        FilterChip(
            selected = isPublished,
            onClick = { onTogglePublished(!isPublished) },
            label = { Text(if (isPublished) "Pub" else "Draft", fontSize = 10.sp) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("${tagPrefix}_publish_chip")
        )
        Switch(
            checked = isEnabled,
            onCheckedChange = onToggleEnabled,
            modifier = Modifier.testTag("${tagPrefix}_visibility_switch")
        )
        Icon(
            imageVector = if (isEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            contentDescription = if (isEnabled) "Visible when published" else "Hidden from students",
            tint = if (isEnabled) Color(0xFF1D4ED8) else Color(0xFF94A3B8),
            modifier = Modifier.size(16.dp)
        )
    }
}
