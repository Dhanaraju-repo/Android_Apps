package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.example.model.PdfDocumentModel
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.util.AdminContentLifecycleService
import com.example.util.AdminFirebaseAuthManager
import com.example.util.LargePdfUploadManager
import com.example.util.PdfUploadMetricsCalculator
import com.example.util.PdfUploadStartRequest
import com.example.util.PdfUploadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Admin Panel PDF Document Upload & Management Tab.
 *
 * Supports:
 * 1. Unit-wise PDF Upload – Admin can upload a PDF directly to an entire Unit.
 * 2. Topic-wise PDF Upload – Admin can upload a PDF to an individual Topic.
 *
 * Workflow:
 * Admin selects Application → Subject → Unit → (Optional) Topic before uploading.
 * Uploads private PDFs to Cloudflare R2 and saves metadata in Firestore under 'pdf_documents'.
 * Allows Admin to upload, preview, replace, publish, unpublish, and delete PDFs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPdfUploadTab(
    initialAppId: String? = null,
    initialSubjectId: String? = null,
    initialUnitId: String? = null,
    initialTopicId: String? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // -------------------------------------------------------------------------
    // HIERARCHY SELECTION STATE
    // -------------------------------------------------------------------------
    val registeredApps = SampleData.appsListState
    var selectedAppId by remember {
        mutableStateOf(initialAppId ?: SampleData.currentActiveAppId.value)
    }
    var appDropdownExpanded by remember { mutableStateOf(false) }
    val currentApp = registeredApps.find { it.id == selectedAppId } ?: SampleData.getActiveApp()

    val availableSubjects = remember(selectedAppId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.getSubjectsForApp(selectedAppId)
    }
    var selectedSubjectId by remember {
        mutableStateOf(initialSubjectId ?: availableSubjects.firstOrNull()?.id)
    }
    var subjectDropdownExpanded by remember { mutableStateOf(false) }
    val selectedSubject = availableSubjects.find { it.id == selectedSubjectId }

    val availableUnits = remember(selectedSubject) {
        selectedSubject?.units ?: emptyList()
    }
    var selectedUnitId by remember {
        mutableStateOf(initialUnitId ?: availableUnits.firstOrNull()?.id)
    }
    var unitDropdownExpanded by remember { mutableStateOf(false) }
    val selectedUnit = availableUnits.find { it.id == selectedUnitId }

    // Upload Level: 0 = Unit Level, 1 = Topic Level
    var uploadLevelIndex by remember {
        mutableIntStateOf(if (!initialTopicId.isNullOrBlank()) 1 else 0)
    }

    val availableTopics = remember(selectedUnit) {
        selectedUnit?.topics ?: emptyList()
    }
    var selectedTopicId by remember {
        mutableStateOf(initialTopicId ?: availableTopics.firstOrNull()?.id)
    }
    var topicDropdownExpanded by remember { mutableStateOf(false) }
    val selectedTopic = if (uploadLevelIndex == 1) {
        availableTopics.find { it.id == selectedTopicId }
    } else null

    // Reset subordinate selections when parents change
    LaunchedEffect(availableSubjects) {
        if (selectedSubjectId == null || availableSubjects.none { it.id == selectedSubjectId }) {
            selectedSubjectId = availableSubjects.firstOrNull()?.id
        }
    }
    LaunchedEffect(availableUnits) {
        if (selectedUnitId == null || availableUnits.none { it.id == selectedUnitId }) {
            selectedUnitId = availableUnits.firstOrNull()?.id
        }
    }
    LaunchedEffect(availableTopics) {
        if (uploadLevelIndex == 1 && (selectedTopicId == null || availableTopics.none { it.id == selectedTopicId })) {
            selectedTopicId = availableTopics.firstOrNull()?.id
        }
    }

    // -------------------------------------------------------------------------
    // LIFECYCLE-SAFE UPLOAD MANAGER & FORM STATE
    // -------------------------------------------------------------------------
    LaunchedEffect(Unit) {
        LargePdfUploadManager.initialize(context)
    }
    val uploadState by LargePdfUploadManager.uiState.collectAsState()

    var pdfTitleInput by remember { mutableStateOf("") }
    var directPdfUrlInput by remember { mutableStateOf("") }
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var selectedFileSizeBytes by remember { mutableLongStateOf(0L) }
    var selectedFileMimeType by remember { mutableStateOf<String?>("application/pdf") }
    var isSelectedFileValidPdf by remember { mutableStateOf(true) }
    var isValidatingSelection by remember { mutableStateOf(false) }
    var localValidationError by remember { mutableStateOf<String?>(null) }
    var isSavingDirectUrl by remember { mutableStateOf(false) }
    var isPublishedDefault by remember { mutableStateOf(true) }
    var activeSectionTab by remember { mutableIntStateOf(0) } // 0 = PDF Upload & Library, 1 = PDF Card Design Studio
    val isAuthorizedAdmin = com.example.model.PdfCardDesignAuthGuard.isAuthorizedAdmin(context)

    // Replacing an existing document
    var documentToReplace by remember { mutableStateOf<PdfDocumentModel?>(null) }
    var previewDocument by remember { mutableStateOf<PdfDocumentModel?>(null) }
    var documentToDelete by remember { mutableStateOf<PdfDocumentModel?>(null) }
    var isMovingPdfToTrash by remember { mutableStateOf(false) }

    val isUploadBusy = uploadState.isBusy
    val isUploadActiveOrPaused = uploadState.isUploadActiveOrPaused

    // Automatically close preview if an upload starts, never generating previews during upload
    LaunchedEffect(isUploadActiveOrPaused) {
        if (isUploadActiveOrPaused && previewDocument != null) {
            previewDocument = null
        }
    }

    // SAF OpenDocument PDF Picker Launcher (supports persistable read URI grants for resumable uploads up to 3 GB)
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Provider may not offer persistable grants; session read grant remains active in process
            }

            selectedFileUri = uri
            isValidatingSelection = true
            localValidationError = null
            LargePdfUploadManager.clearCompletedOrDismissError(context)

            coroutineScope.launch {
                val info = LargePdfUploadManager.inspectSelectedUri(context, uri)
                selectedFileName = info.name
                selectedFileSizeBytes = info.sizeBytes
                selectedFileMimeType = info.mimeType
                isSelectedFileValidPdf = info.isValid
                isValidatingSelection = false
                if (pdfTitleInput.isBlank()) {
                    pdfTitleInput = info.name.removeSuffix(".pdf").removeSuffix(".PDF")
                        .replace('_', ' ').replace('-', ' ').trim()
                }
                localValidationError = info.validationError
            }
        }
    }

    // Filter for existing list: "ALL", "UNIT", "TOPIC"
    var listFilter by remember { mutableStateOf("ALL") }

    // Fetch existing PDFs from SampleData reactive state
    val allAppPdfs = remember(selectedAppId, SampleData.pdfDocumentsState.size) {
        SampleData.pdfDocumentsState.filter { doc ->
            (doc.appId == selectedAppId || doc.appId == "ALL" || selectedAppId == "ALL")
        }
    }

    val filteredPdfs = remember(allAppPdfs, selectedSubjectId, selectedUnitId, selectedTopicId, listFilter) {
        allAppPdfs.filter { doc ->
            val matchSubject = selectedSubjectId == null || doc.subjectId == selectedSubjectId
            val matchUnit = selectedUnitId == null || doc.unitId == selectedUnitId
            val matchFilter = when (listFilter) {
                "UNIT" -> doc.isUnitLevel
                "TOPIC" -> doc.isTopicLevel
                else -> true
            }
            matchSubject && matchUnit && matchFilter
        }.sortedByDescending { it.uploadedAt }
    }

    // Reset form fields cleanly
    fun resetFormFields() {
        pdfTitleInput = ""
        directPdfUrlInput = ""
        selectedFileUri = null
        selectedFileName = null
        selectedFileSizeBytes = 0L
        selectedFileMimeType = "application/pdf"
        isSelectedFileValidPdf = true
        isValidatingSelection = false
        localValidationError = null
        documentToReplace = null
    }

    // Observe verified upload completion
    LaunchedEffect(uploadState.status, uploadState.lastPublishedDocument) {
        if (uploadState.status == PdfUploadStatus.COMPLETED && uploadState.lastPublishedDocument != null) {
            Toast.makeText(context, uploadState.statusMessage ?: "PDF verified & published!", Toast.LENGTH_SHORT).show()
            resetFormFields()
        }
    }

    // Execute upload / enqueue logic
    fun executeUpload() {
        if (!isAuthorizedAdmin) {
            localValidationError = "Only the authorized Administrator can upload or publish PDFs."
            return
        }
        if (isValidatingSelection) return
        val subject = selectedSubject
        val unit = selectedUnit
        if (subject == null || unit == null) {
            localValidationError = "Please select Subject and Unit first."
            return
        }

        if (uploadLevelIndex == 1 && selectedTopic == null) {
            localValidationError = "Please select a Topic for Topic-wise upload."
            return
        }

        val title = pdfTitleInput.trim().ifBlank {
            if (uploadLevelIndex == 0) "${unit.name} Study Document" else "${selectedTopic?.name} Notes"
        }

        val topicId = if (uploadLevelIndex == 1) selectedTopic?.id.orEmpty() else ""
        val targetAppId = selectedAppId.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
            ?: SampleData.currentActiveAppId.value
        val targetTenantId = com.example.util.TenantAuthManager.resolveBindingForAppId(targetAppId).firebaseAuthTenantId

        // Case A: File picked from device -> stream or enqueue via resumable SAF upload pipeline
        if (selectedFileUri != null) {
            if (!isSelectedFileValidPdf || localValidationError != null) {
                localValidationError = localValidationError ?: "Selected file failed PDF size/type validation."
                return
            }
            if (selectedFileSizeBytes <= 0L || selectedFileSizeBytes > PdfUploadMetricsCalculator.MAX_PDF_UPLOAD_BYTES) {
                localValidationError = "Selected PDF size must be between 1 B and 3.00 GB."
                return
            }
            localValidationError = null
            val wasBusy = isUploadActiveOrPaused
            LargePdfUploadManager.startUpload(
                context = context,
                request = PdfUploadStartRequest(
                    appId = targetAppId,
                    subjectId = subject.id,
                    unitId = unit.id,
                    topicId = topicId,
                    documentToReplace = documentToReplace,
                    title = title,
                    fileName = selectedFileName ?: "document_${System.currentTimeMillis()}.pdf",
                    fileUri = selectedFileUri!!,
                    fileSizeBytes = selectedFileSizeBytes,
                    isPublished = isPublishedDefault
                )
            )
            if (wasBusy) {
                Toast.makeText(context, "Added '$title' to FIFO upload queue.", Toast.LENGTH_SHORT).show()
                resetFormFields()
            }
        } else if (directPdfUrlInput.isNotBlank()) {
            // Case B: Direct URL entered
            if (isSavingDirectUrl) return
            val url = directPdfUrlInput.trim()
            if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
                localValidationError = "Enter a valid http(s):// PDF URL."
                return
            }
            val safeName = url.substringAfterLast('/').take(40).ifBlank { "online_document.pdf" }
            val uniqueId = System.currentTimeMillis()
            val dupCheck = PdfUploadMetricsCalculator.isDuplicateUpload(
                fingerprint = PdfUploadMetricsCalculator.buildUploadFingerprint(targetAppId, subject.id, unit.id, topicId, safeName, 0L),
                activeSession = uploadState.activeSession,
                existingDocuments = SampleData.pdfDocumentsState.toList(),
                appId = targetAppId,
                subjectId = subject.id,
                unitId = unit.id,
                topicId = topicId,
                safeFileName = safeName,
                sizeBytes = 0L,
                isReplacing = documentToReplace != null,
                queuedSessions = uploadState.queuedSessions
            )
            if (dupCheck.isDuplicate) {
                localValidationError = dupCheck.reason
                return
            }
            val docId = documentToReplace?.id ?: "pdf_${targetAppId}_${subject.id}_${unit.id}_${topicId.ifBlank { "unit" }}_$uniqueId"
            val pdfDoc = PdfDocumentModel(
                id = docId,
                appId = targetAppId,
                subjectId = subject.id,
                unitId = unit.id,
                topicId = topicId,
                title = title,
                fileName = safeName,
                pdfUrl = url,
                fileSizeBytes = 0L,
                isPublished = documentToReplace?.isPublished ?: isPublishedDefault,
                uploadedAt = documentToReplace?.uploadedAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                tenantId = targetTenantId,
                publicationStatus = if (documentToReplace?.isPublished ?: isPublishedDefault) "PUBLISHED" else "DRAFT"
            )

            coroutineScope.launch {
                isSavingDirectUrl = true
                localValidationError = null
                try {
                    val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                        context = context,
                        appId = targetAppId
                    )
                    if (authCheck.isFailure) {
                        localValidationError = authCheck.exceptionOrNull()?.message ?: "Firebase Admin authorization required."
                        return@launch
                    }
                    val saveResult = SampleData.savePdfDocumentAndAwait(pdfDoc)
                    if (saveResult.isSuccess) {
                        Toast.makeText(context, "PDF URL saved & synced to cloud!", Toast.LENGTH_SHORT).show()
                        resetFormFields()
                    } else {
                        localValidationError = "Failed to save PDF metadata: ${saveResult.exceptionOrNull()?.message ?: "Unknown error"}"
                    }
                } finally {
                    isSavingDirectUrl = false
                }
            }
        } else {
            localValidationError = "Please select a PDF file from device or enter a PDF URL."
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F4FB))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // =====================================================================
        // 1. HEADER HERO BANNER (Soft Pastel Peach-Mint)
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0E5)),
                border = BorderStroke(1.2.dp, Color(0xFFFECBA1)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFC2410C)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "PDF Document Management",
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = "Unit-Wise & Topic-Wise Online Study Material",
                                    color = Color(0xFF9A3412),
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFE7F9F1),
                            border = BorderStroke(1.dp, Color(0xFFA7E3CA))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF047857))
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Private Cloudflare R2",
                                    color = Color(0xFF065F46),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Text(
                        text = "Upload online PDF documents directly to an entire Unit or an individual Topic. PDFs are stored privately in Cloudflare R2 and served to authorized students.",
                        color = Color(0xFF334155),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }



        // =====================================================================
        // 2. HIERARCHY SELECTOR (APP -> SUBJECT -> UNIT -> OPTIONAL TOPIC)
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
                border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Select Target Location",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A)
                    )

                    // Step A: Target Application Selector
                    ExposedDropdownMenuBox(
                        expanded = appDropdownExpanded,
                        onExpandedChange = { appDropdownExpanded = !appDropdownExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = "${currentApp.name} (${currentApp.shortName})",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Application Tenant Context") },
                            leadingIcon = {
                                Icon(Icons.Default.Apps, contentDescription = null, tint = Color(0xFF2563EB))
                            },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = appDropdownExpanded) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color(0xFF0F172A),
                                unfocusedTextColor = Color(0xFF0F172A),
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color(0xFFF8FAFC),
                                focusedBorderColor = Color(0xFF2563EB),
                                unfocusedBorderColor = Color(0xFFCBD5E1)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )

                        ExposedDropdownMenu(
                            expanded = appDropdownExpanded,
                            onDismissRequest = { appDropdownExpanded = false },
                            modifier = Modifier.background(Color.White)
                        ) {
                            registeredApps.forEach { app ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${app.name} (${app.shortName})", fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                                    },
                                    onClick = {
                                        selectedAppId = app.id
                                        appDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Step B: Subject & Unit Selection Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Subject Dropdown
                        ExposedDropdownMenuBox(
                            expanded = subjectDropdownExpanded,
                            onExpandedChange = { subjectDropdownExpanded = !subjectDropdownExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedSubject?.name ?: "Select Subject",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Subject") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectDropdownExpanded) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color(0xFF0F172A),
                                    unfocusedTextColor = Color(0xFF0F172A),
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color(0xFFF8FAFC),
                                    focusedBorderColor = Color(0xFF2563EB),
                                    unfocusedBorderColor = Color(0xFFCBD5E1)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = subjectDropdownExpanded,
                                onDismissRequest = { subjectDropdownExpanded = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                availableSubjects.forEach { subj ->
                                    DropdownMenuItem(
                                        text = { Text(subj.name, color = Color(0xFF0F172A)) },
                                        onClick = {
                                            selectedSubjectId = subj.id
                                            subjectDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Unit Dropdown
                        ExposedDropdownMenuBox(
                            expanded = unitDropdownExpanded,
                            onExpandedChange = { unitDropdownExpanded = !unitDropdownExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedUnit?.let { "Unit ${it.unitNumber}: ${it.name}" } ?: "Select Unit",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Unit") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitDropdownExpanded) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color(0xFF0F172A),
                                    unfocusedTextColor = Color(0xFF0F172A),
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color(0xFFF8FAFC),
                                    focusedBorderColor = Color(0xFF2563EB),
                                    unfocusedBorderColor = Color(0xFFCBD5E1)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = unitDropdownExpanded,
                                onDismissRequest = { unitDropdownExpanded = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                availableUnits.forEach { unit ->
                                    DropdownMenuItem(
                                        text = { Text("Unit ${unit.unitNumber}: ${unit.name}", color = Color(0xFF0F172A)) },
                                        onClick = {
                                            selectedUnitId = unit.id
                                            unitDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Step C: Upload Level Scope (Unit-wise vs Topic-wise)
                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    Text(
                        text = "Upload Level Scope:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF475569)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Level 0: Unit Level
                        Surface(
                            onClick = { uploadLevelIndex = 0 },
                            shape = RoundedCornerShape(10.dp),
                            color = if (uploadLevelIndex == 0) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (uploadLevelIndex == 0) Color(0xFF2563EB) else Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = uploadLevelIndex == 0,
                                    onClick = { uploadLevelIndex = 0 },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF2563EB)),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Unit-wise PDF", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                                    Text("Entire unit study document", fontSize = 10.sp, color = Color(0xFF64748B))
                                }
                            }
                        }

                        // Level 1: Topic Level
                        Surface(
                            onClick = { uploadLevelIndex = 1 },
                            shape = RoundedCornerShape(10.dp),
                            color = if (uploadLevelIndex == 1) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (uploadLevelIndex == 1) Color(0xFF2563EB) else Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = uploadLevelIndex == 1,
                                    onClick = { uploadLevelIndex = 1 },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF2563EB)),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Topic-wise PDF", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                                    Text("Individual topic notes", fontSize = 10.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    }

                    // Step D: Topic Dropdown (visible when Topic-wise selected)
                    if (uploadLevelIndex == 1) {
                        ExposedDropdownMenuBox(
                            expanded = topicDropdownExpanded,
                            onExpandedChange = { topicDropdownExpanded = !topicDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedTopic?.name ?: "Select Target Topic",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Target Topic") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = topicDropdownExpanded) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color(0xFF0F172A),
                                    unfocusedTextColor = Color(0xFF0F172A),
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color(0xFFF8FAFC),
                                    focusedBorderColor = Color(0xFF2563EB),
                                    unfocusedBorderColor = Color(0xFFCBD5E1)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = topicDropdownExpanded,
                                onDismissRequest = { topicDropdownExpanded = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                availableTopics.forEach { topic ->
                                    DropdownMenuItem(
                                        text = { Text(topic.name, color = Color(0xFF0F172A)) },
                                        onClick = {
                                            selectedTopicId = topic.id
                                            topicDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

            // =====================================================================
            // 3. UPLOAD / REPLACE PDF SECTION
            // =====================================================================
            item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F9F1)),
                border = BorderStroke(1.dp, Color(0xFFA7E3CA)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                            text = if (documentToReplace != null) "2. Replace PDF: ${documentToReplace!!.title}" else "2. Upload PDF Document",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )

                        if (documentToReplace != null) {
                            TextButton(onClick = { documentToReplace = null }) {
                                Text("Cancel Replace", fontSize = 11.5.sp, color = Color(0xFFDC2626))
                            }
                        }
                    }

                    // Title Field
                    OutlinedTextField(
                        value = pdfTitleInput,
                        onValueChange = { pdfTitleInput = it },
                        label = { Text("PDF Document Title") },
                        placeholder = {
                            Text(
                                if (uploadLevelIndex == 0) "e.g. Unit 1 Complete Syllabus Guide"
                                else "e.g. Indus Valley Civilisation Detailed Notes"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color(0xFFF8FAFC),
                            focusedBorderColor = Color(0xFF2563EB),
                            unfocusedBorderColor = Color(0xFFCBD5E1)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )

                    // File Selection Box
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedFileName != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelectedFileValidPdf) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, if (isSelectedFileValidPdf) Color(0xFFBBF7D0) else Color(0xFFFECACA)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PictureAsPdf,
                                                contentDescription = null,
                                                tint = if (isSelectedFileValidPdf) Color(0xFFDC2626) else Color(0xFFEAB308),
                                                modifier = Modifier.size(28.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = selectedFileName ?: "Selected PDF",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp,
                                                    color = Color(0xFF0F172A),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val formattedSize = "${PdfUploadMetricsCalculator.formatByteSize(selectedFileSizeBytes)} (%,d bytes)".format(selectedFileSizeBytes)
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = formattedSize,
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF475569)
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = if (isSelectedFileValidPdf) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                                                    ) {
                                                        Text(
                                                            text = selectedFileMimeType ?: "application/pdf",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (isSelectedFileValidPdf) Color(0xFF166534) else Color(0xFF92400E),
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        IconButton(
                                            onClick = {
                                                selectedFileUri = null
                                                selectedFileName = null
                                                selectedFileSizeBytes = 0L
                                                localValidationError = null
                                            },
                                            enabled = !isValidatingSelection
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF64748B))
                                        }
                                    }
                                }
                            }

                            if (isValidatingSelection) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 18.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Inspecting PDF metadata"
                                    )
                                    Text("Inspecting selected PDF metadata safely...", fontSize = 11.5.sp, color = Color(0xFF0284C7))
                                }
                            }

                            Button(
                                onClick = {
                                    pdfPickerLauncher.launch(
                                        arrayOf("application/pdf", "application/octet-stream", "application/x-pdf", "*/*")
                                    )
                                },
                                enabled = !isValidatingSelection,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("select_pdf_button")
                            ) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (selectedFileName == null) {
                                        if (isUploadActiveOrPaused) "Pick Next PDF to Enqueue (Up to 3 GB)"
                                        else "Select PDF from Phone / Device (Up to 3 GB)"
                                    } else {
                                        "Choose Different PDF"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = "Streaming SAF upload • Max 3.00 GB • No preview generated during upload",
                                fontSize = 10.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }

                    // Alternative: Direct PDF URL
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE2E8F0))
                        Text(
                            text = " OR ENTER DIRECT URL ",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE2E8F0))
                    }

                    OutlinedTextField(
                        value = directPdfUrlInput,
                        onValueChange = { directPdfUrlInput = it },
                        label = { Text("Direct PDF URL (Optional)") },
                        placeholder = { Text("https://firebasestorage.googleapis.com/.../document.pdf") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color(0xFFF8FAFC),
                            focusedBorderColor = Color(0xFF2563EB),
                            unfocusedBorderColor = Color(0xFFCBD5E1)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )

                    // Publish Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF1F5F9))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Publish Immediately", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                            Text("When published, document is immediately readable by candidates.", fontSize = 10.5.sp, color = Color(0xFF64748B))
                        }
                        Switch(
                            checked = isPublishedDefault,
                            onCheckedChange = { isPublishedDefault = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF10B981),
                                checkedTrackColor = Color(0xFFD1FAE5)
                            )
                        )
                    }

                    // Lifecycle-Safe Upload Progress, Transfer Speed, ETA, Pause/Resume/Cancel Controls
                    val showProgressCard = uploadState.status == PdfUploadStatus.VALIDATING ||
                        uploadState.status == PdfUploadStatus.UPLOADING ||
                        uploadState.status == PdfUploadStatus.PAUSED ||
                        uploadState.status == PdfUploadStatus.VERIFYING_METADATA ||
                        uploadState.status == PdfUploadStatus.INTERRUPTED_RETRYABLE

                    if (showProgressCard) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                            modifier = Modifier.fillMaxWidth()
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
                                        text = uploadState.activeSession?.fileName ?: selectedFileName ?: "Uploading PDF...",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "%.1f%%".format(uploadState.progressPercent),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF1D4ED8)
                                    )
                                }

                                if (uploadState.status == PdfUploadStatus.VALIDATING || uploadState.status == PdfUploadStatus.VERIFYING_METADATA) {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = Color(0xFF2563EB)
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        progress = { (uploadState.progressPercent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = if (uploadState.status == PdfUploadStatus.PAUSED) Color(0xFFD97706) else Color(0xFF2563EB)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${uploadState.formattedTransferred} / ${uploadState.formattedTotal}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF1E3A8A)
                                    )
                                    Text(
                                        text = "Speed: ${uploadState.formattedSpeed} • ETA: ${uploadState.formattedEta}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF475569)
                                    )
                                }

                                uploadState.statusMessage?.let { msg ->
                                    Text(
                                        text = msg,
                                        fontSize = 11.sp,
                                        color = Color(0xFF2563EB)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (uploadState.status == PdfUploadStatus.UPLOADING) {
                                        OutlinedButton(
                                            onClick = { LargePdfUploadManager.pauseUpload(context) },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB45309)),
                                            border = BorderStroke(1.dp, Color(0xFFD97706)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(36.dp).testTag("pdf_pause_button")
                                        ) {
                                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Pause", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else if (uploadState.status == PdfUploadStatus.PAUSED || uploadState.status == PdfUploadStatus.INTERRUPTED_RETRYABLE) {
                                        Button(
                                            onClick = { LargePdfUploadManager.resumeUpload(context) },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(36.dp).testTag("pdf_resume_button")
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Resume", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            LargePdfUploadManager.cancelUpload(context)
                                            Toast.makeText(context, "Upload cancelled and session cleared", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(36.dp).testTag("pdf_cancel_button")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Cancel", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Error Message & Actionable Recovery Controls
                    val displayedError = localValidationError ?: uploadState.errorMessage
                    if (displayedError != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Default.Error,
                                        contentDescription = null,
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Upload Diagnostics & Resolution",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = Color(0xFF991B1B)
                                        )
                                        Text(
                                            text = displayedError,
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF7F1D1D),
                                            lineHeight = 15.sp
                                        )
                                    }
                                }

                                // Recover failed uploads by retrying them to private Cloudflare R2.
                                val canRetry = uploadState.activeSession != null || selectedFileUri != null
                                if (canRetry && localValidationError == null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (uploadState.activeSession != null) {
                                                    LargePdfUploadManager.retryUpload(context)
                                                } else {
                                                    executeUpload()
                                                }
                                            },
                                            enabled = !isUploadBusy,
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = Color(0xFF2563EB)
                                            ),
                                            border = BorderStroke(1.dp, Color(0xFF2563EB)),
                                            modifier = Modifier.weight(1f).testTag("pdf_retry_button")
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Retry Cloud Upload", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }

                                    }
                                }
                            }
                        }
                    }

                    // Pending Multi-File Upload Queue (FIFO controlled concurrency = 1)
                    if (uploadState.queuedSessions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth().testTag("pdf_upload_queue_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Pending Upload Queue (${uploadState.queuedSessions.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    TextButton(
                                        onClick = { LargePdfUploadManager.clearQueue(context) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("Clear Queue", fontSize = 11.sp, color = Color(0xFFDC2626))
                                    }
                                }
                                uploadState.queuedSessions.forEachIndexed { idx, queued ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "#${idx + 1} • ${queued.title}",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp,
                                                color = Color(0xFF0F172A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${queued.fileName} • ${PdfUploadMetricsCalculator.formatByteSize(queued.expectedSizeBytes)}",
                                                fontSize = 10.sp,
                                                color = Color(0xFF64748B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { LargePdfUploadManager.removeQueuedUpload(context, queued.sessionId) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove from queue", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Action Button (Upload & Save, or Enqueue when active)
                    val canSubmitNewFile = !isValidatingSelection && (selectedFileUri != null || directPdfUrlInput.isNotBlank())
                    Button(
                        onClick = { executeUpload() },
                        enabled = isAuthorizedAdmin && canSubmitNewFile,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isUploadActiveOrPaused) Color(0xFF0284C7) else Color(0xFF16A34A)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("upload_pdf_submit_button")
                    ) {
                        if (isUploadActiveOrPaused && selectedFileUri == null && directPdfUrlInput.isBlank()) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Uploading PDF"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uploadState.status == PdfUploadStatus.PAUSED) {
                                    "Upload Paused (%.1f%%)".format(uploadState.progressPercent)
                                } else {
                                    "Uploading PDF (%.1f%%)...".format(uploadState.progressPercent)
                                },
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isUploadActiveOrPaused && selectedFileUri != null -> "Add to Upload Queue (${uploadState.pendingQueueCount + 1})"
                                    documentToReplace != null -> "Save Replaced PDF"
                                    else -> "Upload & Publish PDF"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 4. EXISTING PDF DOCUMENTS LIST
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                            text = "3. Uploaded PDFs (${filteredPdfs.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )

                        // Filter Chips
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("ALL" to "All", "UNIT" to "Unit", "TOPIC" to "Topic").forEach { (fKey, fLabel) ->
                                val isSel = listFilter == fKey
                                Surface(
                                    onClick = { listFilter = fKey },
                                    shape = RoundedCornerShape(50),
                                    color = if (isSel) Color(0xFF2563EB) else Color(0xFFF1F5F9),
                                    border = BorderStroke(1.dp, if (isSel) Color(0xFF2563EB) else Color(0xFFCBD5E1))
                                ) {
                                    Text(
                                        text = fLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else Color(0xFF475569),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (filteredPdfs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("No PDF documents uploaded for this Unit/Topic yet.", fontSize = 12.sp, color = Color(0xFF64748B))
                                Text("Select a PDF above to upload online.", fontSize = 11.sp, color = Color(0xFF94A3B8))
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            filteredPdfs.forEach { pdfDoc ->
                                AdminPdfDocumentCard(
                                    pdfDoc = pdfDoc,
                                    onPreview = {
                                        if (isUploadActiveOrPaused) {
                                            Toast.makeText(
                                                context,
                                                "PDF preview is disabled while an upload is active or paused to keep transfers smooth.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            previewDocument = pdfDoc
                                        }
                                    },
                                    onReplace = {
                                        documentToReplace = pdfDoc
                                        pdfTitleInput = pdfDoc.title
                                        directPdfUrlInput = pdfDoc.pdfUrl
                                        uploadLevelIndex = if (pdfDoc.isTopicLevel) 1 else 0
                                        selectedTopicId = pdfDoc.topicId.ifBlank { availableTopics.firstOrNull()?.id }
                                    },
                                    onTogglePublish = {
                                        if (com.example.util.AdminSessionManager.checkPermissionOrNotify(context, "Publish/Unpublish PDF")) {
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

    // =========================================================================
    // MODAL DIALOGS: PREVIEW & DELETE CONFIRMATION
    // =========================================================================

    // Full-Screen In-App Live PDF Preview Dialog
    previewDocument?.let { doc ->
        Dialog(
            onDismissRequest = { previewDocument = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF020617)
            ) {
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

    // Delete Confirmation Dialog
    documentToDelete?.let { doc ->
        AlertDialog(
        onDismissRequest = { if (!isMovingPdfToTrash) documentToDelete = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "Delete PDF Document?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFF0F172A)
                )
            },
            text = {
                Text(
                    text = "Move '${doc.title}' to Trash? Candidates will no longer see this document. You can restore it later from the Admin Panel Trash.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF475569)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!com.example.util.AdminSessionManager.checkPermissionOrNotify(context, "Move PDF to Trash")) return@Button
                        isMovingPdfToTrash = true
                        coroutineScope.launch {
                            try {
                                AdminContentLifecycleService.moveFileToTrash(
                                    appId = doc.appId.ifBlank { selectedAppId },
                                    fileType = "PDF",
                                    resourceId = doc.id
                                )
                                SampleData.removePdfDocumentFromLocalState(doc.id)
                                Toast.makeText(context, "PDF moved to Trash", Toast.LENGTH_SHORT).show()
                                documentToDelete = null
                            } catch (error: Exception) {
                                val message = error.message ?: "PDF could not be moved to Trash."
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            } finally {
                                isMovingPdfToTrash = false
                            }
                        }
                    },
                    enabled = !isMovingPdfToTrash,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (isMovingPdfToTrash) "Moving..." else "Move to Trash", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { if (!isMovingPdfToTrash) documentToDelete = null },
                    enabled = !isMovingPdfToTrash,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                ) {
                    Text("Cancel", color = Color(0xFF475569))
                }
            }
        )
    }
}

/**
 * Compact, high-clarity PDF Document Card item for Admin list.
 */
@Composable
private fun AdminPdfDocumentCard(
    pdfDoc: PdfDocumentModel,
    onPreview: () -> Unit,
    onReplace: () -> Unit,
    onTogglePublish: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
    val formattedDate = remember(pdfDoc.uploadedAt) {
        dateFormat.format(Date(pdfDoc.uploadedAt))
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Level Tag + Published Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Level badge
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (pdfDoc.isUnitLevel) Color(0xFFFEF3C7) else Color(0xFFE0F2FE),
                        border = BorderStroke(1.dp, if (pdfDoc.isUnitLevel) Color(0xFFFDE68A) else Color(0xFFBAE6FD))
                    ) {
                        Text(
                            text = if (pdfDoc.isUnitLevel) "UNIT-WISE PDF" else "TOPIC-WISE PDF",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = if (pdfDoc.isUnitLevel) Color(0xFFB45309) else Color(0xFF0369A1),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    // Published status
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (pdfDoc.isPublished) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (pdfDoc.isPublished) Color(0xFF86EFAC) else Color(0xFFCBD5E1))
                    ) {
                        Text(
                            text = if (pdfDoc.isPublished) "PUBLISHED" else "UNPUBLISHED",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pdfDoc.isPublished) Color(0xFF15803D) else Color(0xFF64748B),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    // Storage Origin badge
                    val isCloud = pdfDoc.pdfUrl.startsWith("http", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (isCloud) Color(0xFFF3E8FF) else Color(0xFFCCFBF1),
                        border = BorderStroke(1.dp, if (isCloud) Color(0xFFD8B4FE) else Color(0xFF99F6E4))
                    ) {
                        Text(
                            text = if (isCloud) "CLOUD" else "LOCAL",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCloud) Color(0xFF7E22CE) else Color(0xFF0F766E),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                // Publish Switch
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (pdfDoc.isPublished) "Live" else "Draft",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (pdfDoc.isPublished) Color(0xFF16A34A) else Color(0xFF64748B)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = pdfDoc.isPublished,
                        onCheckedChange = { onTogglePublish() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF10B981),
                            checkedTrackColor = Color(0xFFD1FAE5)
                        )
                    )
                }
            }

            // Document Title & File Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFEE2E2)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pdfDoc.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "File: ${pdfDoc.fileName} • ${pdfDoc.formattedFileSize}",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )
                    Text(
                        text = "Uploaded: $formattedDate",
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0))

            // Action Buttons Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Preview Button
                OutlinedButton(
                    onClick = onPreview,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2563EB)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Replace Button
                    OutlinedButton(
                        onClick = onReplace,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF0284C7)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF0284C7)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Replace", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    // Delete Button
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626))
                    }
                }
            }
        }
    }
}

