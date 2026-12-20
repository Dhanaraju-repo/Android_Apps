package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TranslationWorkflowStatus
import com.example.model.WebUrlContentModel
import com.example.util.ActiveFileTranslationSummary
import com.example.util.ExamTranslationHierarchy
import com.example.util.SubjectTranslationNode
import com.example.util.TopicTranslationNode
import com.example.util.UnitTranslationNode

/**
 * Strict Subjects -> Units -> Topics Hierarchy Navigator for the Unified Translation Studio.
 *
 * Displays exact active pending counts for BOTH Uploaded JSON Files (MCQs + Files)
 * and URL-Linked Content at Subject, Unit, and Topic levels, strictly excluding
 * permanently deleted, duplicate, obsolete, or already-approved items.
 */
@Composable
fun TranslationHierarchyNavigator(
    hierarchy: ExamTranslationHierarchy,
    selectedSubjectId: String?,
    selectedUnitId: String?,
    selectedTopicId: String?,
    selectedFileId: String?,
    activeContentTab: Int, // 0 = Uploaded Files & MCQs, 1 = URL-Linked Content
    onSelectScope: (subjectId: String?, unitId: String?, topicId: String?) -> Unit,
    onSelectFileId: (String?) -> Unit,
    onChangeContentTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var hierarchyExpanded by remember { mutableStateOf(true) }
    val expandedSubjects = remember(hierarchy.examId) { mutableStateMapOf<String, Boolean>() }
    val expandedUnits = remember(hierarchy.examId) { mutableStateMapOf<String, Boolean>() }

    val activeSubjectNode = remember(hierarchy, selectedSubjectId) {
        hierarchy.subjects.firstOrNull { it.subject.id == selectedSubjectId }
    }
    val activeUnitNode = remember(activeSubjectNode, selectedUnitId) {
        activeSubjectNode?.units?.firstOrNull { it.unit.id == selectedUnitId }
    }
    val activeTopicNode = remember(activeUnitNode, selectedTopicId) {
        activeUnitNode?.topics?.firstOrNull { it.topic.id == selectedTopicId }
    }

    val scopedFiles: List<ActiveFileTranslationSummary> = remember(
        hierarchy,
        activeSubjectNode,
        activeUnitNode,
        activeTopicNode
    ) {
        when {
            activeTopicNode != null -> activeTopicNode.files
            activeUnitNode != null -> activeUnitNode.allFiles
            activeSubjectNode != null -> activeSubjectNode.allFiles
            else -> hierarchy.allFiles
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFAF7FF),
        border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("translation_hierarchy_navigator")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header + Exact Active Pending Totals (Uploaded Files/MCQs + URL-Linked Content)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { hierarchyExpanded = !hierarchyExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = null,
                        tint = Color(0xFF5B21B6),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Subjects → Units → Topics",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E1B4B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (hierarchyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (hierarchyExpanded) "Collapse hierarchy" else "Expand hierarchy",
                    tint = Color(0xFF5B21B6),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Summary KPI Row (strictly active non-deleted pending counts)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HierarchyMetricPill(
                    label = "${hierarchy.totalPendingMcqs} Pending MCQs",
                    bgColor = if (hierarchy.totalPendingMcqs > 0) Color(0xFFFEF3C7) else Color(0xFFDCFCE7),
                    textColor = if (hierarchy.totalPendingMcqs > 0) Color(0xFF92400E) else Color(0xFF166534),
                    tag = "hierarchy_total_pending_mcqs"
                )
                HierarchyMetricPill(
                    label = "${hierarchy.totalPendingJsonFiles}/${hierarchy.totalActiveJsonFiles} JSON Files",
                    bgColor = if (hierarchy.totalPendingJsonFiles > 0) Color(0xFFEDE9FE) else Color(0xFFDCFCE7),
                    textColor = if (hierarchy.totalPendingJsonFiles > 0) Color(0xFF5B21B6) else Color(0xFF166534),
                    tag = "hierarchy_total_pending_files"
                )
                if (hierarchy.totalActiveOtherFiles > 0) {
                    HierarchyMetricPill(
                        label = "${hierarchy.totalPendingOtherFiles}/${hierarchy.totalActiveOtherFiles} Other Files",
                        bgColor = if (hierarchy.totalPendingOtherFiles > 0) Color(0xFFFCE7F3) else Color(0xFFDCFCE7),
                        textColor = if (hierarchy.totalPendingOtherFiles > 0) Color(0xFF9D174D) else Color(0xFF166534),
                        tag = "hierarchy_total_pending_other_files"
                    )
                }
                HierarchyMetricPill(
                    label = "${hierarchy.totalPendingUrls}/${hierarchy.totalActiveUrls} Pending URLs",
                    bgColor = if (hierarchy.totalPendingUrls > 0) Color(0xFFE0F2FE) else Color(0xFFDCFCE7),
                    textColor = if (hierarchy.totalPendingUrls > 0) Color(0xFF0369A1) else Color(0xFF166534),
                    tag = "hierarchy_total_pending_urls"
                )
            }

            // Active Scope Breadcrumb + Content Mode Toggle (MCQs/Files vs URL-Linked Content)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedSubjectId == null,
                    onClick = {
                        onSelectScope(null, null, null)
                        onSelectFileId(null)
                    },
                    label = { Text("All Subjects (${hierarchy.subjects.size})", fontSize = 10.5.sp) },
                    modifier = Modifier.testTag("hierarchy_scope_all")
                )
                if (activeSubjectNode != null) {
                    FilterChip(
                        selected = selectedUnitId == null,
                        onClick = {
                            onSelectScope(activeSubjectNode.subject.id, null, null)
                            onSelectFileId(null)
                        },
                        label = {
                            Text(
                                activeSubjectNode.subject.name,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
                if (activeUnitNode != null) {
                    FilterChip(
                        selected = selectedTopicId == null,
                        onClick = {
                            onSelectScope(activeSubjectNode?.subject?.id, activeUnitNode.unit.id, null)
                            onSelectFileId(null)
                        },
                        label = {
                            Text(
                                "Unit ${activeUnitNode.unit.unitNumber}: ${activeUnitNode.unit.name}",
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
                if (activeTopicNode != null) {
                    FilterChip(
                        selected = true,
                        onClick = {},
                        label = {
                            Text(
                                activeTopicNode.topic.name,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            // Mode Switcher for Current Scope: Uploaded Files & MCQs vs URL-Linked Content
            val scopedPendingMcqs = when {
                activeTopicNode != null -> activeTopicNode.pendingMcqCount
                activeUnitNode != null -> activeUnitNode.pendingMcqCount
                activeSubjectNode != null -> activeSubjectNode.pendingMcqCount
                else -> hierarchy.totalPendingMcqs
            }
            val scopedPendingUrls = when {
                activeTopicNode != null -> activeTopicNode.pendingUrlCount
                activeUnitNode != null -> activeUnitNode.pendingUrlCount
                activeSubjectNode != null -> activeSubjectNode.pendingUrlCount
                else -> hierarchy.totalPendingUrls
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = { onChangeContentTab(0) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (activeContentTab == 0) Color(0xFF4338CA) else Color(0xFFEDE9FE),
                    border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .testTag("hierarchy_tab_mcqs_files")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = "Files & MCQs ($scopedPendingMcqs pending)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeContentTab == 0) Color.White else Color(0xFF312E81),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = { onChangeContentTab(1) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (activeContentTab == 1) Color(0xFF0369A1) else Color(0xFFE0F2FE),
                    border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .testTag("hierarchy_tab_url_content")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = "URL Content ($scopedPendingUrls pending)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeContentTab == 1) Color.White else Color(0xFF0C4A6E),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Collapsible Strict Tree: Subjects -> Units -> Topics
            if (hierarchyExpanded) {
                if (hierarchy.subjects.isEmpty()) {
                    Text(
                        text = "No active subjects configured for this exam.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        hierarchy.subjects.forEach { subjNode ->
                            val isSubjSelected = selectedSubjectId == subjNode.subject.id && selectedUnitId == null
                            val isSubjExpanded = expandedSubjects[subjNode.subject.id] == true || selectedSubjectId == subjNode.subject.id
                            SubjectHierarchyCard(
                                node = subjNode,
                                isSelected = isSubjSelected,
                                isExpanded = isSubjExpanded,
                                selectedUnitId = selectedUnitId,
                                selectedTopicId = selectedTopicId,
                                expandedUnits = expandedUnits,
                                onToggleExpand = {
                                    expandedSubjects[subjNode.subject.id] = !isSubjExpanded
                                },
                                onSelectSubject = {
                                    expandedSubjects[subjNode.subject.id] = true
                                    onSelectScope(subjNode.subject.id, null, null)
                                    onSelectFileId(null)
                                },
                                onToggleUnitExpand = { unitId ->
                                    expandedUnits[unitId] = !(expandedUnits[unitId] == true)
                                },
                                onSelectUnit = { unitId ->
                                    expandedSubjects[subjNode.subject.id] = true
                                    expandedUnits[unitId] = true
                                    onSelectScope(subjNode.subject.id, unitId, null)
                                    onSelectFileId(null)
                                },
                                onSelectTopic = { unitId, topicId ->
                                    expandedSubjects[subjNode.subject.id] = true
                                    expandedUnits[unitId] = true
                                    onSelectScope(subjNode.subject.id, unitId, topicId)
                                    onSelectFileId(null)
                                }
                            )
                        }
                    }
                }
            }

            // Active Uploaded JSON Files strip for the current scope (when in MCQs & Files tab)
            if (activeContentTab == 0 && scopedFiles.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedFileId == null,
                        onClick = { onSelectFileId(null) },
                        label = { Text("All Files (${scopedFiles.size})", fontSize = 10.sp) }
                    )
                    scopedFiles.forEach { file ->
                        FilterChip(
                            selected = selectedFileId == file.fileId,
                            onClick = { onSelectFileId(if (selectedFileId == file.fileId) null else file.fileId) },
                            label = {
                                Text(
                                    text = "${file.fileName} (${file.pendingMcqs} pending)",
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectHierarchyCard(
    node: SubjectTranslationNode,
    isSelected: Boolean,
    isExpanded: Boolean,
    selectedUnitId: String?,
    selectedTopicId: String?,
    expandedUnits: Map<String, Boolean>,
    onToggleExpand: () -> Unit,
    onSelectSubject: () -> Unit,
    onToggleUnitExpand: (String) -> Unit,
    onSelectUnit: (String) -> Unit,
    onSelectTopic: (String, String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) Color(0xFFEDE9FE) else Color.White,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) Color(0xFF6D28D9) else Color(0xFFE2E8F0)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hierarchy_subject_${node.subject.id}")
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectSubject),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                        contentDescription = "Toggle ${node.subject.name}",
                        tint = Color(0xFF5B21B6),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = node.subject.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E1B4B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    HierarchyCountsRow(
                        pendingMcqs = node.pendingMcqCount,
                        pendingFiles = node.pendingFileCount,
                        activeFiles = node.activeFileCount,
                        pendingOtherFiles = node.pendingOtherFileCount,
                        activeOtherFiles = node.activeOtherFileCount,
                        pendingUrls = node.pendingUrlCount,
                        activeUrls = node.activeUrlCount
                    )
                }
            }

            if (isExpanded && node.units.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    node.units.forEach { unitNode ->
                        UnitHierarchyRow(
                            node = unitNode,
                            isSelected = selectedUnitId == unitNode.unit.id && selectedTopicId == null,
                            isExpanded = expandedUnits[unitNode.unit.id] == true || selectedUnitId == unitNode.unit.id,
                            selectedTopicId = selectedTopicId,
                            onToggleExpand = { onToggleUnitExpand(unitNode.unit.id) },
                            onSelectUnit = { onSelectUnit(unitNode.unit.id) },
                            onSelectTopic = { topicId -> onSelectTopic(unitNode.unit.id, topicId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitHierarchyRow(
    node: UnitTranslationNode,
    isSelected: Boolean,
    isExpanded: Boolean,
    selectedTopicId: String?,
    onToggleExpand: () -> Unit,
    onSelectUnit: () -> Unit,
    onSelectTopic: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (isSelected) Color(0xFFE0F2FE) else Color(0xFFF8FAFC),
        border = BorderStroke(
            width = if (isSelected) 1.3.dp else 1.dp,
            color = if (isSelected) Color(0xFF0284C7) else Color(0xFFE2E8F0)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hierarchy_unit_${node.unit.id}")
    ) {
        Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectUnit),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                        contentDescription = "Toggle Unit ${node.unit.unitNumber}",
                        tint = Color(0xFF0369A1),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Unit ${node.unit.unitNumber} • ${node.unit.name}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    HierarchyCountsRow(
                        pendingMcqs = node.pendingMcqCount,
                        pendingFiles = node.pendingFileCount,
                        activeFiles = node.activeFileCount,
                        pendingOtherFiles = node.pendingOtherFileCount,
                        activeOtherFiles = node.activeOtherFileCount,
                        pendingUrls = node.pendingUrlCount,
                        activeUrls = node.activeUrlCount
                    )
                }
            }

            if (isExpanded && node.topics.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    node.topics.forEach { topicNode ->
                        TopicHierarchyRow(
                            node = topicNode,
                            isSelected = selectedTopicId == topicNode.topic.id,
                            onSelectTopic = { onSelectTopic(topicNode.topic.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicHierarchyRow(
    node: TopicTranslationNode,
    isSelected: Boolean,
    onSelectTopic: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) Color(0xFFDCFCE7) else Color.White,
        border = BorderStroke(
            width = if (isSelected) 1.3.dp else 1.dp,
            color = if (isSelected) Color(0xFF059669) else Color(0xFFE2E8F0)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelectTopic)
            .testTag("hierarchy_topic_${node.topic.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = node.topic.name,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            HierarchyCountsRow(
                pendingMcqs = node.pendingMcqCount,
                pendingFiles = node.pendingFileCount,
                activeFiles = node.activeFileCount,
                pendingOtherFiles = node.pendingOtherFileCount,
                activeOtherFiles = node.activeOtherFileCount,
                pendingUrls = node.pendingUrlCount,
                activeUrls = node.activeUrlCount
            )
        }
    }
}

@Composable
private fun HierarchyCountsRow(
    pendingMcqs: Int,
    pendingFiles: Int,
    activeFiles: Int,
    pendingOtherFiles: Int = 0,
    activeOtherFiles: Int = 0,
    pendingUrls: Int,
    activeUrls: Int
) {
    val hasPendingUploads = pendingMcqs > 0 || pendingFiles > 0
    val otherSuffix = if (activeOtherFiles > 0) " • $pendingOtherFiles/$activeOtherFiles Doc${if (activeOtherFiles == 1) "" else "s"}" else ""
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HierarchyMetricPill(
            label = "Uploads: $pendingMcqs MCQ${if (pendingMcqs == 1) "" else "s"} • $pendingFiles/$activeFiles File${if (activeFiles == 1) "" else "s"}$otherSuffix",
            bgColor = if (hasPendingUploads) Color(0xFFFEF3C7) else Color(0xFFDCFCE7),
            textColor = if (hasPendingUploads) Color(0xFF92400E) else Color(0xFF166534)
        )
        HierarchyMetricPill(
            label = "URLs: $pendingUrls/$activeUrls",
            bgColor = if (pendingUrls > 0) Color(0xFFE0F2FE) else Color(0xFFF1F5F9),
            textColor = if (pendingUrls > 0) Color(0xFF0369A1) else Color(0xFF475569)
        )
    }
}

@Composable
private fun HierarchyMetricPill(
    label: String,
    bgColor: Color,
    textColor: Color,
    tag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bgColor,
        modifier = if (tag != null) Modifier.testTag(tag) else Modifier
    ) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * Inline URL-Linked Content list for the currently selected Subject / Unit / Topic scope.
 */
@Composable
fun ScopedUrlTranslationListPane(
    urls: List<WebUrlContentModel>,
    targetLangCode: String,
    targetLangLabel: String,
    busyUrlId: String?,
    onTranslateUrl: (WebUrlContentModel) -> Unit,
    onApproveUrl: (WebUrlContentModel) -> Unit,
    modifier: Modifier = Modifier
) {
    if (urls.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = modifier.fillMaxWidth()
        ) {
            Text(
                text = "No active URL-linked content in this Subject / Unit / Topic scope.",
                fontSize = 12.sp,
                color = Color(0xFF64748B),
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        urls.forEach { url ->
            val status = url.resolvedTranslationStatus(targetLangCode)
            val isApproved = status == TranslationWorkflowStatus.APPROVED ||
                (url.approvedLanguages[targetLangCode.trim().lowercase()] == true)
            val isBusy = busyUrlId == url.id
            val levelLabel = when {
                url.isTopicLevel -> "TOPIC URL"
                url.isUnitLevel -> "UNIT URL"
                else -> "SUBJECT URL"
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(1.dp, if (isApproved) Color(0xFF86EFAC) else Color(0xFFBAE6FD)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scoped_url_card_${url.id}")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HierarchyMetricPill(
                            label = levelLabel,
                            bgColor = Color(0xFFE0F2FE),
                            textColor = Color(0xFF0369A1)
                        )
                        HierarchyMetricPill(
                            label = if (isApproved) "Approved ($targetLangLabel)" else status.label,
                            bgColor = if (isApproved) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                            textColor = if (isApproved) Color(0xFF166534) else Color(0xFF92400E)
                        )
                    }
                    Text(
                        text = url.title.ifBlank { url.url },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = url.normalizedUrl.ifBlank { url.url },
                        fontSize = 10.5.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onTranslateUrl(url) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isBusy) "Translating..." else "Translate", fontSize = 11.sp)
                        }
                        if (!isApproved) {
                            Button(
                                onClick = { onApproveUrl(url) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Approve", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
