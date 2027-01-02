package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.ContentDuplicateDetectionResult
import com.example.model.ContentLevel
import com.example.model.ContentSourceMigrationReport
import com.example.model.ExamContentSourceModel
import com.example.model.PdfDocumentModel
import com.example.model.WebUrlContentModel
import com.example.util.*
import kotlinx.coroutines.launch

data class UnifiedUploadPreselect(
    val appId: String = "",
    val subjectId: String = "",
    val unitId: String = "",
    val topicId: String = "",
    val level: ContentLevel = ContentLevel.TOPIC,
    val requestToken: Long = 0L
)

/**
 * Single Unified Content Upload Section for the APPSC Android Inbuilt Admin Panel.
 * Consolidates Subject / Unit / Topic JSON MCQ import and Large Firebase PDF upload
 * under one file picker with automatic MIME + extension + header detection.
 */
@Composable
fun UnifiedContentUploadTab(
    preselect: UnifiedUploadPreselect? = null,
    initialSectionMode: Int = 0
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        LargePdfUploadManager.initialize(context)
        UploadHistoryStore.initialize(context)
    }

    val uploadState by LargePdfUploadManager.uiState.collectAsState()
    val historyEntries by UploadHistoryStore.historyState.collectAsState()

    val registeredApps = SampleData.appsListState
    var selectedAppId by remember {
        mutableStateOf(
            preselect?.appId?.takeIf { it.isNotBlank() } ?: SampleData.currentActiveAppId.value
        )
    }
    var selectedLevel by remember {
        mutableStateOf(preselect?.level ?: ContentLevel.TOPIC)
    }
    val availableSubjects = remember(selectedAppId, SampleData.subjectUpdateRevision.intValue) {
        SampleData.getSubjectsForApp(selectedAppId)
    }
    var selectedSubjectId by remember {
        mutableStateOf(preselect?.subjectId?.takeIf { it.isNotBlank() } ?: availableSubjects.firstOrNull()?.id.orEmpty())
    }
    val selectedSubject = availableSubjects.find { it.id == selectedSubjectId }

    val availableUnits = remember(selectedSubject) {
        selectedSubject?.units.orEmpty()
    }
    var selectedUnitId by remember {
        mutableStateOf(preselect?.unitId?.takeIf { it.isNotBlank() } ?: availableUnits.firstOrNull()?.id.orEmpty())
    }
    val selectedUnit = availableUnits.find { it.id == selectedUnitId }

    val availableTopics = remember(selectedUnit) {
        selectedUnit?.topics.orEmpty()
    }
    var selectedTopicId by remember {
        mutableStateOf(preselect?.topicId?.takeIf { it.isNotBlank() } ?: availableTopics.firstOrNull()?.id.orEmpty())
    }
    val selectedTopic = availableTopics.find { it.id == selectedTopicId }

    // Apply incoming preselect context when opened from Syllabus Subject / Unit / Topic actions
    LaunchedEffect(preselect?.requestToken) {
        val targetPre = preselect ?: return@LaunchedEffect
        if (targetPre.requestToken <= 0L) return@LaunchedEffect
        if (targetPre.appId.isNotBlank()) selectedAppId = targetPre.appId
        selectedLevel = targetPre.level
        if (targetPre.subjectId.isNotBlank()) selectedSubjectId = targetPre.subjectId
        if (targetPre.unitId.isNotBlank()) selectedUnitId = targetPre.unitId
        if (targetPre.topicId.isNotBlank()) selectedTopicId = targetPre.topicId
    }

    // Keep dependent dropdown IDs consistent when parents change
    LaunchedEffect(availableSubjects) {
        if (selectedSubjectId.isBlank() || availableSubjects.none { it.id == selectedSubjectId }) {
            selectedSubjectId = availableSubjects.firstOrNull()?.id.orEmpty()
        }
    }
    LaunchedEffect(availableUnits) {
        if (selectedUnitId.isBlank() || availableUnits.none { it.id == selectedUnitId }) {
            selectedUnitId = availableUnits.firstOrNull()?.id.orEmpty()
        }
    }
    LaunchedEffect(availableTopics) {
        if (selectedTopicId.isBlank() || availableTopics.none { it.id == selectedTopicId }) {
            selectedTopicId = availableTopics.firstOrNull()?.id.orEmpty()
        }
    }

    val currentApp = registeredApps.find { it.id == selectedAppId } ?: SampleData.getActiveApp()
    val destinationTarget = remember(selectedAppId, currentApp, selectedSubject, selectedUnit, selectedTopic, selectedLevel) {
        UploadDestinationTarget(
            appId = selectedAppId,
            appName = currentApp.name,
            subjectId = selectedSubject?.id.orEmpty(),
            subjectName = selectedSubject?.name.orEmpty(),
            unitId = if (selectedLevel == ContentLevel.SUBJECT) "" else selectedUnit?.id.orEmpty(),
            unitName = if (selectedLevel == ContentLevel.SUBJECT) "" else selectedUnit?.name.orEmpty(),
            topicId = if (selectedLevel == ContentLevel.TOPIC) selectedTopic?.id.orEmpty() else "",
            topicName = if (selectedLevel == ContentLevel.TOPIC) selectedTopic?.name.orEmpty() else "",
            level = selectedLevel
        )
    }

    var sectionMode by remember(initialSectionMode) {
        mutableIntStateOf(if (initialSectionMode == 1 || initialSectionMode == 2) 2 else 0)
    } // 0 = Upload, 2 = File Manager
    var isInspecting by remember { mutableStateOf(false) }
    var inspectedFile by remember { mutableStateOf<UnifiedFileInspectionResult?>(null) }
    var inspectionError by remember { mutableStateOf<String?>(null) }

    // Pipeline-specific options for the 1 currently selected file
    var allowDuplicateOverride by remember { mutableStateOf(false) }
    var pdfTitleInput by remember { mutableStateOf("") }
    var isPublishedDefault by remember { mutableStateOf(true) }
    var documentToReplace by remember { mutableStateOf<PdfDocumentModel?>(null) }
    var lastActionMessage by remember { mutableStateOf<String?>(null) }
    var isImportingJson by remember { mutableStateOf(false) }
    var jsonUploadProgress by remember { mutableFloatStateOf(0f) }
    var isDeletingPdf by remember { mutableStateOf(false) }

    var previewDocument by remember { mutableStateOf<PdfDocumentModel?>(null) }
    var documentToDelete by remember { mutableStateOf<PdfDocumentModel?>(null) }
    var activeJsonPackage by remember { mutableStateOf<ActiveJsonPackage?>(null) }
    var jsonPackageToDelete by remember { mutableStateOf<ActiveJsonPackage?>(null) }
    var isDeletingJson by remember { mutableStateOf(false) }

    // Website URL state & Controlled Content Source Migration dialog state
    var websiteUrlInput by remember { mutableStateOf("") }
    var websiteUrlTitleInput by remember { mutableStateOf("") }
    var editingUrlId by remember { mutableStateOf("") }
    var reviewingWebUrl by remember { mutableStateOf<WebUrlContentModel?>(null) }
    var pendingMigrationReport by remember { mutableStateOf<ContentSourceMigrationReport?>(null) }

    LaunchedEffect(selectedAppId, selectedSubjectId, selectedUnitId, selectedTopicId, selectedLevel) {
        activeJsonPackage = null
        val subjectId = selectedSubject?.id.orEmpty()
        if (subjectId.isNotBlank()) {
            try {
                activeJsonPackage = AdminContentLifecycleService.getActiveJsonPackage(
                    appId = selectedAppId,
                    subjectId = subjectId,
                    unitId = if (selectedLevel == ContentLevel.SUBJECT) "" else selectedUnit?.id.orEmpty(),
                    topicId = if (selectedLevel == ContentLevel.TOPIC) selectedTopic?.id.orEmpty() else "",
                    contentLevel = selectedLevel.value
                )
            } catch (error: Exception) {
                android.util.Log.e("UnifiedContentUploadTab", "Could not load active JSON package", error)
            }
        }
    }

    // Update PDF upload history status when LargePdfUploadManager completes or fails
    LaunchedEffect(uploadState.status, uploadState.lastPublishedDocument) {
        if (uploadState.status == PdfUploadStatus.COMPLETED && uploadState.lastPublishedDocument != null) {
            val doc = uploadState.lastPublishedDocument!!
            val level = when {
                doc.isSubjectLevel -> ContentLevel.SUBJECT
                doc.isUnitLevel -> ContentLevel.UNIT
                else -> ContentLevel.TOPIC
            }
            UploadHistoryStore.record(
                context = context,
                entry = UploadHistoryEntry(
                    id = "hist_done_${doc.id}",
                    fileName = doc.fileName,
                    fileSizeBytes = doc.fileSizeBytes,
                    contentType = "PDF",
                    destinationBreadcrumb = "${currentApp.name} → ${selectedSubject?.name ?: doc.subjectId} (${level.value})",
                    appId = doc.appId,
                    subjectId = doc.subjectId,
                    unitId = doc.unitId,
                    topicId = doc.topicId,
                    level = level.value,
                    status = "COMPLETED",
                    summary = "Published '${doc.title}' (${doc.formattedFileSize})"
                )
            )
            inspectedFile = null
            pdfTitleInput = ""
            documentToReplace = null
        }
    }

    // Single SAF file picker accepting both JSON and PDF (one file per upload operation)
    val unifiedFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            isInspecting = true
            inspectionError = null
            lastActionMessage = null
            coroutineScope.launch {
                val result = UnifiedFileDetector.inspectUri(
                    context = context,
                    uri = uri,
                    target = destinationTarget
                )
                inspectedFile = result
                isInspecting = false
                if (!result.isValid) {
                    inspectionError = result.validationError ?: "File validation failed."
                } else if (result.detectedType == DetectedFileType.PDF) {
                    if (pdfTitleInput.isBlank()) {
                        pdfTitleInput = result.fileName
                            .removeSuffix(".pdf").removeSuffix(".PDF")
                            .replace('_', ' ').replace('-', ' ').trim()
                    }
                }
            }
        }
    }

    // Scoped inventory for the currently selected destination
    val destinationPdfs = remember(selectedAppId, selectedSubjectId, selectedUnitId, selectedTopicId, selectedLevel, SampleData.pdfDocumentsState.size) {
        when (selectedLevel) {
            ContentLevel.SUBJECT -> SampleData.getPdfsForSubject(selectedAppId, selectedSubjectId, includeUnpublished = true)
            ContentLevel.UNIT -> SampleData.getPdfsForUnit(selectedAppId, selectedSubjectId, selectedUnitId, includeUnpublished = true)
            ContentLevel.TOPIC -> SampleData.getPdfsForTopic(selectedAppId, selectedSubjectId, selectedUnitId, selectedTopicId, includeUnpublished = true)
        }.sortedByDescending { it.uploadedAt }
    }

    val activeQuestionSig = SampleData.activeQuestionSignature()
    val destinationMcqCount = remember(selectedAppId, selectedSubjectId, selectedUnitId, selectedTopicId, selectedLevel, activeQuestionSig) {
        when (selectedLevel) {
            ContentLevel.SUBJECT -> SampleData.getQuestionsCountForSubject(selectedSubjectId, selectedAppId)
            ContentLevel.UNIT -> SampleData.getQuestionsCountForUnit(selectedSubjectId, selectedUnitId, selectedAppId)
            ContentLevel.TOPIC -> SampleData.getQuestionsCountForTopic(selectedSubjectId, selectedUnitId, selectedTopicId, selectedAppId)
        }
    }

    val destinationUrls = remember(
        selectedAppId,
        selectedSubjectId,
        selectedUnitId,
        selectedTopicId,
        selectedLevel,
        SampleData.webUrlContentsState.size,
        SampleData.subjectUpdateRevision.intValue
    ) {
        when (selectedLevel) {
            ContentLevel.SUBJECT -> SampleData.getUrlsForSubject(selectedAppId, selectedSubjectId, includeUnpublished = true)
            ContentLevel.UNIT -> SampleData.getUrlsForUnit(selectedAppId, selectedSubjectId, selectedUnitId, includeUnpublished = true)
            ContentLevel.TOPIC -> SampleData.getUrlsForTopic(selectedAppId, selectedSubjectId, selectedUnitId, selectedTopicId, includeUnpublished = true)
        }.sortedByDescending { it.updatedAt }
    }

    val activeSourceModel = remember(
        selectedAppId,
        SampleData.subjectUpdateRevision.intValue,
        activeQuestionSig,
        SampleData.pdfDocumentsState.size,
        SampleData.webUrlContentsState.size
    ) {
        ContentStatisticsEngine.getExamContentSourceModel(selectedAppId)
    }

    val examAppStats = remember(
        selectedAppId,
        SampleData.subjectUpdateRevision.intValue,
        activeQuestionSig,
        SampleData.pdfDocumentsState.size,
        SampleData.webUrlContentsState.size
    ) {
        ContentStatisticsEngine.calculateExamAppStats(selectedAppId)
    }

    LaunchedEffect(selectedAppId, selectedSubjectId, selectedUnitId, selectedTopicId, selectedLevel, destinationUrls) {
        val currentUrl = destinationUrls.firstOrNull()
        if (currentUrl != null) {
            websiteUrlInput = currentUrl.normalizedUrl.ifBlank { currentUrl.url }
            websiteUrlTitleInput = currentUrl.title
            editingUrlId = currentUrl.id
        } else {
            websiteUrlInput = ""
            websiteUrlTitleInput = ""
            editingUrlId = ""
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Sub-mode Pills (Pastel Mint)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Unified Content Upload & File Studio",
                                fontWeight = FontWeight.Black,
                                fontSize = 15.5.sp,
                                color = Color(0xFF064E3B)
                            )
                            Text(
                                text = "Single upload entry, active file manager & permanent deletion",
                                fontSize = 11.sp,
                                color = Color(0xFF047857)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            0 to "Upload Content",
                            2 to "File Manager"
                        ).forEach { (idx, label) ->
                            val isSel = sectionMode == idx
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) Color(0xFF047857) else Color(0xFFD1FAE5),
                                border = BorderStroke(1.dp, if (isSel) Color(0xFF047857) else Color(0xFF6EE7B7)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("unified_mode_tab_$idx")
                                    .clickable { sectionMode = idx }
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color(0xFFECFDF5) else Color(0xFF065F46),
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

        if (sectionMode == 2) {
            item {
                AdminContentFileManagerSection(selectedAppId = selectedAppId)
            }
        } else {
            // 1. Destination Selector & Breadcrumb
            item {
                UnifiedDestinationSelectorCard(
                    apps = registeredApps,
                    selectedAppId = selectedAppId,
                    onSelectApp = { newAppId ->
                        selectedAppId = newAppId
                        val firstSubj = SampleData.getSubjectsForApp(newAppId).firstOrNull()
                        selectedSubjectId = firstSubj?.id.orEmpty()
                        val firstUnit = firstSubj?.units?.firstOrNull()
                        selectedUnitId = firstUnit?.id.orEmpty()
                        selectedTopicId = firstUnit?.topics?.firstOrNull()?.id.orEmpty()
                    },
                    selectedLevel = selectedLevel,
                    onSelectLevel = { level -> selectedLevel = level },
                    subjects = availableSubjects,
                    selectedSubject = selectedSubject,
                    onSelectSubject = { subj ->
                        selectedSubjectId = subj.id
                        val firstUnit = subj.units.firstOrNull()
                        selectedUnitId = firstUnit?.id.orEmpty()
                        selectedTopicId = firstUnit?.topics?.firstOrNull()?.id.orEmpty()
                    },
                    units = availableUnits,
                    selectedUnit = selectedUnit,
                    onSelectUnit = { unit ->
                        selectedUnitId = unit.id
                        selectedTopicId = unit.topics.firstOrNull()?.id.orEmpty()
                    },
                    topics = availableTopics,
                    selectedTopic = selectedTopic,
                    onSelectTopic = { topic -> selectedTopicId = topic.id },
                    destinationTarget = destinationTarget
                )
            }

            // 1B. Multi-Format Content Studio Overview (MCQ + Theory + PDF always active)
            item {
                ExamContentSourceConsistencyCard(
                    appName = currentApp.name,
                    activeModel = activeSourceModel,
                    appStats = examAppStats,
                    onRequestSwitchModel = { targetModel ->
                        lastActionMessage = "Multi-format mode enabled: ${targetModel.displayName} is available alongside all other content formats."
                    }
                )
            }

            // 2. Active Large PDF Transfer Progress Card (if uploading / paused / failed)
            if (uploadState.status != PdfUploadStatus.IDLE) {
                item {
                    UnifiedLargePdfProgressCard(
                        uploadState = uploadState,
                        onPause = { LargePdfUploadManager.pauseUpload(context) },
                        onResume = { LargePdfUploadManager.resumeUpload(context) },
                        onCancel = { LargePdfUploadManager.cancelUpload(context) },
                        onRetry = { LargePdfUploadManager.retryUpload(context) },
                        onDismiss = { LargePdfUploadManager.clearCompletedOrDismissError(context) }
                    )
                }
            }

            // 2B. Independent Section B: Theory Learning Content (Website URL & Import) — always accessible
            item {
                UnifiedWebsiteUrlContentSection(
                        destinationTarget = destinationTarget,
                        urlInput = websiteUrlInput,
                        onUrlInputChange = { websiteUrlInput = it },
                        urlTitleInput = websiteUrlTitleInput,
                        onUrlTitleInputChange = { websiteUrlTitleInput = it },
                        isPublished = isPublishedDefault,
                        onPublishedChange = { isPublishedDefault = it },
                        existingUrls = destinationUrls,
                        onSaveOrUpdateUrl = {
                            if (!AdminSessionManager.checkPermissionOrNotify(context, "Save Website URL")) return@UnifiedWebsiteUrlContentSection
                            coroutineScope.launch {
                                val res = UnifiedUploadCoordinator.saveValidatedWebsiteUrl(
                                    context = context,
                                    target = destinationTarget,
                                    rawUrl = websiteUrlInput,
                                    title = websiteUrlTitleInput,
                                    isPublished = isPublishedDefault,
                                    existingUrlId = editingUrlId
                                )
                                if (res.isSuccess) {
                                    val saved = res.getOrThrow()
                                    editingUrlId = saved.id
                                    lastActionMessage = "Saved Website URL (${saved.sourceHost}) to ${destinationTarget.breadcrumb()}. Opening Article Studio..."
                                    reviewingWebUrl = saved
                                    Toast.makeText(context, "Saved URL. Extract, edit, preview, translate & publish.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val err = res.exceptionOrNull()?.message ?: "Failed to save Website URL."
                                    inspectionError = err
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onTestOpenUrl = { urlToOpen ->
                            ContentStatisticsEngine.openExternalUrlSafely(context, urlToOpen)
                        },
                        onEditExistingUrl = { existing ->
                            websiteUrlInput = existing.normalizedUrl.ifBlank { existing.url }
                            websiteUrlTitleInput = existing.title
                            editingUrlId = existing.id
                            isPublishedDefault = existing.isPublished
                        },
                        onTogglePublishUrl = { existing ->
                            if (AdminSessionManager.checkPermissionOrNotify(context, "Publish Website URL")) {
                                SampleData.togglePublishWebUrlContent(existing.id)
                            }
                        },
                        onRemoveUrl = { existing ->
                            if (AdminSessionManager.checkPermissionOrNotify(context, "Remove Website URL")) {
                                coroutineScope.launch {
                                    UnifiedUploadCoordinator.removeWebsiteUrl(context, existing, destinationTarget)
                                    websiteUrlInput = ""
                                    websiteUrlTitleInput = ""
                                    editingUrlId = ""
                                    lastActionMessage = "Removed Website URL from ${destinationTarget.breadcrumb()}."
                                }
                            }
                        },
                        onReviewExistingUrl = { existing -> reviewingWebUrl = existing },
                        onToggleTranslationVisibilityUrl = { existing, show ->
                            if (AdminSessionManager.checkPermissionOrNotify(context, "Update Translation Visibility")) {
                                UrlArticleContentEngine.setWebUrlTranslationVisibility(
                                    context = context,
                                    urlModel = existing,
                                    translationHidden = !show,
                                    isUniversalCa = false
                                )
                            }
                        }
                    )
            }

            // 3. Independent Sections A & C: MCQ JSON & PDF Study Materials File Upload — always accessible
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF6F9FC)),
                    border = BorderStroke(1.dp, Color(0xFFDCE7F3)),
                    modifier = Modifier.fillMaxWidth()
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
                                text = "2. Upload MCQ JSON or PDF Study Material (.json / .pdf)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF0F172A),
                                modifier = Modifier.weight(1f)
                            )
                            if (inspectedFile != null) {
                                TextButton(
                                        onClick = {
                                            inspectedFile = null
                                            inspectionError = null
                                            pdfTitleInput = ""
                                            documentToReplace = null
                                        }
                                    ) {
                                        Text("Reset File", fontSize = 11.5.sp, color = Color(0xFFDC2626))
                                    }
                                }
                            }

                        if (documentToReplace != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFEF3C7),
                                border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Replacing PDF: ${documentToReplace!!.title}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E)
                                    )
                                    TextButton(onClick = { documentToReplace = null }) {
                                        Text("Cancel", fontSize = 11.sp, color = Color(0xFFDC2626))
                                    }
                                }
                            }
                        }

                        val destValidation = destinationTarget.validate()
                        if (!destValidation.isValid) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = destValidation.errorMessage ?: "Select a valid destination.",
                                    fontSize = 12.sp,
                                    color = Color(0xFFDC2626),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Single File Picker Button
                        OutlinedButton(
                            onClick = {
                                unifiedFilePicker.launch(
                                    arrayOf(
                                        "application/json",
                                        "application/pdf",
                                        "text/json",
                                        "text/plain",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            enabled = !isInspecting && !uploadState.isBusy && destValidation.isValid,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, Color(0xFF047857)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("unified_select_file_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, tint = Color(0xFF047857))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (inspectedFile == null) {
                                    "Choose 1 File (.json MCQs or .pdf up to 3 GB)"
                                } else {
                                    "Choose Another File"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF047857)
                            )
                        }

                        if (isInspecting) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                com.example.ui.components.PremiumRainbowLoader(
                                    size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                    customDiameter = 20.dp,
                                    showHaloBackdrop = false,
                                    contentDesc = "Inspecting content file"
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Inspecting file signature, MIME type & schema...", fontSize = 12.sp, color = Color(0xFF475569))
                            }
                        }

                        lastActionMessage?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(msg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF15803D))
                                }
                            }
                        }

                        // Inspected File Summary + Format-Specific Workflow
                        inspectedFile?.let { file ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (file.isValid) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, if (file.isValid) Color(0xFF86EFAC) else Color(0xFFFCA5A5)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = when (file.detectedType) {
                                                DetectedFileType.JSON -> Color(0xFF1D4ED8)
                                                DetectedFileType.PDF -> Color(0xFFDC2626)
                                                DetectedFileType.UNSUPPORTED -> Color(0xFF64748B)
                                            }
                                        ) {
                                            Text(
                                                text = when (file.detectedType) {
                                                    DetectedFileType.JSON -> "DETECTED: MCQ JSON"
                                                    DetectedFileType.PDF -> "DETECTED: PDF ${file.detectedPdfVersion ?: ""}".trim()
                                                    DetectedFileType.UNSUPPORTED -> "UNSUPPORTED FILE"
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = PdfUploadMetricsCalculator.formatByteSize(file.sizeBytes),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A)
                                        )
                                    }
                                    Text(
                                        text = file.fileName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    if (!file.isValid) {
                                        Text(
                                            text = file.validationError ?: inspectionError ?: "File validation failed.",
                                            fontSize = 12.sp,
                                            color = Color(0xFFDC2626),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            if (file.isValid && file.detectedType == DetectedFileType.JSON) {
                                val duplicateDetection = remember(
                                    file.canonicalContentHash,
                                    file.fileName,
                                    destinationTarget,
                                    ContentFileRegistryEngine.registryRevision.intValue
                                ) {
                                    SharedContentReferenceManager.detectDuplicateOrSharedMatch(
                                        contentHash = file.canonicalContentHash,
                                        fileName = file.fileName,
                                        target = destinationTarget,
                                        existingRecords = ContentFileRegistryEngine.buildCategoryFileIndex("ALL")
                                    )
                                }

                                if (duplicateDetection.canReuseAsSharedReference) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFE0F2FE),
                                        border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Default.Hub,
                                                    contentDescription = "Shared content match",
                                                    tint = Color(0xFF0369A1),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Cross-App Shared Content Match (Hash + Topic Verified)",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0C4A6E)
                                                )
                                            }
                                            Text(
                                                text = duplicateDetection.summaryMessage,
                                                fontSize = 11.sp,
                                                color = Color(0xFF0369A1)
                                            )
                                            Button(
                                                onClick = {
                                                    if (!AdminSessionManager.checkPermissionOrNotify(context, "Reuse Shared Content")) return@Button
                                                    isImportingJson = true
                                                    coroutineScope.launch {
                                                        try {
                                                            val reuseRes = UnifiedUploadCoordinator.reuseMatchedJsonReference(
                                                                context = context,
                                                                detection = duplicateDetection,
                                                                target = destinationTarget
                                                            )
                                                            if (reuseRes.isSuccess) {
                                                                val asset = reuseRes.getOrThrow()
                                                                lastActionMessage = "Linked shared reference '${asset.originalFileName}' across ${asset.appBindings.size} exam apps (no duplicate file or translation created)."
                                                                Toast.makeText(context, lastActionMessage, Toast.LENGTH_SHORT).show()
                                                                inspectedFile = null
                                                            } else {
                                                                val err = reuseRes.exceptionOrNull()?.message ?: "Could not link shared content."
                                                                inspectionError = err
                                                                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                                            }
                                                        } finally {
                                                            isImportingJson = false
                                                        }
                                                    }
                                                },
                                                enabled = !isImportingJson,
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0369A1)),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("unified_reuse_shared_reference_button")
                                            ) {
                                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Reuse Shared Reference (Recommended)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                } else if (duplicateDetection.sameAppExactDuplicate != null) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFFFF3EB),
                                        border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = duplicateDetection.summaryMessage,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFF92400E),
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else if (duplicateDetection.filenameOnlyMatchIgnored) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFF3F0FF),
                                        border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = duplicateDetection.summaryMessage,
                                            fontSize = 11.sp,
                                            color = Color(0xFF4338CA),
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                UnifiedJsonPreviewSection(
                                    inspection = file,
                                    allowDuplicateOverride = allowDuplicateOverride,
                                    onToggleDuplicateOverride = { allowDuplicateOverride = it }
                                )

                                Button(
                                    onClick = {
                                        if (!com.example.util.AdminSessionManager.checkPermissionOrNotify(context, "Import MCQs")) return@Button
                                        isImportingJson = true
                                        jsonUploadProgress = 0f
                                        coroutineScope.launch {
                                            try {
                                                val res = UnifiedUploadCoordinator.importValidatedJson(
                                                    context = context,
                                                    inspection = file,
                                                    target = destinationTarget,
                                                    allowDuplicates = allowDuplicateOverride,
                                                    blockOnDuplicateIds = true,
                                                    onProgress = { progress ->
                                                        jsonUploadProgress = progress.coerceIn(0f, 100f)
                                                    }
                                                )
                                                if (res.isSuccess) {
                                                    val exec = res.getOrNull()!!
                                                    lastActionMessage = "${exec.importedCount} MCQs imported to ${destinationTarget.breadcrumb()} (${exec.duplicatesCount} duplicates handled)."
                                                    try {
                                                        activeJsonPackage = AdminContentLifecycleService.getActiveJsonPackage(
                                                            appId = selectedAppId,
                                                            subjectId = destinationTarget.subjectId,
                                                            unitId = destinationTarget.effectiveUnitId,
                                                            topicId = destinationTarget.effectiveTopicId,
                                                            contentLevel = destinationTarget.level.value
                                                        )
                                                    } catch (refreshError: Exception) {
                                                        android.util.Log.e("UnifiedContentUploadTab", "Could not refresh active JSON package", refreshError)
                                                    }
                                                    Toast.makeText(context, lastActionMessage, Toast.LENGTH_SHORT).show()
                                                    inspectedFile = null
                                                } else {
                                                    val err = res.exceptionOrNull()?.message ?: "JSON import failed."
                                                    inspectionError = err
                                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                                }
                                            } catch (error: Exception) {
                                                val message = error.message ?: "JSON import failed."
                                                inspectionError = message
                                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                            } finally {
                                                isImportingJson = false
                                            }
                                        }
                                    },
                                    enabled = !isImportingJson &&
                                        duplicateDetection.sameAppExactDuplicate == null,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("unified_import_json_button")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isImportingJson) "Importing MCQs..." else "Import ${file.previewQuestions.size} MCQs to Destination",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (isImportingJson) {
                                    LinearProgressIndicator(
                                        progress = { (jsonUploadProgress / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                    Text(
                                        text = "Uploading JSON... ${jsonUploadProgress.toInt()}%",
                                        fontSize = 11.sp,
                                        color = Color(0xFF047857),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            } else if (file.isValid && file.detectedType == DetectedFileType.PDF) {
                                OutlinedTextField(
                                    value = pdfTitleInput,
                                    onValueChange = { pdfTitleInput = it },
                                    label = { Text("PDF Document Title") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("unified_pdf_title_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Publish immediately to User Syllabus",
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF334155),
                                        fontWeight = FontWeight.Medium
                                    )
                                    Switch(
                                        checked = isPublishedDefault,
                                        onCheckedChange = { isPublishedDefault = it }
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (!com.example.util.AdminSessionManager.checkPermissionOrNotify(context, "Upload PDF")) return@Button
                                        val res = UnifiedUploadCoordinator.startPdfUpload(
                                            context = context,
                                            inspection = file,
                                            target = destinationTarget,
                                            title = pdfTitleInput,
                                            isPublished = isPublishedDefault,
                                            replaceDocument = documentToReplace
                                        )
                                        if (res.isSuccess) {
                                            lastActionMessage = "Started resumable PDF upload for '${pdfTitleInput.trim()}' to ${destinationTarget.breadcrumb()}."
                                        } else {
                                            val err = res.exceptionOrNull()?.message ?: "Unable to start PDF upload."
                                            inspectionError = err
                                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    enabled = !uploadState.isBusy && pdfTitleInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("unified_upload_pdf_button")
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (documentToReplace != null) "Replace & Publish PDF" else "Upload & Publish PDF",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Scoped Destination Inventory (Synced MCQs Count + Published PDFs + Website URLs)
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F0FF)),
                    border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                    modifier = Modifier.fillMaxWidth()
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
                                text = "3. Content at Selected Destination",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF0F172A)
                            )
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEFF6FF)) {
                                Text(
                                    text = "MULTI-FORMAT • $destinationMcqCount MCQs • ${destinationUrls.size} URLs • ${destinationPdfs.size} PDFs",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        activeJsonPackage?.let { jsonPackage ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF0FDF4),
                                border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Latest JSON package • VALIDATED", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                                        Text(
                                            "${jsonPackage.fileName} • ${PdfUploadMetricsCalculator.formatByteSize(jsonPackage.fileSizeBytes)}",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF475569),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            if (AdminSessionManager.checkPermissionOrNotify(context, "Permanently Delete JSON")) {
                                                jsonPackageToDelete = jsonPackage
                                            }
                                        },
                                        enabled = !isDeletingJson,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("unified_json_delete_permanently")
                                    ) {
                                        Text("Delete", color = Color(0xFFBE123C), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (destinationUrls.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                destinationUrls.forEach { urlDoc ->
                                    UnifiedWebUrlItemCard(
                                        urlDoc = urlDoc,
                                        onOpen = {
                                            ContentStatisticsEngine.openExternalUrlSafely(
                                                context,
                                                urlDoc.normalizedUrl.ifBlank { urlDoc.url }
                                            )
                                        },
                                        onEditReplace = {
                                            websiteUrlInput = urlDoc.normalizedUrl.ifBlank { urlDoc.url }
                                            websiteUrlTitleInput = urlDoc.title
                                            editingUrlId = urlDoc.id
                                            isPublishedDefault = urlDoc.isPublished
                                        },
                                        onTogglePublish = {
                                            if (AdminSessionManager.checkPermissionOrNotify(context, "Publish Website URL")) {
                                                SampleData.togglePublishWebUrlContent(urlDoc.id)
                                            }
                                        },
                                        onDelete = {
                                            if (AdminSessionManager.checkPermissionOrNotify(context, "Remove Website URL")) {
                                                coroutineScope.launch {
                                                    UnifiedUploadCoordinator.removeWebsiteUrl(context, urlDoc, destinationTarget)
                                                }
                                            }
                                        },
                                        onReviewTranslations = { reviewingWebUrl = urlDoc },
                                        onToggleTranslationVisibility = { show ->
                                            if (AdminSessionManager.checkPermissionOrNotify(context, "Update Translation Visibility")) {
                                                UrlArticleContentEngine.setWebUrlTranslationVisibility(
                                                    context = context,
                                                    urlModel = urlDoc,
                                                    translationHidden = !show,
                                                    isUniversalCa = false
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (destinationPdfs.isEmpty() && destinationUrls.isEmpty() && destinationMcqCount == 0) {
                            Text(
                                text = "No MCQ, Theory URL, or PDF content configured at this ${selectedLevel.value.lowercase()} destination yet.",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        } else if (destinationPdfs.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                destinationPdfs.forEach { pdfDoc ->
                                    UnifiedPdfDocumentItemCard(
                                        pdfDoc = pdfDoc,
                                        onPreview = {
                                            if (uploadState.isUploadActiveOrPaused) {
                                                Toast.makeText(context, "Preview paused during active PDF upload.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                previewDocument = pdfDoc
                                            }
                                        },
                                        onReplace = {
                                            documentToReplace = pdfDoc
                                            pdfTitleInput = pdfDoc.title
                                            selectedLevel = when {
                                                pdfDoc.isTopicLevel -> ContentLevel.TOPIC
                                                pdfDoc.isUnitLevel -> ContentLevel.UNIT
                                                else -> ContentLevel.SUBJECT
                                            }
                                            if (pdfDoc.unitId.isNotBlank()) selectedUnitId = pdfDoc.unitId
                                            if (pdfDoc.topicId.isNotBlank()) selectedTopicId = pdfDoc.topicId
                                        },
                                        onTogglePublish = {
                                            if (com.example.util.AdminSessionManager.checkPermissionOrNotify(context, "Publish PDF")) {
                                                SampleData.togglePublishPdfDocument(pdfDoc.id)
                                            }
                                        },
                                        onDelete = {
                                            if (com.example.util.AdminSessionManager.checkPermissionOrNotify(context, "Delete PDF")) {
                                                documentToDelete = pdfDoc
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingMigrationReport?.let { report ->
        ControlledContentSourceMigrationDialog(
            report = report,
            onConfirmMigration = {
                val res = ContentStatisticsEngine.migrateExamContentSourceModel(
                    appId = selectedAppId,
                    targetModel = report.targetModel,
                    confirmClearExistingContent = true
                )
                lastActionMessage = res.message
                inspectedFile = null
                inspectionError = null
                pendingMigrationReport = null
                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
            },
            onDismiss = {
                pendingMigrationReport = null
            }
        )
    }

    previewDocument?.let { doc ->
        Dialog(
            onDismissRequest = { previewDocument = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF020617)) {
                PdfViewerScreen(
                    pdfUrl = doc.pdfUrl,
                    pdfTitle = doc.title,
                    subjectId = doc.subjectId,
                    unitId = doc.unitId,
                    topicId = doc.topicId,
                    onNavigateBack = { previewDocument = null },
                    onNavigateHome = { previewDocument = null }
                )
            }
        }
    }

    documentToDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { if (!isDeletingPdf) documentToDelete = null },
            containerColor = Color(0xFFFFECEF),
            title = { Text("Delete PDF Permanently?", fontWeight = FontWeight.Bold, color = Color(0xFF9F1239)) },
            text = {
                Text(
                    "Permanently deletes '${doc.title}' from Cloudflare R2, Firestore, and local cache. This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletingPdf = true
                        coroutineScope.launch {
                            try {
                                AdminContentLifecycleService.permanentlyDeleteFile(
                                    appId = doc.appId.ifBlank { selectedAppId },
                                    fileType = "PDF",
                                    resourceId = doc.id
                                )
                                Toast.makeText(context, "PDF permanently deleted", Toast.LENGTH_SHORT).show()
                                documentToDelete = null
                            } catch (error: Exception) {
                                val message = error.message ?: "PDF could not be permanently deleted. Please retry."
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            } finally {
                                isDeletingPdf = false
                            }
                        }
                    },
                    enabled = !isDeletingPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBE123C))
                ) {
                    Text(if (isDeletingPdf) "Deleting..." else "Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingPdf,
                    onClick = { documentToDelete = null }
                ) { Text("Cancel") }
            }
        )
    }

    jsonPackageToDelete?.let { jsonPackage ->
        AlertDialog(
            onDismissRequest = { if (!isDeletingJson) jsonPackageToDelete = null },
            containerColor = Color(0xFFFFECEF),
            title = { Text("Delete JSON Package Permanently?", fontWeight = FontWeight.Bold, color = Color(0xFF9F1239)) },
            text = {
                Text(
                    "Permanently deletes '${jsonPackage.fileName}' and its app-scoped MCQs from Cloudflare R2, Firestore, and local cache. If this package is shared across other Exam Apps, only this app's reference is detached."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletingJson = true
                        coroutineScope.launch {
                            try {
                                val result = AdminContentLifecycleService.permanentlyDeleteFile(
                                    appId = jsonPackage.appId,
                                    fileType = "JSON",
                                    resourceId = jsonPackage.id,
                                    deleteSharedEverywhere = false
                                )
                                activeJsonPackage = null
                                lastActionMessage = if (result.detachedSharedReferenceOnly) {
                                    "Shared JSON reference detached from this app (other apps preserved)."
                                } else {
                                    "JSON package permanently deleted."
                                }
                                Toast.makeText(context, lastActionMessage, Toast.LENGTH_SHORT).show()
                                jsonPackageToDelete = null
                            } catch (error: Exception) {
                                val message = error.message ?: "JSON package could not be permanently deleted. Please retry."
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            } finally {
                                isDeletingJson = false
                            }
                        }
                    },
                    enabled = !isDeletingJson,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBE123C))
                ) {
                    Text(if (isDeletingJson) "Deleting..." else "Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingJson,
                    onClick = { jsonPackageToDelete = null }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    reviewingWebUrl?.let { target ->
        AdminUrlArticleTranslationDialog(
            initialTarget = UrlReviewTarget.WebUrl(target, isUniversalCa = false),
            onDismiss = { reviewingWebUrl = null },
            onUpdated = {
                ContentFileRegistryEngine.registryRevision.intValue += 1
            }
        )
    }
}
