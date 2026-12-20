package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import com.example.model.*
import com.example.ui.components.MathAndHighlightText
import com.example.util.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedDestinationSelectorCard(
    apps: List<AppTenantModel>,
    selectedAppId: String,
    onSelectApp: (String) -> Unit,
    selectedLevel: ContentLevel,
    onSelectLevel: (ContentLevel) -> Unit,
    subjects: List<Subject>,
    selectedSubject: Subject?,
    onSelectSubject: (Subject) -> Unit,
    units: List<UnitModel>,
    selectedUnit: UnitModel?,
    onSelectUnit: (UnitModel) -> Unit,
    topics: List<TopicModel>,
    selectedTopic: TopicModel?,
    onSelectTopic: (TopicModel) -> Unit,
    destinationTarget: UploadDestinationTarget
) {
    var appExpanded by remember { mutableStateOf(false) }
    var subjectExpanded by remember { mutableStateOf(false) }
    var unitExpanded by remember { mutableStateOf(false) }
    var topicExpanded by remember { mutableStateOf(false) }

    val currentApp = apps.find { it.id == selectedAppId }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "1. Destination Hierarchy",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = Color(0xFF0F172A)
            )

            // Live Breadcrumb Banner
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFEFF6FF),
                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.AccountTree,
                        contentDescription = null,
                        tint = Color(0xFF1D4ED8),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = destinationTarget.breadcrumb(includeSubject = false),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E3A8A)
                    )
                }
            }

            // Target App Selector (Pastel-Premium Compact Dropdown)
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { appExpanded = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFE4F4F0),
                    border = BorderStroke(1.2.dp, Color(0xFF0F766E)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unified_app_dropdown")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(currentApp?.primaryColorHex ?: 0xFF0F766EL)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Exam Application",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F766E),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = currentApp?.let { "${it.name} (${it.shortName})" } ?: selectedAppId,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF064E3B),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (appExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = "Select Exam Application",
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                com.example.ui.components.PremiumAdminAppDropdownMenu(
                    expanded = appExpanded,
                    onDismissRequest = { appExpanded = false },
                    apps = apps,
                    selectedAppId = selectedAppId,
                    onSelectApp = { app -> onSelectApp(app.id) }
                )
            }

            // Level Selector Pills: Subject / Unit / Topic
            Text(
                text = "Target Scope Level",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF475569)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ContentLevel.entries.forEach { level ->
                    val isSelected = selectedLevel == level
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) Color(0xFF047857) else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (isSelected) Color(0xFF047857) else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unified_level_${level.value.lowercase()}")
                            .clickable { onSelectLevel(level) }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = level.value.lowercase().replaceFirstChar { it.uppercase() },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else Color(0xFF334155)
                            )
                        }
                    }
                }
            }

            // Subject Selector
            ExposedDropdownMenuBox(
                expanded = subjectExpanded,
                onExpandedChange = { subjectExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedSubject?.name ?: "Select Subject",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Subject", fontSize = 12.sp) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                        .testTag("unified_subject_dropdown"),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF047857),
                        unfocusedBorderColor = Color(0xFFCBD5E1),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color(0xFFF8FAFC)
                    )
                )
                ExposedDropdownMenu(
                    expanded = subjectExpanded,
                    onDismissRequest = { subjectExpanded = false },
                    modifier = Modifier.background(Color.White)
                ) {
                    subjects.forEach { subj ->
                        DropdownMenuItem(
                            text = { Text(subj.name, color = Color(0xFF0F172A), fontSize = 13.sp) },
                            onClick = {
                                onSelectSubject(subj)
                                subjectExpanded = false
                            }
                        )
                    }
                }
            }

            // Unit Selector (visible when UNIT or TOPIC)
            if (selectedLevel != ContentLevel.SUBJECT) {
                ExposedDropdownMenuBox(
                    expanded = unitExpanded,
                    onExpandedChange = { unitExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedUnit?.let { "Unit ${it.unitNumber}: ${it.name}" } ?: "Select Unit",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Unit", fontSize = 12.sp) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                            .testTag("unified_unit_dropdown"),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF047857),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color(0xFFF8FAFC)
                        )
                    )
                    ExposedDropdownMenu(
                        expanded = unitExpanded,
                        onDismissRequest = { unitExpanded = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        units.forEach { unit ->
                            DropdownMenuItem(
                                text = { Text("Unit ${unit.unitNumber}: ${unit.name}", color = Color(0xFF0F172A), fontSize = 13.sp) },
                                onClick = {
                                    onSelectUnit(unit)
                                    unitExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Topic Selector (visible when TOPIC)
            if (selectedLevel == ContentLevel.TOPIC) {
                ExposedDropdownMenuBox(
                    expanded = topicExpanded,
                    onExpandedChange = { topicExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedTopic?.name ?: "Select Topic",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Topic", fontSize = 12.sp) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = topicExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                            .testTag("unified_topic_dropdown"),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF047857),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color(0xFFF8FAFC)
                        )
                    )
                    ExposedDropdownMenu(
                        expanded = topicExpanded,
                        onDismissRequest = { topicExpanded = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        topics.forEach { topic ->
                            DropdownMenuItem(
                                text = { Text(topic.name, color = Color(0xFF0F172A), fontSize = 13.sp) },
                                onClick = {
                                    onSelectTopic(topic)
                                    topicExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedJsonPreviewSection(
    inspection: UnifiedFileInspectionResult,
    allowDuplicateOverride: Boolean,
    onToggleDuplicateOverride: (Boolean) -> Unit
) {
    val hierarchySummary = remember(inspection) {
        ContentStatisticsEngine.extractJsonHierarchySummary(inspection)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Validation summary pills (Topics, Sets, Subtopics, MCQs)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hierarchySummary.topicsCount > 0) {
                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEFF6FF), border = BorderStroke(1.dp, Color(0xFFBFDBFE))) {
                    Text(
                        text = "${hierarchySummary.topicsCount} Topics",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1D4ED8),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFECFDF5), border = BorderStroke(1.dp, Color(0xFFA7F3D0))) {
                Text(
                    text = "${hierarchySummary.setsCount} Sets",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF047857),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF3E8FF), border = BorderStroke(1.dp, Color(0xFFD8B4FE))) {
                Text(
                    text = "${maxOf(hierarchySummary.subtopicsCount, inspection.subtopicCount)} Subtopics",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7E22CE),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFDF2F8), border = BorderStroke(1.dp, Color(0xFFFBCFE8))) {
                Text(
                    text = "${inspection.previewQuestions.size} MCQs Found",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFBE185D),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
        }
        if (inspection.hasDuplicateIds) {
            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
                val count = (inspection.duplicateQuestionIdsInFile + inspection.duplicateQuestionIdsInDb).distinct().size
                Text(
                    text = "$count Duplicate IDs",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB45309),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (inspection.hasDuplicateIds) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFFFFBEB),
                border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val details = buildList {
                        if (inspection.duplicateQuestionIdsInFile.isNotEmpty()) {
                            add("Inside file: ${inspection.duplicateQuestionIdsInFile.take(4).joinToString(", ")}")
                        }
                        if (inspection.duplicateQuestionIdsInDb.isNotEmpty()) {
                            add("Already in database: ${inspection.duplicateQuestionIdsInDb.take(4).joinToString(", ")}")
                        }
                    }.joinToString(" • ")
                    Text(
                        text = "Duplicate Question IDs detected ($details)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF92400E)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Create separate copies on collision instead of blocking/overwriting",
                            fontSize = 11.sp,
                            color = Color(0xFF78350F),
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = allowDuplicateOverride,
                            onCheckedChange = onToggleDuplicateOverride
                        )
                    }
                }
            }
        }

        // Question Live Preview Cards (first 15 for instant scroll performance)
        Text(
            text = "MCQ Live Preview (showing ${minOf(inspection.previewQuestions.size, 15)} of ${inspection.previewQuestions.size})",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF334155)
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            inspection.previewQuestions.take(15).forEachIndexed { idx, q ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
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
                            Text(
                                text = "Q${idx + 1} • ID: ${q.id}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1D4ED8)
                            )
                            val catTag = q.customFields["category"] ?: q.tags.firstOrNull()
                            if (!catTag.isNullOrBlank()) {
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFE0F2FE)) {
                                    Text(
                                        text = catTag,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0369A1),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        MathAndHighlightText(
                            text = q.questionText,
                            highlights = q.questionHighlights,
                            fontSize = 12.5.sp,
                            color = Color(0xFF0F172A)
                        )

                        q.options.forEach { (key, optText) ->
                            val isCorrect = key.equals(q.correctOption, ignoreCase = true)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isCorrect) Color(0xFF16A34A) else Color(0xFFE2E8F0)
                                ) {
                                    Text(
                                        text = key,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCorrect) Color.White else Color(0xFF334155),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = optText,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isCorrect) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCorrect) Color(0xFF15803D) else Color(0xFF334155)
                                )
                            }
                        }

                        if (!q.explanation.isNullOrBlank()) {
                            Text(
                                text = "Explanation: ${q.explanation}",
                                fontSize = 10.5.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedLargePdfProgressCard(
    uploadState: LargePdfUploadUiState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    if (uploadState.status == PdfUploadStatus.IDLE && !uploadState.isBusy) return

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            1.2.dp,
            when (uploadState.status) {
                PdfUploadStatus.FAILED -> Color(0xFFFCA5A5)
                PdfUploadStatus.COMPLETED -> Color(0xFF86EFAC)
                else -> Color(0xFF93C5FD)
            }
        ),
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = when (uploadState.status) {
                            PdfUploadStatus.COMPLETED -> Icons.Default.CheckCircle
                            PdfUploadStatus.FAILED -> Icons.Default.ErrorOutline
                            PdfUploadStatus.PAUSED -> Icons.Default.PauseCircle
                            else -> Icons.Default.CloudUpload
                        },
                        contentDescription = null,
                        tint = when (uploadState.status) {
                            PdfUploadStatus.COMPLETED -> Color(0xFF16A34A)
                            PdfUploadStatus.FAILED -> Color(0xFFDC2626)
                            PdfUploadStatus.PAUSED -> Color(0xFFD97706)
                            else -> Color(0xFF2563EB)
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = uploadState.activeSession?.fileName
                            ?: uploadState.lastPublishedDocument?.fileName
                            ?: "Large PDF Transfer",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "${uploadState.progressPercent.toInt()}%",
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = Color(0xFF1D4ED8)
                )
            }

            LinearProgressIndicator(
                progress = { (uploadState.progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${uploadState.formattedTransferred} / ${uploadState.formattedTotal}",
                    fontSize = 11.sp,
                    color = Color(0xFF475569),
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${uploadState.formattedSpeed} • ETA ${uploadState.formattedEta}",
                    fontSize = 11.sp,
                    color = Color(0xFF475569),
                    fontWeight = FontWeight.Medium
                )
            }

            uploadState.errorMessage?.let { err ->
                Text(
                    text = err,
                    fontSize = 11.5.sp,
                    color = Color(0xFFDC2626),
                    fontWeight = FontWeight.Medium
                )
            }
            uploadState.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    fontSize = 11.5.sp,
                    color = Color(0xFF0F766E)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (uploadState.status) {
                    PdfUploadStatus.UPLOADING,
                    PdfUploadStatus.PENDING,
                    PdfUploadStatus.VALIDATING,
                    PdfUploadStatus.VERIFYING_METADATA -> {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel", fontSize = 12.sp)
                        }
                    }
                    PdfUploadStatus.PAUSED -> {
                        Button(
                            onClick = onResume,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resume", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                        ) {
                            Text("Cancel", fontSize = 12.sp)
                        }
                    }
                    PdfUploadStatus.FAILED, PdfUploadStatus.INTERRUPTED_RETRYABLE -> {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Discard", fontSize = 12.sp)
                        }
                    }
                    PdfUploadStatus.COMPLETED, PdfUploadStatus.CANCELLED -> {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Dismiss", fontSize = 12.sp)
                        }
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
fun UnifiedPdfDocumentItemCard(
    pdfDoc: PdfDocumentModel,
    onPreview: () -> Unit,
    onReplace: () -> Unit,
    onTogglePublish: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
    val formattedDate = remember(pdfDoc.uploadedAt) { dateFormat.format(Date(pdfDoc.uploadedAt)) }

    val (levelLabel, levelBg, levelColor) = when {
        pdfDoc.isSubjectLevel -> Triple("SUBJECT PDF", Color(0xFFDCFCE7), Color(0xFF15803D))
        pdfDoc.isUnitLevel -> Triple("UNIT PDF", Color(0xFFFEF3C7), Color(0xFFB45309))
        else -> Triple("TOPIC PDF", Color(0xFFE0F2FE), Color(0xFF0369A1))
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(4.dp), color = levelBg) {
                        Text(
                            text = levelLabel,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = levelColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (pdfDoc.isPublished) Color(0xFFDCFCE7) else Color(0xFFF1F5F9)
                    ) {
                        Text(
                            text = if (pdfDoc.isPublished) "PUBLISHED" else "DRAFT",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pdfDoc.isPublished) Color(0xFF15803D) else Color(0xFF64748B),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Switch(checked = pdfDoc.isPublished, onCheckedChange = { onTogglePublish() })
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFEE2E2)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(pdfDoc.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                    Text("${pdfDoc.fileName} • ${pdfDoc.formattedFileSize} • $formattedDate", fontSize = 10.5.sp, color = Color(0xFF64748B))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onPreview, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(32.dp), contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onReplace, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(32.dp), contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Replace", fontSize = 11.sp)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedUploadHistoryList(
    entries: List<UploadHistoryEntry>,
    onClearHistory: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Upload History (${entries.size})", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                if (entries.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Clear History", fontSize = 11.5.sp, color = Color(0xFFDC2626))
                    }
                }
            }

            if (entries.isEmpty()) {
                Text(
                    text = "No uploads recorded yet. Uploaded JSON packages and PDF documents will appear here.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            } else {
                entries.forEach { entry ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (entry.contentType == "JSON") Color(0xFFDBEAFE) else Color(0xFFFEE2E2)
                                    ) {
                                        Text(
                                            text = entry.contentType,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (entry.contentType == "JSON") Color(0xFF1D4ED8) else Color(0xFFDC2626),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = when (entry.status) {
                                            "COMPLETED" -> Color(0xFFDCFCE7)
                                            "FAILED" -> Color(0xFFFEE2E2)
                                            else -> Color(0xFFFEF3C7)
                                        }
                                    ) {
                                        Text(
                                            text = entry.status,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when (entry.status) {
                                                "COMPLETED" -> Color(0xFF15803D)
                                                "FAILED" -> Color(0xFFDC2626)
                                                else -> Color(0xFFB45309)
                                            },
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = dateFormat.format(Date(entry.timestamp)),
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B)
                                )
                            }

                            Text(
                                text = entry.fileName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = entry.destinationBreadcrumb,
                                fontSize = 11.sp,
                                color = Color(0xFF1D4ED8),
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = entry.summary,
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                            entry.errorMessage?.let { err ->
                                Text(text = err, fontSize = 11.sp, color = Color(0xFFDC2626))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExamContentSourceConsistencyCard(
    appName: String,
    activeModel: ExamContentSourceModel,
    appStats: ExamAppHierarchicalStats,
    onRequestSwitchModel: (ExamContentSourceModel) -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exam_content_source_consistency_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Exam-Wise Content Source Model",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "$appName • Enforced across Subject → Unit → Topic",
                        fontSize = 11.sp,
                        color = Color(0xFF475569)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (activeModel) {
                        ExamContentSourceModel.JSON -> Color(0xFFDBEAFE)
                        ExamContentSourceModel.PDF -> Color(0xFFFEE2E2)
                        ExamContentSourceModel.URL -> Color(0xFFDCFCE7)
                    }
                ) {
                    Text(
                        text = "ACTIVE: ${activeModel.shortBadge}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        color = when (activeModel) {
                            ExamContentSourceModel.JSON -> Color(0xFF1D4ED8)
                            ExamContentSourceModel.PDF -> Color(0xFFDC2626)
                            ExamContentSourceModel.URL -> Color(0xFF15803D)
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Three Content Source Model options (Model A: JSON, Model B: PDF, Model C: Website URL)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExamContentSourceModel.entries.forEach { model ->
                    val isSelected = activeModel == model
                    val accentColor = when (model) {
                        ExamContentSourceModel.JSON -> Color(0xFF1D4ED8)
                        ExamContentSourceModel.PDF -> Color(0xFFDC2626)
                        ExamContentSourceModel.URL -> Color(0xFF047857)
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) accentColor else Color(0xFFF8FAFC),
                        border = BorderStroke(1.2.dp, if (isSelected) accentColor else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("source_model_option_${model.value.lowercase()}")
                            .clickable {
                                if (!isSelected) onRequestSwitchModel(model)
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = when (model) {
                                    ExamContentSourceModel.JSON -> "Option A: JSON"
                                    ExamContentSourceModel.PDF -> "Option B: PDF"
                                    ExamContentSourceModel.URL -> "Option C: URL"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isSelected) Color.White else Color(0xFF0F172A),
                                maxLines = 1
                            )
                            Text(
                                text = when (model) {
                                    ExamContentSourceModel.JSON -> "MCQ Practice"
                                    ExamContentSourceModel.PDF -> "PDF Documents"
                                    ExamContentSourceModel.URL -> "Website Links"
                                },
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) Color.White.copy(alpha = 0.88f) else Color(0xFF64748B),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Hierarchical Exam App Statistics Summary Banner
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val summaryItems = when (activeModel) {
                        ExamContentSourceModel.JSON -> listOf(
                            "${appStats.subjectsCount} Subjects",
                            "${appStats.unitsCount} Units",
                            "${appStats.topicsCount} Topics",
                            "${appStats.setsCount} Sets",
                            "${appStats.mcqsCount} MCQs"
                        )
                        ExamContentSourceModel.PDF -> listOf(
                            "${appStats.subjectsCount} Subjects",
                            "${appStats.unitsCount} Units",
                            "${appStats.topicsCount} Topics",
                            "${appStats.pdfsCount} PDFs"
                        )
                        ExamContentSourceModel.URL -> listOf(
                            "${appStats.subjectsCount} Subjects",
                            "${appStats.unitsCount} Units",
                            "${appStats.topicsCount} Topics",
                            "${appStats.urlsCount} URLs"
                        )
                    }
                    Text(
                        text = summaryItems.joinToString(" • "),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                }
            }
        }
    }
}

@Composable
fun UnifiedWebsiteUrlContentSection(
    destinationTarget: UploadDestinationTarget,
    urlInput: String,
    onUrlInputChange: (String) -> Unit,
    urlTitleInput: String,
    onUrlTitleInputChange: (String) -> Unit,
    isPublished: Boolean,
    onPublishedChange: (Boolean) -> Unit,
    existingUrls: List<WebUrlContentModel>,
    onSaveOrUpdateUrl: () -> Unit,
    onTestOpenUrl: (String) -> Unit,
    onEditExistingUrl: (WebUrlContentModel) -> Unit,
    onTogglePublishUrl: (WebUrlContentModel) -> Unit,
    onRemoveUrl: (WebUrlContentModel) -> Unit,
    onReviewExistingUrl: ((WebUrlContentModel) -> Unit)? = null,
    onToggleTranslationVisibilityUrl: ((WebUrlContentModel, Boolean) -> Unit)? = null
) {
    val liveValidation = remember(urlInput) {
        if (urlInput.isBlank()) null else ContentStatisticsEngine.validateWebsiteUrl(urlInput)
    }
    val destValidation = destinationTarget.validate()

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unified_website_url_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2. External Website URL Configuration (${destinationTarget.level.value})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFF0F172A)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFDCFCE7)
                ) {
                    Text(
                        text = "HTTPS READY",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF15803D),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            OutlinedTextField(
                value = urlTitleInput,
                onValueChange = onUrlTitleInputChange,
                label = { Text("Resource Title (Optional)") },
                placeholder = { Text("e.g., Official APPSC Portal / Study Reference") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("unified_url_title_input")
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlInputChange,
                label = { Text("Paste External Website URL (https://...)") },
                placeholder = { Text("https://psc.ap.gov.in") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                isError = liveValidation != null && !liveValidation.isValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("unified_url_input")
            )

            liveValidation?.let { validation ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (validation.isValid) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, if (validation.isValid) Color(0xFF86EFAC) else Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (validation.isValid) {
                                    "VALIDATED (${if (validation.isHttps) "HTTPS" else "HTTP"}) • Host: ${validation.host}"
                                } else {
                                    validation.errorMessage ?: "Invalid URL"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (validation.isValid) Color(0xFF15803D) else Color(0xFFDC2626)
                            )
                            if (validation.isValid) {
                                Text(
                                    text = validation.normalizedUrl,
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (validation.isValid) {
                            TextButton(onClick = { onTestOpenUrl(validation.normalizedUrl) }) {
                                Text("Test Link", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Publish Website Link for Direct Student Navigation",
                    fontSize = 12.sp,
                    color = Color(0xFF334155),
                    fontWeight = FontWeight.Medium
                )
                Switch(
                    checked = isPublished,
                    onCheckedChange = onPublishedChange
                )
            }

            Button(
                onClick = onSaveOrUpdateUrl,
                enabled = destValidation.isValid && liveValidation?.isValid == true,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("unified_save_url_button")
            ) {
                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (existingUrls.isNotEmpty()) "Update / Replace Website URL" else "Save Website URL to ${destinationTarget.level.value}",
                    fontWeight = FontWeight.Bold
                )
            }

            if (existingUrls.isNotEmpty()) {
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Text(
                    text = "Configured Website URL at Selected ${destinationTarget.level.value}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = Color(0xFF0F172A)
                )
                existingUrls.forEach { item ->
                    UnifiedWebUrlItemCard(
                        urlDoc = item,
                        onOpen = { onTestOpenUrl(item.normalizedUrl.ifBlank { item.url }) },
                        onEditReplace = { onEditExistingUrl(item) },
                        onTogglePublish = { onTogglePublishUrl(item) },
                        onDelete = { onRemoveUrl(item) },
                        onReviewTranslations = onReviewExistingUrl?.let { cb -> { cb(item) } },
                        onToggleTranslationVisibility = onToggleTranslationVisibilityUrl?.let { cb ->
                            { show -> cb(item, show) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun UnifiedWebUrlItemCard(
    urlDoc: WebUrlContentModel,
    onOpen: () -> Unit,
    onEditReplace: () -> Unit,
    onTogglePublish: () -> Unit,
    onDelete: () -> Unit,
    onReviewTranslations: (() -> Unit)? = null,
    onToggleTranslationVisibility: ((Boolean) -> Unit)? = null
) {
    val formattedDate = remember(urlDoc.updatedAt) {
        ContentStatisticsEngine.formatTimestamp(urlDoc.updatedAt.coerceAtLeast(urlDoc.uploadedAt))
    }

    val (levelLabel, levelBg, levelColor) = when {
        urlDoc.isSubjectLevel -> Triple("SUBJECT URL", Color(0xFFDCFCE7), Color(0xFF15803D))
        urlDoc.isUnitLevel -> Triple("UNIT URL", Color(0xFFFEF3C7), Color(0xFFB45309))
        else -> Triple("TOPIC URL", Color(0xFFE0F2FE), Color(0xFF0369A1))
    }

    val readerLangs = remember(urlDoc.appId) {
        com.example.util.MultilingualExamManager.getReaderLanguagesForExam(
            urlDoc.appId.ifBlank { com.example.data.SampleData.currentActiveAppId.value },
            respectStudentVisibility = false
        )
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(4.dp), color = levelBg) {
                        Text(
                            text = levelLabel,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = levelColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (urlDoc.isPublished) Color(0xFFDCFCE7) else Color(0xFFF1F5F9)
                    ) {
                        Text(
                            text = if (urlDoc.isPublished) "PUBLISHED" else "DRAFT",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (urlDoc.isPublished) Color(0xFF15803D) else Color(0xFF64748B),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if ((urlDoc.content as String?).orEmpty().isNotBlank()) Color(0xFFE0F2FE) else Color(0xFFFEF3C7)
                    ) {
                        Text(
                            text = if ((urlDoc.content as String?).orEmpty().isNotBlank()) "ARTICLE FETCHED" else "LINK ONLY",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if ((urlDoc.content as String?).orEmpty().isNotBlank()) Color(0xFF0369A1) else Color(0xFFB45309),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Switch(checked = urlDoc.isPublished, onCheckedChange = { onTogglePublish() })
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = urlDoc.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = urlDoc.normalizedUrl.ifBlank { urlDoc.url },
                    fontSize = 11.5.sp,
                    color = Color(0xFF1D4ED8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Host: ${urlDoc.sourceHost} • Updated: $formattedDate",
                    fontSize = 10.5.sp,
                    color = Color(0xFF64748B)
                )
            }

            if (readerLangs.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    readerLangs.forEach { lang ->
                        val st = urlDoc.resolvedTranslationStatus(lang.code)
                        val isApproved = st == com.example.model.TranslationWorkflowStatus.APPROVED
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (isApproved) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = "${lang.code.uppercase()}: ${st.label}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isApproved) Color(0xFF15803D) else Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (onToggleTranslationVisibility != null) {
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { onToggleTranslationVisibility(urlDoc.translationHidden) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("web_url_vis_btn_${urlDoc.id}")
                        ) {
                            Text(
                                text = if (!urlDoc.translationHidden) "Translations: Shown" else "Translations: Hidden",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (!urlDoc.translationHidden) Color(0xFF059669) else Color(0xFFDC2626)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onOpen,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Open", fontSize = 11.sp)
                    }
                    if (onReviewTranslations != null) {
                        OutlinedButton(
                            onClick = onReviewTranslations,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(34.dp).testTag("web_url_review_btn_${urlDoc.id}"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("3-Lang Review", fontSize = 11.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onEditReplace,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Edit", fontSize = 11.sp)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove URL", tint = Color(0xFFDC2626))
                    }
                }
            }
        }
    }
}

@Composable
fun ControlledContentSourceMigrationDialog(
    report: ContentSourceMigrationReport,
    onConfirmMigration: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "Controlled Content Source Migration",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color(0xFF0F172A)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Switch Exam App '${report.appId}' from ${report.currentModel.displayName} to ${report.targetModel.displayName}?",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1E293B)
                )
                if (report.hasExistingContent) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Existing Content Check",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                text = "• JSON MCQs: ${report.existingMcqsCount}\n• PDF Documents: ${report.existingPdfsCount}\n• Website URLs: ${report.existingUrlsCount}",
                                fontSize = 11.5.sp,
                                color = Color(0xFF78350F)
                            )
                        }
                    }
                }
                Text(
                    text = report.message,
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmMigration,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (report.requiresConfirmation) Color(0xFFB45309) else Color(0xFF047857)
                )
            ) {
                Text(if (report.requiresConfirmation) "Confirm & Migrate Model" else "Switch Model")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

