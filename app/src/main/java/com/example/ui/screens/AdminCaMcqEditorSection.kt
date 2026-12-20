package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.Question
import com.example.util.CurrentAffairsDepartmentEngine
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Inline MCQ Question, Answer, Explanation, Duplicate Detection & Set Manager.
 * Complements existing Method A & Method B JSON upload workflows in AdminCurrentAffairsTab.
 */
@Composable
fun AdminCaMcqEditorSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId

    val editions = SampleData.monthlyCurrentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }.sortedByDescending { CurrentAffairsDepartmentEngine.monthSortKey(it.month, it.year) }

    var selectedEditionId by remember(editions.size) { mutableStateOf(editions.firstOrNull()?.id ?: "") }
    val edition = editions.find { it.id == selectedEditionId } ?: editions.firstOrNull()
    var selectedSetId by remember(edition?.id, edition?.sets?.size) { mutableStateOf(edition?.sets?.firstOrNull()?.id ?: "") }
    val activeSet = edition?.sets?.find { it.id == selectedSetId } ?: edition?.sets?.firstOrNull()

    var editingQuestion by remember { mutableStateOf<Question?>(null) }
    var pendingDeleteSet by remember { mutableStateOf<MonthlyMcqSetModel?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    if (edition == null) return

    val allEditionQuestions = remember(edition) { edition.sets.flatMap { it.questions } }
    val dupReport = remember(allEditionQuestions) {
        CurrentAffairsDepartmentEngine.findDuplicateMcqQuestions(allEditionQuestions)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_mcq_editor_section")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MCQ Set & Question Editor", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Inspect, edit answers/explanations, detect duplicates, reorder sets", fontSize = 11.5.sp, color = Color(0xFF64748B))
                }
                Button(
                    onClick = {
                        val nextIdx = edition.sets.size + 1
                        val newSet = MonthlyMcqSetModel(
                            id = "set-${UUID.randomUUID().toString().take(8)}",
                            title = "Set $nextIdx",
                            month = edition.month,
                            year = edition.year,
                            questions = emptyList()
                        )
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = edition.copy(sets = edition.sets + newSet),
                                auditAction = "CREATE_MCQ_SET",
                                targetType = "MCQ",
                                details = "Created ${newSet.title} in ${edition.month} ${edition.year}"
                            )
                            if (res.isSuccess) {
                                selectedSetId = newSet.id
                                Toast.makeText(context, "${newSet.title} created & synced.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Set", fontSize = 12.sp)
                }
            }

            // Month selector
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                editions.forEach { ed ->
                    FilterChip(
                        selected = ed.id == edition.id,
                        onClick = { selectedEditionId = ed.id },
                        label = { Text("${ed.month} ${ed.year} (${ed.sets.size} sets)", fontSize = 11.5.sp) }
                    )
                }
            }

            // Duplicate Detector Banner
            if (dupReport.hasDuplicates) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFFF7ED),
                    border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("⚠ ${dupReport.message}", fontSize = 12.sp, color = Color(0xFFC2410C), modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            val dupSet = dupReport.matchingIds.toSet()
                            val cleanedSets = edition.sets.map { s ->
                                s.copy(questions = s.questions.filterNot { dupSet.contains(it.id) })
                            }
                            scope.launch {
                                val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                    edition = edition.copy(sets = cleanedSets),
                                    auditAction = "DEDUPLICATE_MCQS",
                                    targetType = "MCQ",
                                    details = "Removed ${dupSet.size} duplicate question(s)"
                                )
                                if (res.isSuccess) Toast.makeText(context, "Duplicates removed & synced.", Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("Deduplicate", fontWeight = FontWeight.Bold, color = Color(0xFFC2410C)) }
                    }
                }
            }

            // Sets selector chips
            if (edition.sets.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    edition.sets.forEach { set ->
                        FilterChip(
                            selected = set.id == activeSet?.id,
                            onClick = { selectedSetId = set.id },
                            label = { Text("${set.title} (${set.questions.size} Qs)", fontSize = 11.5.sp) }
                        )
                    }
                }
            }

            if (activeSet != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = {
                        editingQuestion = Question(
                            id = "q-${UUID.randomUUID().toString().take(10)}",
                            appId = activeAppId,
                            subjectId = "subj-current-affairs",
                            unitId = edition.id,
                            topicId = activeSet.id,
                            subtopic = activeSet.title,
                            questionText = "",
                            options = mapOf("A" to "", "B" to "", "C" to "", "D" to ""),
                            correctOption = "A",
                            explanation = "",
                            setName = activeSet.title
                        )
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Question to ${activeSet.title}", fontSize = 12.sp)
                    }
                    TextButton(onClick = { pendingDeleteSet = activeSet }) {
                        Text("Delete Set", fontSize = 12.sp, color = Color(0xFFDC2626))
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search questions in ${activeSet.title}...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val visibleQuestions = activeSet.questions.filter {
                    searchQuery.isBlank() || it.questionText.contains(searchQuery, true)
                }
                visibleQuestions.forEachIndexed { idx, q ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Q${idx + 1}. ${q.questionText}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("Answer: ${q.correctOption} • ${if (q.explanation.isNullOrBlank()) "No explanation" else "Has explanation"}", fontSize = 11.sp, color = Color(0xFF047857))
                            }
                            IconButton(onClick = { editingQuestion = q }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit question", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Inline Question Editor Dialog
    if (editingQuestion != null && activeSet != null) {
        val baseQ = editingQuestion!!
        var qText by remember(baseQ.id) { mutableStateOf(baseQ.questionText) }
        var optA by remember(baseQ.id) { mutableStateOf(baseQ.options["A"].orEmpty()) }
        var optB by remember(baseQ.id) { mutableStateOf(baseQ.options["B"].orEmpty()) }
        var optC by remember(baseQ.id) { mutableStateOf(baseQ.options["C"].orEmpty()) }
        var optD by remember(baseQ.id) { mutableStateOf(baseQ.options["D"].orEmpty()) }
        var correctOpt by remember(baseQ.id) { mutableStateOf(baseQ.correctOption.ifBlank { "A" }) }
        var explanation by remember(baseQ.id) { mutableStateOf(baseQ.explanation.orEmpty()) }

        AlertDialog(
            onDismissRequest = { editingQuestion = null },
            title = { Text("Edit MCQ Question", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("Question Stem *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("Option A *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("Option B *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("Option C *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("Option D *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("A", "B", "C", "D").forEach { key ->
                            FilterChip(selected = correctOpt == key, onClick = { correctOpt = key }, label = { Text("Ans: $key", fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(value = explanation, onValueChange = { explanation = it }, label = { Text("Detailed Explanation") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (qText.isBlank() || optA.isBlank() || optB.isBlank()) {
                        Toast.makeText(context, "Question text and at least Options A & B are required.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val updatedQ = baseQ.copy(
                        questionText = qText.trim(),
                        options = linkedMapOf("A" to optA.trim(), "B" to optB.trim(), "C" to optC.trim(), "D" to optD.trim()),
                        correctOption = correctOpt,
                        explanation = explanation.trim().takeIf { it.isNotBlank() }
                    )
                    val updatedSetQs = if (activeSet.questions.any { it.id == updatedQ.id }) {
                        activeSet.questions.map { if (it.id == updatedQ.id) updatedQ else it }
                    } else {
                        activeSet.questions + updatedQ
                    }
                    val updatedSets = edition.sets.map { if (it.id == activeSet.id) it.copy(questions = updatedSetQs) else it }
                    editingQuestion = null
                    scope.launch {
                        val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                            edition = edition.copy(sets = updatedSets),
                            auditAction = "EDIT_MCQ_QUESTION",
                            targetType = "MCQ",
                            details = "Updated question in ${activeSet.title}"
                        )
                        Toast.makeText(
                            context,
                            if (res.isSuccess) "Question synced to cloud." else "Sync failed: ${res.exceptionOrNull()?.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text("Save & Sync") }
            },
            dismissButton = { TextButton(onClick = { editingQuestion = null }) { Text("Cancel") } }
        )
    }

    if (pendingDeleteSet != null) {
        val target = pendingDeleteSet!!
        AlertDialog(
            onDismissRequest = { pendingDeleteSet = null },
            title = { Text("Delete ${target.title}?", fontWeight = FontWeight.Bold) },
            text = { Text("Permanently remove ${target.title} (${target.questions.size} questions) from ${edition.month} ${edition.year}?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        pendingDeleteSet = null
                        val remaining = edition.sets.filterNot { it.id == target.id }
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = edition.copy(sets = remaining),
                                auditAction = "DELETE_MCQ_SET",
                                targetType = "MCQ",
                                details = "Deleted ${target.title}"
                            )
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "Set deleted from cloud." else "Delete failed.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteSet = null }) { Text("Cancel") } }
        )
    }
}
