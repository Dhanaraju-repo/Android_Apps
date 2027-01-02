package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.model.CurrentAffair
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.SupportedLanguage
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.util.CurrentAffairsTranslationManager
import com.example.util.LanguagePolicyEngine
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch

/**
 * Medium-wise Translation, Manual Translation Editor, Complete Preview & Eligible-App Publishing Studio
 * for Monthly Current Affairs Practice MCQs.
 */
@Composable
fun CaMcqMediumTranslationStudioCard(
    edition: MonthlyCurrentAffairsModel,
    onEditionUpdated: (MonthlyCurrentAffairsModel) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val availableLanguages = remember { LanguagePolicyEngine.resolveAllAvailableTranslationOptionsAcrossApps() }
    var selectedLangCode by remember(availableLanguages) {
        mutableStateOf(availableLanguages.firstOrNull()?.code ?: "te")
    }
    val selectedLang = remember(selectedLangCode, availableLanguages) {
        availableLanguages.firstOrNull { it.code == selectedLangCode }
            ?: SupportedLanguageCatalog.findByCode(selectedLangCode)
    }

    val liveEdition = remember(edition.id, SampleData.monthlyCurrentAffairsState.size, edition.updatedAt) {
        SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == edition.id } ?: edition
    }
    val allQuestions = remember(liveEdition) { liveEdition.sets.flatMap { it.questions } }
    var activeQuestionIdx by remember(liveEdition.id, selectedLangCode) { mutableIntStateOf(0) }
    val safeIdx = activeQuestionIdx.coerceIn(0, (allQuestions.size - 1).coerceAtLeast(0))
    val activeQuestion = allQuestions.getOrNull(safeIdx)
    val activeSet = activeQuestion?.let { q ->
        liveEdition.sets.firstOrNull { s -> s.questions.any { it.id == q.id } }
    }

    val existingLocalized = activeQuestion?.languages?.get(selectedLangCode)
    var editQuestionText by remember(liveEdition.id, selectedLangCode, activeQuestion?.id, existingLocalized?.updatedAt) {
        mutableStateOf(existingLocalized?.question.orEmpty())
    }
    var editOptA by remember(liveEdition.id, selectedLangCode, activeQuestion?.id, existingLocalized?.updatedAt) {
        mutableStateOf(existingLocalized?.options?.get("A").orEmpty())
    }
    var editOptB by remember(liveEdition.id, selectedLangCode, activeQuestion?.id, existingLocalized?.updatedAt) {
        mutableStateOf(existingLocalized?.options?.get("B").orEmpty())
    }
    var editOptC by remember(liveEdition.id, selectedLangCode, activeQuestion?.id, existingLocalized?.updatedAt) {
        mutableStateOf(existingLocalized?.options?.get("C").orEmpty())
    }
    var editOptD by remember(liveEdition.id, selectedLangCode, activeQuestion?.id, existingLocalized?.updatedAt) {
        mutableStateOf(existingLocalized?.options?.get("D").orEmpty())
    }
    var editExplanation by remember(liveEdition.id, selectedLangCode, activeQuestion?.id, existingLocalized?.updatedAt) {
        mutableStateOf(existingLocalized?.explanation.orEmpty())
    }

    val eligibleApps = remember(selectedLangCode, SampleData.appsListState.size) {
        CurrentAffairsTranslationManager.resolveEligibleAppsForLanguage(selectedLangCode)
    }
    var selectedAppIds by remember(selectedLangCode, liveEdition.id) {
        val alreadyPublished = liveEdition.languageVersions[selectedLangCode]?.publishedAppIds.orEmpty()
        mutableStateOf(
            if (alreadyPublished.isNotEmpty()) alreadyPublished.toSet()
            else eligibleApps.filter { it.isActive }.map { it.id }.toSet()
        )
    }
    var appSearchQuery by remember(selectedLangCode) { mutableStateOf("") }
    var showPreview by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    val counts = remember(liveEdition, selectedLangCode) {
        CurrentAffairsTranslationManager.summarizeEditionLanguageStatus(liveEdition, selectedLangCode)
    }
    val versionState = liveEdition.languageVersions[selectedLangCode]

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, Color(0xFFC7D2FE)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ca_mcq_medium_translation_studio")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Medium-Wise Translation & Selective Publishing",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E1B4B)
                )
                Text(
                    text = "${liveEdition.title} (${liveEdition.month} ${liveEdition.year}) • ${allQuestions.size} MCQs • English master preserved",
                    fontSize = 11.5.sp,
                    color = Color(0xFF4338CA)
                )
            }

            // 1. Available Translation Directions from 264 Apps
            Text(
                text = "1. Select Translation Direction (264-App Mediums)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF334155)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableLanguages.forEach { lang ->
                    val ver = liveEdition.languageVersions[lang.code]
                    val badge = when {
                        ver?.isPublished == true -> " • Live (${ver.publishedAppIds.size})"
                        ver?.isManuallyEdited == true -> " • Edited"
                        ver?.isReady == true -> " • Ready"
                        else -> ""
                    }
                    FilterChip(
                        selected = selectedLangCode == lang.code,
                        onClick = {
                            selectedLangCode = lang.code
                            statusBanner = null
                            errorBanner = null
                        },
                        label = {
                            Text(
                                text = "EN → ${lang.englishName}$badge",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedLangCode == lang.code) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("ca_mcq_dir_chip_${lang.code}")
                    )
                }
            }

            // Translate / Regenerate preserving manual edits
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isBusy && allQuestions.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            isBusy = true
                            errorBanner = null
                            val res = CurrentAffairsTranslationManager.translateCaCompilationIntoMedium(
                                editionId = liveEdition.id,
                                targetLanguageCode = selectedLangCode,
                                preserveManualEdits = true
                            )
                            isBusy = false
                            res.onSuccess { out ->
                                onEditionUpdated(out.edition)
                                statusBanner = "Translated ${out.translatedCount} MCQ(s) into ${selectedLang.englishName}" +
                                    (if (out.preservedManualCount > 0) " • Preserved ${out.preservedManualCount} manual edit(s)" else "") +
                                    (if (out.failedCount > 0) " • ${out.failedCount} failed" else "")
                            }.onFailure { err ->
                                errorBanner = err.message ?: "Translation failed."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ca_mcq_translate_medium_btn")
                ) {
                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isBusy) "Translating..." else "Translate EN → ${selectedLang.englishName}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    enabled = !isBusy && allQuestions.isNotEmpty(),
                    onClick = { showPreview = !showPreview },
                    modifier = Modifier.testTag("ca_mcq_toggle_preview_btn")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showPreview) "Hide Preview" else "Preview", fontSize = 12.sp)
                }
            }

            if (statusBanner != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusBanner!!,
                        fontSize = 11.5.sp,
                        color = Color(0xFF166534),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            if (errorBanner != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorBanner!!,
                        fontSize = 11.5.sp,
                        color = Color(0xFFDC2626),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // 2. Manual Translation Editor
            if (activeQuestion != null && activeSet != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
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
                            Text(
                                text = "2. Manual Translation Editor (${selectedLang.englishName})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { if (safeIdx > 0) activeQuestionIdx = safeIdx - 1 },
                                    enabled = safeIdx > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous")
                                }
                                Text(
                                    text = "Q${safeIdx + 1}/${allQuestions.size}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                IconButton(
                                    onClick = { if (safeIdx < allQuestions.lastIndex) activeQuestionIdx = safeIdx + 1 },
                                    enabled = safeIdx < allQuestions.lastIndex,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.ChevronRight, contentDescription = "Next")
                                }
                            }
                        }

                        // English Master Reference
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFEEF2FF),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("ENGLISH MASTER (PRESERVED)", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF3730A3))
                                Text(activeQuestion.questionText, fontSize = 11.5.sp, color = Color(0xFF1E293B))
                                Text("Answer: ${activeQuestion.correctOption}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                            }
                        }

                        OutlinedTextField(
                            value = editQuestionText,
                            onValueChange = { editQuestionText = it },
                            label = { Text("${selectedLang.englishName} Question") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_mcq_manual_edit_question")
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editOptA,
                                onValueChange = { editOptA = it },
                                label = { Text("Option A") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = editOptB,
                                onValueChange = { editOptB = it },
                                label = { Text("Option B") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editOptC,
                                onValueChange = { editOptC = it },
                                label = { Text("Option C") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = editOptD,
                                onValueChange = { editOptD = it },
                                label = { Text("Option D") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = editExplanation,
                            onValueChange = { editExplanation = it },
                            label = { Text("${selectedLang.englishName} Explanation") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    errorBanner = null
                                    val res = CurrentAffairsTranslationManager.updateManualCaTranslation(
                                        editionId = liveEdition.id,
                                        setId = activeSet.id,
                                        questionId = activeQuestion.id,
                                        languageCode = selectedLangCode,
                                        editedQuestion = editQuestionText,
                                        editedOptions = mapOf(
                                            "A" to editOptA,
                                            "B" to editOptB,
                                            "C" to editOptC,
                                            "D" to editOptD
                                        ),
                                        editedExplanation = editExplanation
                                    )
                                    isBusy = false
                                    res.onSuccess { updated ->
                                        onEditionUpdated(updated)
                                        statusBanner = "Saved manual ${selectedLang.englishName} edit for Q${safeIdx + 1} (protected from overwrite)."
                                    }.onFailure { err ->
                                        errorBanner = err.message ?: "Failed to save manual edit."
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_mcq_save_manual_edit_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save ${selectedLang.englishName} Manual Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Complete Translation Preview
            if (showPreview) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEFCE8),
                    border = BorderStroke(1.dp, Color(0xFFFDE047)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ca_mcq_translation_preview_box")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Preview • ${selectedLang.englishName} (${allQuestions.size} MCQs)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF854D0E)
                        )
                        allQuestions.take(5).forEachIndexed { idx, q ->
                            val tr = q.languages[selectedLangCode]
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Q${idx + 1}. ${tr?.question?.ifBlank { "[Not translated]" } ?: "[Not translated]"}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                tr?.options?.forEach { (k, v) ->
                                    Text("  $k) $v", fontSize = 11.sp, color = Color(0xFF334155))
                                }
                                if (!tr?.explanation.isNullOrBlank()) {
                                    Text("  Exp: ${tr?.explanation}", fontSize = 10.5.sp, color = Color(0xFF475569))
                                }
                            }
                            HorizontalDivider(color = Color(0xFFFEF08A))
                        }
                        if (allQuestions.size > 5) {
                            Text("+ ${allQuestions.size - 5} more translated MCQs", fontSize = 11.sp, color = Color(0xFF854D0E))
                        }
                    }
                }
            }

            // 4. Eligible Apps Selector & Explicit Publish
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF0FDF4),
                border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "3. Select Eligible ${selectedLang.englishName} Apps (${eligibleApps.size})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF166534)
                            )
                            Text(
                                text = "Only English + ${selectedLang.englishName} configured apps are shown. Incompatible apps are blocked.",
                                fontSize = 10.5.sp,
                                color = Color(0xFF15803D)
                            )
                        }
                        TextButton(
                            onClick = {
                                selectedAppIds = if (selectedAppIds.size == eligibleApps.size) emptySet()
                                else eligibleApps.map { it.id }.toSet()
                            }
                        ) {
                            Text(
                                if (selectedAppIds.size == eligibleApps.size) "Clear" else "Select All",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text("Filter eligible ${selectedLang.englishName} apps...", fontSize = 11.5.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val filteredEligible = remember(eligibleApps, appSearchQuery) {
                        val q = appSearchQuery.trim().lowercase()
                        if (q.isBlank()) eligibleApps.take(12)
                        else eligibleApps.filter {
                            it.name.lowercase().contains(q) || it.id.lowercase().contains(q)
                        }.take(12)
                    }

                    filteredEligible.forEach { app ->
                        val isSel = selectedAppIds.contains(app.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAppIds = if (isSel) selectedAppIds - app.id else selectedAppIds + app.id
                                }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSel,
                                onCheckedChange = { checked ->
                                    selectedAppIds = if (checked) selectedAppIds + app.id else selectedAppIds - app.id
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${app.name} (${app.code.ifBlank { app.id }})",
                                fontSize = 11.5.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val canPublish = !isBusy &&
                        selectedAppIds.isNotEmpty() &&
                        counts.total > 0 &&
                        counts.failed == 0 &&
                        counts.missing == 0

                    Button(
                        enabled = canPublish,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                errorBanner = null
                                val res = CurrentAffairsTranslationManager.publishCaMediumToSelectedApps(
                                    editionId = liveEdition.id,
                                    languageCode = selectedLangCode,
                                    selectedAppIds = selectedAppIds
                                )
                                isBusy = false
                                res.onSuccess { out ->
                                    onEditionUpdated(out.masterEdition)
                                    val msg = "Published English + ${selectedLang.englishName} to ${out.publishedAppIds.size} compatible app(s)."
                                    statusBanner = msg
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    errorBanner = err.message ?: "Publishing failed."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_mcq_confirm_publish_btn")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (versionState?.isPublished == true) {
                                "Republish ${selectedLang.englishName} to ${selectedAppIds.size} Selected App(s)"
                            } else {
                                "Confirm & Publish ${selectedLang.englishName} to ${selectedAppIds.size} App(s)"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Medium-wise Translation, Manual Translation Editor, Complete Preview & Eligible-App Publishing Studio
 * for External URL Current Affairs Articles.
 */
@Composable
fun CaExternalArticleMediumTranslationStudioCard(
    article: CurrentAffair,
    onArticleUpdated: (CurrentAffair) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val availableLanguages = remember { LanguagePolicyEngine.resolveAllAvailableTranslationOptionsAcrossApps() }
    var selectedLangCode by remember(availableLanguages) {
        mutableStateOf(availableLanguages.firstOrNull()?.code ?: "te")
    }
    val selectedLang = remember(selectedLangCode, availableLanguages) {
        availableLanguages.firstOrNull { it.code == selectedLangCode }
            ?: SupportedLanguageCatalog.findByCode(selectedLangCode)
    }

    val liveArticle = remember(article.id, SampleData.currentAffairsState.size, article.updatedAt) {
        SampleData.currentAffairsState.firstOrNull { it.id == article.id } ?: article
    }

    var editTitle by remember(liveArticle.id, selectedLangCode, liveArticle.updatedAt) {
        mutableStateOf((liveArticle.localizedTitles as Map<String, String>?)?.get(selectedLangCode).orEmpty())
    }
    var editSummary by remember(liveArticle.id, selectedLangCode, liveArticle.updatedAt) {
        mutableStateOf((liveArticle.localizedSummaries as Map<String, String>?)?.get(selectedLangCode).orEmpty())
    }
    var editContent by remember(liveArticle.id, selectedLangCode, liveArticle.updatedAt) {
        mutableStateOf((liveArticle.localizedContents as Map<String, String>?)?.get(selectedLangCode).orEmpty())
    }

    val eligibleApps = remember(selectedLangCode, SampleData.appsListState.size) {
        CurrentAffairsTranslationManager.resolveEligibleAppsForLanguage(selectedLangCode)
    }
    var selectedAppIds by remember(selectedLangCode, liveArticle.id) {
        val prev = liveArticle.publishedAppIdsByLanguage[selectedLangCode].orEmpty()
        mutableStateOf(
            if (prev.isNotEmpty()) prev.toSet()
            else eligibleApps.filter { it.isActive }.map { it.id }.toSet()
        )
    }
    var appSearchQuery by remember(selectedLangCode) { mutableStateOf("") }
    var showPreview by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, Color(0xFFC7D2FE)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ca_ext_medium_translation_studio")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Medium-Wise Translation & Selective Publishing",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E1B4B)
                )
                Text(
                    text = "${liveArticle.title} (${liveArticle.month} ${liveArticle.year}) • English master preserved",
                    fontSize = 11.5.sp,
                    color = Color(0xFF4338CA)
                )
            }

            // 1. Translation Directions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableLanguages.forEach { lang ->
                    val isApproved = liveArticle.isTranslationApproved(lang.code)
                    val pubCount = liveArticle.publishedAppIdsByLanguage[lang.code]?.size ?: 0
                    val isManual = liveArticle.manuallyEditedLanguages[lang.code] == true
                    val badge = when {
                        isApproved && pubCount > 0 -> " • Live ($pubCount)"
                        isManual -> " • Edited"
                        liveArticle.hasLocalizedText(lang.code) -> " • Draft"
                        else -> ""
                    }
                    FilterChip(
                        selected = selectedLangCode == lang.code,
                        onClick = {
                            selectedLangCode = lang.code
                            statusBanner = null
                            errorBanner = null
                        },
                        label = { Text("EN → ${lang.englishName}$badge", fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("ca_ext_dir_chip_${lang.code}")
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        scope.launch {
                            isBusy = true
                            errorBanner = null
                            val res = UrlArticleContentEngine.translateCurrentAffairIntoMedium(
                                article = liveArticle,
                                targetLanguageCode = selectedLangCode,
                                preserveManualEdits = true
                            )
                            isBusy = false
                            res.onSuccess { updated ->
                                onArticleUpdated(updated)
                                editTitle = (updated.localizedTitles as Map<String, String>?)?.get(selectedLangCode).orEmpty()
                                editSummary = (updated.localizedSummaries as Map<String, String>?)?.get(selectedLangCode).orEmpty()
                                editContent = (updated.localizedContents as Map<String, String>?)?.get(selectedLangCode).orEmpty()
                                statusBanner = if (updated.manuallyEditedLanguages[selectedLangCode] == true) {
                                    "Preserved existing manual ${selectedLang.englishName} edits."
                                } else {
                                    "Generated ${selectedLang.englishName} translation draft."
                                }
                            }.onFailure { err ->
                                errorBanner = err.message ?: "Translation failed."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ca_ext_translate_medium_btn")
                ) {
                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isBusy) "Translating..." else "Translate EN → ${selectedLang.englishName}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { showPreview = !showPreview },
                    modifier = Modifier.testTag("ca_ext_toggle_preview_btn")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showPreview) "Hide Preview" else "Preview", fontSize = 12.sp)
                }
            }

            if (statusBanner != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(statusBanner!!, fontSize = 11.5.sp, color = Color(0xFF166534), modifier = Modifier.padding(10.dp))
                }
            }
            if (errorBanner != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(errorBanner!!, fontSize = 11.5.sp, color = Color(0xFFDC2626), modifier = Modifier.padding(10.dp))
                }
            }

            // 2. Manual Translation Editor
            OutlinedTextField(
                value = editTitle,
                onValueChange = { editTitle = it },
                label = { Text("${selectedLang.englishName} Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ca_ext_manual_edit_title")
            )
            OutlinedTextField(
                value = editSummary,
                onValueChange = { editSummary = it },
                label = { Text("${selectedLang.englishName} Summary") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = editContent,
                onValueChange = { editContent = it },
                label = { Text("${selectedLang.englishName} Article Body (Headings, Paragraphs & Facts)") },
                minLines = 5,
                maxLines = 12,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ca_ext_manual_edit_content")
            )

            Button(
                enabled = !isBusy,
                onClick = {
                    errorBanner = null
                    val res = UrlArticleContentEngine.saveManualCurrentAffairTranslation(
                        article = liveArticle,
                        languageCode = selectedLangCode,
                        editedTitle = editTitle,
                        editedSummary = editSummary,
                        editedContent = editContent
                    )
                    res.onSuccess { updated ->
                        onArticleUpdated(updated)
                        statusBanner = "Saved manual ${selectedLang.englishName} translation (preserved from overwrite)."
                    }.onFailure { err ->
                        errorBanner = err.message ?: "Failed to save manual edit."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ca_ext_save_manual_edit_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save ${selectedLang.englishName} Manual Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            // 3. Complete Preview
            if (showPreview) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEFCE8),
                    border = BorderStroke(1.dp, Color(0xFFFDE047)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ca_ext_translation_preview_box")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Preview • ${selectedLang.englishName}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF854D0E)
                        )
                        Text(editTitle.ifBlank { "(No translated title)" }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        if (editSummary.isNotBlank()) {
                            Text(editSummary, fontSize = 12.sp, color = Color(0xFF475569))
                        }
                        HorizontalDivider(color = Color(0xFFFEF08A))
                        Text(editContent.ifBlank { "(No translated body)" }, fontSize = 12.5.sp, color = Color(0xFF1E293B))
                    }
                }
            }

            // 4. Eligible Apps Selector & Explicit Publish
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF0FDF4),
                border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Select Eligible ${selectedLang.englishName} Apps (${eligibleApps.size})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF166534)
                            )
                            Text(
                                text = "Showing only English + ${selectedLang.englishName} apps.",
                                fontSize = 10.5.sp,
                                color = Color(0xFF15803D)
                            )
                        }
                        TextButton(
                            onClick = {
                                selectedAppIds = if (selectedAppIds.size == eligibleApps.size) emptySet()
                                else eligibleApps.map { it.id }.toSet()
                            }
                        ) {
                            Text(if (selectedAppIds.size == eligibleApps.size) "Clear" else "Select All", fontSize = 11.5.sp)
                        }
                    }

                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text("Filter eligible ${selectedLang.englishName} apps...", fontSize = 11.5.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val filteredEligible = remember(eligibleApps, appSearchQuery) {
                        val q = appSearchQuery.trim().lowercase()
                        if (q.isBlank()) eligibleApps.take(12)
                        else eligibleApps.filter {
                            it.name.lowercase().contains(q) || it.id.lowercase().contains(q)
                        }.take(12)
                    }

                    filteredEligible.forEach { app ->
                        val isSel = selectedAppIds.contains(app.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAppIds = if (isSel) selectedAppIds - app.id else selectedAppIds + app.id
                                }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSel,
                                onCheckedChange = { checked ->
                                    selectedAppIds = if (checked) selectedAppIds + app.id else selectedAppIds - app.id
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${app.name} (${app.code.ifBlank { app.id }})",
                                fontSize = 11.5.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        enabled = !isBusy && selectedAppIds.isNotEmpty() && editTitle.isNotBlank() && editContent.isNotBlank(),
                        onClick = {
                            errorBanner = null
                            // Ensure latest editor fields are saved before publishing
                            val saved = UrlArticleContentEngine.saveManualCurrentAffairTranslation(
                                article = liveArticle,
                                languageCode = selectedLangCode,
                                editedTitle = editTitle,
                                editedSummary = editSummary,
                                editedContent = editContent
                            ).getOrElse { liveArticle }
                            val res = UrlArticleContentEngine.publishCurrentAffairMediumToSelectedApps(
                                article = saved,
                                languageCode = selectedLangCode,
                                selectedAppIds = selectedAppIds
                            )
                            res.onSuccess { updated ->
                                onArticleUpdated(updated)
                                val msg = "Published English + ${selectedLang.englishName} to ${selectedAppIds.size} compatible app(s)."
                                statusBanner = msg
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                errorBanner = err.message ?: "Publishing failed."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_ext_confirm_publish_btn")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Confirm & Publish ${selectedLang.englishName} to ${selectedAppIds.size} App(s)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminCaMediumTranslationStudioDialog(
    mcqEdition: MonthlyCurrentAffairsModel? = null,
    externalArticle: CurrentAffair? = null,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFF6F9FC),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 720.dp)
                .fillMaxHeight(0.92f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFEDE9FE))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Current Affairs Medium-Wise Studio",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E1B4B)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF1E1B4B))
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    if (mcqEdition != null) {
                        CaMcqMediumTranslationStudioCard(edition = mcqEdition)
                    } else if (externalArticle != null) {
                        CaExternalArticleMediumTranslationStudioCard(article = externalArticle)
                    }
                }
            }
        }
    }
}
