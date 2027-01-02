package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.example.data.SampleData
import com.example.model.*
import com.example.util.LanguagePolicyEngine
import com.example.util.MultilingualExamManager
import java.util.*

/**
 * Compact, mobile-first Unified Translation Studio shell (2-Language Policy):
 * 0 -> Translate & Verify (Paginated 25/page workspace for EN + State Mother Tongue / Central Hindi)
 * 1 -> Syllabus Nodes (Subject/Unit/Topic 2-language translation)
 * 2 -> URL Articles (2-language URL article fetch, preview, verify, approve & visibility controls)
 * 3 -> MCQs & JSON (Paginated 25/page question catalog creation, validation & JSON import/export)
 * 4 -> Unified Exams (Exam config, 2-language binding & visibility)
 * 5 -> Visibility (App-level language visibility controls for Individual, Selected, or All apps)
 * 6 -> Localized Alerts (EN + Official 2nd Language exam notifications)
 * 7 -> Additional Studio tools / history
 */
@Composable
fun AdminMultilingualStudioTab() {
    var subTab by remember { mutableIntStateOf(0) }
    val subTabs = listOf(
        "Translate & Verify",
        "Syllabus Nodes",
        "URL Articles",
        "Queue & TM",
        "MCQs & JSON",
        "Exams",
        "Visibility",
        "Alerts"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF3F6FB))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Slim unified header + scrollable tab pills (soft pastel lavender/sky tint)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFEDE9FE),
            border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF6D28D9).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = "Translation Studio",
                            tint = Color(0xFF5B21B6),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "Unified Translation Studio",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E1B4B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                    ) {
                        Text(
                            text = "EN • 2nd Lang",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0369A1),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(subTabs.indices.toList()) { idx ->
                        val selected = subTab == idx
                        Surface(
                            onClick = { subTab = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) Color(0xFF5B21B6) else Color(0xFFF5F3FF),
                            border = BorderStroke(1.dp, if (selected) Color(0xFF4C1D95) else Color(0xFFD8D0FA)),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("admin_multilingual_subtab_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = subTabs[idx],
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else Color(0xFF312E81),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (subTab) {
                0 -> AdminManualTranslationStudio(onOpenMcqManager = { subTab = 4 })
                1 -> AdminSyllabusNodeTranslationPanel()
                2 -> AdminUrlArticleTranslationSection()
                3 -> AdminTranslationQueueAndOpsPanel()
                4 -> AdminMultilingualMcqPanel()
                5 -> AdminUnifiedExamsPanel()
                6 -> AdminTranslationVisibilityPanel()
                else -> AdminLocalizedAlertsPanel()
            }
        }
    }
}

@Composable
private fun AdminTranslationVisibilityPanel() {
    val context = LocalContext.current
    val visibilityCfg by MultilingualExamManager.visibilityConfig.collectAsState()
    val apps = SampleData.appsListState
    var selectedScope by remember { mutableStateOf(TranslationVisibilityScope.INDIVIDUAL_APP) }
    var selectedIndividualAppId by remember(apps) {
        mutableStateOf(SampleData.currentActiveAppId.value.ifBlank { apps.firstOrNull()?.id.orEmpty() })
    }
    var selectedMultiAppIds by remember { mutableStateOf(setOf<String>()) }

    val activeTargetAppIds = remember(selectedScope, selectedIndividualAppId, selectedMultiAppIds) {
        when (selectedScope) {
            TranslationVisibilityScope.INDIVIDUAL_APP -> listOfNotNull(selectedIndividualAppId.takeIf { it.isNotBlank() })
            TranslationVisibilityScope.SELECTED_APPS -> selectedMultiAppIds.toList()
            TranslationVisibilityScope.ALL_APPS -> emptyList()
        }
    }

    val secondaryLangCodeForScope = remember(selectedScope, selectedIndividualAppId, selectedMultiAppIds) {
        val sampleAppId = if (selectedScope == TranslationVisibilityScope.SELECTED_APPS) {
            selectedMultiAppIds.firstOrNull().orEmpty().ifBlank { selectedIndividualAppId }
        } else {
            selectedIndividualAppId
        }
        LanguagePolicyEngine.resolveSecondaryLanguageCode(sampleAppId)
    }

    val secondaryVisibleForScope = remember(
        visibilityCfg,
        selectedScope,
        selectedIndividualAppId,
        selectedMultiAppIds,
        secondaryLangCodeForScope
    ) {
        when (selectedScope) {
            TranslationVisibilityScope.ALL_APPS ->
                !visibilityCfg.hideAllTranslationsGlobally && (secondaryLangCodeForScope !in visibilityCfg.globalHiddenLanguages)
            TranslationVisibilityScope.INDIVIDUAL_APP ->
                MultilingualExamManager.isLanguageVisibleForStudent(selectedIndividualAppId, secondaryLangCodeForScope)
            TranslationVisibilityScope.SELECTED_APPS -> {
                selectedMultiAppIds.firstOrNull()?.let {
                    MultilingualExamManager.isLanguageVisibleForStudent(it, secondaryLangCodeForScope)
                } ?: true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_translation_visibility_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFEAF7F1),
                border = BorderStroke(1.dp, Color(0xFFB7E4CF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Student Translation Visibility Controls",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF064E3B)
                    )
                    Text(
                        text = "Control whether the official regional language (or Hindi for Central exams) is visible to students per app, selected apps, or all apps. Admin review remains accessible.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF1F3B32),
                        lineHeight = 16.sp
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            TranslationVisibilityScope.INDIVIDUAL_APP to "Individual",
                            TranslationVisibilityScope.SELECTED_APPS to "Selected",
                            TranslationVisibilityScope.ALL_APPS to "All Apps"
                        ).forEach { (scopeType, label) ->
                            FilterChip(
                                selected = selectedScope == scopeType,
                                onClick = { selectedScope = scopeType },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("visibility_scope_${scopeType.name}")
                            )
                        }
                    }

                    if (selectedScope == TranslationVisibilityScope.INDIVIDUAL_APP) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(apps, key = { it.id }) { app ->
                                FilterChip(
                                    selected = selectedIndividualAppId == app.id,
                                    onClick = { selectedIndividualAppId = app.id },
                                    label = { Text(app.shortName.ifBlank { app.name }, fontSize = 11.sp) }
                                )
                            }
                        }
                    } else if (selectedScope == TranslationVisibilityScope.SELECTED_APPS) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Select target apps (${selectedMultiAppIds.size} selected):", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            apps.forEach { app ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedMultiAppIds = if (app.id in selectedMultiAppIds) {
                                                selectedMultiAppIds - app.id
                                            } else {
                                                selectedMultiAppIds + app.id
                                            }
                                        }
                                ) {
                                    Checkbox(
                                        checked = app.id in selectedMultiAppIds,
                                        onCheckedChange = { checked ->
                                            selectedMultiAppIds = if (checked) selectedMultiAppIds + app.id else selectedMultiAppIds - app.id
                                        }
                                    )
                                    Text("${app.name} (${app.id})", fontSize = 11.5.sp)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFFB7E4CF))

                    if (secondaryLangCodeForScope != "en") {
                        val targetMeta = SupportedLanguageCatalog.findByCode(secondaryLangCodeForScope)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show ${targetMeta.englishName} (${targetMeta.nativeLabel}) to Students",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (secondaryVisibleForScope) "Visible to students" else "Hidden for selected scope",
                                    fontSize = 11.sp,
                                    color = if (secondaryVisibleForScope) Color(0xFF059669) else Color(0xFFDC2626)
                                )
                            }
                            Switch(
                                checked = secondaryVisibleForScope,
                                onCheckedChange = { visible ->
                                    if (selectedScope == TranslationVisibilityScope.SELECTED_APPS && activeTargetAppIds.isEmpty()) {
                                        Toast.makeText(context, "Select at least one app first.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        MultilingualExamManager.setLanguageVisibility(
                                            context = context,
                                            scope = selectedScope,
                                            appIds = activeTargetAppIds,
                                            languageCode = secondaryLangCodeForScope,
                                            visible = visible
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("visibility_toggle_mother")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (selectedScope == TranslationVisibilityScope.SELECTED_APPS && activeTargetAppIds.isEmpty()) {
                                    Toast.makeText(context, "Select at least one app first.", Toast.LENGTH_SHORT).show()
                                } else {
                                    MultilingualExamManager.setAllTranslationsVisibility(
                                        context = context,
                                        scope = selectedScope,
                                        appIds = activeTargetAppIds,
                                        visible = false
                                    )
                                    Toast.makeText(context, "Non-English translations hidden for selected scope.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("visibility_hide_all_non_en")
                        ) {
                            Text(
                                "Hide Non-English",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                MultilingualExamManager.setAllTranslationsVisibility(
                                    context = context,
                                    scope = selectedScope,
                                    appIds = activeTargetAppIds,
                                    visible = true
                                )
                                Toast.makeText(context, "Translations enabled for selected scope.", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("visibility_show_all_btn")
                        ) {
                            Text(
                                "Show All Translations",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUnifiedExamsPanel() {
    val context = LocalContext.current
    val exams by MultilingualExamManager.unifiedExams.collectAsState()
    var filterType by remember { mutableStateOf<ExamType?>(null) }
    var editingExam by remember { mutableStateOf<UnifiedExamConfig?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }

    val filteredExams = remember(exams, filterType) {
        if (filterType == null) exams else exams.filter { it.examType == filterType }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = filterType == null,
                        onClick = { filterType = null },
                        label = { Text("All (${exams.size})", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = filterType == ExamType.CENTRAL,
                        onClick = { filterType = ExamType.CENTRAL },
                        label = { Text("Central", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = filterType == ExamType.STATE,
                        onClick = { filterType = ExamType.STATE },
                        label = { Text("State", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                    )
                }

                Button(
                    onClick = {
                        editingExam = null
                        showEditorDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("admin_add_unified_exam_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Exam", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }

        items(filteredExams, key = { it.examId }) { exam ->
            val accent = Color(exam.accentColorHex)
            val readerLangs = remember(exam.examId) {
                MultilingualExamManager.getReaderLanguagesForExam(exam.examId, respectStudentVisibility = false)
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF6F2FF),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = exam.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${exam.examType.displayName} • ${exam.category} • ${exam.examId}",
                                fontSize = 10.5.sp,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = {
                                    editingExam = exam
                                    showEditorDialog = true
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Exam", tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    val deleted = MultilingualExamManager.deleteUnifiedExam(context, exam.examId)
                                    Toast.makeText(
                                        context,
                                        if (deleted) "Deleted ${exam.name}" else "At least one exam must remain",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Exam", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            readerLangs.forEach { l ->
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = accent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = l.nativeLabel,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        FilterChip(
                            selected = exam.isPublished,
                            onClick = { MultilingualExamManager.toggleExamPublished(context, exam.examId) },
                            label = { Text(if (exam.isPublished) "Live" else "Draft", fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = exam.isVisible,
                            onClick = { MultilingualExamManager.toggleExamVisible(context, exam.examId) },
                            label = { Text(if (exam.isVisible) "Visible" else "Hidden", fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        UnifiedExamEditorDialog(
            initialExam = editingExam,
            onDismiss = { showEditorDialog = false },
            onSave = { updated ->
                MultilingualExamManager.upsertUnifiedExam(context, updated)
                showEditorDialog = false
                Toast.makeText(context, "Saved ${updated.name}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun UnifiedExamEditorDialog(
    initialExam: UnifiedExamConfig?,
    onDismiss: () -> Unit,
    onSave: (UnifiedExamConfig) -> Unit
) {
    var name by remember { mutableStateOf(initialExam?.name ?: "") }
    var examId by remember { mutableStateOf(initialExam?.examId ?: "") }
    var category by remember { mutableStateOf(initialExam?.category ?: "Andhra Pradesh") }
    var examType by remember { mutableStateOf(initialExam?.examType ?: ExamType.STATE) }
    var secondaryLangCode by remember {
        mutableStateOf(
            initialExam?.let { LanguagePolicyEngine.resolveSecondaryLanguageCode(it.examId, exam = it) }
                ?: "te"
        )
    }
    var selectedAccent by remember { mutableStateOf(initialExam?.accentColorHex ?: 0xFF2563EB) }
    val allowedSecondaryLangs = remember {
        SupportedLanguageCatalog.allLanguages.filter {
            it.code != "en" && !LanguagePolicyEngine.isRemovedLegacyLanguage(it.code)
        }
    }
    val palette = listOf(0xFF2563EB, 0xFF059669, 0xFF4F46E5, 0xFFD97706, 0xFFDC2626, 0xFF7C3AED, 0xFF0D9488)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF6F2FF),
        title = {
            Text(
                text = if (initialExam == null) "Create Unified Exam" else "Edit ${initialExam.name}",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (initialExam == null) {
                            examId = it.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]+"), "_")
                        }
                    },
                    label = { Text("Examination Name (e.g., AP DSC, SSC MTS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = examId,
                    onValueChange = { if (initialExam == null) examId = it.uppercase(Locale.ROOT) },
                    label = { Text("Canonical Exam ID") },
                    enabled = initialExam == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("State or Central Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExamType.values().forEach { type ->
                        FilterChip(
                            selected = examType == type,
                            onClick = {
                                examType = type
                                if (type == ExamType.CENTRAL) {
                                    secondaryLangCode = "hi"
                                }
                            },
                            label = { Text(type.displayName, fontSize = 11.sp) }
                        )
                    }
                }
                if (examType == ExamType.CENTRAL) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Central Government Policy: English + Hindi (हिंदी)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0369A1),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Official State Mother Language (2nd Language):",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(allowedSecondaryLangs, key = { "l2_${it.code}" }) { lang ->
                            FilterChip(
                                selected = secondaryLangCode == lang.code,
                                onClick = { secondaryLangCode = lang.code },
                                label = { Text("${lang.nativeLabel} (${lang.englishName})", fontSize = 11.sp) }
                            )
                        }
                    }
                }
                Text("Accent Color:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    palette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .clickable { selectedAccent = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selectedAccent == hex) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanId = examId.trim().ifBlank {
                        cleanName.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]+"), "_")
                    }
                    val target2nd = if (examType == ExamType.CENTRAL) "hi" else secondaryLangCode
                    val resolvedLangs = LanguagePolicyEngine.normalizeLanguageList(
                        appId = cleanId,
                        rawCodes = listOf("en", target2nd),
                        examType = examType,
                        stateName = if (examType == ExamType.STATE) category else "",
                        category = category
                    )
                    if (cleanName.isNotBlank() && cleanId.isNotBlank()) {
                        onSave(
                            (initialExam ?: UnifiedExamConfig(
                                examId = cleanId,
                                name = cleanName,
                                shortName = cleanName.take(14),
                                category = category.trim().ifBlank { examType.displayName },
                                examType = examType,
                                supportedLanguages = resolvedLangs,
                                defaultLanguage = "en"
                            )).copy(
                                name = cleanName,
                                shortName = cleanName.take(14),
                                category = category.trim().ifBlank { examType.displayName },
                                examType = examType,
                                stateName = if (examType == ExamType.STATE) category.trim() else "",
                                supportedLanguages = resolvedLangs,
                                defaultLanguage = "en",
                                accentColorHex = selectedAccent,
                                secondaryAccentHex = selectedAccent
                            )
                        )
                    }
                }
            ) { Text("Save Exam") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AdminLocalizedAlertsPanel() {
    val context = LocalContext.current
    val exams by MultilingualExamManager.unifiedExams.collectAsState()
    var selectedExamId by remember { mutableStateOf(exams.firstOrNull()?.examId ?: "APPSC_GROUP_2") }
    val selectedExam = remember(exams, selectedExamId) {
        exams.firstOrNull { it.examId == selectedExamId } ?: exams.first()
    }
    val secondaryCode = remember(selectedExam) {
        LanguagePolicyEngine.resolveSecondaryLanguageCode(selectedExam.examId, exam = selectedExam)
    }
    val secondaryLang = remember(secondaryCode) { SupportedLanguageCatalog.findByCode(secondaryCode) }

    var notifType by remember { mutableStateOf(ExamNotificationType.HALL_TICKET_RELEASED) }
    var enTitle by remember { mutableStateOf("") }
    var enBody by remember { mutableStateOf("") }
    var secondaryTitle by remember { mutableStateOf("") }
    var secondaryBody by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFFEFE2),
                border = BorderStroke(1.dp, Color(0xFFF3C69F)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Publish Localized Exam Notification",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF3E1F0D)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(exams, key = { it.examId }) { ex ->
                            FilterChip(
                                selected = ex.examId == selectedExamId,
                                onClick = { selectedExamId = ex.examId },
                                label = { Text(ex.shortName, fontSize = 11.sp) }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ExamNotificationType.values().toList()) { t ->
                            FilterChip(
                                selected = notifType == t,
                                onClick = { notifType = t },
                                label = { Text(t.displayName, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = enTitle,
                        onValueChange = { enTitle = it },
                        label = { Text("English Title *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = enBody,
                        onValueChange = { enBody = it },
                        label = { Text("English Message *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = secondaryTitle,
                        onValueChange = { secondaryTitle = it },
                        label = { Text("${secondaryLang.englishName} (${secondaryLang.nativeLabel}) Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = secondaryBody,
                        onValueChange = { secondaryBody = it },
                        label = { Text("${secondaryLang.englishName} (${secondaryLang.nativeLabel}) Message") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (enTitle.isBlank() || enBody.isBlank()) {
                                Toast.makeText(context, "English title and message are required.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val contentMap = mutableMapOf(
                                "en" to LocalizedNotificationContent(enTitle.trim(), enBody.trim())
                            )
                            if (secondaryTitle.isNotBlank() && secondaryBody.isNotBlank()) {
                                contentMap[secondaryCode] = LocalizedNotificationContent(
                                    secondaryTitle.trim(),
                                    secondaryBody.trim()
                                )
                            }
                            val created = MultilingualExamManager.createLocalizedNotification(
                                examId = selectedExam.examId,
                                notificationType = notifType,
                                localizedContent = contentMap
                            )
                            SampleData.adminNotificationsState.add(0, created)
                            enTitle = ""
                            enBody = ""
                            secondaryTitle = ""
                            secondaryBody = ""
                            Toast.makeText(context, "Published localized alert for ${selectedExam.name}", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_publish_localized_alert_btn")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Publish Notification", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

