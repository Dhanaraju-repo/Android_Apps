package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import com.example.util.CurrentAffairsTranslationManager
import com.example.util.TenantAuthManager
import kotlinx.coroutines.launch

private data class CaReviewQuestionRef(
    val setId: String,
    val setTitle: String,
    val indexInEdition: Int,
    val question: Question
)

/**
 * Per-Exam-App Admin Translation Review, Verification, Editing, Approval & Rejection Studio
 * for Monthly Current Affairs MCQs. Keeps every Exam App's approvals completely independent.
 */
@Composable
fun AdminCaTranslationReviewSection(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allApps = SampleData.appsListState
    val defaultAppId by SampleData.currentActiveAppId

    var selectedReviewAppId by remember(defaultAppId, allApps.size) {
        mutableStateOf(TenantAuthManager.normalizeInternalAppId(defaultAppId))
    }

    val appEditions = remember(
        selectedReviewAppId,
        SampleData.monthlyCurrentAffairsState.size,
        SampleData.monthlyCurrentAffairsState.sumOf { it.updatedAt }
    ) {
        CurrentAffairsTranslationManager.getEditionsForAdminApp(selectedReviewAppId)
    }

    var selectedEditionId by remember(selectedReviewAppId, appEditions.size) {
        mutableStateOf(appEditions.firstOrNull()?.id.orEmpty())
    }
    val activeEdition = appEditions.firstOrNull { it.id == selectedEditionId } ?: appEditions.firstOrNull()

    val targetLangCodes = remember(selectedReviewAppId) {
        CurrentAffairsTranslationManager.getTargetTranslationLanguagesForApp(selectedReviewAppId)
    }
    var selectedLangCode by remember(selectedReviewAppId, targetLangCodes) {
        mutableStateOf(targetLangCodes.firstOrNull() ?: "te")
    }
    if (selectedLangCode !in targetLangCodes && targetLangCodes.isNotEmpty()) {
        selectedLangCode = targetLangCodes.first()
    }

    var statusFilter by remember { mutableStateOf("ALL") } // ALL, PENDING, APPROVED, REJECTED, FAILED
    var currentPage by remember(selectedReviewAppId, selectedEditionId, selectedLangCode, statusFilter) { mutableIntStateOf(1) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val unsavedCaDrafts = remember(selectedReviewAppId, selectedEditionId, selectedLangCode) {
        mutableStateMapOf<String, EditableTranslationDraft>()
    }
    var editingTarget by remember { mutableStateOf<CaReviewQuestionRef?>(null) }
    var rejectingTarget by remember { mutableStateOf<CaReviewQuestionRef?>(null) }
    var rejectionReasonInput by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF7F2)),
        border = BorderStroke(1.dp, Color(0xFFD8B4FE)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_ca_translation_review_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF3E8FF)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = "CA Translation Review",
                            tint = Color(0xFF7C3AED),
                            modifier = Modifier.padding(8.dp).size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Current Affairs Translation Approval",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1E293B)
                        )
                        Text(
                            text = "Edit, verify, approve, or reject per Exam App. Only approved translations reach students.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
                if (isBusy) {
                    PremiumRainbowLoader(
                        size = RainbowLoaderSize.SMALL,
                        contentDesc = "Updating CA translations",
                        testTag = "ca_translation_busy_loader"
                    )
                }
            }

            // 1. Independent Exam App Switcher
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Select Exam App (Independent Approval)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF475569)
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allApps.forEach { app ->
                        val normApp = TenantAuthManager.normalizeInternalAppId(app.id)
                        val isSel = normApp == selectedReviewAppId || app.id == selectedReviewAppId
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                selectedReviewAppId = normApp
                                statusMessage = null
                            },
                            label = {
                                Text(
                                    text = app.shortName.ifBlank { app.name },
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFEDE9FE),
                                selectedLabelColor = Color(0xFF5B21B6)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ca_review_app_chip_${app.id}")
                        )
                    }
                }
            }

            if (activeEdition == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No Monthly Current Affairs MCQs uploaded for this Exam App yet. Upload an English Current Affairs JSON above to prepare translations.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                // 2. Edition Selector
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    appEditions.forEach { ed ->
                        val isSel = ed.id == activeEdition.id
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedEditionId = ed.id },
                            label = { Text("${ed.month} ${ed.year}", fontSize = 11.5.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                // 3. Two App-Supported Non-English Language Tabs + Status Summary
                val selectedCounts = remember(activeEdition, selectedLangCode) {
                    CurrentAffairsTranslationManager.summarizeEditionLanguageStatus(activeEdition, selectedLangCode)
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    targetLangCodes.forEach { code ->
                        val info = SupportedLanguageCatalog.findByCode(code)
                        val langCounts = CurrentAffairsTranslationManager.summarizeEditionLanguageStatus(activeEdition, code)
                        val isSel = selectedLangCode == code
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedLangCode = code },
                            label = {
                                Text(
                                    text = "${info.nativeLabel} (${langCounts.approved}/${langCounts.total} Approved)",
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFDCFCE7),
                                selectedLabelColor = Color(0xFF166534)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ca_review_lang_chip_$code")
                        )
                    }
                }

                // 4. Status Filter Chips + Batch Actions
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "All (${selectedCounts.total})",
                        "PENDING" to "Pending (${selectedCounts.pending})",
                        "APPROVED" to "Approved (${selectedCounts.approved})",
                        "REJECTED" to "Rejected (${selectedCounts.rejected})",
                        "FAILED" to "Failed (${selectedCounts.failed + selectedCounts.missing})"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                try {
                                    val res = CurrentAffairsTranslationManager.autoTranslateMissingForAppEdition(
                                        appId = selectedReviewAppId,
                                        editionId = activeEdition.id,
                                        languageCode = selectedLangCode
                                    )
                                    statusMessage = res.fold(
                                        onSuccess = { count -> "Prepared $count draft translation(s) for $selectedLangCode." },
                                        onFailure = { err -> "Auto-translate failed: ${err.message}" }
                                    )
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ca_auto_translate_missing_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Auto-Translate Missing", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                try {
                                    val res = CurrentAffairsTranslationManager.approveAllValidTranslationsForAppEdition(
                                        appId = selectedReviewAppId,
                                        editionId = activeEdition.id,
                                        languageCode = selectedLangCode
                                    )
                                    statusMessage = res.fold(
                                        onSuccess = { sum ->
                                            "Approved ${sum.approvedCount} question(s) for $selectedReviewAppId ($selectedLangCode)" +
                                                if (sum.skippedCount > 0) " • ${sum.skippedCount} skipped (review errors)" else ""
                                        },
                                        onFailure = { err -> "Batch approve failed: ${err.message}" }
                                    )
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ca_approve_all_valid_button")
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approve All Valid", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage!!,
                            fontSize = 12.sp,
                            color = Color(0xFF166534),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // 5. Question Translation Review Cards (Paginated Max 25 per Page)
                val flattenedQuestions = remember(activeEdition, selectedLangCode, statusFilter) {
                    var idxCounter = 0
                    activeEdition.sets.flatMap { set ->
                        set.questions.map { q ->
                            CaReviewQuestionRef(set.id, set.title, ++idxCounter, q)
                        }
                    }.filter { ref ->
                        val entry = ref.question.languages[selectedLangCode]
                        val ws = entry?.resolvedStatus() ?: TranslationWorkflowStatus.PENDING_TRANSLATION
                        val st = when {
                            entry == null -> "FAILED"
                            ws == TranslationWorkflowStatus.REJECTED -> "REJECTED"
                            ws == TranslationWorkflowStatus.FAILED -> "FAILED"
                            entry.isVerified || ws == TranslationWorkflowStatus.APPROVED -> "APPROVED"
                            else -> "PENDING"
                        }
                        statusFilter == "ALL" || statusFilter == st
                    }
                }
                val totalCaPages = TranslationPaginationHelper.totalPagesFor(flattenedQuestions.size)
                val safeCaPage = currentPage.coerceIn(1, totalCaPages)
                val pagedCaRefs = remember(flattenedQuestions, safeCaPage) {
                    val start = (safeCaPage - 1) * TranslationPaginationHelper.MAX_PAGE_SIZE
                    val end = (start + TranslationPaginationHelper.MAX_PAGE_SIZE).coerceAtMost(flattenedQuestions.size)
                    if (start >= flattenedQuestions.size) emptyList() else flattenedQuestions.subList(start, end)
                }

                if (pagedCaRefs.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Page $safeCaPage/$totalCaPages (${flattenedQuestions.size} total, max 25/page)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4338CA),
                            modifier = Modifier.testTag("ca_pagination_summary")
                        )
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    try {
                                        val res = CurrentAffairsTranslationManager.approveQuestionsPageForAppEdition(
                                            appId = selectedReviewAppId,
                                            editionId = activeEdition.id,
                                            languageCode = selectedLangCode,
                                            questionIds = pagedCaRefs.map { it.question.id }
                                        )
                                        statusMessage = res.fold(
                                            onSuccess = { sum -> "Approved ${sum.approvedCount} question(s) on Page $safeCaPage (${sum.skippedCount} skipped)." },
                                            onFailure = { err -> "Approve page failed: ${err.message}" }
                                        )
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            modifier = Modifier.heightIn(min = 40.dp).testTag("ca_approve_page_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Approve Page", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (flattenedQuestions.isEmpty()) {
                    Text(
                        text = "No questions match filter '$statusFilter' for $selectedLangCode.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    pagedCaRefs.forEach { ref ->
                        val q = ref.question
                        val entry = q.languages[selectedLangCode]
                        val draftEntry = unsavedCaDrafts["${q.id}_$selectedLangCode"]
                        val workflowStatus = when {
                            draftEntry != null -> draftEntry.status
                            entry == null -> TranslationWorkflowStatus.FAILED
                            else -> entry.resolvedStatus()
                        }
                        val (badgeBg, badgeInk, badgeLabel) = translationStatusBadgeColors(workflowStatus)

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF3EEFE),
                            border = BorderStroke(1.dp, Color(0xFFD8D0FA)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_translation_card_${q.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Q${ref.indexInEdition} • ${ref.setTitle}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF475569)
                                    )
                                    Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                                        Text(
                                            text = badgeLabel,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeInk,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // English reference
                                Text(
                                    text = "EN: ${q.languages["en"]?.question ?: q.questionText}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    fontWeight = FontWeight.Medium
                                )

                                HorizontalDivider(color = Color(0xFFE2E8F0))

                                // Translated content preview
                                if (entry != null && entry.question.isNotBlank()) {
                                    val langName = SupportedLanguageCatalog.findByCode(selectedLangCode).nativeLabel
                                    Text(
                                        text = "$langName: ${entry.question}",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0F172A)
                                    )
                                    if (entry.options.isNotEmpty()) {
                                        Text(
                                            text = entry.options.entries.joinToString("  •  ") { "${it.key}) ${it.value}" },
                                            fontSize = 11.sp,
                                            color = Color(0xFF475569),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (workflowStatus == TranslationWorkflowStatus.REJECTED && entry.resolvedRejectionReason.isNotBlank()) {
                                        Text(
                                            text = "Rejection reason: ${entry.resolvedRejectionReason}",
                                            fontSize = 11.sp,
                                            color = Color(0xFFDC2626)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = entry?.resolvedErrorMessage?.ifBlank { "No translation prepared yet." }
                                            ?: "No translation prepared yet.",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFFB45309)
                                    )
                                }

                                // Action Row (accessible >= 48dp touch height)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { editingTarget = ref },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ca_edit_translation_${q.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit", fontSize = 11.5.sp)
                                    }

                                    Button(
                                        enabled = !isBusy,
                                        onClick = {
                                            scope.launch {
                                                isBusy = true
                                                try {
                                                    val res = CurrentAffairsTranslationManager.approveQuestionTranslationForApp(
                                                        appId = selectedReviewAppId,
                                                        editionId = activeEdition.id,
                                                        setId = ref.setId,
                                                        questionId = q.id,
                                                        languageCode = selectedLangCode
                                                    )
                                                    val msg = res.fold(
                                                        onSuccess = { "Approved Q${ref.indexInEdition} ($selectedLangCode) for $selectedReviewAppId" },
                                                        onFailure = { err -> "Cannot approve: ${err.message}" }
                                                    )
                                                    statusMessage = msg
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                } finally {
                                                    isBusy = false
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ca_approve_translation_${q.id}")
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Verify & Approve", fontSize = 11.5.sp)
                                    }

                                    OutlinedButton(
                                        enabled = !isBusy,
                                        onClick = {
                                            rejectionReasonInput = entry?.resolvedRejectionReason.orEmpty()
                                            rejectingTarget = ref
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ca_reject_translation_${q.id}")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reject", fontSize = 11.5.sp)
                                    }

                                    TextButton(
                                        enabled = !isBusy,
                                        onClick = {
                                            scope.launch {
                                                isBusy = true
                                                try {
                                                    val res = CurrentAffairsTranslationManager.retranslateQuestionForApp(
                                                        appId = selectedReviewAppId,
                                                        editionId = activeEdition.id,
                                                        setId = ref.setId,
                                                        questionId = q.id,
                                                        languageCode = selectedLangCode
                                                    )
                                                    statusMessage = res.fold(
                                                        onSuccess = { "Re-translated Q${ref.indexInEdition} ($selectedLangCode) as PENDING review." },
                                                        onFailure = { err -> "Re-translate failed: ${err.message}" }
                                                    )
                                                } finally {
                                                    isBusy = false
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ca_retranslate_${q.id}")
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Re-Translate", fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (totalCaPages > 1) {
                        val visibleCaPages = TranslationPaginationHelper.visiblePageNumbers(safeCaPage, totalCaPages)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                enabled = safeCaPage > 1,
                                onClick = { currentPage = (safeCaPage - 1).coerceAtLeast(1) },
                                modifier = Modifier.heightIn(min = 40.dp).testTag("ca_page_prev_btn")
                            ) { Text("Prev", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            visibleCaPages.forEach { p ->
                                FilterChip(
                                    selected = p == safeCaPage,
                                    onClick = { currentPage = p },
                                    label = { Text("$p", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.testTag("ca_page_num_$p")
                                )
                            }
                            OutlinedButton(
                                enabled = safeCaPage < totalCaPages,
                                onClick = { currentPage = (safeCaPage + 1).coerceAtMost(totalCaPages) },
                                modifier = Modifier.heightIn(min = 40.dp).testTag("ca_page_next_btn")
                            ) { Text("Next", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
    }

    // Edit & Re-Verify Dialog
    val activeEd = activeEdition
    val editRef = editingTarget
    if (activeEd != null && editRef != null) {
        val currentEntry = editRef.question.languages[selectedLangCode] ?: LocalizedQuestionContent()
        val caDraftKey = "${editRef.question.id}_$selectedLangCode"
        val existingDraft = unsavedCaDrafts[caDraftKey]
        var qText by remember(caDraftKey) { mutableStateOf(existingDraft?.question ?: currentEntry.question) }
        var optA by remember(caDraftKey) { mutableStateOf(existingDraft?.optionA ?: currentEntry.options["A"].orEmpty()) }
        var optB by remember(caDraftKey) { mutableStateOf(existingDraft?.optionB ?: currentEntry.options["B"].orEmpty()) }
        var optC by remember(caDraftKey) { mutableStateOf(existingDraft?.optionC ?: currentEntry.options["C"].orEmpty()) }
        var optD by remember(caDraftKey) { mutableStateOf(existingDraft?.optionD ?: currentEntry.options["D"].orEmpty()) }
        var explanation by remember(caDraftKey) { mutableStateOf(existingDraft?.explanation ?: currentEntry.explanation) }
        fun bufferCaDraft() {
            unsavedCaDrafts[caDraftKey] = EditableTranslationDraft(
                question = qText,
                optionA = optA,
                optionB = optB,
                optionC = optC,
                optionD = optD,
                explanation = explanation,
                isVerified = false,
                status = TranslationWorkflowStatus.PENDING_VERIFICATION,
                rejectionReason = ""
            )
        }

        val langName = SupportedLanguageCatalog.findByCode(selectedLangCode).nativeLabel
        AlertDialog(
            onDismissRequest = {
                bufferCaDraft()
                editingTarget = null
            },
            containerColor = Color(0xFFFAF7F2),
            title = { Text("Edit $langName Translation (Q${editRef.indexInEdition})", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "English: ${editRef.question.languages["en"]?.question ?: editRef.question.questionText}",
                        fontSize = 11.5.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(value = qText, onValueChange = { qText = it; bufferCaDraft() }, label = { Text("Translated Question *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optA, onValueChange = { optA = it; bufferCaDraft() }, label = { Text("Option A *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optB, onValueChange = { optB = it; bufferCaDraft() }, label = { Text("Option B *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optC, onValueChange = { optC = it; bufferCaDraft() }, label = { Text("Option C *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optD, onValueChange = { optD = it; bufferCaDraft() }, label = { Text("Option D *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = explanation, onValueChange = { explanation = it; bufferCaDraft() }, label = { Text("Explanation") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        unsavedCaDrafts.remove(caDraftKey)
                        val draft = LocalizedQuestionContent(
                            question = qText.trim(),
                            options = linkedMapOf("A" to optA.trim(), "B" to optB.trim(), "C" to optC.trim(), "D" to optD.trim()),
                            explanation = explanation.trim()
                        )
                        editingTarget = null
                        scope.launch {
                            isBusy = true
                            try {
                                val res = CurrentAffairsTranslationManager.editQuestionTranslationForApp(
                                    appId = selectedReviewAppId,
                                    editionId = activeEd.id,
                                    setId = editRef.setId,
                                    questionId = editRef.question.id,
                                    languageCode = selectedLangCode,
                                    updatedContent = draft
                                )
                                statusMessage = res.fold(
                                    onSuccess = { "Saved $langName draft (Pending approval) for $selectedReviewAppId." },
                                    onFailure = { err -> "Save failed: ${err.message}" }
                                )
                            } finally {
                                isBusy = false
                            }
                        }
                    }) { Text("Save Draft") }

                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        onClick = {
                            unsavedCaDrafts.remove(caDraftKey)
                            val updated = LocalizedQuestionContent(
                                question = qText.trim(),
                                options = linkedMapOf("A" to optA.trim(), "B" to optB.trim(), "C" to optC.trim(), "D" to optD.trim()),
                                explanation = explanation.trim()
                            )
                            editingTarget = null
                            scope.launch {
                                isBusy = true
                                try {
                                    val res = CurrentAffairsTranslationManager.approveQuestionTranslationForApp(
                                        appId = selectedReviewAppId,
                                        editionId = activeEd.id,
                                        setId = editRef.setId,
                                        questionId = editRef.question.id,
                                        languageCode = selectedLangCode,
                                        editedContent = updated
                                    )
                                    val msg = res.fold(
                                        onSuccess = { "Verified & approved $langName translation for $selectedReviewAppId." },
                                        onFailure = { err -> "Approval blocked: ${err.message}" }
                                    )
                                    statusMessage = msg
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                } finally {
                                    isBusy = false
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save & Approve")
                    }
                }
            },
            dismissButton = { TextButton(onClick = { editingTarget = null }) { Text("Cancel") } }
        )
    }

    // Rejection Reason Dialog
    val rejectRef = rejectingTarget
    if (activeEd != null && rejectRef != null) {
        AlertDialog(
            onDismissRequest = { rejectingTarget = null },
            title = { Text("Reject Translation (Q${rejectRef.indexInEdition})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Rejected translations are hidden from students on $selectedReviewAppId and fall back to English.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = rejectionReasonInput,
                        onValueChange = { rejectionReasonInput = it },
                        label = { Text("Rejection Note") },
                        placeholder = { Text("e.g., Incorrect terminology / incomplete option") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        val reason = rejectionReasonInput
                        rejectingTarget = null
                        scope.launch {
                            isBusy = true
                            try {
                                val res = CurrentAffairsTranslationManager.rejectQuestionTranslationForApp(
                                    appId = selectedReviewAppId,
                                    editionId = activeEd.id,
                                    setId = rejectRef.setId,
                                    questionId = rejectRef.question.id,
                                    languageCode = selectedLangCode,
                                    reason = reason
                                )
                                statusMessage = res.fold(
                                    onSuccess = { "Rejected Q${rejectRef.indexInEdition} ($selectedLangCode) on $selectedReviewAppId." },
                                    onFailure = { err -> "Reject failed: ${err.message}" }
                                )
                            } finally {
                                isBusy = false
                            }
                        }
                    }
                ) { Text("Confirm Reject") }
            },
            dismissButton = { TextButton(onClick = { rejectingTarget = null }) { Text("Cancel") } }
        )
    }
}
