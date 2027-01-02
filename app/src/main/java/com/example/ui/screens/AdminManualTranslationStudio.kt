package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.ui.theme.applyLanguageTypography
import com.example.util.ContentFileRegistryEngine
import com.example.util.EducationalTranslationEngine
import com.example.util.LanguagePolicyEngine
import com.example.util.MultilingualExamManager
import com.example.util.TenantAuthManager
import com.example.util.TranslationHierarchyInventoryEngine
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch
import java.util.Locale

private const val TRANSLATION_VERIFICATION_PAGE_SIZE = 25

data class EditableTranslationDraft(
    val question: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val explanation: String,
    val isVerified: Boolean,
    val status: TranslationWorkflowStatus,
    val rejectionReason: String
)

/**
 * Pure pagination helper used both by UI and Robolectric tests.
 */
object TranslationPaginationHelper {
    const val MAX_PAGE_SIZE = TRANSLATION_VERIFICATION_PAGE_SIZE

    fun totalPagesFor(totalCount: Int, pageSize: Int = MAX_PAGE_SIZE): Int {
        if (totalCount <= 0 || pageSize <= 0) return 1
        return ((totalCount + pageSize - 1) / pageSize).coerceAtLeast(1)
    }

    fun slicePage(
        items: List<Question>,
        page: Int,
        pageSize: Int = MAX_PAGE_SIZE
    ): List<Question> {
        if (items.isEmpty()) return emptyList()
        val safePage = page.coerceIn(1, totalPagesFor(items.size, pageSize))
        val start = (safePage - 1) * pageSize
        val end = (start + pageSize).coerceAtMost(items.size)
        return items.subList(start, end)
    }

    fun visiblePageNumbers(currentPage: Int, totalPages: Int): List<Int> {
        if (totalPages <= 7) return (1..totalPages).toList()
        val set = linkedSetOf(1, totalPages)
        for (p in (currentPage - 1)..(currentPage + 1)) {
            if (p in 1..totalPages) set.add(p)
        }
        return set.toList().sorted()
    }
}

/**
 * Unified, mobile-first & desktop-responsive Translation Studio (Unified Two-Language Policy):
 * - English + Official State Mother Tongue (or Hindi for Central Government exams)
 * - Paginated list displaying up to 25 MCQs per page with Next, Previous, and page numbers
 * - Preserves selected language, translation status, approval state, and unsaved draft edits across pages
 */
