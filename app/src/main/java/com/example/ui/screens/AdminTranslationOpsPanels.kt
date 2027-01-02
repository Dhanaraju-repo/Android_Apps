package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.example.data.SampleData
import com.example.model.SupportedLanguageCatalog
import com.example.model.TerminologyGlossaryEntry
import com.example.model.TranslationContentType
import com.example.model.TranslationJobItem
import com.example.model.TranslationJobStatus
import com.example.model.TranslationVersionRecord
import com.example.model.TranslationWorkflowStatus
import com.example.util.EducationalTranslationEngine
import com.example.util.LanguagePolicyEngine
import com.example.util.MultilingualExamManager
import com.example.util.TranslationHistoryManager
import com.example.util.TranslationJobQueueManager
import com.example.util.TranslationMemoryAndGlossaryManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PastelCardIvory = Color(0xFFFAF7F2)
private val PastelCardLavender = Color(0xFFF3EEFE)
private val PastelCardMint = Color(0xFFEAF7F1)
private val PastelCardSky = Color(0xFFEEF6FF)
private val PastelBorderSoft = Color(0xFFD8D0FA)

@Composable
fun translationStatusBadgeColors(status: TranslationWorkflowStatus): Triple<Color, Color, String> =
    when (status) {
        TranslationWorkflowStatus.APPROVED -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), status.label)
        TranslationWorkflowStatus.PENDING_TRANSLATION -> Triple(Color(0xFFE0E7FF), Color(0xFF3730A3), status.label)
        TranslationWorkflowStatus.TRANSLATION_PROCESSING -> Triple(Color(0xFFE0F2FE), Color(0xFF0369A1), status.label)
        TranslationWorkflowStatus.TRANSLATION_COMPLETED -> Triple(Color(0xFFCCFBF1), Color(0xFF0F766E), status.label)
        TranslationWorkflowStatus.PENDING_VERIFICATION -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), status.label)
        TranslationWorkflowStatus.REJECTED -> Triple(Color(0xFFFEE2E2), Color(0xFF991B1B), status.label)
        TranslationWorkflowStatus.FAILED -> Triple(Color(0xFFFFEDD5), Color(0xFF9A3412), status.label)
        TranslationWorkflowStatus.INCOMPLETE -> Triple(Color(0xFFFFEDD5), Color(0xFF9A3412), status.label)
    }

/**
 * Admin panel for translating, editing, verifying, approving, and rejecting Subjects, Units & Topics
 * per Exam App using the strict 2-language policy.
 */
