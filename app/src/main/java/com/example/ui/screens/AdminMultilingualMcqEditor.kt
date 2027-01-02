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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnifiedExamConfig
import com.example.ui.components.InstantLanguageSwitcher
import com.example.ui.theme.applyLanguageTypography
import com.example.util.EducationalTranslationEngine
import com.example.util.MultilingualExamManager
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Compact Multilingual MCQ Management Panel inside Unified Translation Studio:
 * - Author & edit Unified Two-Language MCQ versions under shared question_id
 * - Real-time search, per-language verification badges & Hard Publish Gate
 * - Responsive mobile-first full-screen / tablet modal editor + live preview
 * - Multilingual JSON Import / Export
 */
@Composable
fun AdminMultilingualMcqPanel() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val exams by MultilingualExamManager.unifiedExams.collectAsState()
    var selectedExamId by remember { mutableStateOf(exams.firstOrNull()?.examId ?: "APPSC_GROUP_2") }
    val selectedExam = remember(exams, selectedExamId) {
        exams.firstOrNull { it.examId == selectedExamId } ?: exams.first()
    }

    var searchQuery by remember { mutableStateOf("") }
    var editingQuestion by remember { mutableStateOf<Question?>(null) }
    var showMcqDialog by remember { mutableStateOf(false) }
    var showJsonImportDialog by remember { mutableStateOf(false) }
    var examDropdownExpanded by remember { mutableStateOf(false) }

    val questionRevision = SampleData.activeQuestionSignature()
    val allQuestions = remember(questionRevision, SampleData.questionsState.size) {
        SampleData.questionsState.toList()
    }
    val examQuestions = remember(allQuestions, selectedExam) {
        val validIds = (listOf(selectedExam.examId) + selectedExam.legacyAppIds)
            .map { it.lowercase(Locale.ROOT) }
            .toSet()
        allQuestions.filter { q ->
            val appLower = q.appId.lowercase(Locale.ROOT)
            appLower in validIds ||
                MultilingualExamManager.resolveUnifiedExamIdForApp(q.appId)
                    .equals(selectedExam.examId, ignoreCase = true)
        }
    }

    val filteredQuestions = remember(examQuestions, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) examQuestions
        else examQuestions.filter { item ->
            item.id.lowercase(Locale.ROOT).contains(q) ||
                item.subjectId.lowercase(Locale.ROOT).contains(q) ||
                item.questionText.lowercase(Locale.ROOT).contains(q) ||
                item.languages.values.any { it.question.lowercase(Locale.ROOT).contains(q) }
        }
    }
    var currentPage by remember(selectedExamId, searchQuery) { mutableIntStateOf(0) }
    val pageSize = 25
    val totalPages = ((filteredQuestions.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, totalPages - 1)
    val pagedQuestions = remember(filteredQuestions, safePage) {
        filteredQuestions.drop(safePage * pageSize).take(pageSize)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Toolbar
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            onClick = { examDropdownExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${selectedExam.shortName} (${examQuestions.size} MCQs)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Exam", modifier = Modifier.size(18.dp))
                            }
                        }
                        DropdownMenu(
                            expanded = examDropdownExpanded,
                            onDismissRequest = { examDropdownExpanded = false }
                        ) {
                            exams.forEach { exam ->
                                DropdownMenuItem(
                                    text = { Text(exam.name, fontSize = 12.5.sp) },
                                    onClick = {
                                        selectedExamId = exam.examId
                                        examDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            editingQuestion = null
                            showMcqDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("admin_add_multilingual_mcq_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Add MCQ", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search MCQs...", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { showJsonImportDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("admin_import_multilingual_json_btn")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Import", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            val json = MultilingualExamManager.exportQuestionsToMultilingualJson(examQuestions)
                            clipboard.setText(AnnotatedString(json))
                            Toast.makeText(
                                context,
                                "Exported ${examQuestions.size} MCQs in Multilingual JSON format",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("admin_export_multilingual_json_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Export JSON", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            if (filteredQuestions.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (examQuestions.isEmpty()) {
                                "No MCQs linked to ${selectedExam.name} yet. Tap 'Add MCQ' or 'Import'."
                            } else {
                                "No questions match your search."
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(pagedQuestions, key = { it.id }) { question ->
                    val validation = remember(question, selectedExam, examQuestions) {
                        MultilingualExamManager.validateQuestion(question, selectedExam, examQuestions)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(
                            1.dp,
                            if (validation.isPublishable) Color(0xFFA7F3D0) else Color(0xFFFDE68A)
                        ),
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
                                    text = "${question.id} • Ans ${question.correctOption} • ${question.status.uppercase()}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF475569),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        editingQuestion = question
                                        showMcqDialog = true
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit MCQ", tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                                }
                            }

                            Text(
                                text = question.languages["en"]?.question?.ifBlank { question.questionText } ?: question.questionText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(validation.languageStatuses, key = { it.languageCode }) { st ->
                                    val (bg, fg) = when {
                                        st.isComplete && st.isVerified -> Color(0xFFDCFCE7) to Color(0xFF166534)
                                        st.isComplete && !st.isVerified -> Color(0xFFFEF3C7) to Color(0xFF92400E)
                                        else -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
                                    }
                                    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
                                        Text(
                                            text = st.badgeText,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = fg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (validation.duplicateOfQuestionId != null) {
                                    item {
                                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEE2E2)) {
                                            Text(
                                                text = "Duplicate of ${validation.duplicateOfQuestionId}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF991B1B),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (filteredQuestions.isNotEmpty()) {
            val startIdx = safePage * pageSize + 1
            val endIdx = minOf((safePage + 1) * pageSize, filteredQuestions.size)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { if (safePage > 0) currentPage = safePage - 1 },
                        enabled = safePage > 0
                    ) { Text("← Prev") }
                    Text(
                        text = "$startIdx–$endIdx of ${filteredQuestions.size} (Page ${safePage + 1}/$totalPages)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155)
                    )
                    TextButton(
                        onClick = { if (safePage < totalPages - 1) currentPage = safePage + 1 },
                        enabled = safePage < totalPages - 1
                    ) { Text("Next →") }
                }
            }
        }
    }

    if (showMcqDialog) {
        MultilingualMcqEditorDialog(
            exam = selectedExam,
            initialQuestion = editingQuestion,
            existingQuestions = examQuestions,
            onDismiss = { showMcqDialog = false },
            onSave = { savedQ ->
                SampleData.updateQuestion(savedQ)
                showMcqDialog = false
                Toast.makeText(
                    context,
                    "Saved & synced ${savedQ.id} (${savedQ.status.uppercase()})",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showJsonImportDialog) {
        MultilingualJsonImportDialog(
            exam = selectedExam,
            existingQuestions = examQuestions,
            onDismiss = { showJsonImportDialog = false },
            onImported = { questions ->
                questions.forEach { q -> SampleData.updateQuestion(q) }
                showJsonImportDialog = false
            }
        )
    }
}

@Composable
private fun MultilingualMcqEditorDialog(
    exam: UnifiedExamConfig,
    initialQuestion: Question?,
    existingQuestions: List<Question>,
    onDismiss: () -> Unit,
    onSave: (Question) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isAutoTranslating by remember { mutableStateOf(false) }
    val supportedLangs = remember(exam) {
        MultilingualExamManager.getReaderLanguagesForExam(exam.examId, respectStudentVisibility = false)
    }
    var activeEditLang by remember { mutableStateOf(supportedLangs.first().code) }
    var previewLang by remember { mutableStateOf(supportedLangs.first().code) }

    var questionId by remember {
        mutableStateOf(initialQuestion?.id ?: "${exam.examId}_${System.currentTimeMillis() % 100000}")
    }
    var subjectId by remember { mutableStateOf(initialQuestion?.subjectId ?: "GENERAL_KNOWLEDGE") }
    var topicId by remember { mutableStateOf(initialQuestion?.topicId ?: "GENERAL") }
    var difficulty by remember { mutableStateOf(initialQuestion?.difficulty ?: "MEDIUM") }
    var correctOption by remember { mutableStateOf(initialQuestion?.correctOption ?: "A") }
    var masterVerified by remember { mutableStateOf(initialQuestion?.isVerified ?: false) }

    val localizedDrafts = remember(initialQuestion, supportedLangs) {
        mutableStateMapOf<String, LocalizedQuestionContent>().apply {
            supportedLangs.forEach { l ->
                val existing = initialQuestion?.languages?.get(l.code)
                put(
                    l.code,
                    existing ?: if (l.code == "en" && initialQuestion != null) {
                        LocalizedQuestionContent(
                            question = initialQuestion.questionText,
                            options = initialQuestion.options,
                            explanation = initialQuestion.explanation.orEmpty(),
                            isVerified = initialQuestion.isVerified
                        )
                    } else {
                        LocalizedQuestionContent()
                    }
                )
            }
        }
    }

    val currentDraft = localizedDrafts[activeEditLang] ?: LocalizedQuestionContent()

    val candidateQuestion = remember(
        questionId, subjectId, topicId, difficulty, correctOption, masterVerified,
        localizedDrafts.toMap()
    ) {
        val enContent = localizedDrafts["en"] ?: localizedDrafts.values.firstOrNull() ?: LocalizedQuestionContent()
        (initialQuestion ?: Question(
            id = questionId.trim(),
            appId = exam.examId,
            subjectId = subjectId.trim(),
            unitId = topicId.trim(),
            topicId = topicId.trim(),
            questionText = enContent.question,
            options = enContent.options,
            correctOption = correctOption,
            explanation = enContent.explanation
        )).copy(
            id = questionId.trim(),
            appId = exam.examId,
            subjectId = subjectId.trim(),
            unitId = topicId.trim(),
            topicId = topicId.trim(),
            difficulty = difficulty,
            correctOption = correctOption,
            questionText = enContent.question,
            options = enContent.options,
            explanation = enContent.explanation,
            languages = localizedDrafts.toMap(),
            isVerified = masterVerified
        )
    }

    val validation = remember(candidateQuestion, exam, existingQuestions) {
        MultilingualExamManager.validateQuestion(candidateQuestion, exam, existingQuestions)
    }
    val previewResolved = remember(candidateQuestion, previewLang) {
        MultilingualExamManager.resolveLocalizedMcq(candidateQuestion, previewLang, bypassVisibilityCheck = true)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 680.dp
            Surface(
                shape = if (isWide) RoundedCornerShape(18.dp) else RoundedCornerShape(0.dp),
                color = Color.White,
                modifier = if (isWide) {
                    Modifier
                        .widthIn(max = 680.dp)
                        .heightIn(max = 780.dp)
                        .align(Alignment.Center)
                } else {
                    Modifier.fillMaxSize()
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Header
                    Surface(
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close")
                            }
                            Text(
                                text = if (initialQuestion == null) "New Multilingual MCQ" else "Edit ${initialQuestion.id}",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isWide) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = questionId,
                                    onValueChange = { if (initialQuestion == null) questionId = it },
                                    label = { Text("Question ID") },
                                    enabled = initialQuestion == null,
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = subjectId,
                                    onValueChange = { subjectId = it },
                                    label = { Text("Subject") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = topicId,
                                    onValueChange = { topicId = it },
                                    label = { Text("Topic") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = questionId,
                                onValueChange = { if (initialQuestion == null) questionId = it },
                                label = { Text("Question ID") },
                                enabled = initialQuestion == null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = subjectId,
                                    onValueChange = { subjectId = it },
                                    label = { Text("Subject") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = topicId,
                                    onValueChange = { topicId = it },
                                    label = { Text("Topic") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Correct:", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            listOf("A", "B", "C", "D").forEach { opt ->
                                FilterChip(
                                    selected = correctOption == opt,
                                    onClick = { correctOption = opt },
                                    label = { Text(opt, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Edit Version:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(1f)
                            )
                            InstantLanguageSwitcher(
                                supportedLanguages = supportedLangs,
                                selectedLanguageCode = activeEditLang,
                                compact = true,
                                onLanguageSelected = { activeEditLang = it }
                            )
                        }

                        val activeLangMeta = SupportedLanguageCatalog.findByCode(activeEditLang)
                        if (activeEditLang != "en") {
                            OutlinedButton(
                                onClick = {
                                    if (!isAutoTranslating) {
                                        val enSource = localizedDrafts["en"] ?: LocalizedQuestionContent()
                                        if (enSource.question.isBlank()) {
                                            Toast.makeText(context, "Enter English question first to auto-translate.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            isAutoTranslating = true
                                            coroutineScope.launch {
                                                val translated = EducationalTranslationEngine.generateAutoTranslationCheckedAsync(enSource, activeEditLang)
                                                localizedDrafts[activeEditLang] = translated
                                                isAutoTranslating = false
                                                val ok = translated.resolvedStatus() != TranslationWorkflowStatus.FAILED
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "Auto-translated into ${activeLangMeta.nativeLabel}!" else translated.resolvedErrorMessage.ifBlank { "Translation failed" },
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                },
                                enabled = !isAutoTranslating,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_mcq_editor_auto_translate_btn")
                            ) {
                                if (isAutoTranslating) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 16.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Auto-translating question"
                                    )
                                } else {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isAutoTranslating) {
                                        "Auto-Translating to ${activeLangMeta.englishName}..."
                                    } else {
                                        "Auto-Translate from English → ${activeLangMeta.nativeLabel}"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        CompositionLocalProvider(
                            LocalLayoutDirection provides LayoutDirection.Ltr
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = currentDraft.question,
                                    onValueChange = { text ->
                                        localizedDrafts[activeEditLang] = currentDraft.copy(question = text)
                                    },
                                    label = { Text("Question (${activeLangMeta.nativeLabel})") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = currentDraft.options["A"].orEmpty(),
                                        onValueChange = { text ->
                                            val updatedOpts = currentDraft.options.toMutableMap().apply { put("A", text) }
                                            localizedDrafts[activeEditLang] = currentDraft.copy(options = updatedOpts)
                                        },
                                        label = { Text("Option A") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = currentDraft.options["B"].orEmpty(),
                                        onValueChange = { text ->
                                            val updatedOpts = currentDraft.options.toMutableMap().apply { put("B", text) }
                                            localizedDrafts[activeEditLang] = currentDraft.copy(options = updatedOpts)
                                        },
                                        label = { Text("Option B") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = currentDraft.options["C"].orEmpty(),
                                        onValueChange = { text ->
                                            val updatedOpts = currentDraft.options.toMutableMap().apply { put("C", text) }
                                            localizedDrafts[activeEditLang] = currentDraft.copy(options = updatedOpts)
                                        },
                                        label = { Text("Option C") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = currentDraft.options["D"].orEmpty(),
                                        onValueChange = { text ->
                                            val updatedOpts = currentDraft.options.toMutableMap().apply { put("D", text) }
                                            localizedDrafts[activeEditLang] = currentDraft.copy(options = updatedOpts)
                                        },
                                        label = { Text("Option D") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                OutlinedTextField(
                                    value = currentDraft.explanation,
                                    onValueChange = { text ->
                                        localizedDrafts[activeEditLang] = currentDraft.copy(explanation = text)
                                    },
                                    label = { Text("Explanation (${activeLangMeta.nativeLabel})") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = currentDraft.isVerified,
                                onCheckedChange = { checked ->
                                    localizedDrafts[activeEditLang] = currentDraft.copy(isVerified = checked)
                                }
                            )
                            Text("${activeLangMeta.englishName} text verified by reviewer", fontSize = 11.5.sp)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = masterVerified,
                                onCheckedChange = { masterVerified = it }
                            )
                            Text("Master MCQ verified for publication", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }

                        // Validation Status Summary
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (validation.isPublishable) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
                            border = BorderStroke(
                                1.dp,
                                if (validation.isPublishable) Color(0xFFA7F3D0) else Color(0xFFFDE68A)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = validation.languageStatuses.joinToString("  •  ") { it.badgeText },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (validation.isPublishable) Color(0xFF065F46) else Color(0xFF92400E)
                                )
                                if (validation.issues.isNotEmpty()) {
                                    Text(
                                        text = validation.issues.joinToString("\n"),
                                        fontSize = 10.sp,
                                        color = Color(0xFF991B1B)
                                    )
                                }
                            }
                        }

                        // Live 2-Language Student Preview
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Student Preview", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                                    InstantLanguageSwitcher(
                                        supportedLanguages = supportedLangs,
                                        selectedLanguageCode = previewLang,
                                        compact = true,
                                        onLanguageSelected = { previewLang = it }
                                    )
                                }
                                CompositionLocalProvider(
                                    LocalLayoutDirection provides LayoutDirection.Ltr
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = previewResolved.questionText.ifBlank { "(Empty question)" },
                                            style = applyLanguageTypography(MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), previewLang),
                                            color = Color(0xFF0F172A)
                                        )
                                        listOf("A", "B", "C", "D").forEach { k ->
                                            Text(
                                                text = "$k) ${previewResolved.options[k].orEmpty().ifBlank { "—" }}",
                                                style = applyLanguageTypography(MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), previewLang, preferCompactUi = true),
                                                color = if (k == correctOption) Color(0xFF15803D) else Color(0xFF475569)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Sticky Footer
                    Surface(
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onSave(candidateQuestion.copy(status = "draft")) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save Draft", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    if (!validation.isPublishable) {
                                        Toast.makeText(
                                            context,
                                            "Publish blocked: complete and verify required languages first.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        onSave(candidateQuestion.copy(status = "published"))
                                    }
                                },
                                enabled = validation.isPublishable,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_publish_mcq_btn")
                            ) {
                                Text("Publish", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultilingualJsonImportDialog(
    exam: UnifiedExamConfig,
    existingQuestions: List<Question>,
    onDismiss: () -> Unit,
    onImported: (List<Question>) -> Unit
) {
    val context = LocalContext.current
    var rawJson by remember { mutableStateOf("") }
    var summaryText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Import Multilingual MCQ JSON", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste JSON matching shared question_id + languages map schema. Incomplete or unverified items are automatically held in Draft status.",
                    fontSize = 11.5.sp,
                    color = Color(0xFF475569)
                )
                OutlinedTextField(
                    value = rawJson,
                    onValueChange = { rawJson = it },
                    label = { Text("Multilingual JSON Array or Object") },
                    minLines = 6,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
                summaryText?.let {
                    Text(it, fontSize = 11.5.sp, color = Color(0xFF065F46), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = MultilingualExamManager.importQuestionsFromMultilingualJson(
                        jsonString = rawJson,
                        examConfig = exam,
                        existingQuestions = existingQuestions
                    )
                    if (result.parseErrors.isNotEmpty() && result.importedQuestions.isEmpty()) {
                        summaryText = result.parseErrors.joinToString("\n")
                    } else {
                        Toast.makeText(
                            context,
                            "Imported ${result.importedQuestions.size} MCQs (${result.blockedFromPublishCount} held as draft, ${result.duplicateQuestionIds.size} duplicates flagged)",
                            Toast.LENGTH_LONG
                        ).show()
                        onImported(result.importedQuestions)
                    }
                }
            ) { Text("Validate & Import") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