@Composable
fun AdminManualTranslationStudio(
    onOpenMcqManager: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val exams by MultilingualExamManager.unifiedExams.collectAsState()
    var selectedExamId by rememberSaveable {
        mutableStateOf(exams.firstOrNull()?.examId ?: "APPSC_GROUP_2")
    }
    val selectedExam = remember(exams, selectedExamId) {
        exams.firstOrNull { it.examId == selectedExamId } ?: exams.first()
    }

    val motherLangCode = remember(selectedExam) {
        LanguagePolicyEngine.resolveSecondaryLanguageCode(selectedExam.examId, exam = selectedExam)
    }
    val activeTargetLang = motherLangCode
    val targetLangInfo = remember(activeTargetLang) {
        SupportedLanguageCatalog.findByCode(activeTargetLang)
    }

    var filterStatus by rememberSaveable { mutableStateOf("ALL") } // "ALL", "PENDING", "VERIFIED", "REJECTED", "FAILED"
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var examDropdownExpanded by remember { mutableStateOf(false) }

    var currentPage by rememberSaveable(selectedExamId, activeTargetLang, filterStatus, searchQuery) {
        mutableIntStateOf(1)
    }
    var selectedQuestionId by rememberSaveable { mutableStateOf<String?>(null) }
    var openMobileEditor by remember { mutableStateOf(false) }

    var showBatchConfirmDialog by remember { mutableStateOf(false) }
    var isAutoTranslatingBatch by remember { mutableStateOf(false) }
    var batchProgressText by remember { mutableStateOf<String?>(null) }
    var translatingQuestionId by remember { mutableStateOf<String?>(null) }

    // Preserves unsaved edits across page navigation and screen size switches.
    val unsavedDrafts: SnapshotStateMap<String, EditableTranslationDraft> = remember(selectedExam.examId) {
        mutableStateMapOf()
    }

    var selectedSubjectId by rememberSaveable(selectedExamId) { mutableStateOf<String?>(null) }
    var selectedUnitId by rememberSaveable(selectedExamId) { mutableStateOf<String?>(null) }
    var selectedTopicId by rememberSaveable(selectedExamId) { mutableStateOf<String?>(null) }
    var selectedFileId by rememberSaveable(selectedExamId) { mutableStateOf<String?>(null) }
    var activeContentTab by rememberSaveable(selectedExamId) { mutableIntStateOf(0) } // 0=MCQs & Files, 1=URL Content
    var busyUrlId by remember { mutableStateOf<String?>(null) }

    val questionRevision = SampleData.activeQuestionSignature()
    val registryRev = ContentFileRegistryEngine.registryRevision.intValue
    val subjectsRev = SampleData.subjectUpdateRevision.intValue
    val allQuestions = remember(questionRevision, SampleData.questionsState.size, registryRev) {
        SampleData.questionsState.toList()
    }

    // Strict Subjects -> Units -> Topics active hierarchy (excludes deleted, tombstoned, duplicate, obsolete)
    val hierarchy = remember(
        selectedExam.examId,
        activeTargetLang,
        allQuestions,
        SampleData.subjectsState.size,
        subjectsRev,
        SampleData.webUrlContentsState.size,
        SampleData.pdfDocumentsState.size,
        registryRev
    ) {
        TranslationHierarchyInventoryEngine.buildHierarchyForExam(
            examIdOrAppId = selectedExam.examId,
            targetLangCode = activeTargetLang,
            subjectsSource = SampleData.subjectsState.toList(),
            questionsSource = allQuestions,
            urlsSource = SampleData.webUrlContentsState.toList(),
            pdfsSource = SampleData.pdfDocumentsState.toList(),
            context = context
        )
    }

    val examQuestions = remember(hierarchy, selectedSubjectId, selectedUnitId, selectedTopicId, selectedFileId) {
        val subjNode = hierarchy.subjects.firstOrNull { it.subject.id == selectedSubjectId }
        val unitNode = subjNode?.units?.firstOrNull { it.unit.id == selectedUnitId }
        val topicNode = unitNode?.topics?.firstOrNull { it.topic.id == selectedTopicId }
        val scoped = when {
            topicNode != null -> topicNode.activeQuestions
            unitNode != null -> unitNode.allActiveQuestions
            subjNode != null -> subjNode.allActiveQuestions
            else -> hierarchy.allActiveQuestions
        }
        if (selectedFileId.isNullOrBlank()) {
            scoped
        } else {
            scoped.filter { q ->
                val fileKey = q.importBatchId?.trim()?.takeIf { it.isNotBlank() }
                    ?: q.source?.trim()?.takeIf { it.isNotBlank() }
                    ?: "scope_${q.subjectId}_${q.unitId}_${q.topicId}"
                fileKey == selectedFileId
            }
        }
    }

    val scopedUrls = remember(hierarchy, selectedSubjectId, selectedUnitId, selectedTopicId, filterStatus, searchQuery, activeTargetLang) {
        val subjNode = hierarchy.subjects.firstOrNull { it.subject.id == selectedSubjectId }
        val unitNode = subjNode?.units?.firstOrNull { it.unit.id == selectedUnitId }
        val topicNode = unitNode?.topics?.firstOrNull { it.topic.id == selectedTopicId }
        val base = when {
            topicNode != null -> topicNode.activeUrls
            unitNode != null -> unitNode.allActiveUrls
            subjNode != null -> subjNode.allActiveUrls
            else -> hierarchy.allActiveUrls
        }
        val query = searchQuery.trim().lowercase(Locale.ROOT)
        base.filter { url ->
            val pending = TranslationHierarchyInventoryEngine.isUrlPendingForLanguage(url, activeTargetLang)
            val statusMatches = when (filterStatus) {
                "PENDING", "PENDING_TRANSLATION" -> pending
                "VERIFIED" -> !pending
                else -> true
            }
            val searchMatches = query.isBlank() ||
                url.title.lowercase(Locale.ROOT).contains(query) ||
                url.url.lowercase(Locale.ROOT).contains(query)
            statusMatches && searchMatches
        }
    }

    val summary = remember(examQuestions, activeTargetLang) {
        MultilingualExamManager.getTranslationVerificationSummary(
            examIdOrAppId = selectedExam.examId,
            questions = examQuestions,
            targetLangCode = activeTargetLang
        )
    }

    val filteredQuestions = remember(examQuestions, activeTargetLang, filterStatus, searchQuery) {
        examQuestions.filter { q ->
            val langContent = q.languages[activeTargetLang]
            val workflowStatus = langContent?.resolvedStatus() ?: TranslationWorkflowStatus.PENDING_TRANSLATION
            val statusMatches = when (filterStatus) {
                "PENDING_TRANSLATION" -> workflowStatus == TranslationWorkflowStatus.PENDING_TRANSLATION
                "PROCESSING" -> workflowStatus == TranslationWorkflowStatus.TRANSLATION_PROCESSING
                "COMPLETED" -> workflowStatus == TranslationWorkflowStatus.TRANSLATION_COMPLETED
                "PENDING" -> workflowStatus.isAwaitingReview
                "VERIFIED" -> workflowStatus == TranslationWorkflowStatus.APPROVED
                "REJECTED" -> workflowStatus == TranslationWorkflowStatus.REJECTED
                "FAILED" -> workflowStatus == TranslationWorkflowStatus.FAILED
                else -> true
            }
            val query = searchQuery.trim().lowercase(Locale.ROOT)
            val searchMatches = query.isBlank() ||
                q.id.lowercase(Locale.ROOT).contains(query) ||
                q.subjectId.lowercase(Locale.ROOT).contains(query) ||
                q.questionText.lowercase(Locale.ROOT).contains(query) ||
                (langContent?.question?.lowercase(Locale.ROOT)?.contains(query) == true)

            statusMatches && searchMatches
        }
    }

    val totalPages = remember(filteredQuestions.size) {
        TranslationPaginationHelper.totalPagesFor(filteredQuestions.size)
    }
    val safePage = currentPage.coerceIn(1, totalPages)
    LaunchedEffect(filteredQuestions.size, totalPages) {
        if (currentPage > totalPages) currentPage = totalPages
        if (currentPage < 1) currentPage = 1
    }

    val pagedQuestions = remember(filteredQuestions, safePage) {
        TranslationPaginationHelper.slicePage(filteredQuestions, safePage)
    }
    val pageStartIndex = (safePage - 1) * TRANSLATION_VERIFICATION_PAGE_SIZE

    val selectedGlobalIndex = remember(filteredQuestions, pagedQuestions, selectedQuestionId, pageStartIndex) {
        val idxInFiltered = filteredQuestions.indexOfFirst { it.id == selectedQuestionId }
        when {
            idxInFiltered >= 0 -> idxInFiltered
            pagedQuestions.isNotEmpty() -> pageStartIndex
            else -> -1
        }
    }
    val activeDesktopQuestion = filteredQuestions.getOrNull(selectedGlobalIndex)
    val mobileEditingQuestion = remember(allQuestions, selectedQuestionId, openMobileEditor) {
        if (!openMobileEditor) null
        else allQuestions.firstOrNull { it.id == selectedQuestionId }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(safePage) {
        listState.scrollToItem(0)
    }

    fun selectGlobalIndex(targetIdx: Int) {
        val q = filteredQuestions.getOrNull(targetIdx) ?: return
        selectedQuestionId = q.id
        val targetPage = (targetIdx / TRANSLATION_VERIFICATION_PAGE_SIZE) + 1
        if (targetPage != safePage) currentPage = targetPage
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSplitDesktop = maxWidth >= 720.dp
        val headerScrollState = rememberScrollState()
        var topControlsExpanded by rememberSaveable { mutableStateOf(true) }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Multilingual Studio • ${selectedExam.shortName}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF4338CA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (topControlsExpanded && headerScrollState.value > 0) {
                        TextButton(
                            onClick = { coroutineScope.launch { headerScrollState.animateScrollTo(0) } },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Top", fontSize = 11.sp, color = Color(0xFF5B21B6))
                        }
                    }
                    TextButton(
                        onClick = { topControlsExpanded = !topControlsExpanded },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = if (topControlsExpanded) "Hide Filters" else "Show Filters",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF5B21B6)
                        )
                    }
                }
            }

            if (topControlsExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (isSplitDesktop) 300.dp else 260.dp)
                        .verticalScroll(headerScrollState),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
            // COMPACT UNIFIED CONTROL BAR (Soft Pastel Lavender Surface)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF3EEFE),
                border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: Exam Picker Dropdown + Target Official Language Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                onClick = { examDropdownExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFAF7FF),
                                border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedExam.shortName,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF1E1B4B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "2-Lang Policy: English + ${targetLangInfo.englishName}",
                                            fontSize = 10.sp,
                                            color = Color(0xFF5B21B6),
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Select Exam",
                                        tint = Color(0xFF4338CA),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = examDropdownExpanded,
                                onDismissRequest = { examDropdownExpanded = false }
                            ) {
                                exams.forEach { exam ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${exam.name} (${exam.examId})",
                                                fontSize = 12.5.sp,
                                                fontWeight = if (exam.examId == selectedExam.examId) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            selectedExamId = exam.examId
                                            selectedQuestionId = null
                                            currentPage = 1
                                            examDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF2563EB),
                            modifier = Modifier.testTag("studio_target_lang_$activeTargetLang")
                        ) {
                            Text(
                                text = targetLangInfo.nativeLabel,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Row 2: Search + Quick Add MCQ
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                currentPage = 1
                            },
                            placeholder = { Text("Search ID, subject, text...", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            searchQuery = ""
                                            currentPage = 1
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(15.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            modifier = Modifier.weight(1f)
                        )

                        if (onOpenMcqManager != null) {
                            FilledTonalIconButton(
                                onClick = onOpenMcqManager,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Manage & Add MCQs", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Row 3: Combined Filter Count Pills + Batch Auto/Verify
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioStatusFilterChip(
                            label = "All ${summary.totalCount}",
                            selected = filterStatus == "ALL",
                            activeBg = Color(0xFF4338CA),
                            onClick = { filterStatus = "ALL"; currentPage = 1 }
                        )
                        StudioStatusFilterChip(
                            label = "Pending ${summary.pendingVerificationCount}",
                            selected = filterStatus == "PENDING",
                            activeBg = Color(0xFFB45309),
                            onClick = { filterStatus = "PENDING"; currentPage = 1 }
                        )
                        StudioStatusFilterChip(
                            label = "Need Auto ${summary.pendingTranslationCount}",
                            selected = filterStatus == "PENDING_TRANSLATION",
                            activeBg = Color(0xFF3730A3),
                            onClick = { filterStatus = "PENDING_TRANSLATION"; currentPage = 1 }
                        )
                        StudioStatusFilterChip(
                            label = "Approved ${summary.verifiedCount}",
                            selected = filterStatus == "VERIFIED",
                            activeBg = Color(0xFF059669),
                            onClick = { filterStatus = "VERIFIED"; currentPage = 1 }
                        )
                        StudioStatusFilterChip(
                            label = "Rejected ${summary.rejectedCount}",
                            selected = filterStatus == "REJECTED",
                            activeBg = Color(0xFFDC2626),
                            onClick = { filterStatus = "REJECTED"; currentPage = 1 }
                        )
                        StudioStatusFilterChip(
                            label = "Failed ${summary.failedCount}",
                            selected = filterStatus == "FAILED",
                            activeBg = Color(0xFF991B1B),
                            onClick = { filterStatus = "FAILED"; currentPage = 1 }
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        FilledTonalButton(
                            onClick = {
                                if (!isAutoTranslatingBatch && examQuestions.isNotEmpty()) {
                                    isAutoTranslatingBatch = true
                                    batchProgressText = "0/${examQuestions.size}"
                                    coroutineScope.launch {
                                        val translatedCount = MultilingualExamManager.autoTranslateMissingQuestionsForExam(
                                            examIdOrAppId = selectedExam.examId,
                                            questions = examQuestions,
                                            includeUntranslatedEnglish = true,
                                            targetLangCode = activeTargetLang,
                                            onProgress = { done, total ->
                                                batchProgressText = "$done/$total"
                                            }
                                        )
                                        isAutoTranslatingBatch = false
                                        batchProgressText = null
                                        Toast.makeText(
                                            context,
                                            if (translatedCount > 0) {
                                                "Auto-translated $translatedCount MCQs into ${targetLangInfo.nativeLabel}"
                                            } else {
                                                "No untranslated/failed MCQs updated — check Failed tab for diagnostics."
                                            },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = !isAutoTranslatingBatch && examQuestions.isNotEmpty(),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("admin_auto_translate_missing_btn")
                        ) {
                            if (isAutoTranslatingBatch) {
                                com.example.ui.components.PremiumRainbowLoader(
                                    size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                    customDiameter = 16.dp,
                                    showHaloBackdrop = false,
                                    contentDesc = "Auto-translating batch"
                                )
                            } else {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(13.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = batchProgressText ?: "Auto",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        if (pagedQuestions.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    val approvedPageCount = MultilingualExamManager.approveQuestionsPage(
                                        questionIds = pagedQuestions.map { it.id },
                                        languageCode = activeTargetLang
                                    )
                                    Toast.makeText(
                                        context,
                                        "Approved $approvedPageCount question(s) on Page $safePage (${targetLangInfo.nativeLabel})",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                enabled = !isAutoTranslatingBatch,
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("admin_approve_page_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Approve Page", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }

                        if (summary.pendingVerificationCount > 0 || summary.failedCount > 0 || summary.rejectedCount > 0) {
                            Button(
                                onClick = { showBatchConfirmDialog = true },
                                enabled = !isAutoTranslatingBatch,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("admin_batch_verify_translations_btn")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Verify All", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    // Slim progress indicator + Unsaved draft badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (summary.totalCount > 0) {
                            LinearProgressIndicator(
                                progress = { (summary.verifiedCount.toFloat() / summary.totalCount.toFloat()).coerceIn(0f, 1f) },
                                color = Color(0xFF059669),
                                trackColor = Color(0xFFD8D0FA),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                        if (unsavedDrafts.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFEF3C7),
                                border = BorderStroke(1.dp, Color(0xFFFDE68A))
                            ) {
                                Text(
                                    text = "${unsavedDrafts.size} unsaved edit(s)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // STRICT SUBJECTS -> UNITS -> TOPICS HIERARCHY (Uploaded Files & MCQs + URL-Linked Content)
            com.example.ui.components.TranslationHierarchyNavigator(
                hierarchy = hierarchy,
                selectedSubjectId = selectedSubjectId,
                selectedUnitId = selectedUnitId,
                selectedTopicId = selectedTopicId,
                selectedFileId = selectedFileId,
                activeContentTab = activeContentTab,
                onSelectScope = { subjId, unitId, topicId ->
                    selectedSubjectId = subjId
                    selectedUnitId = unitId
                    selectedTopicId = topicId
                    currentPage = 1
                },
                onSelectFileId = { fileId ->
                    selectedFileId = fileId
                    currentPage = 1
                },
                onChangeContentTab = { activeContentTab = it }
            )
                }
            }

            // MAIN WORKSPACE: Scoped URL-Linked Content OR 2-Pane/Single MCQ Verification Workspace
            if (activeContentTab == 1) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    com.example.ui.components.ScopedUrlTranslationListPane(
                        urls = scopedUrls,
                        targetLangCode = activeTargetLang,
                        targetLangLabel = targetLangInfo.nativeLabel,
                        busyUrlId = busyUrlId,
                        onTranslateUrl = { urlModel ->
                            if (busyUrlId == null) {
                                busyUrlId = urlModel.id
                                coroutineScope.launch {
                                    UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                                        context = context,
                                        urlModel = urlModel,
                                        targetLanguageCodes = listOf("en", activeTargetLang),
                                        isUniversalCa = false
                                    )
                                    busyUrlId = null
                                    Toast.makeText(
                                        context,
                                        "Prepared ${targetLangInfo.nativeLabel} translation for '${urlModel.title}'",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onApproveUrl = { urlModel ->
                            if (busyUrlId == null) {
                                busyUrlId = urlModel.id
                                coroutineScope.launch {
                                    val (_, validation) = UrlArticleContentEngine.verifyAndApproveWebUrlTranslation(
                                        context = context,
                                        urlModel = urlModel,
                                        languageCode = activeTargetLang,
                                        isUniversalCa = false
                                    )
                                    busyUrlId = null
                                    val toastMsg = if (validation.isValid) {
                                        "Approved URL translation (${targetLangInfo.nativeLabel})"
                                    } else {
                                        validation.errorMessage.ifBlank { "Please translate the URL content before approving." }
                                    }
                                    Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            } else if (isSplitDesktop) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Left Pane: Paginated Question List + Pagination Controls
                    Column(
                        modifier = Modifier.weight(0.43f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            TranslationQuestionListPane(
                                questions = pagedQuestions,
                                listState = listState,
                                activeTargetLang = activeTargetLang,
                                filterStatus = filterStatus,
                                targetLangName = targetLangInfo.englishName,
                                selectedQuestionId = activeDesktopQuestion?.id,
                                translatingQuestionId = translatingQuestionId,
                                unsavedDrafts = unsavedDrafts,
                                onSelectOrEdit = { q -> selectedQuestionId = q.id },
                                onAutoTranslate = { q ->
                                    if (translatingQuestionId == null) {
                                        translatingQuestionId = q.id
                                        coroutineScope.launch {
                                            val updated = MultilingualExamManager.autoTranslateQuestionAndSave(
                                                question = q,
                                                targetLangCode = activeTargetLang,
                                                markVerified = false
                                            )
                                            unsavedDrafts.remove("${q.id}_$activeTargetLang")
                                            translatingQuestionId = null
                                            val ok = !updated.languages[activeTargetLang]?.question.isNullOrBlank()
                                            Toast.makeText(
                                                context,
                                                if (ok) "Drafted ${targetLangInfo.nativeLabel} translation" else "Could not translate.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onToggleVerify = { q, verified ->
                                    val resultQ = MultilingualExamManager.verifyTranslationForQuestion(
                                        questionId = q.id,
                                        languageCode = activeTargetLang,
                                        verified = verified
                                    )
                                    val resultEntry = resultQ?.languages?.get(activeTargetLang)
                                    val msg = when {
                                        verified && resultEntry?.resolvedStatus() == TranslationWorkflowStatus.FAILED ->
                                            resultEntry.resolvedErrorMessage.ifBlank { "Validation failed for ${targetLangInfo.nativeLabel}" }
                                        verified -> "Approved ${q.id} (${targetLangInfo.nativeLabel})"
                                        else -> "Marked ${q.id} as pending"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            )
                        }

                        TranslationPaginationBar(
                            currentPage = safePage,
                            totalPages = totalPages,
                            totalFilteredCount = filteredQuestions.size,
                            pageStartIndex = pageStartIndex,
                            pageItemCount = pagedQuestions.size,
                            onPageSelected = { targetPage ->
                                currentPage = targetPage
                                TranslationPaginationHelper.slicePage(filteredQuestions, targetPage)
                                    .firstOrNull()?.let { selectedQuestionId = it.id }
                            }
                        )
                    }

                    // Right Pane: Inline Live Translation & Verification Editor
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFEAF7F1),
                        border = BorderStroke(1.dp, Color(0xFFB7E4CF)),
                        modifier = Modifier.weight(0.57f).fillMaxHeight()
                    ) {
                        if (activeDesktopQuestion != null) {
                            key(activeDesktopQuestion.id, activeTargetLang) {
                                UnifiedTranslationWorkspacePane(
                                    question = activeDesktopQuestion,
                                    motherLangCode = motherLangCode,
                                    initialEditLangCode = activeTargetLang,
                                    currentPosition = selectedGlobalIndex + 1,
                                    totalCount = filteredQuestions.size,
                                    hasPrev = selectedGlobalIndex > 0,
                                    hasNext = selectedGlobalIndex in 0 until filteredQuestions.lastIndex,
                                    unsavedDrafts = unsavedDrafts,
                                    onPrev = { selectGlobalIndex(selectedGlobalIndex - 1) },
                                    onNext = { selectGlobalIndex(selectedGlobalIndex + 1) },
                                    onClose = null,
                                    onReject = { langCode, reason ->
                                        unsavedDrafts.remove("${activeDesktopQuestion.id}_$langCode")
                                        MultilingualExamManager.rejectTranslationForQuestion(
                                            questionId = activeDesktopQuestion.id,
                                            languageCode = langCode,
                                            rejectionReason = reason
                                        )
                                        Toast.makeText(context, "Marked translation Rejected.", Toast.LENGTH_SHORT).show()
                                    },
                                    onSave = { langCode, updatedContent, markVerified, advanceNext ->
                                        unsavedDrafts.remove("${activeDesktopQuestion.id}_$langCode")
                                        val resQ = MultilingualExamManager.verifyTranslationForQuestion(
                                            questionId = activeDesktopQuestion.id,
                                            languageCode = langCode,
                                            verified = markVerified,
                                            updatedContent = updatedContent
                                        )
                                        val resEntry = resQ?.languages?.get(langCode)
                                        val approvedOk = !markVerified || resEntry?.resolvedStatus() == TranslationWorkflowStatus.APPROVED
                                        val langLabel = SupportedLanguageCatalog.findByCode(langCode).nativeLabel
                                        Toast.makeText(
                                            context,
                                            if (!approvedOk) resEntry?.resolvedErrorMessage.orEmpty().ifBlank { "Validation failed" }
                                            else if (markVerified) "$langLabel approved & live!"
                                            else "Saved $langLabel draft.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        if (advanceNext && approvedOk) {
                                            selectGlobalIndex(selectedGlobalIndex + 1)
                                        }
                                    }
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Select any question on the left to review, edit, and verify translations.",
                                    fontSize = 13.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
            } else {
                // MOBILE SINGLE-COLUMN PAGINATED LIST + STICKY PAGINATION BAR
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        TranslationQuestionListPane(
                            questions = pagedQuestions,
                            listState = listState,
                            activeTargetLang = activeTargetLang,
                            filterStatus = filterStatus,
                            targetLangName = targetLangInfo.englishName,
                            selectedQuestionId = selectedQuestionId,
                            translatingQuestionId = translatingQuestionId,
                            unsavedDrafts = unsavedDrafts,
                            onSelectOrEdit = { q ->
                                selectedQuestionId = q.id
                                openMobileEditor = true
                            },
                            onAutoTranslate = { q ->
                                if (translatingQuestionId == null) {
                                    translatingQuestionId = q.id
                                    coroutineScope.launch {
                                        val updated = MultilingualExamManager.autoTranslateQuestionAndSave(
                                            question = q,
                                            targetLangCode = activeTargetLang,
                                            markVerified = false
                                        )
                                        unsavedDrafts.remove("${q.id}_$activeTargetLang")
                                        translatingQuestionId = null
                                        val entry = updated.languages[activeTargetLang]
                                        val ok = entry != null && entry.resolvedStatus() != TranslationWorkflowStatus.FAILED
                                        Toast.makeText(
                                            context,
                                            if (ok) "Drafted ${targetLangInfo.nativeLabel} translation" else entry?.resolvedErrorMessage ?: "Could not translate.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onToggleVerify = { q, verified ->
                                val resultQ = MultilingualExamManager.verifyTranslationForQuestion(
                                    questionId = q.id,
                                    languageCode = activeTargetLang,
                                    verified = verified
                                )
                                val resultEntry = resultQ?.languages?.get(activeTargetLang)
                                val msg = when {
                                    verified && resultEntry?.resolvedStatus() == TranslationWorkflowStatus.FAILED ->
                                        resultEntry.resolvedErrorMessage.ifBlank { "Validation failed for ${targetLangInfo.nativeLabel}" }
                                    verified -> "${targetLangInfo.nativeLabel} approved & live!"
                                    else -> "Marked as pending"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        )
                    }

                    TranslationPaginationBar(
                        currentPage = safePage,
                        totalPages = totalPages,
                        totalFilteredCount = filteredQuestions.size,
                        pageStartIndex = pageStartIndex,
                        pageItemCount = pagedQuestions.size,
                        onPageSelected = { targetPage -> currentPage = targetPage }
                    )
                }
            }
        }
    }

    // Mobile Full-Screen Translation Workspace Dialog
    if (mobileEditingQuestion != null) {
        val currentIdx = remember(filteredQuestions, mobileEditingQuestion.id) {
            filteredQuestions.indexOfFirst { it.id == mobileEditingQuestion.id }
        }
        Dialog(
            onDismissRequest = { openMobileEditor = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFFEAF7F1)
            ) {
                key(mobileEditingQuestion.id, activeTargetLang) {
                    UnifiedTranslationWorkspacePane(
                        question = mobileEditingQuestion,
                        motherLangCode = motherLangCode,
                        initialEditLangCode = activeTargetLang,
                        currentPosition = if (currentIdx >= 0) currentIdx + 1 else 1,
                        totalCount = filteredQuestions.size.coerceAtLeast(1),
                        hasPrev = currentIdx > 0,
                        hasNext = currentIdx in 0 until filteredQuestions.lastIndex,
                        unsavedDrafts = unsavedDrafts,
                        onPrev = { selectGlobalIndex(currentIdx - 1) },
                        onNext = { selectGlobalIndex(currentIdx + 1) },
                        onClose = { openMobileEditor = false },
                        onReject = { langCode, reason ->
                            unsavedDrafts.remove("${mobileEditingQuestion.id}_$langCode")
                            MultilingualExamManager.rejectTranslationForQuestion(
                                questionId = mobileEditingQuestion.id,
                                languageCode = langCode,
                                rejectionReason = reason
                            )
                            Toast.makeText(context, "Marked translation Rejected.", Toast.LENGTH_SHORT).show()
                        },
                        onSave = { langCode, updatedContent, markVerified, advanceNext ->
                            unsavedDrafts.remove("${mobileEditingQuestion.id}_$langCode")
                            val resQ = MultilingualExamManager.verifyTranslationForQuestion(
                                questionId = mobileEditingQuestion.id,
                                languageCode = langCode,
                                verified = markVerified,
                                updatedContent = updatedContent
                            )
                            val resEntry = resQ?.languages?.get(langCode)
                            val approvedOk = !markVerified || resEntry?.resolvedStatus() == TranslationWorkflowStatus.APPROVED
                            val langLabel = SupportedLanguageCatalog.findByCode(langCode).nativeLabel
                            Toast.makeText(
                                context,
                                if (!approvedOk) resEntry?.resolvedErrorMessage.orEmpty().ifBlank { "Validation failed" }
                                else if (markVerified) "$langLabel approved & live!"
                                else "Saved $langLabel draft.",
                                Toast.LENGTH_SHORT
                            ).show()
                            if (advanceNext && approvedOk) {
                                val nextQ = filteredQuestions.getOrNull(currentIdx + 1)
                                if (nextQ != null) {
                                    selectGlobalIndex(currentIdx + 1)
                                } else {
                                    openMobileEditor = false
                                }
                            } else if (approvedOk) {
                                openMobileEditor = false
                            }
                        }
                    )
                }
            }
        }
    }

    // Batch Verify Confirmation Dialog
    if (showBatchConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBatchConfirmDialog = false },
            containerColor = Color(0xFFEAF7F1),
            title = {
                Text(
                    text = "Verify All ${targetLangInfo.nativeLabel} Translations?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Text(
                    text = "Marks all ${summary.pendingVerificationCount} pending ${targetLangInfo.englishName} translations with drafted text as Admin-verified and makes them live for students.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val verifiedCount = MultilingualExamManager.batchVerifyTranslations(
                            questionIds = filteredQuestions.map { it.id },
                            languageCode = activeTargetLang
                        )
                        Toast.makeText(
                            context,
                            "Verified $verifiedCount questions in ${targetLangInfo.nativeLabel}!",
                            Toast.LENGTH_LONG
                        ).show()
                        showBatchConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                ) {
                    Text("Verify All (${summary.pendingVerificationCount})")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showBatchConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TranslationPaginationBar(
    currentPage: Int,
    totalPages: Int,
    totalFilteredCount: Int,
    pageStartIndex: Int,
    pageItemCount: Int,
    onPageSelected: (Int) -> Unit
) {
    if (totalFilteredCount <= 0) return
    val visiblePages = remember(currentPage, totalPages) {
        TranslationPaginationHelper.visiblePageNumbers(currentPage, totalPages)
    }
    val startNum = pageStartIndex + 1
    val endNum = pageStartIndex + pageItemCount

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF3EEFE),
        border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("translation_pagination_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Showing $startNum–$endNum of $totalFilteredCount (Max 25/page)",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF312E81),
                    modifier = Modifier.testTag("translation_pagination_summary")
                )
                Text(
                    text = "Page $currentPage / $totalPages",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF5B21B6)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { if (currentPage > 1) onPageSelected(currentPage - 1) },
                    enabled = currentPage > 1,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("translation_page_prev_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page", modifier = Modifier.size(16.dp))
                    Text("Prev", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }

                visiblePages.forEachIndexed { idx, p ->
                    if (idx > 0 && p - visiblePages[idx - 1] > 1) {
                        Text("…", fontSize = 12.sp, color = Color(0xFF64748B), modifier = Modifier.padding(horizontal = 2.dp))
                    }
                    val isCurrent = p == currentPage
                    Surface(
                        onClick = { onPageSelected(p) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isCurrent) Color(0xFF5B21B6) else Color(0xFFFAF7FF),
                        border = BorderStroke(1.dp, if (isCurrent) Color(0xFF4C1D95) else Color(0xFFD8D0FA)),
                        modifier = Modifier
                            .sizeIn(minWidth = 34.dp, minHeight = 34.dp)
                            .testTag("translation_page_num_$p")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Text(
                                text = p.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrent) Color.White else Color(0xFF312E81),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { if (currentPage < totalPages) onPageSelected(currentPage + 1) },
                    enabled = currentPage < totalPages,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("translation_page_next_btn")
                ) {
                    Text("Next", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun StudioStatusFilterChip(
    label: String,
    selected: Boolean,
    activeBg: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) activeBg else Color(0xFFFAF7FF),
        border = BorderStroke(1.dp, if (selected) activeBg else Color(0xFFD8D0FA))
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else Color(0xFF312E81),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun TranslationQuestionListPane(
    questions: List<Question>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    activeTargetLang: String,
    filterStatus: String,
    targetLangName: String,
    selectedQuestionId: String?,
    translatingQuestionId: String?,
    unsavedDrafts: Map<String, EditableTranslationDraft>,
    onSelectOrEdit: (Question) -> Unit,
    onAutoTranslate: (Question) -> Unit,
    onToggleVerify: (Question, Boolean) -> Unit
) {
    val targetLangInfo = remember(activeTargetLang) { SupportedLanguageCatalog.findByCode(activeTargetLang) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("translation_question_list"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        if (questions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEAF7F1),
                    border = BorderStroke(1.dp, Color(0xFFB7E4CF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.CheckCircleOutline, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(30.dp))
                        Text(
                            text = if (filterStatus == "PENDING") {
                                "All $targetLangName translations are verified!"
                            } else {
                                "No questions match your search or filter."
                            },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1E293B)
                        )
                    }
                }
            }
        } else {
            items(questions, key = { it.id }) { question ->
                val targetContent = question.languages[activeTargetLang]
                val draftKey = "${question.id}_$activeTargetLang"
                val pendingDraft = unsavedDrafts[draftKey]
                val targetStatus = pendingDraft?.status ?: targetContent?.resolvedStatus() ?: TranslationWorkflowStatus.PENDING
                val isVerified = pendingDraft?.isVerified ?: (targetStatus == TranslationWorkflowStatus.APPROVED)
                val isSelected = selectedQuestionId == question.id
                val enReady = question.questionText.isNotBlank() || !question.languages["en"]?.question.isNullOrBlank()
                val displayTargetText = pendingDraft?.question?.ifBlank { null }
                    ?: targetContent?.question?.takeIf { it.isNotBlank() }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) Color(0xFFE0F2FE) else Color(0xFFF6FAFD),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = when {
                            isSelected -> Color(0xFF0284C7)
                            isVerified -> Color(0xFF86EFAC)
                            targetStatus == TranslationWorkflowStatus.FAILED || targetStatus == TranslationWorkflowStatus.REJECTED -> Color(0xFFFCA5A5)
                            else -> Color(0xFFFDE68A)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectOrEdit(question) }
                        .testTag("translation_item_${question.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Top metadata + 2-language status pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFE2E8F0)
                                ) {
                                    Text(
                                        text = question.id,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF334155),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (question.subjectId.isNotBlank()) {
                                    Text(
                                        text = question.subjectId,
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF475569),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (pendingDraft != null) {
                                    Surface(shape = RoundedCornerShape(5.dp), color = Color(0xFFFEF3C7)) {
                                        Text(
                                            text = "Edited",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF92400E),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                StudioLangMiniBadge(label = "EN", verified = enReady, hasDraft = enReady)
                                StudioLangMiniBadge(
                                    label = targetLangInfo.code.uppercase(Locale.ROOT),
                                    verified = isVerified,
                                    hasDraft = !displayTargetText.isNullOrBlank(),
                                    status = targetStatus
                                )
                            }
                        }

                        // English Primary Snippet
                        Text(
                            text = question.languages["en"]?.question?.ifBlank { question.questionText }
                                ?: question.questionText.ifBlank { "(No English text)" },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F172A),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 16.sp
                        )

                        // Active Target Translation Snippet
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFEDE9FE),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${targetLangInfo.nativeLabel}: ${displayTargetText ?: "No draft yet"}",
                                style = applyLanguageTypography(MaterialTheme.typography.bodySmall, activeTargetLang, preferCompactUi = true),
                                color = if (displayTargetText.isNullOrBlank()) Color(0xFF64748B) else Color(0xFF1E1B4B),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }

                        val issueMsg = targetContent?.resolvedErrorMessage?.ifBlank { targetContent.resolvedRejectionReason }.orEmpty()
                        if ((targetStatus == TranslationWorkflowStatus.FAILED || targetStatus == TranslationWorkflowStatus.REJECTED) && issueMsg.isNotBlank()) {
                            Text(
                                text = "${targetStatus.label}: $issueMsg",
                                fontSize = 10.5.sp,
                                color = Color(0xFFB91C1C),
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Compact Actions Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onSelectOrEdit(question) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("admin_review_translation_btn_${question.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            val isThisTranslating = translatingQuestionId == question.id
                            OutlinedButton(
                                onClick = { onAutoTranslate(question) },
                                enabled = translatingQuestionId == null,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("admin_auto_translate_single_btn_${question.id}")
                            ) {
                                if (isThisTranslating) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 16.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Auto-translating question"
                                    )
                                } else {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(13.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Auto", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            if (!isVerified) {
                                Button(
                                    onClick = { onToggleVerify(question, true) },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("admin_verify_single_btn_${question.id}")
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Verify", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                TextButton(
                                    onClick = { onToggleVerify(question, false) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Verified ✓", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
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
private fun StudioLangMiniBadge(
    label: String,
    verified: Boolean,
    hasDraft: Boolean,
    status: TranslationWorkflowStatus? = null
) {
    val (bg, fg) = when {
        status == TranslationWorkflowStatus.FAILED || status == TranslationWorkflowStatus.REJECTED ->
            Color(0xFFFEE2E2) to Color(0xFF991B1B)
        verified || status == TranslationWorkflowStatus.APPROVED -> Color(0xFFDCFCE7) to Color(0xFF166534)
        hasDraft -> Color(0xFFFEF3C7) to Color(0xFF92400E)
        else -> Color(0xFFE2E8F0) to Color(0xFF475569)
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = when {
                status == TranslationWorkflowStatus.FAILED -> "$label !"
                status == TranslationWorkflowStatus.REJECTED -> "$label ✕"
                verified -> "$label ✓"
                hasDraft -> "$label •"
                else -> label
            },
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

/**
 * Shared mobile & desktop workspace editor for the Unified Two-Language Policy (English + State/Hindi).
 */
@Composable
fun UnifiedTranslationWorkspacePane(
    question: Question,
    motherLangCode: String,
    initialEditLangCode: String,
    currentPosition: Int,
    totalCount: Int,
    hasPrev: Boolean,
    hasNext: Boolean,
    unsavedDrafts: SnapshotStateMap<String, EditableTranslationDraft>? = null,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: (() -> Unit)?,
    onReject: ((langCode: String, reason: String) -> Unit)? = null,
    onSave: (langCode: String, updatedContent: LocalizedQuestionContent, markVerified: Boolean, advanceNext: Boolean) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val editableLangCodes = remember(motherLangCode) {
        listOf("en", motherLangCode).filter { !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }.distinct()
    }
    var activeLangCode by remember(question.id, initialEditLangCode) {
        mutableStateOf(
            if (initialEditLangCode in editableLangCodes) initialEditLangCode else motherLangCode
        )
    }
    val activeLangInfo = remember(activeLangCode) { SupportedLanguageCatalog.findByCode(activeLangCode) }
    val draftKey = "${question.id}_$activeLangCode"

    val existingForLang = remember(question, activeLangCode) {
        question.languages[activeLangCode] ?: if (activeLangCode == "en") {
            LocalizedQuestionContent(
                question = question.questionText,
                options = question.options,
                explanation = question.explanation.orEmpty(),
                isVerified = true,
                translationStatus = TranslationWorkflowStatus.APPROVED.code
            )
        } else {
            LocalizedQuestionContent()
        }
    }

    val initialDraft = remember(draftKey, existingForLang) {
        unsavedDrafts?.get(draftKey) ?: EditableTranslationDraft(
            question = existingForLang.question,
            optionA = existingForLang.options["A"].orEmpty(),
            optionB = existingForLang.options["B"].orEmpty(),
            optionC = existingForLang.options["C"].orEmpty(),
            optionD = existingForLang.options["D"].orEmpty(),
            explanation = existingForLang.explanation,
            isVerified = existingForLang.isVerified,
            status = existingForLang.resolvedStatus(),
            rejectionReason = existingForLang.resolvedRejectionReason
        )
    }

    var draftQuestionText by remember(draftKey) { mutableStateOf(initialDraft.question) }
    var draftOptionA by remember(draftKey) { mutableStateOf(initialDraft.optionA) }
    var draftOptionB by remember(draftKey) { mutableStateOf(initialDraft.optionB) }
    var draftOptionC by remember(draftKey) { mutableStateOf(initialDraft.optionC) }
    var draftOptionD by remember(draftKey) { mutableStateOf(initialDraft.optionD) }
    var draftExplanation by remember(draftKey) { mutableStateOf(initialDraft.explanation) }
    var isVerifiedState by remember(draftKey) { mutableStateOf(initialDraft.isVerified) }
    var statusState by remember(draftKey) { mutableStateOf(initialDraft.status) }
    var errorBanner by remember(draftKey) {
        mutableStateOf(existingForLang.resolvedErrorMessage.ifBlank { existingForLang.resolvedRejectionReason }.takeIf { it.isNotBlank() })
    }
    var rejectionReasonInput by remember(draftKey) { mutableStateOf(initialDraft.rejectionReason) }
    var isAutoTranslating by remember(draftKey) { mutableStateOf(false) }
    var showEnglishRef by remember(question.id) { mutableStateOf(true) }
    var showHistoryDialog by remember(question.id) { mutableStateOf(false) }

    fun syncDraftBuffer() {
        unsavedDrafts?.set(
            draftKey,
            EditableTranslationDraft(
                question = draftQuestionText,
                optionA = draftOptionA,
                optionB = draftOptionB,
                optionC = draftOptionC,
                optionD = draftOptionD,
                explanation = draftExplanation,
                isVerified = isVerifiedState,
                status = statusState,
                rejectionReason = rejectionReasonInput
            )
        )
    }

    fun buildCurrentDraft(verifiedFlag: Boolean, statusOverride: TranslationWorkflowStatus? = null): LocalizedQuestionContent {
        val finalStatus = statusOverride ?: if (verifiedFlag) TranslationWorkflowStatus.APPROVED else statusState
        return LocalizedQuestionContent(
            question = draftQuestionText.trim(),
            options = mapOf(
                "A" to draftOptionA.trim(),
                "B" to draftOptionB.trim(),
                "C" to draftOptionC.trim(),
                "D" to draftOptionD.trim()
            ),
            explanation = draftExplanation.trim(),
            isVerified = verifiedFlag,
            translationStatus = finalStatus.code,
            errorMessage = if (finalStatus == TranslationWorkflowStatus.FAILED) errorBanner.orEmpty() else "",
            rejectionReason = if (finalStatus == TranslationWorkflowStatus.REJECTED) rejectionReasonInput.trim() else "",
            updatedAt = System.currentTimeMillis()
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Sticky Top Bar (Pastel Lavender Header)
        Surface(
            color = Color(0xFFEDE9FE),
            border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (onClose != null) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Q $currentPosition / $totalCount • ${question.id}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1E1B4B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Ans: Option ${question.correctOption} • ${statusState.label}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = translationStatusBadgeColors(statusState).second,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalIconButton(
                            onClick = { showHistoryDialog = true },
                            modifier = Modifier.size(48.dp).testTag("admin_question_history_btn")
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Version History", modifier = Modifier.size(18.dp))
                        }
                        FilledTonalIconButton(
                            onClick = onPrev,
                            enabled = hasPrev,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Question", modifier = Modifier.size(20.dp))
                        }
                        FilledTonalIconButton(
                            onClick = onNext,
                            enabled = hasNext,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Question", modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // 2-Language Switcher Bar (English | Official Secondary Language)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    editableLangCodes.forEach { code ->
                        val lang = SupportedLanguageCatalog.findByCode(code)
                        val selected = activeLangCode == code
                        val verified = if (code == "en") {
                            question.questionText.isNotBlank() || question.languages["en"]?.isVerified == true
                        } else {
                            question.languages[code]?.isVerified == true
                        }
                        Surface(
                            onClick = { activeLangCode = code },
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) Color(0xFF5B21B6) else Color(0xFFFAF7FF),
                            border = BorderStroke(1.dp, if (selected) Color(0xFF4C1D95) else Color(0xFFC4B5FD)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workspace_lang_tab_$code")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (verified) "${lang.nativeLabel} ✓" else lang.nativeLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else Color(0xFF312E81),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Scrollable Editor Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeLangCode != "en") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF6FAFD),
                    border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showEnglishRef = !showEnglishRef },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "English Reference (Ans: ${question.correctOption})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0369A1)
                            )
                            Text(
                                text = if (showEnglishRef) "Hide ▲" else "Show ▼",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB)
                            )
                        }
                        if (showEnglishRef) {
                            val enText = question.languages["en"]?.question?.ifBlank { question.questionText } ?: question.questionText
                            val enOpts = question.languages["en"]?.options?.takeIf { it.isNotEmpty() } ?: question.options
                            val enExp = question.languages["en"]?.explanation?.ifBlank { question.explanation.orEmpty() } ?: question.explanation.orEmpty()
                            Text(enText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                            listOf("A", "B", "C", "D").forEach { optKey ->
                                val t = enOpts[optKey].orEmpty()
                                if (t.isNotBlank()) {
                                    Text(
                                        text = "$optKey) $t",
                                        fontSize = 11.sp,
                                        color = if (optKey.equals(question.correctOption, true)) Color(0xFF15803D) else Color(0xFF334155),
                                        fontWeight = if (optKey.equals(question.correctOption, true)) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                            if (enExp.isNotBlank()) {
                                Text("Explanation: $enExp", fontSize = 10.5.sp, color = Color(0xFF475569))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activeLangInfo.englishName} (${activeLangInfo.nativeLabel}) Fields",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (!isAutoTranslating) {
                                isAutoTranslating = true
                                coroutineScope.launch {
                                    val enContent = question.languages["en"] ?: LocalizedQuestionContent(
                                        question = question.questionText,
                                        options = question.options,
                                        explanation = question.explanation.orEmpty()
                                    )
                                    val draft = EducationalTranslationEngine.generateAutoTranslationCheckedAsync(
                                        enContent = enContent,
                                        targetLanguageCode = activeLangCode,
                                        markVerified = false
                                    )
                                    if (draft.resolvedStatus() == TranslationWorkflowStatus.FAILED) {
                                        statusState = TranslationWorkflowStatus.FAILED
                                        errorBanner = draft.resolvedErrorMessage.ifBlank { "Translation failed." }
                                    } else {
                                        draftQuestionText = draft.question
                                        draftOptionA = draft.options["A"].orEmpty()
                                        draftOptionB = draft.options["B"].orEmpty()
                                        draftOptionC = draft.options["C"].orEmpty()
                                        draftOptionD = draft.options["D"].orEmpty()
                                        draftExplanation = draft.explanation
                                        statusState = TranslationWorkflowStatus.PENDING
                                        errorBanner = null
                                        syncDraftBuffer()
                                    }
                                    isAutoTranslating = false
                                }
                            }
                        },
                        enabled = !isAutoTranslating,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("admin_dialog_auto_translate_btn")
                    ) {
                        if (isAutoTranslating) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 16.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Translating question"
                            )
                        } else {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (isAutoTranslating) "Translating..." else "Translate / Retry",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            errorBanner?.let { errMsg ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_workspace_error_banner")
                ) {
                    Text(
                        text = errMsg,
                        fontSize = 11.5.sp,
                        color = Color(0xFF991B1B),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draftQuestionText,
                    onValueChange = {
                        draftQuestionText = it
                        if (statusState == TranslationWorkflowStatus.FAILED) statusState = TranslationWorkflowStatus.PENDING
                        errorBanner = null
                        syncDraftBuffer()
                    },
                    label = { Text("Question (${activeLangInfo.nativeLabel})") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_draft_question_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftOptionA,
                        onValueChange = { draftOptionA = it; syncDraftBuffer() },
                        label = { Text("Option A") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_draft_optA_input")
                    )
                    OutlinedTextField(
                        value = draftOptionB,
                        onValueChange = { draftOptionB = it; syncDraftBuffer() },
                        label = { Text("Option B") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_draft_optB_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftOptionC,
                        onValueChange = { draftOptionC = it; syncDraftBuffer() },
                        label = { Text("Option C") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_draft_optC_input")
                    )
                    OutlinedTextField(
                        value = draftOptionD,
                        onValueChange = { draftOptionD = it; syncDraftBuffer() },
                        label = { Text("Option D") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_draft_optD_input")
                    )
                }

                OutlinedTextField(
                    value = draftExplanation,
                    onValueChange = { draftExplanation = it; syncDraftBuffer() },
                    label = { Text("Explanation (${activeLangInfo.nativeLabel})") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_draft_explanation_input")
                )
            }

            if (activeLangCode != "en") {
                OutlinedTextField(
                    value = rejectionReasonInput,
                    onValueChange = { rejectionReasonInput = it; syncDraftBuffer() },
                    label = { Text("Rejection Note (if rejecting)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_workspace_reject_note_input")
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF3EEFE),
                border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Checkbox(
                        checked = isVerifiedState,
                        onCheckedChange = {
                            isVerifiedState = it
                            syncDraftBuffer()
                        },
                        modifier = Modifier.testTag("admin_verify_checkbox")
                    )
                    Column {
                        Text(
                            text = "Approve & Verify ${activeLangInfo.englishName}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Verified translations become immediately visible to students.",
                            fontSize = 10.5.sp,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        }

        // 3. Sticky Footer Actions
        Surface(
            color = Color(0xFFEDE9FE),
            border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { onSave(activeLangCode, buildCurrentDraft(false, TranslationWorkflowStatus.PENDING), false, false) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(0.30f)
                        .testTag("admin_save_draft_unverified_btn")
                ) {
                    Text("Draft", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                if (activeLangCode != "en" && onReject != null) {
                    OutlinedButton(
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                        onClick = {
                            val note = rejectionReasonInput.trim().ifBlank { "Needs translation correction" }
                            statusState = TranslationWorkflowStatus.REJECTED
                            isVerifiedState = false
                            onReject(activeLangCode, note)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(0.28f)
                            .testTag("admin_reject_translation_btn")
                    ) {
                        Text("Reject", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
                Button(
                    onClick = {
                        val candidate = buildCurrentDraft(true, TranslationWorkflowStatus.APPROVED)
                        if (activeLangCode != "en") {
                            val enSource = question.languages["en"] ?: LocalizedQuestionContent(
                                question = question.questionText,
                                options = question.options,
                                explanation = question.explanation.orEmpty()
                            )
                            val check = MultilingualExamManager.validateLocalizedQuestionEntry(activeLangCode, candidate, enSource)
                            if (!check.isValid) {
                                statusState = TranslationWorkflowStatus.FAILED
                                errorBanner = check.errorMessage
                                isVerifiedState = false
                                return@Button
                            }
                        }
                        errorBanner = null
                        statusState = TranslationWorkflowStatus.APPROVED
                        isVerifiedState = true
                        onSave(activeLangCode, candidate, true, hasNext)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(0.45f)
                        .testTag("admin_confirm_verify_and_publish_btn")
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (hasNext) "Verify & Next" else "Verify & Save",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (showHistoryDialog) {
            TranslationVersionHistoryDialog(
                contentType = com.example.model.TranslationContentType.MCQ,
                contentId = question.id,
                languageCode = activeLangCode,
                onDismiss = { showHistoryDialog = false },
                onRestored = {
                    unsavedDrafts?.remove(draftKey)
                }
            )
        }
    }
}

/**
 * Compatibility wrapper preserving AdminTranslationReviewDialog API in full-screen responsive layout.
 */
@Composable
fun AdminTranslationReviewDialog(
    question: Question,
    targetLangCode: String,
    onDismiss: () -> Unit,
    onSave: (LocalizedQuestionContent, Boolean) -> Unit
) {
    val motherLangCode = remember(question.appId) {
        LanguagePolicyEngine.resolveSecondaryLanguageCode(question.appId)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFEAF7F1)
        ) {
            UnifiedTranslationWorkspacePane(
                question = question,
                motherLangCode = motherLangCode,
                initialEditLangCode = targetLangCode,
                currentPosition = 1,
                totalCount = 1,
                hasPrev = false,
                hasNext = false,
                onPrev = {},
                onNext = {},
                onClose = onDismiss,
                onReject = { _, reason ->
                    onSave(
                        (question.languages[targetLangCode] ?: LocalizedQuestionContent()).copy(
                            isVerified = false,
                            translationStatus = TranslationWorkflowStatus.REJECTED.code,
                            rejectionReason = reason
                        ),
                        false
                    )
                },
                onSave = { _, updatedContent, markVerified, _ ->
                    onSave(updatedContent, markVerified)
                }
            )
        }
    }
}

