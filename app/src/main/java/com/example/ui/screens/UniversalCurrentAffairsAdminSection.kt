package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.util.AdminFirebaseAuthManager
import com.example.util.UniversalCurrentAffairsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * UNIVERSAL COMMON MONTHLY CURRENT AFFAIRS ADMIN MODULE
 *
 * Provides centralized single-JSON multilingual Current Affairs management across all connected
 * Android and Web applications:
 * 1. Admin Dashboard (Total months, questions, languages, registered apps, existing Medium Codes,
 *    missing translations, published versions, last upload date, last publication status)
 * 2. Existing App Medium Mapping Inspector (TM -> te-IN, EM -> en-IN, HM -> hi-IN, + all regional mediums)
 * 3. One Common Multilingual JSON Upload, Validation, Language-wise Preview (Telugu, English, Hindi, etc.),
 *    Publish, and Update Existing Month
 * 4. Missing Translation Tracker & Single-Language Non-Destructive Patcher
 * 5. Upload Version History & 1-Click Rollback
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalCurrentAffairsAdminSection() {
    val context = LocalContext.current
    val compilations = UniversalCurrentAffairsManager.universalCompilationsState
    val versionHistory = UniversalCurrentAffairsManager.versionHistoryState
    val missingTranslations = UniversalCurrentAffairsManager.missingTranslationsState
    val lastUploadDate by UniversalCurrentAffairsManager.lastUploadDateState
    val lastPubStatus by UniversalCurrentAffairsManager.lastPublicationStatusState
    val registeredApps = SampleData.appsListState

    val scope = rememberCoroutineScope()
    var activeSubTab by remember { mutableStateOf(0) } // 0: Upload/Validate/Publish, 1: Preview by Medium, 2: Missing Translations, 3: Version History & Rollback, 4: Medium Registry

    var jsonInput by remember {
        mutableStateOf(UniversalCurrentAffairsManager.getSampleUniversalMultilingualJson("October", 2026))
    }
    var targetMonth by remember { mutableStateOf("October") }
    var targetYear by remember { mutableStateOf("2026") }
    var validationReport by remember {
        mutableStateOf<UniversalCurrentAffairsManager.ValidationReport?>(null)
    }

    LaunchedEffect(Unit) {
        if (validationReport == null) {
            val initialInput = jsonInput
            val report = withContext(Dispatchers.Default) {
                UniversalCurrentAffairsManager.validateUniversalJson(initialInput, "October", 2026)
            }
            validationReport = report
        }
    }

    // Preview state
    var selectedPreviewMonthId by remember {
        mutableStateOf(compilations.firstOrNull()?.id ?: "ca-October-2026")
    }
    var selectedPreviewMediumCode by remember { mutableStateOf("TM") } // Default Telugu Medium preview

    // Missing translation patch state
    var patchMonth by remember { mutableStateOf("October") }
    var patchYear by remember { mutableStateOf("2026") }
    var patchMediumCode by remember { mutableStateOf("TM") }
    var patchQuestionId by remember { mutableStateOf("OCT26-001") }
    var patchQuestionText by remember { mutableStateOf("") }
    var patchOptionA by remember { mutableStateOf("") }
    var patchOptionB by remember { mutableStateOf("") }
    var patchOptionC by remember { mutableStateOf("") }
    var patchOptionD by remember { mutableStateOf("") }
    var patchExplanation by remember { mutableStateOf("") }

    // Confirmation dialog before overwriting an existing month
    var pendingOverwriteCompilation by remember {
        mutableStateOf<UniversalCurrentAffairsManager.UniversalMonthlyCompilation?>(null)
    }
    var reviewingCaUrl by remember { mutableStateOf<com.example.model.WebUrlContentModel?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { inputStream ->
                            BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { reader ->
                                reader.readText()
                            }.trimStart('\uFEFF')
                        } ?: throw IllegalStateException("Unable to read selected JSON file.")
                    }
                    jsonInput = content
                    val report = withContext(Dispatchers.Default) {
                        UniversalCurrentAffairsManager.validateUniversalJson(
                            jsonString = content,
                            fallbackMonth = targetMonth,
                            fallbackYear = targetYear.toIntOrNull() ?: 2026
                        )
                    }
                    validationReport = report
                    targetMonth = report.month
                    targetYear = report.year.toString()
                    Toast.makeText(context, "Multilingual JSON loaded and validated!", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "Failed to read file: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val totalMonths = compilations.size
    val totalUniversalQuestions = compilations.sumOf { it.questions.size }
    val allAvailableLanguages = compilations.flatMap { it.supportedLanguages }.distinct()
    val detectedMediumsInApps = remember(registeredApps.size) {
        registeredApps.map { UniversalCurrentAffairsManager.detectAppMedium(it) }
            .distinctBy { it.mediumCode }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.5.dp, Color(0xFF6366F1)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .testTag("universal_ca_admin_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF4338CA))
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFFFD700).copy(alpha = 0.2f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Public,
                                        contentDescription = "Universal Multilingual CA",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "UNIVERSAL COMMON MONTHLY CURRENT AFFAIRS",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Single Multilingual JSON Upload • Automatic Medium Resolution Across All Apps",
                                    color = Color(0xFFC7D2FE),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF10B981)
                        ) {
                            Text(
                                text = "SCHEMA v2.0",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 10. ADMIN DASHBOARD METRICS GRID
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminMetricPill("Uploaded Months", "$totalMonths", Color(0xFF38BDF8))
                        AdminMetricPill("Total Questions", "$totalUniversalQuestions MCQs", Color(0xFF34D399))
                        AdminMetricPill("Languages", allAvailableLanguages.joinToString(", ").ifBlank { "en-IN, te-IN, hi-IN" }, Color(0xFFA78BFA))
                        AdminMetricPill("Registered Apps", "${registeredApps.size} Apps", Color(0xFFFBBF24))
                        AdminMetricPill("Medium Codes", "${detectedMediumsInApps.size} (${detectedMediumsInApps.take(4).joinToString("/") { it.mediumCode }})", Color(0xFFF472B6))
                        AdminMetricPill(
                            "Missing Translations",
                            "${missingTranslations.size}",
                            if (missingTranslations.isEmpty()) Color(0xFF34D399) else Color(0xFFF87171)
                        )
                        AdminMetricPill("Published Versions", "${versionHistory.size}", Color(0xFF60A5FA))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Last Upload: $lastUploadDate",
                            color = Color(0xFFE0E7FF),
                            fontSize = 10.5.sp
                        )
                        Text(
                            text = "Status: $lastPubStatus",
                            color = Color(0xFF6EE7B7),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Navigation Tabs for Universal CA Management
            ScrollableTabRow(
                selectedTabIndex = activeSubTab,
                containerColor = Color(0xFFF8FAFC),
                contentColor = Color(0xFF1E1B4B),
                edgePadding = 8.dp
            ) {
                val tabs = listOf(
                    "1. Upload & Validate JSON",
                    "2. Medium Preview (TM/EM/HM)",
                    "3. Missing Translations (${missingTranslations.size})",
                    "4. Version History & Rollback (${versionHistory.size})",
                    "5. App Medium Mapping (${registeredApps.size})",
                    "6. PDFs & Website URLs (All Apps)"
                )
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = activeSubTab == idx,
                        onClick = { activeSubTab = idx },
                        text = {
                            Text(
                                text = title,
                                fontSize = 11.5.sp,
                                fontWeight = if (activeSubTab == idx) FontWeight.Black else FontWeight.SemiBold
                            )
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeSubTab) {
                    // =========================================================
                    // TAB 0: ONE COMMON MULTILINGUAL JSON UPLOAD, VALIDATE & PUBLISH
                    // =========================================================
                    0 -> {
                        Text(
                            text = "One Common Multilingual JSON Upload (Schema v2.0)",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Upload once. Every connected Android & Web application automatically displays Current Affairs in its assigned Medium (TM → te-IN, EM → en-IN, HM → hi-IN, etc.).",
                            fontSize = 11.5.sp,
                            color = Color(0xFF475569)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { filePickerLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("universal_ca_upload_file_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = "Upload JSON File", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upload JSON File", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val sample = UniversalCurrentAffairsManager.getUploadedOct2026RepairedSampleJson()
                                        jsonInput = sample
                                        validationReport = withContext(Dispatchers.Default) {
                                            UniversalCurrentAffairsManager.validateUniversalJson(sample, "October", 2026)
                                        }
                                        Toast.makeText(context, "Loaded Repaired Oct 2026 Sample JSON (8 Qs / 12 Sections Valid)", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("universal_ca_load_sample_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.CheckCircleOutline, contentDescription = "Load Repaired Oct 2026 JSON", modifier = Modifier.size(16.dp), tint = Color(0xFF059669))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Oct 2026 (Repaired)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val rawSample = UniversalCurrentAffairsManager.getUploadedOct2026RawSampleJson()
                                        jsonInput = rawSample
                                        validationReport = withContext(Dispatchers.Default) {
                                            UniversalCurrentAffairsManager.validateUniversalJson(rawSample, "October", 2026)
                                        }
                                        Toast.makeText(context, "Loaded Raw Oct 2026 JSON — See Q8 (OCT26-S008) Validation Errors Below", Toast.LENGTH_LONG).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("universal_ca_load_raw_sample_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFEF4444))
                            ) {
                                Icon(Icons.Default.BugReport, contentDescription = "Test Raw Oct 2026 JSON", modifier = Modifier.size(16.dp), tint = Color(0xFFDC2626))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Test Raw (Q8 Err)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                            }
                        }

                        OutlinedTextField(
                            value = jsonInput,
                            onValueChange = { jsonInput = it },
                            label = { Text("Universal Multilingual Current Affairs JSON (schema_version 2.0)") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 260.dp)
                                .testTag("universal_ca_json_input"),
                            textStyle = LocalTextStyle.current.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                        )

                        // Action Buttons Row: Validate, Preview, Publish / Update Month
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val inputSnap = jsonInput
                                    val mSnap = targetMonth
                                    val ySnap = targetYear.toIntOrNull() ?: 2026
                                    scope.launch {
                                        val report = withContext(Dispatchers.Default) {
                                            UniversalCurrentAffairsManager.validateUniversalJson(
                                                jsonString = inputSnap,
                                                fallbackMonth = mSnap,
                                                fallbackYear = ySnap
                                            )
                                        }
                                        validationReport = report
                                        targetMonth = report.month
                                        targetYear = report.year.toString()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("universal_ca_validate_button")
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = "Validate JSON", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Validate JSON", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    val inputSnap = jsonInput
                                    val mSnap = targetMonth
                                    val ySnap = targetYear.toIntOrNull() ?: 2026
                                    scope.launch {
                                        val report = withContext(Dispatchers.Default) {
                                            UniversalCurrentAffairsManager.validateUniversalJson(
                                                jsonString = inputSnap,
                                                fallbackMonth = mSnap,
                                                fallbackYear = ySnap
                                            )
                                        }
                                        validationReport = report
                                        activeSubTab = 1
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("universal_ca_preview_button")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = "Preview JSON", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Preview JSON", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    val inputSnap = jsonInput
                                    val mSnap = targetMonth
                                    val ySnap = targetYear.toIntOrNull() ?: 2026
                                    scope.launch {
                                        val report = withContext(Dispatchers.Default) {
                                            UniversalCurrentAffairsManager.validateUniversalJson(
                                                jsonString = inputSnap,
                                                fallbackMonth = mSnap,
                                                fallbackYear = ySnap
                                            )
                                        }
                                        validationReport = report
                                        if (!report.isValid || report.parsedCompilation == null) {
                                            Toast.makeText(
                                                context,
                                                "Cannot publish invalid JSON. Fix ${report.errors.size} validation error(s) first.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            val comp = report.parsedCompilation
                                            val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                                context = context,
                                                appId = SampleData.currentActiveAppId.value
                                            )
                                            if (authCheck.isFailure) {
                                                Toast.makeText(
                                                    context,
                                                    authCheck.exceptionOrNull()?.message ?: "Administrator authentication required.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                return@launch
                                            }
                                            val exists = compilations.any {
                                                it.month.equals(comp.month, ignoreCase = true) && it.year == comp.year
                                            }
                                            if (exists) {
                                                pendingOverwriteCompilation = comp
                                            } else {
                                                val res = UniversalCurrentAffairsManager.publishUniversalCompilationAndAwait(
                                                    compilation = comp,
                                                    actionType = "INITIAL_PUBLISH"
                                                )
                                                res.onSuccess { published ->
                                                    selectedPreviewMonthId = published.id
                                                    Toast.makeText(
                                                        context,
                                                        "Published ${published.month} ${published.year} (${published.questions.size} MCQs in ${published.supportedLanguages.joinToString(", ")}) to all connected apps!",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        "Publish failed: ${err.message}",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("universal_ca_publish_button")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = "Publish", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Publish / Update", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Validation Report Panel
                        validationReport?.let { report ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (report.isValid) Color(0xFFECFDF5) else Color(0xFFFEF2F2),
                                border = BorderStroke(
                                    1.dp,
                                    if (report.isValid) Color(0xFF10B981) else Color(0xFFEF4444)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (report.isValid) Icons.Default.CheckCircle else Icons.Default.Error,
                                            contentDescription = null,
                                            tint = if (report.isValid) Color(0xFF059669) else Color(0xFFDC2626),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (report.isValid) {
                                                "JSON VALIDATION PASSED • Ready to Publish (${report.month} ${report.year})"
                                            } else {
                                                "JSON VALIDATION FAILED (${report.errors.size} Error(s)) • Publishing Blocked"
                                            },
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.5.sp,
                                            color = if (report.isValid) Color(0xFF065F46) else Color(0xFF991B1B)
                                        )
                                    }

                                    Text(
                                        text = "Schema: v${report.schemaVersion} | Questions: ${report.parsedQuestionCount} | Languages: ${report.supportedLanguages.joinToString(", ")} | Categories: ${report.categories.joinToString(", ")}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF334155),
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    Text(
                                        text = "✓ Structure Checked  ✓ Question IDs & Duplicates Checked  ✓ 4 Options (A–D) Checked  ✓ Correct Answers Checked  ✓ Explanations Checked  ✓ Source References Checked",
                                        fontSize = 10.5.sp,
                                        color = if (report.isValid) Color(0xFF047857) else Color(0xFF64748B)
                                    )

                                    if (report.errors.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        report.errors.take(6).forEach { err ->
                                            Text(
                                                text = "• $err",
                                                fontSize = 11.sp,
                                                color = Color(0xFFB91C1C),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    if (report.warnings.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        report.warnings.take(4).forEach { warn ->
                                            Text(
                                                text = "⚠ $warn",
                                                fontSize = 11.sp,
                                                color = Color(0xFFB45309),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // =========================================================
                    // TAB 1: LANGUAGE-WISE / MEDIUM-WISE PREVIEW (TM, EM, HM, etc.)
                    // =========================================================
                    1 -> {
                        val activeComp = validationReport?.parsedCompilation
                            ?: compilations.find { it.id == selectedPreviewMonthId }
                            ?: compilations.firstOrNull()

                        Text(
                            text = "Language-wise & Medium-wise Content Preview",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Preview how each connected application displays questions in its assigned Medium. Option keys (A, B, C, D) and correct_option remain identical across all languages.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF475569)
                        )

                        // Month Selector Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            compilations.forEach { comp ->
                                FilterChip(
                                    selected = selectedPreviewMonthId == comp.id,
                                    onClick = {
                                        selectedPreviewMonthId = comp.id
                                        validationReport = null
                                    },
                                    label = {
                                        Text("${comp.month} ${comp.year} (v${comp.version})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                )
                            }
                        }

                        // Medium Preview Selector (TM -> te-IN, EM -> en-IN, HM -> hi-IN, + Other Mediums)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UniversalCurrentAffairsManager.MEDIUM_REGISTRY.forEach { mInfo ->
                                val isSelected = selectedPreviewMediumCode == mInfo.mediumCode
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedPreviewMediumCode = mInfo.mediumCode },
                                    label = {
                                        Text(
                                            text = "${mInfo.languageName} Preview (${mInfo.mediumCode} → ${mInfo.bcp47Code})",
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium
                                        )
                                    }
                                )
                            }
                        }

                        if (activeComp != null) {
                            val selectedMediumInfo = UniversalCurrentAffairsManager.resolveMediumMapping(selectedPreviewMediumCode)
                            val previewResolution = UniversalCurrentAffairsManager.resolveCompilationForBcp47(
                                compilation = activeComp,
                                bcp47Code = selectedMediumInfo.bcp47Code
                            )

                            // Live App Medium Test Switcher Bar
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFEEF2FF),
                                border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Previewing: ${selectedMediumInfo.mediumName} (${selectedMediumInfo.mediumCode} → ${selectedMediumInfo.bcp47Code})",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.sp,
                                            color = Color(0xFF1E1B4B)
                                        )
                                        Text(
                                            text = "Available: ${previewResolution.availableQuestionsForMedium.size}/${previewResolution.totalQuestionsInMonth} MCQs | Missing: ${previewResolution.missingQuestionIdsForMedium.size}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF4338CA)
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            val matchingApp = registeredApps.firstOrNull {
                                                UniversalCurrentAffairsManager.detectAppMedium(it).mediumCode == selectedMediumInfo.mediumCode
                                            }
                                            if (matchingApp != null) {
                                                SampleData.currentActiveAppId.value = matchingApp.id
                                                Toast.makeText(
                                                    context,
                                                    "Switched active app to ${matchingApp.shortName} (${selectedMediumInfo.mediumCode} -> ${selectedMediumInfo.bcp47Code})",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                val current = SampleData.getActiveApp()
                                                val idx = registeredApps.indexOfFirst { it.id == current.id }
                                                if (idx != -1) {
                                                    registeredApps[idx] = current.copy(
                                                        medium = selectedMediumInfo.languageName,
                                                        languageCode = selectedMediumInfo.shortLangCode
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        "Set active app Medium to ${selectedMediumInfo.mediumCode} (${selectedMediumInfo.bcp47Code})",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Test in Student App", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (previewResolution.unavailableReasonMessage != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Missing Translation Behaviour (No Language Substitution)",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.sp,
                                            color = Color(0xFF991B1B)
                                        )
                                        Text(
                                            text = previewResolution.unavailableReasonMessage,
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF7F1D1D)
                                        )
                                    }
                                }
                            }

                            // Show preview cards for the first 3 questions in the selected Medium
                            previewResolution.availableQuestionsForMedium.take(3).forEachIndexed { idx, q ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Q${idx + 1} • ${q.topicId} (${q.source ?: "PIB"})",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = Color(0xFF4F46E5)
                                            )
                                            Text(
                                                text = "Correct: Option ${q.correctOption}",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 11.sp,
                                                color = Color(0xFF059669)
                                            )
                                        }
                                        Text(
                                            text = q.questionText,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        q.options.forEach { (k, v) ->
                                            val isAns = k == q.correctOption
                                            Text(
                                                text = "($k) $v",
                                                fontSize = 11.5.sp,
                                                fontWeight = if (isAns) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isAns) Color(0xFF047857) else Color(0xFF334155)
                                            )
                                        }
                                        if (!q.explanation.isNullOrBlank()) {
                                            Text(
                                                text = "Explanation: ${q.explanation}",
                                                fontSize = 11.sp,
                                                color = Color(0xFF475569)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // =========================================================
                    // TAB 2: MISSING TRANSLATION REGISTRY & NON-DESTRUCTIVE UPDATER
                    // =========================================================
                    2 -> {
                        Text(
                            text = "Missing Translations Audit & Single-Language Patcher",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Upload or update a missing translation for any Medium and publish it without altering other language versions.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF475569)
                        )

                        if (missingTranslations.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(1.dp, Color(0xFF10B981)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF059669))
                                    Text(
                                        text = "100% Translation Coverage across TM (te-IN), EM (en-IN), and HM (hi-IN) for all published months!",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color(0xFF065F46)
                                    )
                                }
                            }
                        } else {
                            missingTranslations.forEach { rec ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${rec.month} ${rec.year} • Question: ${rec.questionId} • Missing: ${rec.mediumCode} (${rec.missingBcp47Code})",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 11.5.sp,
                                                color = Color(0xFF991B1B)
                                            )
                                            Text(
                                                text = "Affected: ${rec.affectedAppCount} ${rec.languageName} App(s) (${rec.sampleAffectedApps.joinToString(", ")})",
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF7F1D1D)
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                patchMonth = rec.month
                                                patchYear = rec.year.toString()
                                                patchMediumCode = rec.mediumCode
                                                if (!rec.questionId.startsWith("ALL")) {
                                                    patchQuestionId = rec.questionId
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Fill Patch", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // Non-Destructive Single-Question / Single-Language Updater Form
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Update / Add Single Medium Translation (Preserves Other Languages)",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF1E293B)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = patchMonth,
                                        onValueChange = { patchMonth = it },
                                        label = { Text("Month") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = patchYear,
                                        onValueChange = { patchYear = it },
                                        label = { Text("Year") },
                                        modifier = Modifier.weight(0.8f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = patchMediumCode,
                                        onValueChange = { patchMediumCode = it },
                                        label = { Text("Medium / BCP47") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = patchQuestionId,
                                        onValueChange = { patchQuestionId = it },
                                        label = { Text("Question ID") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                                OutlinedTextField(
                                    value = patchQuestionText,
                                    onValueChange = { patchQuestionText = it },
                                    label = { Text("Translated Question Text") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = patchOptionA,
                                        onValueChange = { patchOptionA = it },
                                        label = { Text("Option A") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = patchOptionB,
                                        onValueChange = { patchOptionB = it },
                                        label = { Text("Option B") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = patchOptionC,
                                        onValueChange = { patchOptionC = it },
                                        label = { Text("Option C") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = patchOptionD,
                                        onValueChange = { patchOptionD = it },
                                        label = { Text("Option D") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                                OutlinedTextField(
                                    value = patchExplanation,
                                    onValueChange = { patchExplanation = it },
                                    label = { Text("Translated Explanation") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        val bcp47 = UniversalCurrentAffairsManager.resolveMediumMapping(patchMediumCode).bcp47Code
                                        if (patchQuestionText.isBlank() || patchOptionA.isBlank() || patchOptionB.isBlank() ||
                                            patchOptionC.isBlank() || patchOptionD.isBlank() || patchExplanation.isBlank()
                                        ) {
                                            Toast.makeText(
                                                context,
                                                "All fields (Question, Options A-D, Explanation) are required.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            val trans = UniversalCurrentAffairsManager.UniversalQuestionTranslation(
                                                bcp47Code = bcp47,
                                                question = patchQuestionText.trim(),
                                                options = linkedMapOf(
                                                    "A" to patchOptionA.trim(),
                                                    "B" to patchOptionB.trim(),
                                                    "C" to patchOptionC.trim(),
                                                    "D" to patchOptionD.trim()
                                                ),
                                                explanation = patchExplanation.trim()
                                            )
                                            scope.launch {
                                                val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                                    context = context,
                                                    appId = SampleData.currentActiveAppId.value
                                                )
                                                if (authCheck.isFailure) {
                                                    Toast.makeText(
                                                        context,
                                                        authCheck.exceptionOrNull()?.message ?: "Administrator authentication required.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    return@launch
                                                }
                                                val res = UniversalCurrentAffairsManager.updateMissingTranslationForMonthAndAwait(
                                                    month = patchMonth.trim(),
                                                    year = patchYear.toIntOrNull() ?: 2026,
                                                    bcp47LanguageCode = bcp47,
                                                    questionTranslations = mapOf(patchQuestionId.trim() to trans)
                                                )
                                                res.onSuccess {
                                                    Toast.makeText(
                                                        context,
                                                        "Published $bcp47 translation for $patchQuestionId without altering other languages!",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, "Update failed: ${err.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Publish Single-Language Translation Patch", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // =========================================================
                    // TAB 3: UPLOAD VERSION HISTORY & 1-CLICK ROLLBACK
                    // =========================================================
                    3 -> {
                        Text(
                            text = "Upload History & Version Rollback",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Every publish or update automatically creates a version backup. Roll back to any previous version with 1 click.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF475569)
                        )

                        versionHistory.forEach { snap ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${snap.month} ${snap.year} • v${snap.versionNumber} (${snap.actionType})",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = snap.summary,
                                            fontSize = 11.sp,
                                            color = Color(0xFF334155)
                                        )
                                        Text(
                                            text = "Questions: ${snap.questionCount} | Languages: ${snap.supportedLanguages.joinToString(", ")} | Saved: ${snap.createdAt}",
                                            fontSize = 10.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                                    context = context,
                                                    appId = SampleData.currentActiveAppId.value
                                                )
                                                if (authCheck.isFailure) {
                                                    Toast.makeText(
                                                        context,
                                                        authCheck.exceptionOrNull()?.message ?: "Administrator authentication required.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    return@launch
                                                }
                                                val result = UniversalCurrentAffairsManager.rollbackToVersionAndAwait(snap.versionId)
                                                result.onSuccess { restored ->
                                                    Toast.makeText(
                                                        context,
                                                        "Rolled back ${restored.month} ${restored.year} to v${snap.versionNumber}!",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, "Rollback failed: ${err.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                        border = BorderStroke(1.dp, Color(0xFFDC2626))
                                    ) {
                                        Icon(Icons.Default.History, contentDescription = "Rollback", modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Rollback", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // =========================================================
                    // TAB 4: EXISTING APP MEDIUM MAPPING REGISTRY
                    // =========================================================
                    4 -> {
                        Text(
                            text = "Existing App Registry Medium Mapping (${registeredApps.size} Connected Apps)",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "All existing Medium Codes are mapped to canonical BCP-47 language tags without renaming any application or creating duplicate Medium Codes.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF475569)
                        )

                        UniversalCurrentAffairsManager.MEDIUM_REGISTRY.forEach { mInfo ->
                            val countForMedium = registeredApps.count {
                                UniversalCurrentAffairsManager.detectAppMedium(it).mediumCode == mInfo.mediumCode
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFF312E81)
                                        ) {
                                            Text(
                                                text = "${mInfo.mediumCode} → ${mInfo.bcp47Code}",
                                                color = Color.White,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 10.5.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "${mInfo.mediumName} (${mInfo.nativeName})",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                            Text(
                                                text = "ISO: ${mInfo.shortLangCode} • JSON Key: translations[\"${mInfo.bcp47Code}\"]",
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "$countForMedium App(s)",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp,
                                        color = Color(0xFF059669)
                                    )
                                }
                            }
                        }
                    }

                    // =========================================================
                    // TAB 5: INDEPENDENT CURRENT AFFAIRS PDF & WEBSITE URLS
                    // =========================================================
                    5 -> {
                        var caUrlTitle by remember { mutableStateOf("") }
                        var caUrlInput by remember { mutableStateOf("") }
                        var caPdfTitle by remember { mutableStateOf("") }
                        var caPdfUrlInput by remember { mutableStateOf("") }

                        Text(
                            text = "Current Affairs Independent PDF & Website URL Integration",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Special Exception: Current Affairs supports JSON, PDF, and Website URLs across all Exam Apps independently of each exam app's Subject → Unit → Topic content-source model.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF475569)
                        )

                        // External Website URL Card for Current Affairs
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Add Current Affairs Website URL (All Exam Apps)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF0F172A)
                                )
                                OutlinedTextField(
                                    value = caUrlTitle,
                                    onValueChange = { caUrlTitle = it },
                                    label = { Text("Resource Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = caUrlInput,
                                    onValueChange = { caUrlInput = it },
                                    label = { Text("Paste Website URL (https://...)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ca_independent_url_input")
                                )
                                Button(
                                    onClick = {
                                        val res = UniversalCurrentAffairsManager.saveCurrentAffairsWebsiteUrl(
                                            appId = "ALL",
                                            monthId = "ca-$targetMonth-$targetYear",
                                            title = caUrlTitle,
                                            rawUrl = caUrlInput
                                        )
                                        res.onSuccess { saved ->
                                            caUrlTitle = ""
                                            caUrlInput = ""
                                            Toast.makeText(
                                                context,
                                                "Saved Current Affairs Website URL (${saved.sourceHost})!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "Invalid URL",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ca_independent_save_url_button")
                                ) {
                                    Text("Save Current Affairs Website URL", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // PDF Document Card for Current Affairs
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Attach Current Affairs PDF Document (All Exam Apps)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF0F172A)
                                )
                                OutlinedTextField(
                                    value = caPdfTitle,
                                    onValueChange = { caPdfTitle = it },
                                    label = { Text("PDF Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = caPdfUrlInput,
                                    onValueChange = { caPdfUrlInput = it },
                                    label = { Text("PDF URL / Storage Link") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ca_independent_pdf_input")
                                )
                                Button(
                                    onClick = {
                                        val res = UniversalCurrentAffairsManager.saveCurrentAffairsPdfDocument(
                                            appId = "ALL",
                                            monthId = "ca-$targetMonth-$targetYear",
                                            title = caPdfTitle,
                                            fileName = "${targetMonth}_${targetYear}_ca.pdf",
                                            pdfUrl = caPdfUrlInput
                                        )
                                        res.onSuccess {
                                            caPdfTitle = ""
                                            caPdfUrlInput = ""
                                            Toast.makeText(
                                                context,
                                                "Saved Current Affairs PDF across all Exam Apps!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "Failed saving PDF",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ca_independent_save_pdf_button")
                                ) {
                                    Text("Save Current Affairs PDF", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // List of Active Current Affairs URLs & PDFs
                        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.forEach { urlItem ->
                            UnifiedWebUrlItemCard(
                                urlDoc = urlItem,
                                onOpen = {
                                    com.example.util.ContentStatisticsEngine.openExternalUrlSafely(
                                        context,
                                        urlItem.normalizedUrl.ifBlank { urlItem.url }
                                    )
                                },
                                onEditReplace = {
                                    caUrlTitle = urlItem.title
                                    caUrlInput = urlItem.normalizedUrl.ifBlank { urlItem.url }
                                },
                                onTogglePublish = {
                                    UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(
                                        context = context,
                                        updated = urlItem.copy(
                                            isPublished = !urlItem.isPublished,
                                            publicationStatus = if (!urlItem.isPublished) "PUBLISHED" else "DRAFT"
                                        ),
                                        syncToCloud = true
                                    )
                                },
                                onDelete = {
                                    UniversalCurrentAffairsManager.removeCurrentAffairsWebsiteUrl(urlItem.id)
                                },
                                onReviewTranslations = { reviewingCaUrl = urlItem },
                                onToggleTranslationVisibility = { show ->
                                    com.example.util.UrlArticleContentEngine.setWebUrlTranslationVisibility(
                                        context = context,
                                        urlModel = urlItem,
                                        translationHidden = !show,
                                        isUniversalCa = true
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Overwrite Confirmation Dialog (Never overwrite existing monthly content without backup confirmation)
    if (pendingOverwriteCompilation != null) {
        val comp = pendingOverwriteCompilation!!
        AlertDialog(
            onDismissRequest = { pendingOverwriteCompilation = null },
            title = {
                Text("Update Existing Month (${comp.month} ${comp.year})?", fontWeight = FontWeight.Black)
            },
            text = {
                Text(
                    "An active compilation for ${comp.month} ${comp.year} already exists. Proceeding will automatically archive the current version in Version History for 1-click Rollback and publish v${comp.version} (${comp.questions.size} MCQs across ${comp.supportedLanguages.joinToString(", ")}) to all connected applications."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                context = context,
                                appId = SampleData.currentActiveAppId.value
                            )
                            if (authCheck.isFailure) {
                                Toast.makeText(
                                    context,
                                    authCheck.exceptionOrNull()?.message ?: "Administrator authentication required.",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@launch
                            }
                            val res = UniversalCurrentAffairsManager.publishUniversalCompilationAndAwait(
                                compilation = comp,
                                actionType = "MONTH_UPDATE"
                            )
                            res.onSuccess { published ->
                                selectedPreviewMonthId = published.id
                                pendingOverwriteCompilation = null
                                Toast.makeText(
                                    context,
                                    "Backed up previous version & updated ${published.month} ${published.year} across all connected apps!",
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "Update failed: ${err.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                ) {
                    Text("Backup & Publish Update", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverwriteCompilation = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    reviewingCaUrl?.let { target ->
        AdminUrlArticleTranslationDialog(
            initialTarget = UrlReviewTarget.WebUrl(target, isUniversalCa = true),
            onDismiss = { reviewingCaUrl = null },
            onUpdated = { reviewingCaUrl = null }
        )
    }
}

@Composable
private fun AdminMetricPill(label: String, value: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label.uppercase(),
                color = Color(0xFFCBD5E1),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = value,
                color = accentColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
