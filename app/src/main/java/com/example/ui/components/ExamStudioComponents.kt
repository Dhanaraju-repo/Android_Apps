package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.*
import com.example.util.ExamPaperPdfGenerator
import com.example.util.MockTestEngine
import com.example.util.TenantAuthManager
import java.io.File
import java.util.Locale
import java.util.UUID

private val StudioEmerald = Color(0xFF0D5C46)
private val StudioIvory = Color(0xFFFCFBF7)
private val StudioInk = Color(0xFF0F172A)
private val StudioMuted = Color(0xFF475569)
private val StudioBorder = Color(0xFFCBD5E1)

/**
 * Full-featured Independent Section Builder Dialog:
 * - Custom name + quick preset chips
 * - Independent Subject / Unit / Topic / Monthly Current Affairs source tree
 * - Required question count, duration (minutes), positive & negative marks
 * - Section instructions, difficulty filter + optional E/M/H breakdown
 * - Metadata filters (language, attempted history, bookmarked only, batch/source)
 * - Auto / Manual / Hybrid selection mode + Manual Question Picker launcher
 */
@Composable
fun SectionEditorDialog(
    appId: String,
    initialSection: CustomMockTestSection?,
    allSubjects: List<Subject>,
    caMonths: List<MonthlyCurrentAffairsModel>,
    allQuestions: List<Question>,
    pastTests: List<GeneratedMockTest>,
    bookmarkedIds: Set<String>,
    onDismiss: () -> Unit,
    onSaveSection: (CustomMockTestSection) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialSection?.name ?: "") }
    var questionsInput by remember { mutableStateOf((initialSection?.requestedQuestions ?: 25).toString()) }
    var minutesInput by remember { mutableStateOf((initialSection?.durationMinutes ?: 30).toString()) }
    var positiveInput by remember { mutableStateOf((initialSection?.positiveMarks ?: 1.0).toString()) }
    var negativeInput by remember { mutableStateOf((initialSection?.negativeMarks ?: 0.33).toString()) }
    var instructions by remember { mutableStateOf(initialSection?.instructions ?: "") }

    var selectedSubjectIds by remember { mutableStateOf(initialSection?.subjectIds?.toSet() ?: emptySet()) }
    var selectedEntireSubjects by remember { mutableStateOf(initialSection?.entireSubjectIds?.toSet() ?: emptySet()) }
    var selectedUnitIds by remember { mutableStateOf(initialSection?.unitIds?.toSet() ?: emptySet()) }
    var selectedTopicIds by remember { mutableStateOf(initialSection?.topicIds?.toSet() ?: emptySet()) }
    var caAllMonths by remember { mutableStateOf(initialSection?.currentAffairsSelectedAll ?: false) }
    var caSelectedMonths by remember { mutableStateOf(initialSection?.currentAffairsMonths?.toSet() ?: emptySet()) }

    var difficulty by remember { mutableStateOf(initialSection?.difficulty ?: "Mixed") }
    var easyCountInput by remember { mutableStateOf((initialSection?.difficultyDistribution?.get("Easy") ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var mediumCountInput by remember { mutableStateOf((initialSection?.difficultyDistribution?.get("Medium") ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var hardCountInput by remember { mutableStateOf((initialSection?.difficultyDistribution?.get("Hard") ?: 0).takeIf { it > 0 }?.toString() ?: "") }

    var languageFilter by remember { mutableStateOf(initialSection?.languageFilter ?: "All") }
    var attemptedFilter by remember { mutableStateOf(initialSection?.attemptedFilter ?: "All") }
    var bookmarkedOnly by remember { mutableStateOf(initialSection?.bookmarkedOnly ?: false) }
    var uploadBatchFilter by remember { mutableStateOf(initialSection?.uploadBatchFilter ?: "") }
    var sourceSelectionMode by remember { mutableStateOf(initialSection?.sourceSelectionMode ?: "Auto") }
    var manuallySelectedIds by remember { mutableStateOf(initialSection?.manuallySelectedQuestionIds ?: emptyList()) }

    var showManualPicker by remember { mutableStateOf(false) }
    var expandedSubjectId by remember { mutableStateOf<String?>(null) }

    val attemptedIds = remember(pastTests) {
        pastTests.flatMap { it.userAnswers.keys }.toSet()
    }

    val availableLanguages = remember(allQuestions) {
        listOf("All") + allQuestions.map { it.language.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val previewSection = remember(
        name, questionsInput, minutesInput, positiveInput, negativeInput, instructions,
        selectedSubjectIds, selectedEntireSubjects, selectedUnitIds, selectedTopicIds,
        caAllMonths, caSelectedMonths, difficulty, easyCountInput, mediumCountInput, hardCountInput,
        languageFilter, attemptedFilter, bookmarkedOnly, uploadBatchFilter, sourceSelectionMode, manuallySelectedIds
    ) {
        val diffDist = buildMap {
            easyCountInput.toIntOrNull()?.takeIf { it > 0 }?.let { put("Easy", it) }
            mediumCountInput.toIntOrNull()?.takeIf { it > 0 }?.let { put("Medium", it) }
            hardCountInput.toIntOrNull()?.takeIf { it > 0 }?.let { put("Hard", it) }
        }
        CustomMockTestSection(
            id = initialSection?.id ?: UUID.randomUUID().toString(),
            name = name.trim(),
            requestedQuestions = questionsInput.toIntOrNull() ?: 0,
            durationMinutes = minutesInput.toIntOrNull() ?: 0,
            subjectIds = selectedSubjectIds.toList(),
            entireSubjectIds = selectedEntireSubjects.toList(),
            unitIds = selectedUnitIds.toList(),
            topicIds = selectedTopicIds.toList(),
            currentAffairsSelectedAll = caAllMonths,
            currentAffairsMonths = caSelectedMonths.toList(),
            difficulty = difficulty,
            difficultyDistribution = diffDist,
            sourceSelectionMode = sourceSelectionMode,
            positiveMarks = positiveInput.toDoubleOrNull() ?: 1.0,
            negativeMarks = negativeInput.toDoubleOrNull() ?: 0.0,
            instructions = instructions.trim(),
            languageFilter = languageFilter,
            attemptedFilter = attemptedFilter,
            bookmarkedOnly = bookmarkedOnly,
            uploadBatchFilter = uploadBatchFilter.trim(),
            manuallySelectedQuestionIds = manuallySelectedIds
        )
    }

    val eligibleQuestions = remember(previewSection, allQuestions, allSubjects, attemptedIds, bookmarkedIds) {
        MockTestEngine.getCandidateQuestionsForSection(
            appId = appId,
            section = previewSection,
            allQuestions = allQuestions,
            subjects = allSubjects,
            attemptedQuestionIds = attemptedIds,
            bookmarkedQuestionIds = bookmarkedIds
        )
    }

    if (showManualPicker) {
        ManualQuestionPickerDialog(
            sectionName = name.ifBlank { "New Section" },
            requiredCount = previewSection.requestedQuestions.coerceAtLeast(1),
            candidateQuestions = eligibleQuestions,
            attemptedIds = attemptedIds,
            bookmarkedIds = bookmarkedIds,
            initialSelectedIds = manuallySelectedIds,
            onDismiss = { showManualPicker = false },
            onConfirmSelection = { chosen ->
                manuallySelectedIds = chosen
                if (chosen.isNotEmpty() && sourceSelectionMode == "Auto") {
                    sourceSelectionMode = if (chosen.size >= previewSection.requestedQuestions) "Manual" else "Hybrid"
                }
                showManualPicker = false
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(20.dp),
            color = StudioIvory
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = Color.White, shadowElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (initialSection == null) "Create Exam Section" else "Edit Exam Section",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = StudioInk
                            )
                            Text(
                                text = "Eligible Question Bank Pool: ${eligibleQuestions.size} Qs",
                                fontSize = 12.sp,
                                color = if (eligibleQuestions.size >= (previewSection.requestedQuestions.coerceAtLeast(1))) StudioEmerald else Color(0xFFDC2626),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Section Builder")
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Section Name + Quick Suggestions
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Section Name *") },
                        placeholder = { Text("e.g. Arithmetic, Reasoning, Indian Polity...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("section_name_input")
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Arithmetic", "Reasoning", "General Studies", "Indian Polity", "Indian Economy", "General Science", "Current Affairs").forEach { preset ->
                            SuggestionChip(
                                onClick = { if (name.isBlank()) name = preset else name = preset },
                                label = { Text(preset, fontSize = 11.5.sp) }
                            )
                        }
                    }

                    // Question Count & Duration
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = questionsInput,
                            onValueChange = { questionsInput = it.filter(Char::isDigit) },
                            label = { Text("Questions *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("section_questions_input")
                        )
                        OutlinedTextField(
                            value = minutesInput,
                            onValueChange = { minutesInput = it.filter(Char::isDigit) },
                            label = { Text("Duration (mins) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("section_minutes_input")
                        )
                    }

                    // Marking per section
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = positiveInput,
                            onValueChange = { positiveInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("+ Marks / Q") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = negativeInput,
                            onValueChange = { negativeInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("- Penalty / Wrong") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text("Optional Section Instructions") },
                        placeholder = { Text("e.g. Attempt all questions in this section...") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Independent Question Source Selector
                    Text(
                        text = "Independent Section Question Sources",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = StudioInk
                    )

                    if (allSubjects.isEmpty() && caMonths.isEmpty()) {
                        Text(
                            text = "No syllabus subjects synced yet.",
                            fontSize = 12.sp,
                            color = StudioMuted
                        )
                    } else {
                        allSubjects.forEach { subject ->
                            val isSubSelected = subject.id in selectedSubjectIds
                            val isEntire = subject.id in selectedEntireSubjects
                            val isExpanded = expandedSubjectId == subject.id
                            val subjQuestionsCount = remember(allQuestions, subject.id) {
                                allQuestions.count { it.isActive && it.subjectId == subject.id }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, if (isSubSelected) StudioEmerald else StudioBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedSubjectId = if (isExpanded) null else subject.id
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isSubSelected,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    selectedSubjectIds = selectedSubjectIds + subject.id
                                                    selectedEntireSubjects = selectedEntireSubjects + subject.id
                                                } else {
                                                    selectedSubjectIds = selectedSubjectIds - subject.id
                                                    selectedEntireSubjects = selectedEntireSubjects - subject.id
                                                    val uIds = subject.units.map { it.id }.toSet()
                                                    val tIds = subject.units.flatMap { it.topics }.map { it.id }.toSet()
                                                    selectedUnitIds = selectedUnitIds - uIds
                                                    selectedTopicIds = selectedTopicIds - tIds
                                                }
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(subject.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = StudioInk)
                                            Text(
                                                text = "$subjQuestionsCount active Qs • ${if (isEntire) "Entire Subject" else "${subject.units.size} units"}",
                                                fontSize = 11.sp,
                                                color = StudioMuted
                                            )
                                        }
                                        if (subject.units.isNotEmpty()) {
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = "Expand Subject Units"
                                            )
                                        }
                                    }

                                    if (isExpanded && subject.units.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        subject.units.forEach { unit ->
                                            val isUnitSel = unit.id in selectedUnitIds
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = isUnitSel,
                                                    onCheckedChange = { checked ->
                                                        if (checked) {
                                                            selectedSubjectIds = selectedSubjectIds + subject.id
                                                            selectedEntireSubjects = selectedEntireSubjects - subject.id
                                                            selectedUnitIds = selectedUnitIds + unit.id
                                                        } else {
                                                            selectedUnitIds = selectedUnitIds - unit.id
                                                            val tIds = unit.topics.map { it.id }.toSet()
                                                            selectedTopicIds = selectedTopicIds - tIds
                                                        }
                                                    }
                                                )
                                                Text(unit.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = StudioInk)
                                            }
                                            unit.topics.forEach { topic ->
                                                val isTopicSel = topic.id in selectedTopicIds
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 38.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = isTopicSel,
                                                        onCheckedChange = { checked ->
                                                            if (checked) {
                                                                selectedSubjectIds = selectedSubjectIds + subject.id
                                                                selectedEntireSubjects = selectedEntireSubjects - subject.id
                                                                selectedUnitIds = selectedUnitIds + unit.id
                                                                selectedTopicIds = selectedTopicIds + topic.id
                                                            } else {
                                                                selectedTopicIds = selectedTopicIds - topic.id
                                                            }
                                                        }
                                                    )
                                                    Text(topic.name, fontSize = 11.5.sp, color = StudioMuted)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Monthly Current Affairs source card inside section
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, if (caAllMonths || caSelectedMonths.isNotEmpty()) StudioEmerald else StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = caAllMonths,
                                        onCheckedChange = { checked ->
                                            caAllMonths = checked
                                            if (checked) caSelectedMonths = emptySet()
                                        }
                                    )
                                    Column {
                                        Text("Published Current Affairs (All Months)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = StudioInk)
                                        Text("Include Current Affairs MCQs in this section", fontSize = 11.sp, color = StudioMuted)
                                    }
                                }
                                if (!caAllMonths && caMonths.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        caMonths.forEach { m ->
                                            val key = "ca-month-${m.id}"
                                            val sel = key in caSelectedMonths
                                            FilterChip(
                                                selected = sel,
                                                onClick = {
                                                    caSelectedMonths = if (sel) caSelectedMonths - key else caSelectedMonths + key
                                                },
                                                label = { Text(m.title, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Question Selection Studio Filters
                    Text("Question Filters & Selection Mode", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StudioInk)

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Mixed", "Easy", "Medium", "Hard").forEach { level ->
                            FilterChip(
                                selected = difficulty == level,
                                onClick = { difficulty = level },
                                label = { Text("Diff: $level", fontSize = 11.5.sp) }
                            )
                        }
                    }

                    // Optional Difficulty Breakdown (Easy/Medium/Hard exact counts)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = easyCountInput,
                            onValueChange = { easyCountInput = it.filter(Char::isDigit) },
                            label = { Text("Easy Qs", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = mediumCountInput,
                            onValueChange = { mediumCountInput = it.filter(Char::isDigit) },
                            label = { Text("Med Qs", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = hardCountInput,
                            onValueChange = { hardCountInput = it.filter(Char::isDigit) },
                            label = { Text("Hard Qs", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableLanguages.forEach { lang ->
                            FilterChip(
                                selected = languageFilter == lang,
                                onClick = { languageFilter = lang },
                                label = { Text(if (lang == "All") "All Languages" else lang, fontSize = 11.5.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("All", "Unattempted Only", "Previously Attempted").forEach { opt ->
                            FilterChip(
                                selected = attemptedFilter == opt,
                                onClick = { attemptedFilter = opt },
                                label = { Text(opt, fontSize = 11.5.sp) }
                            )
                        }
                        FilterChip(
                            selected = bookmarkedOnly,
                            onClick = { bookmarkedOnly = !bookmarkedOnly },
                            label = { Text("Bookmarked Only", fontSize = 11.5.sp) }
                        )
                    }

                    OutlinedTextField(
                        value = uploadBatchFilter,
                        onValueChange = { uploadBatchFilter = it },
                        label = { Text("Filter by Set / Upload Batch / Source (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Automatic vs Manual vs Hybrid selection mode
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("Auto", "Manual", "Hybrid").forEach { mode ->
                            val selected = sourceSelectionMode.equals(mode, true)
                            FilterChip(
                                selected = selected,
                                onClick = { sourceSelectionMode = mode },
                                label = { Text(mode, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showManualPicker = true },
                        enabled = eligibleQuestions.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (manuallySelectedIds.isEmpty())
                                "Open Manual Question Selection Studio (${eligibleQuestions.size} available)"
                            else
                                "Edit Manual Picks (${manuallySelectedIds.size} selected / ${previewSection.requestedQuestions} target)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Footer save button
                Surface(color = Color.White, shadowElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                when {
                                    previewSection.name.isBlank() -> {
                                        Toast.makeText(context, "Enter a section name.", Toast.LENGTH_SHORT).show()
                                    }
                                    previewSection.requestedQuestions <= 0 -> {
                                        Toast.makeText(context, "Questions must be greater than 0.", Toast.LENGTH_SHORT).show()
                                    }
                                    previewSection.durationMinutes <= 0 -> {
                                        Toast.makeText(context, "Duration must be greater than 0 minutes.", Toast.LENGTH_SHORT).show()
                                    }
                                    previewSection.subjectIds.isEmpty() &&
                                        previewSection.entireSubjectIds.isEmpty() &&
                                        previewSection.unitIds.isEmpty() &&
                                        previewSection.topicIds.isEmpty() &&
                                        !previewSection.currentAffairsSelectedAll &&
                                        previewSection.currentAffairsMonths.isEmpty() -> {
                                        Toast.makeText(context, "Select at least one Subject, Unit, Topic, or Current Affairs source.", Toast.LENGTH_SHORT).show()
                                    }
                                    else -> onSaveSection(previewSection)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_section_button")
                        ) {
                            Text("Save Section", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Searchable Manual Question Selection Studio with multi-select checkboxes and full option preview.
 */
@Composable
fun ManualQuestionPickerDialog(
    sectionName: String,
    requiredCount: Int,
    candidateQuestions: List<Question>,
    attemptedIds: Set<String>,
    bookmarkedIds: Set<String>,
    initialSelectedIds: List<String>,
    onDismiss: () -> Unit,
    onConfirmSelection: (List<String>) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(initialSelectedIds.toList()) }
    var expandedPreviewId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(candidateQuestions, searchQuery) {
        if (searchQuery.isBlank()) candidateQuestions
        else {
            val q = searchQuery.trim()
            candidateQuestions.filter {
                it.questionText.contains(q, true) ||
                    it.subtopic.contains(q, true) ||
                    it.difficulty.contains(q, true) ||
                    it.options.values.any { opt -> opt.contains(q, true) }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(20.dp),
            color = StudioIvory
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = Color.White, shadowElevation = 2.dp) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Question Selection Studio", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = StudioInk)
                                Text(
                                    text = "$sectionName • Selected ${selectedIds.size} / $requiredCount target",
                                    fontSize = 12.sp,
                                    color = if (selectedIds.size == requiredCount) StudioEmerald else StudioMuted,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close Picker")
                            }
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search question bank text, options, subtopic...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                val autoFill = (selectedIds + filtered.map { it.id }).distinct().take(requiredCount)
                                selectedIds = autoFill
                            }) {
                                Text("Auto-fill $requiredCount")
                            }
                            TextButton(onClick = { selectedIds = emptyList() }) {
                                Text("Clear All", color = Color(0xFFDC2626))
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { q ->
                        val isChecked = q.id in selectedIds
                        val isPreviewExpanded = expandedPreviewId == q.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, if (isChecked) StudioEmerald else StudioBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (isChecked) selectedIds - q.id else selectedIds + q.id
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) (selectedIds + q.id).distinct() else selectedIds - q.id
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = q.questionText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = StudioInk,
                                            maxLines = if (isPreviewExpanded) Int.MAX_VALUE else 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AssistChip(onClick = { expandedPreviewId = if (isPreviewExpanded) null else q.id }, label = { Text(q.difficulty, fontSize = 10.sp) })
                                            if (q.id in attemptedIds) {
                                                AssistChip(onClick = {}, label = { Text("Attempted", fontSize = 10.sp) })
                                            }
                                            if (q.id in bookmarkedIds) {
                                                AssistChip(onClick = {}, label = { Text("Bookmarked", fontSize = 10.sp) })
                                            }
                                        }
                                    }
                                    IconButton(onClick = { expandedPreviewId = if (isPreviewExpanded) null else q.id }) {
                                        Icon(
                                            imageVector = if (isPreviewExpanded) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Preview Options"
                                        )
                                    }
                                }

                                if (isPreviewExpanded) {
                                    ExamPaperPdfGenerator.orderedOptionEntries(q).forEach { (key, opt) ->
                                        Text(
                                            text = "($key) $opt ${if (key == q.correctOption) "✓" else ""}",
                                            fontSize = 12.sp,
                                            color = if (key == q.correctOption) StudioEmerald else StudioMuted,
                                            fontWeight = if (key == q.correctOption) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.padding(start = 42.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(color = Color.White, shadowElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = { onConfirmSelection(selectedIds) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Use ${selectedIds.size} Selected", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pre-finalization Question Paper Preview & Editing Studio:
 * Inspect paper quality, reveal/hide answer keys, reorder questions within a section,
 * replace a question with an eligible alternative from the Question Bank, or remove questions,
 * then save as Draft, Current Paper, or New Paper Version.
 */
@Composable
fun PaperEditorAndQualityDialog(
    test: GeneratedMockTest,
    allQuestions: List<Question>,
    allSubjects: List<Subject>,
    onDismiss: () -> Unit,
    onSaveFinalizedPaper: (editedTest: GeneratedMockTest, asNewVersion: Boolean) -> Unit,
    onOpenPdfExport: (GeneratedMockTest) -> Unit
) {
    val context = LocalContext.current
    var editableTitle by remember(test.id) { mutableStateOf(test.title) }
    var workingQuestions by remember(test.id) { mutableStateOf(test.questions.toList()) }
    var workingSections by remember(test.id) { mutableStateOf(test.customSections.toList()) }
    var workingSectionMap by remember(test.id) { mutableStateOf(test.sectionQuestionIds.toMutableMap()) }
    var revealAnswerKeys by remember { mutableStateOf(false) }

    val draftWorkingTest = remember(editableTitle, workingQuestions, workingSections, workingSectionMap) {
        MockTestEngine.createEditedPaperVersion(
            basePaper = test,
            editedSections = workingSections,
            editedQuestions = workingQuestions,
            editedSectionQuestionIds = workingSectionMap,
            newTitle = editableTitle.ifBlank { test.title },
            asNewVersion = false
        )
    }

    val qualityReport = remember(draftWorkingTest) {
        MockTestEngine.analyzePaperQuality(draftWorkingTest)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f),
            shape = RoundedCornerShape(20.dp),
            color = StudioIvory
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = Color.White, shadowElevation = 2.dp) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Question Paper Review & Editor", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = StudioInk)
                                Text(
                                    text = "Version v${test.paperVersion} • ${workingQuestions.size} Questions • ${draftWorkingTest.durationMinutes} mins • ${"%.1f".format(Locale.US, draftWorkingTest.totalMarks)} Marks",
                                    fontSize = 12.sp,
                                    color = StudioEmerald,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close Paper Editor")
                            }
                        }

                        OutlinedTextField(
                            value = editableTitle,
                            onValueChange = { editableTitle = it },
                            label = { Text("Paper Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = revealAnswerKeys, onCheckedChange = { revealAnswerKeys = it })
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Preview Answer Keys", fontSize = 12.5.sp, color = StudioInk)
                            }
                            TextButton(onClick = { onOpenPdfExport(draftWorkingTest) }) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export PDFs")
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quality Inspection Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (qualityReport.isReady) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
                            border = BorderStroke(1.dp, if (qualityReport.isReady) Color(0xFF86EFAC) else Color(0xFFFCA5A5)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (qualityReport.isReady) "Paper Quality Check Passed" else "Paper Needs Attention",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = if (qualityReport.isReady) Color(0xFF166534) else Color(0xFF991B1B)
                                )
                                qualityReport.errors.forEach { err ->
                                    Text("• Error: $err", fontSize = 12.sp, color = Color(0xFFDC2626))
                                }
                                qualityReport.warnings.forEach { warn ->
                                    Text("• Note: $warn", fontSize = 12.sp, color = Color(0xFFB45309))
                                }
                                if (qualityReport.errors.isEmpty() && qualityReport.warnings.isEmpty()) {
                                    Text("• Zero duplicate questions, valid options/answers, and complete explanations.", fontSize = 12.sp, color = Color(0xFF166534))
                                }
                            }
                        }
                    }

                    itemsIndexed(workingQuestions, key = { idx, q -> "${q.id}_$idx" }) { index, q ->
                        val assignedSection = draftWorkingTest.resolveSectionForQuestion(q.id, index)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Q.${index + 1}" + (assignedSection?.let { " • ${it.name}" } ?: ""),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = StudioEmerald
                                    )
                                    Row {
                                        IconButton(
                                            enabled = index > 0,
                                            onClick = {
                                                val list = workingQuestions.toMutableList()
                                                val moved = list.removeAt(index)
                                                list.add(index - 1, moved)
                                                workingQuestions = list
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            enabled = index < workingQuestions.lastIndex,
                                            onClick = {
                                                val list = workingQuestions.toMutableList()
                                                val moved = list.removeAt(index)
                                                list.add(index + 1, moved)
                                                workingQuestions = list
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                val usedIds = workingQuestions.map { it.id }.toSet()
                                                val pool = if (assignedSection != null) {
                                                    MockTestEngine.getCandidateQuestionsForSection(
                                                        appId = test.appId,
                                                        section = assignedSection,
                                                        allQuestions = allQuestions,
                                                        subjects = allSubjects
                                                    )
                                                } else {
                                                    allQuestions.filter { it.isActive && it.subjectId == q.subjectId }
                                                }
                                                val replacement = pool.firstOrNull { it.id !in usedIds }
                                                if (replacement != null) {
                                                    val list = workingQuestions.toMutableList()
                                                    list[index] = replacement
                                                    workingQuestions = list
                                                    if (assignedSection != null) {
                                                        val updatedMap = workingSectionMap.toMutableMap()
                                                        val secIds = updatedMap[assignedSection.id].orEmpty().map { if (it == q.id) replacement.id else it }
                                                        updatedMap[assignedSection.id] = secIds
                                                        workingSectionMap = updatedMap
                                                    }
                                                    Toast.makeText(context, "Replaced Q.${index + 1} from Question Bank.", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "No unused eligible replacement found for this section.", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.SwapHoriz, contentDescription = "Replace Question", tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            enabled = workingQuestions.size > 1,
                                            onClick = {
                                                workingQuestions = workingQuestions.filterNot { it.id == q.id }
                                                val updatedMap = workingSectionMap.mapValues { (_, ids) -> ids.filterNot { it == q.id } }.toMutableMap()
                                                workingSectionMap = updatedMap
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove Question", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                Text(q.questionText, fontSize = 13.sp, color = StudioInk, fontWeight = FontWeight.Medium)

                                ExamPaperPdfGenerator.orderedOptionEntries(q).forEach { (key, text) ->
                                    val highlight = revealAnswerKeys && key == q.correctOption
                                    Text(
                                        text = "($key) $text" + if (highlight) "  [KEY]" else "",
                                        fontSize = 12.sp,
                                        color = if (highlight) StudioEmerald else StudioMuted,
                                        fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(color = Color.White, shadowElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!qualityReport.isReady) {
                                    Toast.makeText(context, "Resolve paper errors before finalizing.", Toast.LENGTH_SHORT).show()
                                } else {
                                    onSaveFinalizedPaper(draftWorkingTest, false)
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Save Current", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                if (!qualityReport.isReady) {
                                    Toast.makeText(context, "Resolve paper errors before saving new version.", Toast.LENGTH_SHORT).show()
                                } else {
                                    onSaveFinalizedPaper(draftWorkingTest, true)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Save as v${test.paperVersion + 1}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reusable Real A4 PDF Export Studio Dialog for Question Paper, Answer Key, Detailed Explanations, and OMR Practice Sheet.
 */
@Composable
fun PdfExportStudioDialog(
    test: GeneratedMockTest,
    onDismiss: () -> Unit,
    onExportRecorded: (PdfExportRecord) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedType by remember { mutableStateOf(PdfDocumentType.QUESTION_PAPER) }
    var lastExportedFile by remember(test.id, selectedType) { mutableStateOf<File?>(null) }

    val previewText = remember(test, selectedType) {
        ExamPaperPdfGenerator.buildDocumentPreviewText(test, selectedType.storageKey)
    }

    fun generateAndRecordPdf(): File? {
        return try {
            val identity = TenantAuthManager.currentAccountIdentity(test.appId, context)
            val (file, record) = ExamPaperPdfGenerator.generateA4PdfFile(
                context = context,
                test = test,
                documentType = selectedType,
                ownerUid = identity?.uid.orEmpty(),
                tenantId = identity?.firebaseAuthTenantId.orEmpty()
            )
            lastExportedFile = file
            onExportRecorded(record)
            file
        } catch (e: Exception) {
            Toast.makeText(context, "PDF export failed: ${e.message}", Toast.LENGTH_LONG).show()
            null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Exam Paper PDF Export Studio",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.5.sp,
                            color = StudioInk
                        )
                        Text(
                            text = "${test.title} • v${test.paperVersion} • A4 Vector PDF",
                            fontSize = 12.sp,
                            color = StudioMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close PDF Studio", tint = StudioMuted)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PdfDocumentType.values().forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.shortLabel, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioEmerald,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = previewText,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF1E293B)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val file = lastExportedFile ?: generateAndRecordPdf()
                            if (file != null) {
                                ExamPaperPdfGenerator.openPdfFile(context, file, "${test.title} - ${selectedType.displayName}")
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open PDF", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = {
                            val file = lastExportedFile ?: generateAndRecordPdf()
                            if (file != null) {
                                ExamPaperPdfGenerator.printPdfFile(context, file, "${test.title}_${selectedType.shortLabel}")
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Print A4", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            val file = generateAndRecordPdf()
                            if (file != null) {
                                Toast.makeText(context, "Generated A4 PDF: ${file.name}", Toast.LENGTH_SHORT).show()
                                ExamPaperPdfGenerator.sharePdfFile(context, file, "${test.title} - ${selectedType.displayName}")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.2f).height(48.dp).testTag("export_share_pdf_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export / Share", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