@Composable
fun AdminSyllabusNodeTranslationPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exams by MultilingualExamManager.unifiedExams.collectAsState()
    var selectedExamId by remember(exams.size) { mutableStateOf(exams.firstOrNull()?.examId ?: "APPSC_GROUP_2") }
    val selectedExam = exams.firstOrNull { it.examId == selectedExamId } ?: exams.firstOrNull()
    val secondaryLang = remember(selectedExam) {
        LanguagePolicyEngine.resolveSecondaryLanguageCode(selectedExam?.examId.orEmpty(), exam = selectedExam)
    }
    val secondaryMeta = remember(secondaryLang) { SupportedLanguageCatalog.findByCode(secondaryLang) }

    val revision = SampleData.subjectUpdateRevision.intValue
    val subjects = remember(selectedExamId, SampleData.subjectsState.size, revision) {
        val validIds = ((selectedExam?.legacyAppIds.orEmpty()) + listOfNotNull(selectedExam?.examId))
            .map { it.lowercase(Locale.ROOT) }.toSet()
        SampleData.subjectsState.filter { s ->
            val appLower = s.appId.lowercase(Locale.ROOT)
            appLower in validIds || MultilingualExamManager.resolveUnifiedExamIdForApp(s.appId).equals(selectedExamId, true)
        }
    }

    var isTranslatingBatch by remember { mutableStateOf(false) }
    var editingNode by remember { mutableStateOf<SyllabusNodeEditTarget?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_syllabus_translation_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PastelCardLavender,
                border = BorderStroke(1.dp, PastelBorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Subjects, Units & Topics Translation (${secondaryMeta.nativeLabel})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E1B4B)
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        exams.forEach { exam ->
                            FilterChip(
                                selected = exam.examId == selectedExamId,
                                onClick = { selectedExamId = exam.examId },
                                label = { Text(exam.shortName, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    Button(
                        enabled = !isTranslatingBatch && subjects.isNotEmpty(),
                        onClick = {
                            scope.launch {
                                isTranslatingBatch = true
                                var updatedCount = 0
                                subjects.forEach { subj ->
                                    if (!subj.isTranslationApproved(secondaryLang)) {
                                        val res = MultilingualExamManager.autoTranslateSyllabusNodeAndSave(
                                            nodeType = TranslationContentType.SUBJECT,
                                            nodeId = subj.id,
                                            examAppId = selectedExamId,
                                            targetLanguageCode = secondaryLang
                                        )
                                        if (res.isSuccess) updatedCount++
                                    }
                                    subj.units.forEach { u ->
                                        if (!u.isTranslationApproved(secondaryLang)) {
                                            val res = MultilingualExamManager.autoTranslateSyllabusNodeAndSave(
                                                nodeType = TranslationContentType.UNIT,
                                                nodeId = u.id,
                                                examAppId = selectedExamId,
                                                targetLanguageCode = secondaryLang
                                            )
                                            if (res.isSuccess) updatedCount++
                                        }
                                        u.topics.forEach { t ->
                                            if (!t.isTranslationApproved(secondaryLang)) {
                                                val res = MultilingualExamManager.autoTranslateSyllabusNodeAndSave(
                                                    nodeType = TranslationContentType.TOPIC,
                                                    nodeId = t.id,
                                                    examAppId = selectedExamId,
                                                    targetLanguageCode = secondaryLang
                                                )
                                                if (res.isSuccess) updatedCount++
                                            }
                                        }
                                    }
                                }
                                isTranslatingBatch = false
                                Toast.makeText(
                                    context,
                                    "Drafted $updatedCount syllabus node translation(s) into ${secondaryMeta.nativeLabel}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5B21B6)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("syllabus_auto_translate_all_btn")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isTranslatingBatch) "Translating Syllabus Nodes..." else "Auto-Translate Missing Nodes (${secondaryMeta.code.uppercase()})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (subjects.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PastelCardIvory,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No subjects found for ${selectedExam?.shortName ?: selectedExamId}.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(subjects, key = { it.id }) { subject ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PastelCardMint,
                    border = BorderStroke(1.dp, Color(0xFFB7E4CF)),
                    modifier = Modifier.fillMaxWidth().testTag("syllabus_subject_row_${subject.id}")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SyllabusNodeRow(
                            typeLabel = "SUBJECT",
                            englishName = subject.name,
                            englishSub = subject.heroQuote,
                            localizedName = subject.resolveLocalizedName(secondaryLang, enforceApproval = false),
                            status = subject.resolvedTranslationStatus(secondaryLang),
                            onEdit = {
                                editingNode = SyllabusNodeEditTarget(
                                    type = TranslationContentType.SUBJECT,
                                    id = subject.id,
                                    enTitle = subject.name,
                                    enSub = subject.heroQuote,
                                    locTitle = (subject.localizedNames as Map<String, String>?)?.get(secondaryLang).orEmpty(),
                                    locSub = (subject.localizedQuotes as Map<String, String>?)?.get(secondaryLang).orEmpty(),
                                    status = subject.resolvedTranslationStatus(secondaryLang)
                                )
                            },
                            onApprove = {
                                val res = MultilingualExamManager.approveSyllabusNodeTranslation(
                                    nodeType = TranslationContentType.SUBJECT,
                                    nodeId = subject.id,
                                    examAppId = selectedExamId,
                                    targetLanguageCode = secondaryLang
                                )
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Subject approved (${secondaryMeta.nativeLabel})"
                                    else (res.exceptionOrNull()?.message ?: "Auto-translate or edit first"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        subject.units.forEach { unit ->
                            val unitSub = unit.subtitle.orEmpty()
                            SyllabusNodeRow(
                                typeLabel = "UNIT ${unit.unitNumber}",
                                englishName = unit.name,
                                englishSub = unitSub,
                                localizedName = unit.resolveLocalizedName(secondaryLang, enforceApproval = false),
                                status = unit.resolvedTranslationStatus(secondaryLang),
                                indentDp = 8,
                                onEdit = {
                                    editingNode = SyllabusNodeEditTarget(
                                        type = TranslationContentType.UNIT,
                                        id = unit.id,
                                        enTitle = unit.name,
                                        enSub = unitSub,
                                        locTitle = (unit.localizedNames as Map<String, String>?)?.get(secondaryLang).orEmpty(),
                                        locSub = (unit.localizedSubtitles as Map<String, String>?)?.get(secondaryLang).orEmpty(),
                                        status = unit.resolvedTranslationStatus(secondaryLang)
                                    )
                                },
                                onApprove = {
                                    val res = MultilingualExamManager.approveSyllabusNodeTranslation(
                                        nodeType = TranslationContentType.UNIT,
                                        nodeId = unit.id,
                                        examAppId = selectedExamId,
                                        targetLanguageCode = secondaryLang
                                    )
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Unit approved (${secondaryMeta.nativeLabel})"
                                        else (res.exceptionOrNull()?.message ?: "Auto-translate or edit first"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                            unit.topics.forEach { topic ->
                                val topicSub = topic.subtitle.orEmpty()
                                SyllabusNodeRow(
                                    typeLabel = "TOPIC",
                                    englishName = topic.name,
                                    englishSub = topicSub,
                                    localizedName = topic.resolveLocalizedName(secondaryLang, enforceApproval = false),
                                    status = topic.resolvedTranslationStatus(secondaryLang),
                                    indentDp = 16,
                                    onEdit = {
                                        editingNode = SyllabusNodeEditTarget(
                                            type = TranslationContentType.TOPIC,
                                            id = topic.id,
                                            enTitle = topic.name,
                                            enSub = topicSub,
                                            locTitle = (topic.localizedNames as Map<String, String>?)?.get(secondaryLang).orEmpty(),
                                            locSub = (topic.localizedSubtitles as Map<String, String>?)?.get(secondaryLang).orEmpty(),
                                            status = topic.resolvedTranslationStatus(secondaryLang)
                                        )
                                    },
                                    onApprove = {
                                        val res = MultilingualExamManager.approveSyllabusNodeTranslation(
                                            nodeType = TranslationContentType.TOPIC,
                                            nodeId = topic.id,
                                            examAppId = selectedExamId,
                                            targetLanguageCode = secondaryLang
                                        )
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Topic approved (${secondaryMeta.nativeLabel})"
                                            else (res.exceptionOrNull()?.message ?: "Auto-translate or edit first"),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingNode?.let { node ->
        var locTitle by remember(node.id, secondaryLang) { mutableStateOf(node.locTitle) }
        var locSub by remember(node.id, secondaryLang) { mutableStateOf(node.locSub) }
        var rejectNote by remember(node.id, secondaryLang) { mutableStateOf("") }
        var isAutoBusy by remember(node.id) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { editingNode = null },
            containerColor = PastelCardIvory,
            title = { Text("Edit ${node.type.displayLabel} (${secondaryMeta.nativeLabel})", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("EN: ${node.enTitle}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                    OutlinedTextField(
                        value = locTitle,
                        onValueChange = { locTitle = it },
                        label = { Text("Translated Name *") },
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_node_title_input")
                    )
                    if (node.enSub.isNotBlank() || locSub.isNotBlank()) {
                        OutlinedTextField(
                            value = locSub,
                            onValueChange = { locSub = it },
                            label = { Text("Translated Subtitle / Quote") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedButton(
                        enabled = !isAutoBusy,
                        onClick = {
                            scope.launch {
                                isAutoBusy = true
                                val res = EducationalTranslationEngine.translateSyllabusNodeAsync(
                                    name = node.enTitle,
                                    subtitleOrDesc = node.enSub,
                                    targetLanguageCode = secondaryLang,
                                    examAppId = selectedExamId
                                )
                                if (res.isSuccess) {
                                    locTitle = res.localizedName
                                    locSub = res.localizedSubtitle
                                } else {
                                    Toast.makeText(context, res.errorMessage.ifBlank { "Translation failed" }, Toast.LENGTH_SHORT).show()
                                }
                                isAutoBusy = false
                            }
                        }
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isAutoBusy) "Translating..." else "Auto-Translate", fontSize = 11.5.sp)
                    }
                    OutlinedTextField(
                        value = rejectNote,
                        onValueChange = { rejectNote = it },
                        label = { Text("Rejection note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        MultilingualExamManager.rejectSyllabusNodeTranslation(
                            nodeType = node.type,
                            nodeId = node.id,
                            examAppId = selectedExamId,
                            targetLanguageCode = secondaryLang,
                            reason = rejectNote.ifBlank { "Needs review" }
                        )
                        editingNode = null
                    }) { Text("Reject", fontSize = 11.sp, color = Color(0xFFDC2626)) }
                    OutlinedButton(onClick = {
                        MultilingualExamManager.saveManualSyllabusNodeTranslation(
                            nodeType = node.type,
                            nodeId = node.id,
                            examAppId = selectedExamId,
                            targetLanguageCode = secondaryLang,
                            localizedName = locTitle,
                            localizedSubtitle = locSub
                        )
                        editingNode = null
                    }) { Text("Save Draft", fontSize = 11.sp) }
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        onClick = {
                            val res = MultilingualExamManager.approveSyllabusNodeTranslation(
                                nodeType = node.type,
                                nodeId = node.id,
                                examAppId = selectedExamId,
                                targetLanguageCode = secondaryLang,
                                editedName = locTitle,
                                editedSubtitle = locSub
                            )
                            if (res.isFailure) {
                                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Validation failed", Toast.LENGTH_SHORT).show()
                            } else {
                                editingNode = null
                            }
                        },
                        modifier = Modifier.testTag("syllabus_node_approve_btn")
                    ) { Text("Approve", fontSize = 11.sp) }
                }
            },
            dismissButton = { TextButton(onClick = { editingNode = null }) { Text("Close") } }
        )
    }
}

private data class SyllabusNodeEditTarget(
    val type: TranslationContentType,
    val id: String,
    val enTitle: String,
    val enSub: String,
    val locTitle: String,
    val locSub: String,
    val status: TranslationWorkflowStatus
)

@Composable
private fun SyllabusNodeRow(
    typeLabel: String,
    englishName: String,
    englishSub: String,
    localizedName: String,
    status: TranslationWorkflowStatus,
    indentDp: Int = 0,
    onEdit: () -> Unit,
    onApprove: () -> Unit
) {
    val (bg, fg, lbl) = translationStatusBadgeColors(status)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = PastelCardIvory,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth().padding(start = indentDp.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(typeLabel, fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = Color(0xFF4338CA))
                    Surface(shape = RoundedCornerShape(5.dp), color = bg) {
                        Text(lbl, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                }
                Text(englishName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                if (localizedName != englishName && localizedName.isNotBlank()) {
                    Text(localizedName, fontSize = 11.5.sp, color = Color(0xFF065F46), fontWeight = FontWeight.SemiBold)
                } else if (englishSub.isNotBlank()) {
                    Text(englishSub, fontSize = 10.5.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Edit $englishName translation", tint = Color(0xFF4338CA), modifier = Modifier.size(18.dp))
            }
            if (status != TranslationWorkflowStatus.APPROVED) {
                IconButton(onClick = onApprove, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Check, contentDescription = "Approve $englishName translation", tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Operations hub: Background Translation Queue Monitor + TM & Glossary Manager + Audit/Version History.
 */
@Composable
fun AdminTranslationQueueAndOpsPanel() {
    var opsTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Queue Monitor", "TM & Glossary", "Version History")
    Column(
        modifier = Modifier.fillMaxSize().testTag("admin_translation_ops_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                FilterChip(
                    selected = opsTab == idx,
                    onClick = { opsTab = idx },
                    label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PastelCardLavender,
                        selectedLabelColor = Color(0xFF4C1D95)
                    ),
                    modifier = Modifier.testTag("ops_subtab_$idx")
                )
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (opsTab) {
                0 -> QueueMonitorSubPanel()
                1 -> TmAndGlossarySubPanel()
                else -> AuditHistorySubPanel()
            }
        }
    }
}

@Composable
private fun QueueMonitorSubPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val jobs by TranslationJobQueueManager.jobs.collectAsState()
    var batchSize by remember { mutableIntStateOf(25) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PastelCardSky,
                border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Background Translation Queue", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0C4A6E))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Batch:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1), maxLines = 1, softWrap = false)
                            listOf(10, 25, 50).forEach { sz ->
                                FilterChip(
                                    selected = batchSize == sz,
                                    onClick = { batchSize = sz },
                                    label = { Text("$sz", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val recovered = TranslationJobQueueManager.restoreInterruptedJobs()
                                Toast.makeText(context, "Recovered ${recovered.size} interrupted job(s)", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("Recover", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                val appId = SampleData.currentActiveAppId.value
                                val secLang = LanguagePolicyEngine.resolveSecondaryLanguageCode(appId)
                                val activeHierarchy = com.example.util.TranslationHierarchyInventoryEngine.buildHierarchyForExam(
                                    examIdOrAppId = appId,
                                    targetLangCode = secLang,
                                    context = context
                                )
                                val jobItems = activeHierarchy.allPendingQuestions.map { q ->
                                    TranslationJobItem(
                                        itemId = q.id,
                                        contentType = TranslationContentType.MCQ.code,
                                        titlePreview = q.questionText.take(64)
                                    )
                                }
                                if (jobItems.isEmpty()) {
                                    Toast.makeText(context, "All active MCQs are already approved!", Toast.LENGTH_SHORT).show()
                                } else {
                                    val outcome = TranslationJobQueueManager.enqueueTranslationJob(
                                        examAppId = appId,
                                        contentType = TranslationContentType.MCQ,
                                        targetLang = secLang,
                                        items = jobItems,
                                        batchSize = batchSize,
                                        startImmediately = false
                                    )
                                    Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                                    scope.launch { TranslationJobQueueManager.processJobSynchronously(outcome.job.jobId) }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("queue_start_mcq_job_btn")
                        ) { Text("Enqueue Active Exam MCQs", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        if (jobs.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(12.dp), color = PastelCardIvory, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No background translation jobs queued yet. Upload English MCQs or start a batch job above.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(jobs, key = { it.jobId }) { job ->
                val (publishable, _) = TranslationJobQueueManager.canPublishJobResults(job.jobId)
                val typeLabel = TranslationContentType.values().firstOrNull { it.code == job.contentType }?.displayLabel ?: job.contentType
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PastelCardIvory,
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth().testTag("queue_job_card_${job.jobId}")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${job.examAppId} • $typeLabel (${job.targetLang.uppercase()})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(job.status, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF4338CA), maxLines = 1, softWrap = false)
                        }
                        LinearProgressIndicator(
                            progress = { job.progressFraction },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            "Processed ${job.processedItems}/${job.totalItems} • Failed: ${job.failedItems} • Batch: ${job.batchSize} • Ready to publish: ${if (publishable) "Yes" else "Incomplete"}",
                            fontSize = 10.5.sp,
                            color = Color(0xFF475569)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            if (job.status == TranslationJobStatus.RUNNING.code || job.status == TranslationJobStatus.QUEUED.code) {
                                OutlinedButton(onClick = { TranslationJobQueueManager.pauseJob(job.jobId) }) {
                                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Pause", fontSize = 11.sp)
                                }
                            }
                            if (job.status == TranslationJobStatus.PAUSED.code || job.status == TranslationJobStatus.QUEUED.code) {
                                Button(onClick = {
                                    TranslationJobQueueManager.resumeJob(job.jobId, startRunner = false)
                                    scope.launch { TranslationJobQueueManager.processJobSynchronously(job.jobId) }
                                }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Resume", fontSize = 11.sp)
                                }
                            }
                            if (job.failedItems > 0) {
                                OutlinedButton(onClick = {
                                    TranslationJobQueueManager.retryFailedItems(job.jobId, startRunner = false)
                                    scope.launch { TranslationJobQueueManager.processJobSynchronously(job.jobId) }
                                }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Retry Failed", fontSize = 11.sp)
                                }
                            }
                            if (!job.isTerminal) {
                                TextButton(onClick = { TranslationJobQueueManager.cancelJob(job.jobId) }) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Cancel", fontSize = 11.sp, color = Color(0xFFDC2626))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TmAndGlossarySubPanel() {
    val entries by TranslationMemoryAndGlossaryManager.glossaryEntries.collectAsState()
    val tmEntries by TranslationMemoryAndGlossaryManager.memoryEntries.collectAsState()
    var enTerm by remember { mutableStateOf("") }
    var tgtTerm by remember { mutableStateOf("") }
    var tgtLang by remember { mutableStateOf("te") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PastelCardMint,
                border = BorderStroke(1.dp, Color(0xFFB7E4CF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Terminology Glossary (${entries.size}) & Translation Memory (${tmEntries.size})",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF065F46)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("te" to "Telugu", "hi" to "Hindi").forEach { (code, label) ->
                            FilterChip(selected = tgtLang == code, onClick = { tgtLang = code }, label = { Text(label, fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(
                        value = enTerm,
                        onValueChange = { enTerm = it },
                        label = { Text("English Source Term (e.g., Fundamental Rights)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("glossary_en_term_input")
                    )
                    OutlinedTextField(
                        value = tgtTerm,
                        onValueChange = { tgtTerm = it },
                        label = { Text("Preferred ${tgtLang.uppercase()} Term") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("glossary_tgt_term_input")
                    )
                    Button(
                        enabled = enTerm.isNotBlank() && tgtTerm.isNotBlank(),
                        onClick = {
                            TranslationMemoryAndGlossaryManager.upsertGlossaryEntry(
                                TerminologyGlossaryEntry(
                                    sourceTerm = enTerm,
                                    targetTerm = tgtTerm,
                                    targetLanguageCode = tgtLang,
                                    subjectScope = "CUSTOM_ADMIN"
                                )
                            )
                            enTerm = ""
                            tgtTerm = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("glossary_add_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Glossary Term", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        items(entries.filter { it.targetLanguageCode == tgtLang }, key = { it.id }) { g ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PastelCardIvory,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${g.sourceTerm} → ${g.targetTerm}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("${g.subjectScope.ifBlank { "Global" }} • ${if (g.isActive) "Active" else "Paused"}", fontSize = 10.sp, color = Color(0xFF64748B))
                    }
                    IconButton(onClick = { TranslationMemoryAndGlossaryManager.deleteGlossaryEntry(g.id) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete glossary entry", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditHistorySubPanel() {
    val context = LocalContext.current
    val records by TranslationHistoryManager.records.collectAsState()
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        if (records.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(12.dp), color = PastelCardIvory, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No translation version history recorded yet. Any auto-translation, edit, approval, or rejection is logged here.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(records.take(100), key = { it.versionId }) { rec ->
                val typeLabel = TranslationContentType.values().firstOrNull { it.code == rec.contentType }?.displayLabel ?: rec.contentType
                val statusLabel = TranslationWorkflowStatus.fromString(rec.translationStatus, rec.approvalStatus == "APPROVED").label
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PastelCardIvory,
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$typeLabel • ${rec.contentId} (${rec.targetLang.uppercase()})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF312E81),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(fmt.format(Date(rec.updatedAt)), fontSize = 10.sp, color = Color(0xFF64748B), maxLines = 1, softWrap = false)
                        }
                        Text(rec.titleOrQuestion, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("v${rec.translationVersion} • $statusLabel • ${rec.changeSummary}", fontSize = 10.sp, color = Color(0xFF475569), modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                val res = TranslationHistoryManager.restoreVersion(rec)
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Version restored as Pending Verification" else (res.exceptionOrNull()?.message ?: "Target item not found"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Restore", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Per-item Version History & Non-Destructive Restore Dialog for MCQs & URL Articles.
 */
@Composable
fun TranslationVersionHistoryDialog(
    contentType: TranslationContentType,
    contentId: String,
    languageCode: String,
    onDismiss: () -> Unit,
    onRestored: () -> Unit = {}
) {
    val context = LocalContext.current
    val allHistory by TranslationHistoryManager.records.collectAsState()
    val versions = remember(allHistory, contentType, contentId, languageCode) {
        allHistory.filter {
            it.contentType == contentType.code &&
                it.contentId == contentId &&
                it.targetLang.equals(languageCode, ignoreCase = true)
        }
    }
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PastelCardIvory,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = Color(0xFF5B21B6))
                Text("Version History ($contentId)", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
            }
        },
        text = {
            if (versions.isEmpty()) {
                Text("No saved translation versions yet for ${languageCode.uppercase()}.", fontSize = 12.sp, color = Color(0xFF475569))
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    versions.forEach { rec: TranslationVersionRecord ->
                        val statusLabel = TranslationWorkflowStatus.fromString(rec.translationStatus, rec.approvalStatus == "APPROVED").label
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PastelCardLavender,
                            border = BorderStroke(1.dp, PastelBorderSoft),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("v${rec.translationVersion} • $statusLabel • ${fmt.format(Date(rec.updatedAt))}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5B21B6))
                                Text(rec.titleOrQuestion, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                if (rec.changeSummary.isNotBlank()) {
                                    Text(rec.changeSummary, fontSize = 10.5.sp, color = Color(0xFF475569))
                                }
                                HorizontalDivider(color = PastelBorderSoft)
                                TextButton(
                                    onClick = {
                                        val res = TranslationHistoryManager.restoreVersion(rec)
                                        if (res.isSuccess) {
                                            Toast.makeText(context, "Version restored as Pending Verification", Toast.LENGTH_SHORT).show()
                                            onRestored()
                                            onDismiss()
                                        } else {
                                            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Restore failed", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("restore_version_${rec.versionId}")
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore Version (Safe)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
