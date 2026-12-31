package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ExamAppsData
import com.example.data.SampleData
import com.example.model.DiscoveredSubLink
import com.example.model.SupportedLanguageCatalog
import com.example.model.WebUrlContentModel
import com.example.ui.components.SubLinksManagerCard
import com.example.util.AdminContentLifecycleService
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.ExternalArticleUtils
import com.example.util.LanguagePolicyEngine
import com.example.util.TenantAuthManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

enum class GuidedStudioMode {
    SYLLABUS_THEORY, // Single Exam App + Single Subject/Unit/Topic ONLY (no All Apps / Multi-app!)
    CURRENT_AFFAIRS  // Supports Single App, Selective Multi-App, and All Apps (264)
}

enum class GuidedPublishScope {
    SINGLE_APP,
    SELECTIVE_APPS,
    ALL_APPS
}

enum class GuidedStudioStep(val index: Int, val label: String) {
    SELECT_APP(0, "App"),
    SELECT_LOCATION(1, "Location"),
    FETCH_URL(2, "Fetch"),
    EXTRACT(3, "Extract"),
    EDIT(4, "Edit"),
    TRANSLATE(5, "Translate"),
    PREVIEW(6, "Preview"),
    PUBLISH(7, "Publish")
}

/**
 * Pure policy helpers for strict publishing isolation and translation gating
 * inside [GuidedMobileContentStudio].
 */
object GuidedContentStudioPolicy {
    fun allowedScopesFor(mode: GuidedStudioMode): List<GuidedPublishScope> = when (mode) {
        GuidedStudioMode.SYLLABUS_THEORY -> listOf(GuidedPublishScope.SINGLE_APP)
        GuidedStudioMode.CURRENT_AFFAIRS -> listOf(
            GuidedPublishScope.SINGLE_APP,
            GuidedPublishScope.SELECTIVE_APPS,
            GuidedPublishScope.ALL_APPS
        )
    }

    fun resolveTargetAppIds(
        mode: GuidedStudioMode,
        requestedScope: GuidedPublishScope,
        primaryAppId: String,
        selectedAppIds: List<String>,
        allRegisteredAppIds: List<String>
    ): List<String> {
        val cleanPrimary = TenantAuthManager.normalizeInternalAppId(primaryAppId).ifBlank { primaryAppId.trim() }
        // Hard-enforce single-app isolation for Subjects, Units & Topics regardless of requested scope
        if (mode == GuidedStudioMode.SYLLABUS_THEORY) {
            return if (cleanPrimary.isNotBlank()) listOf(cleanPrimary) else emptyList()
        }
        return when (requestedScope) {
            GuidedPublishScope.SINGLE_APP -> if (cleanPrimary.isNotBlank()) listOf(cleanPrimary) else emptyList()
            GuidedPublishScope.SELECTIVE_APPS -> selectedAppIds
                .map { TenantAuthManager.normalizeInternalAppId(it) }
                .filter { it.isNotBlank() }
                .distinct()
            GuidedPublishScope.ALL_APPS -> allRegisteredAppIds
                .map { TenantAuthManager.normalizeInternalAppId(it) }
                .filter { it.isNotBlank() }
                .distinct()
        }
    }

    fun isTranslationBlockedForPublish(
        status: String,
        includeSecondaryLanguage: Boolean
    ): Boolean {
        if (!includeSecondaryLanguage) return false
        val norm = status.trim().uppercase()
        return norm == "FAILED" || norm == "INCOMPLETE"
    }

    fun canAdvanceFromStep(
        step: GuidedStudioStep,
        selectedAppId: String,
        mode: GuidedStudioMode,
        subjectId: String,
        urlText: String,
        extractedBody: String,
        titleText: String
    ): Boolean = when (step) {
        GuidedStudioStep.SELECT_APP -> selectedAppId.isNotBlank()
        GuidedStudioStep.SELECT_LOCATION ->
            mode == GuidedStudioMode.CURRENT_AFFAIRS || subjectId.isNotBlank()
        GuidedStudioStep.FETCH_URL -> ExternalArticleUtils.isValidHttpUrl(urlText)
        GuidedStudioStep.EXTRACT -> extractedBody.isNotBlank() || titleText.isNotBlank()
        GuidedStudioStep.EDIT -> titleText.trim().length >= 3
        GuidedStudioStep.TRANSLATE -> true
        GuidedStudioStep.PREVIEW -> true
        GuidedStudioStep.PUBLISH -> titleText.trim().length >= 3
    }
}

/**
 * Premium Mobile-First Guided Content Studio.
 * Workflow: Select Exam App -> Select Content Location -> Fetch URL -> Extract -> Edit -> Translate -> Preview -> Publish
 *
 * Reuses all existing engines (`UrlArticleContentEngine`, `CurrentAffairsDepartmentEngine`,
 * `FullScreenArticleEditorDialog`, `SubLinksManagerCard`, `SampleData`, `AdminContentLifecycleService`).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GuidedMobileContentStudioDialog(
    initialMode: GuidedStudioMode = GuidedStudioMode.SYLLABUS_THEORY,
    initialAppId: String = SampleData.currentActiveAppId.value,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editorScrollState = rememberScrollState()
    val bodyBringIntoView = remember { BringIntoViewRequester() }
    val apps = SampleData.appsListState

    var studioMode by remember { mutableStateOf(initialMode) }
    var currentStep by remember { mutableStateOf(GuidedStudioStep.SELECT_APP) }
    var appSearch by remember { mutableStateOf("") }
    var selectedAppId by remember { mutableStateOf(initialAppId.ifBlank { apps.firstOrNull()?.id.orEmpty() }) }
    var publishScope by remember { mutableStateOf(GuidedPublishScope.SINGLE_APP) }
    var selectiveAppIds by remember { mutableStateOf<List<String>>(listOf(selectedAppId)) }

    // Syllabus hierarchy location
    var selectedSubjectId by remember { mutableStateOf("") }
    var selectedUnitId by remember { mutableStateOf("") }
    var selectedTopicId by remember { mutableStateOf("") }

    // Current Affairs metadata
    var caCategory by remember { mutableStateOf("Polity") }
    var caMonth by remember { mutableStateOf("December") }
    var caYear by remember { mutableStateOf("2026") }

    // Content state
    var contentId by remember { mutableStateOf("") }
    var sourceUrl by remember { mutableStateOf("") }
    var sourceWebsiteName by remember { mutableStateOf("") }
    var authorName by remember { mutableStateOf("") }
    var publishedDate by remember { mutableStateOf(CurrentAffairsDepartmentEngine.currentDateStr()) }
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var bodyField by remember { mutableStateOf(TextFieldValue("")) }
    var contentHash by remember { mutableStateOf("") }
    var fetchedAt by remember { mutableLongStateOf(0L) }
    var subLinks by remember { mutableStateOf<List<DiscoveredSubLink>>(emptyList()) }
    var draftAutoSavedAt by remember { mutableLongStateOf(0L) }

    // Translation state
    val motherLang = remember(selectedAppId) {
        SupportedLanguageCatalog.findByCode(LanguagePolicyEngine.resolveSecondaryLanguageCode(selectedAppId))
    }
    var translatedTitle by remember { mutableStateOf("") }
    var translatedSummary by remember { mutableStateOf("") }
    var translatedBody by remember { mutableStateOf("") }
    var translationStatus by remember { mutableStateOf("PENDING") }
    var includeSecondaryLang by remember { mutableStateOf(false) }
    var previewLang by remember { mutableStateOf("en") }

    // UI flags
    var isFetching by remember { mutableStateOf(false) }
    var isTranslating by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var showFullEditor by remember { mutableStateOf(false) }

    // Enforce single-app lock when switching into Syllabus mode
    LaunchedEffect(studioMode) {
        if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) {
            publishScope = GuidedPublishScope.SINGLE_APP
        }
    }

    val appSubjects = remember(selectedAppId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        val norm = TenantAuthManager.normalizeInternalAppId(selectedAppId)
        SampleData.subjectsState.filter {
            TenantAuthManager.normalizeInternalAppId(it.appId).equals(norm, ignoreCase = true)
        }
    }
    val selectedSubject = remember(appSubjects, selectedSubjectId) {
        appSubjects.find { it.id == selectedSubjectId }
    }
    val selectedUnit = remember(selectedSubject, selectedUnitId) {
        selectedSubject?.units?.find { it.id == selectedUnitId }
    }

    val allRegisteredAppIds = remember {
        ExamAppsData.allExams.map { it.id }.distinct()
    }
    val resolvedTargetApps = remember(studioMode, publishScope, selectedAppId, selectiveAppIds, allRegisteredAppIds) {
        GuidedContentStudioPolicy.resolveTargetAppIds(
            mode = studioMode,
            requestedScope = publishScope,
            primaryAppId = selectedAppId,
            selectedAppIds = selectiveAppIds,
            allRegisteredAppIds = allRegisteredAppIds
        )
    }

    fun applyRichSnippet(prefix: String, suffix: String = "", placeholder: String = "text") {
        val raw = bodyField.text
        val lo = minOf(bodyField.selection.start.coerceIn(0, raw.length), bodyField.selection.end.coerceIn(0, raw.length))
        val hi = maxOf(bodyField.selection.start.coerceIn(0, raw.length), bodyField.selection.end.coerceIn(0, raw.length))
        val replacement = "$prefix${raw.substring(lo, hi).ifBlank { placeholder }}$suffix"
        bodyField = TextFieldValue(raw.replaceRange(lo, hi, replacement), TextRange(lo + replacement.length))
    }

    fun saveDraftNow(showToast: Boolean = true) {
        if (title.trim().isBlank() && sourceUrl.trim().isBlank()) return
        val id = contentId.ifBlank {
            val prefix = if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) "theory_studio_" else "ca_studio_"
            "$prefix${UUID.randomUUID().toString().take(10)}".also { contentId = it }
        }
        val normUrl = ExternalArticleUtils.normalizeExternalArticleUrl(sourceUrl)
        val now = System.currentTimeMillis()
        if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) {
            val doc = WebUrlContentModel(
                id = id,
                appId = selectedAppId,
                subjectId = selectedSubjectId,
                unitId = selectedUnitId,
                topicId = selectedTopicId,
                title = title.trim().ifBlank { "Untitled Theory Draft" },
                url = sourceUrl.trim(),
                normalizedUrl = normUrl,
                sourceHost = ExternalArticleUtils.extractDisplayHost(sourceUrl),
                isPublished = false,
                publicationStatus = "DRAFT",
                reviewStatus = "DRAFT",
                summary = summary.trim(),
                content = bodyField.text,
                authorName = authorName.trim(),
                publishedDate = publishedDate,
                sourceWebsiteName = sourceWebsiteName.trim(),
                localizedTitles = buildMap {
                    put("en", title.trim())
                    if (translatedTitle.isNotBlank()) put(motherLang.code, translatedTitle.trim())
                },
                localizedSummaries = buildMap {
                    put("en", summary.trim())
                    if (translatedSummary.isNotBlank()) put(motherLang.code, translatedSummary.trim())
                },
                localizedContents = buildMap {
                    put("en", bodyField.text)
                    if (translatedBody.isNotBlank()) put(motherLang.code, translatedBody)
                },
                approvedLanguages = buildMap {
                    put("en", true)
                    if (translationStatus == "APPROVED") put(motherLang.code, true)
                },
                translationStatuses = mapOf("en" to "APPROVED", motherLang.code to translationStatus),
                sourceContentHash = contentHash,
                fetchedAt = if (fetchedAt > 0L) fetchedAt else now,
                discoveredSubLinks = subLinks,
                uploadedAt = now,
                updatedAt = now
            )
            SampleData.updateWebUrlContentInPlace(doc)
            draftAutoSavedAt = now
            if (showToast) {
                Toast.makeText(context, "Theory draft saved locally.", Toast.LENGTH_SHORT).show()
            }
        } else {
            val isAll = publishScope == GuidedPublishScope.ALL_APPS
            val caDraft = ExternalArticleUtils.buildExternalArticleRecord(
                id = id,
                appId = if (isAll) "ALL" else selectedAppId,
                title = title.trim().ifBlank { "Untitled CA Draft" },
                externalUrl = sourceUrl.trim(),
                sourceWebsiteName = sourceWebsiteName.ifBlank { ExternalArticleUtils.extractDisplayHost(sourceUrl) },
                category = caCategory.ifBlank { "General" },
                language = "English",
                month = caMonth,
                year = caYear,
                publishedDate = publishedDate,
                status = "DRAFT",
                summary = summary.trim(),
                content = bodyField.text,
                sourceContentHash = contentHash,
                fetchedAt = if (fetchedAt > 0L) fetchedAt else now
            ).copy(
                authorName = authorName.trim(),
                discoveredSubLinks = subLinks,
                mappedAppIds = if (isAll) listOf("ALL") else resolvedTargetApps
            )
            // Persist draft into Current Affairs local store so reopening/publishing preserves edits.
            SampleData.upsertCurrentAffairLocalOnly(caDraft)
            draftAutoSavedAt = now
            if (showToast) {
                Toast.makeText(context, "Current Affairs draft saved locally.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            containerColor = Color(0xFFF8F7FF),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFF6D28D9))
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                            Spacer(Modifier.width(4.dp))
                            Column {
                                Text(
                                    "Guided Content Studio",
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    if (studioMode == GuidedStudioMode.SYLLABUS_THEORY)
                                        "Subjects / Units / Topics • Single-App Locked"
                                    else
                                        "Current Affairs • ${resolvedTargetApps.size} target app(s)",
                                    color = Color(0xFFE0E7FF),
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.18f)
                        ) {
                            Text(
                                "${currentStep.index + 1}/8",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Mode toggle pills
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            GuidedStudioMode.SYLLABUS_THEORY to "📚 Theory (1 App)",
                            GuidedStudioMode.CURRENT_AFFAIRS to "📰 Current Affairs"
                        ).forEach { (m, label) ->
                            val selected = studioMode == m
                            Surface(
                                onClick = { studioMode = m },
                                shape = RoundedCornerShape(50),
                                color = if (selected) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color(0xFF1E1B4B) else Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Compact 8-step progress indicator
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(GuidedStudioStep.entries) { step ->
                            val isActive = step == currentStep
                            val isDone = step.index < currentStep.index
                            val canJumpToStep = step.index <= currentStep.index || step.index == currentStep.index + 1
                            Surface(
                                onClick = {
                                    if (canJumpToStep) currentStep = step
                                },
                                shape = RoundedCornerShape(50),
                                color = when {
                                    isActive -> Color.White
                                    isDone -> Color(0xFF10B981)
                                    else -> Color.White.copy(alpha = 0.18f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (isDone) {
                                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                    }
                                    Text(
                                        text = "${step.index + 1}.${step.label}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isActive -> Color(0xFF312E81)
                                            else -> Color.White
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (currentStep.index > 0) {
                                    currentStep = GuidedStudioStep.entries[currentStep.index - 1]
                                } else onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 42.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(if (currentStep.index > 0) "Back" else "Close", fontSize = 11.5.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { saveDraftNow(showToast = true) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 42.dp)
                        ) {
                            Icon(Icons.Default.Save, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Draft", fontSize = 11.5.sp, maxLines = 1)
                        }
                        if (currentStep == GuidedStudioStep.EDIT) {
                            OutlinedButton(
                                onClick = { currentStep = GuidedStudioStep.PREVIEW },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 42.dp)
                            ) {
                                Icon(Icons.Default.Visibility, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Preview", fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        if (currentStep != GuidedStudioStep.PUBLISH) {
                            val canNext = GuidedContentStudioPolicy.canAdvanceFromStep(
                                step = currentStep,
                                selectedAppId = selectedAppId,
                                mode = studioMode,
                                subjectId = selectedSubjectId,
                                urlText = sourceUrl,
                                extractedBody = bodyField.text,
                                titleText = title
                            )
                            Button(
                                enabled = canNext,
                                onClick = {
                                    if (currentStep.index < GuidedStudioStep.entries.lastIndex) {
                                        currentStep = GuidedStudioStep.entries[currentStep.index + 1]
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                                modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                            ) {
                                Text("Next", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(editorScrollState)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                statusBanner?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(msg, fontSize = 11.5.sp, color = Color(0xFF065F46), modifier = Modifier.padding(10.dp))
                    }
                }
                errorBanner?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(msg, fontSize = 11.5.sp, color = Color(0xFF991B1B), modifier = Modifier.padding(10.dp))
                    }
                }

                when (currentStep) {
                    GuidedStudioStep.SELECT_APP -> {
                        Text("Step 1 • Select Exam App", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                        OutlinedTextField(
                            value = appSearch,
                            onValueChange = { appSearch = it },
                            placeholder = { Text("Search 264 exam apps...") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        val filteredApps = remember(appSearch, apps.size) {
                            val q = appSearch.trim().lowercase()
                            if (q.isBlank()) apps.take(25)
                            else apps.filter { it.name.lowercase().contains(q) || it.id.lowercase().contains(q) }.take(25)
                        }
                        filteredApps.forEach { app ->
                            val isSelected = selectedAppId.equals(app.id, ignoreCase = true)
                            Surface(
                                onClick = {
                                    selectedAppId = app.id
                                    selectedSubjectId = ""
                                    selectedUnitId = ""
                                    selectedTopicId = ""
                                    if (!selectiveAppIds.contains(app.id)) selectiveAppIds = listOf(app.id)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) Color(0xFFEEF2FF) else Color.White,
                                border = BorderStroke(if (isSelected) 1.6.dp else 1.dp, if (isSelected) Color(0xFF4F46E5) else Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        Text(app.id, fontSize = 10.5.sp, color = Color(0xFF64748B))
                                    }
                                    if (isSelected) Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4F46E5))
                                }
                            }
                        }
                    }

                    GuidedStudioStep.SELECT_LOCATION -> {
                        if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) {
                            Text("Step 2 • Select Subject, Unit & Topic", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                            Text("Locked exclusively to: $selectedAppId (no All Apps or multi-app publishing).", fontSize = 11.5.sp, color = Color(0xFF047857), fontWeight = FontWeight.SemiBold)
                            Text("Subject *", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            appSubjects.forEach { subj ->
                                val active = selectedSubjectId == subj.id
                                Surface(
                                    onClick = { selectedSubjectId = subj.id; selectedUnitId = ""; selectedTopicId = "" },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) Color(0xFFEDE9FE) else Color.White,
                                    border = BorderStroke(1.dp, if (active) Color(0xFF7C3AED) else Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(subj.name, modifier = Modifier.padding(10.dp), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            }
                            if (selectedSubject != null && selectedSubject.units.isNotEmpty()) {
                                Text("Unit (optional)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(selectedSubject.units) { u ->
                                        FilterChip(
                                            selected = selectedUnitId == u.id,
                                            onClick = { selectedUnitId = if (selectedUnitId == u.id) "" else u.id; selectedTopicId = "" },
                                            label = { Text(u.name, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                            if (selectedUnit != null && selectedUnit.topics.isNotEmpty()) {
                                Text("Topic (optional)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(selectedUnit.topics) { t ->
                                        FilterChip(
                                            selected = selectedTopicId == t.id,
                                            onClick = { selectedTopicId = if (selectedTopicId == t.id) "" else t.id },
                                            label = { Text(t.name, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("Step 2 • Publishing Scope & Metadata", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                            GuidedContentStudioPolicy.allowedScopesFor(GuidedStudioMode.CURRENT_AFFAIRS).forEach { opt ->
                                val active = publishScope == opt
                                val (titleTxt, descTxt) = when (opt) {
                                    GuidedPublishScope.SINGLE_APP -> "Single App" to "Publish exclusively to $selectedAppId"
                                    GuidedPublishScope.SELECTIVE_APPS -> "Selective Apps" to "Choose multiple specific apps (${selectiveAppIds.size} selected)"
                                    GuidedPublishScope.ALL_APPS -> "All Apps (264)" to "Publish across all ${allRegisteredAppIds.size} registered Exam Apps"
                                }
                                Surface(
                                    onClick = { publishScope = opt },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) Color(0xFFEEF2FF) else Color.White,
                                    border = BorderStroke(if (active) 1.6.dp else 1.dp, if (active) Color(0xFF4F46E5) else Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(selected = active, onClick = { publishScope = opt })
                                        Column {
                                            Text(titleTxt, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text(descTxt, fontSize = 11.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                }
                            }
                            if (publishScope == GuidedPublishScope.SELECTIVE_APPS) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(apps.take(30)) { app ->
                                        val picked = selectiveAppIds.contains(app.id)
                                        FilterChip(
                                            selected = picked,
                                            onClick = {
                                                selectiveAppIds = if (picked) selectiveAppIds - app.id else selectiveAppIds + app.id
                                            },
                                            label = { Text(app.shortName.ifBlank { app.name }, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(value = caCategory, onValueChange = { caCategory = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = caMonth, onValueChange = { caMonth = it }, label = { Text("Month") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = caYear, onValueChange = { caYear = it }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    GuidedStudioStep.FETCH_URL -> {
                        Text("Step 3 • Fetch Main URL", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                        OutlinedTextField(
                            value = sourceUrl,
                            onValueChange = { sourceUrl = it; errorBanner = null },
                            label = { Text("Main Article / Theory URL *") },
                            placeholder = { Text("https://example.edu/article") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = !isFetching && ExternalArticleUtils.isValidHttpUrl(sourceUrl),
                            onClick = {
                                isFetching = true
                                errorBanner = null
                                statusBanner = "Fetching URL & filtering relevant main-content sub-links..."
                                scope.launch {
                                    val res = if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) {
                                        UrlArticleContentEngine.extractTheoryUrlWithInheritedSubLinks(
                                            context = context,
                                            mainUrl = sourceUrl.trim(),
                                            maxDepth = 2,
                                            onProgress = { statusBanner = it }
                                        ).map { it.mainSnapshot }
                                    } else {
                                        UrlArticleContentEngine.fetchOriginalArticleIfNeeded(
                                            context = context,
                                            rawUrl = sourceUrl.trim(),
                                            forceRefresh = true
                                        )
                                    }
                                    isFetching = false
                                    res.onSuccess { snap ->
                                        title = snap.title.ifBlank { title }
                                        summary = snap.summary.ifBlank { summary }
                                        bodyField = TextFieldValue(snap.markdownContent)
                                        sourceWebsiteName = snap.sourceWebsiteName.ifBlank { ExternalArticleUtils.extractDisplayHost(sourceUrl) }
                                        authorName = snap.authorName.ifBlank { authorName }
                                        contentHash = snap.contentHash
                                        fetchedAt = snap.fetchedAt
                                        subLinks = snap.internalSubLinks
                                        statusBanner = "Extracted ${snap.markdownContent.length} chars & ${snap.internalSubLinks.size} relevant sub-link(s)."
                                        currentStep = GuidedStudioStep.EXTRACT
                                    }.onFailure { err ->
                                        errorBanner = err.message ?: "Failed to fetch URL."
                                        statusBanner = null
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            if (isFetching) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            else Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isFetching) "Fetching..." else "Fetch & Extract Content", fontWeight = FontWeight.Bold)
                        }
                    }

                    GuidedStudioStep.EXTRACT -> {
                        Text("Step 4 • Extracted Content & Sub-Links", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(title.ifBlank { "No title extracted" }, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${bodyField.text.length} chars extracted • ${subLinks.size} clean internal sub-link(s) (ads/promos excluded)", fontSize = 11.5.sp, color = Color(0xFF047857))
                            }
                        }
                        if (subLinks.isNotEmpty()) {
                            val effectiveParentId = contentId.ifBlank {
                                val prefix = if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) "theory_studio_" else "ca_studio_"
                                "$prefix${UUID.randomUUID().toString().take(10)}".also { contentId = it }
                            }
                            SubLinksManagerCard(
                                activeAppId = selectedAppId,
                                parentId = effectiveParentId,
                                parentUrl = sourceUrl,
                                subjectId = selectedSubjectId,
                                unitId = selectedUnitId,
                                topicId = selectedTopicId,
                                subLinks = subLinks,
                                enableNestedTheoryMode = (studioMode == GuidedStudioMode.SYLLABUS_THEORY),
                                onSubLinksChanged = { subLinks = it }
                            )
                        }
                    }

                    GuidedStudioStep.EDIT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Step 5 • Edit Content", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                            TextButton(onClick = { showFullEditor = true }) {
                                Icon(Icons.Default.OpenInFull, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Full Screen", fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "H2" to { applyRichSnippet("\n## ", "\n", "Heading") },
                                "B" to { applyRichSnippet("**", "**", "bold") },
                                "I" to { applyRichSnippet("*", "*", "italic") },
                                "• List" to { applyRichSnippet("\n• ", "", "item") },
                                "1. List" to { applyRichSnippet("\n1. ", "", "item") },
                                "Quote" to { applyRichSnippet("\n> ", "\n", "quote") },
                                "Link" to { applyRichSnippet("[", "](https://)", "label") }
                            ).forEach { (label, action) ->
                                Surface(
                                    onClick = action,
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFEDE9FE),
                                    border = BorderStroke(1.dp, Color(0xFFC4B5FD))
                                ) {
                                    Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF312E81), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Summary") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = bodyField,
                            onValueChange = { bodyField = it },
                            label = { Text("Main Content Body (Markdown)") },
                            minLines = 10,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(bodyBringIntoView)
                                .onFocusEvent { if (it.isFocused) scope.launch { delay(200); bodyBringIntoView.bringIntoView() } }
                        )
                        if (draftAutoSavedAt > 0L) {
                            Text("Draft saved ✓", fontSize = 10.5.sp, color = Color(0xFF047857))
                        }
                    }

                    GuidedStudioStep.TRANSLATE -> {
                        Text("Step 6 • Translation Studio (EN + ${motherLang.englishName})", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Include ${motherLang.englishName} (${motherLang.code.uppercase()})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Switch(checked = includeSecondaryLang, onCheckedChange = { includeSecondaryLang = it })
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (translationStatus == "APPROVED") Color(0xFFDCFCE7) else if (translationStatus == "FAILED") Color(0xFFFEE2E2) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                "Status: $translationStatus",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Button(
                            enabled = !isTranslating && bodyField.text.isNotBlank(),
                            onClick = {
                                isTranslating = true
                                errorBanner = null
                                scope.launch {
                                    val tempModel = WebUrlContentModel(
                                        id = contentId.ifBlank { "tmp_trans" },
                                        appId = selectedAppId,
                                        title = title,
                                        summary = summary,
                                        content = bodyField.text,
                                        url = sourceUrl
                                    )
                                    val (updated, outcome) = UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                                        context = context,
                                        urlModel = tempModel,
                                        targetLanguageCodes = listOf(motherLang.code),
                                        isUniversalCa = false
                                    )
                                    isTranslating = false
                                    if (outcome.failedLanguages.isEmpty()) {
                                        translatedTitle = updated.localizedTitles[motherLang.code].orEmpty()
                                        translatedSummary = updated.localizedSummaries[motherLang.code].orEmpty()
                                        translatedBody = updated.localizedContents[motherLang.code].orEmpty()
                                        translationStatus = "APPROVED"
                                        includeSecondaryLang = true
                                        statusBanner = "Translated into ${motherLang.englishName}. Review & edit below if needed."
                                    } else {
                                        translationStatus = "FAILED"
                                        errorBanner = "Auto-translation failed (${outcome.failedLanguages.values.firstOrNull()}). Edit manually or publish English only."
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Translate, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isTranslating) "Translating..." else "Auto-Translate to ${motherLang.englishName}", fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(value = translatedTitle, onValueChange = { translatedTitle = it; if (it.isNotBlank()) translationStatus = "APPROVED" }, label = { Text("Translated Title (${motherLang.code.uppercase()})") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = translatedSummary, onValueChange = { translatedSummary = it }, label = { Text("Translated Summary") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = translatedBody, onValueChange = { translatedBody = it; if (it.isNotBlank()) translationStatus = "APPROVED" }, label = { Text("Translated Body (Manual Correction)") }, minLines = 6, modifier = Modifier.fillMaxWidth())
                    }

                    GuidedStudioStep.PREVIEW -> {
                        Text("Step 7 • Mobile User App Preview", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = previewLang == "en", onClick = { previewLang = "en" }, label = { Text("English") })
                            if (translatedTitle.isNotBlank() || translatedBody.isNotBlank()) {
                                FilterChip(selected = previewLang == motherLang.code, onClick = { previewLang = motherLang.code }, label = { Text(motherLang.nativeLabel) })
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (previewLang == "en") title.ifBlank { "(Untitled)" } else translatedTitle.ifBlank { title },
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A)
                                )
                                val shownSummary = if (previewLang == "en") summary else translatedSummary.ifBlank { summary }
                                if (shownSummary.isNotBlank()) {
                                    Text(shownSummary, fontSize = 13.sp, color = Color(0xFF475569))
                                }
                                HorizontalDivider()
                                Text(
                                    text = if (previewLang == "en") bodyField.text.ifBlank { "(Empty body)" } else translatedBody.ifBlank { bodyField.text },
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    color = Color(0xFF1E293B)
                                )
                                if (subLinks.isNotEmpty()) {
                                    HorizontalDivider()
                                    Text("Sub-links (${subLinks.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1))
                                    subLinks.forEach { l ->
                                        Text("• ${l.title}", fontSize = 12.sp, color = Color(0xFF0284C7))
                                    }
                                }
                            }
                        }
                    }

                    GuidedStudioStep.PUBLISH -> {
                        val blockedByTranslation = GuidedContentStudioPolicy.isTranslationBlockedForPublish(
                            status = translationStatus,
                            includeSecondaryLanguage = includeSecondaryLang
                        )
                        Text("Step 8 • Final Confirmation & Publish", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E1B4B))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = BorderStroke(1.2.dp, Color(0xFF6366F1)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Title: $title", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                Text("Mode: ${if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) "Subjects / Units / Topics (Single-App Locked)" else "Current Affairs"}", fontSize = 12.sp)
                                Text("Target App(s): ${resolvedTargetApps.size} app(s) (${if (publishScope == GuidedPublishScope.ALL_APPS && studioMode == GuidedStudioMode.CURRENT_AFFAIRS) "ALL 264" else resolvedTargetApps.joinToString(", ")})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF047857))
                                Text("Sub-links attached: ${subLinks.size}", fontSize = 12.sp)
                                Text("Translation: ${if (includeSecondaryLang) "${motherLang.englishName} ($translationStatus)" else "English only"}", fontSize = 12.sp, color = if (blockedByTranslation) Color(0xFFDC2626) else Color(0xFF334155))
                            }
                        }
                        if (blockedByTranslation) {
                            Text(
                                "Cannot publish failed/incomplete ${motherLang.englishName} translation. Fix manually in Step 6 or turn off secondary language to publish English only.",
                                fontSize = 11.5.sp,
                                color = Color(0xFFDC2626),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            enabled = !isPublishing && !blockedByTranslation && resolvedTargetApps.isNotEmpty() && title.trim().length >= 3,
                            onClick = {
                                isPublishing = true
                                errorBanner = null
                                scope.launch {
                                    try {
                                        val finalId = contentId.ifBlank {
                                            (if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) "theory_studio_" else "ext_") +
                                                UUID.randomUUID().toString().take(10)
                                        }
                                        contentId = finalId
                                        if (studioMode == GuidedStudioMode.SYLLABUS_THEORY) {
                                            val doc = WebUrlContentModel(
                                                id = finalId,
                                                appId = selectedAppId,
                                                subjectId = selectedSubjectId,
                                                unitId = selectedUnitId,
                                                topicId = selectedTopicId,
                                                title = title.trim(),
                                                url = sourceUrl.trim(),
                                                normalizedUrl = ExternalArticleUtils.normalizeExternalArticleUrl(sourceUrl),
                                                sourceHost = ExternalArticleUtils.extractDisplayHost(sourceUrl),
                                                isPublished = true,
                                                publicationStatus = "PUBLISHED",
                                                reviewStatus = "APPROVED",
                                                summary = summary.trim(),
                                                content = bodyField.text,
                                                authorName = authorName.trim(),
                                                publishedDate = publishedDate,
                                                sourceWebsiteName = sourceWebsiteName.trim(),
                                                localizedTitles = buildMap {
                                                    put("en", title.trim())
                                                    if (includeSecondaryLang && translatedTitle.isNotBlank()) put(motherLang.code, translatedTitle.trim())
                                                },
                                                localizedSummaries = buildMap {
                                                    put("en", summary.trim())
                                                    if (includeSecondaryLang && translatedSummary.isNotBlank()) put(motherLang.code, translatedSummary.trim())
                                                },
                                                localizedContents = buildMap {
                                                    put("en", bodyField.text)
                                                    if (includeSecondaryLang && translatedBody.isNotBlank()) put(motherLang.code, translatedBody)
                                                },
                                                approvedLanguages = buildMap {
                                                    put("en", true)
                                                    if (includeSecondaryLang && translationStatus == "APPROVED") put(motherLang.code, true)
                                                },
                                                translationStatuses = mapOf("en" to "APPROVED", motherLang.code to if (includeSecondaryLang) translationStatus else "PENDING"),
                                                sourceContentHash = contentHash,
                                                fetchedAt = if (fetchedAt > 0L) fetchedAt else System.currentTimeMillis(),
                                                discoveredSubLinks = subLinks,
                                                uploadedAt = System.currentTimeMillis(),
                                                updatedAt = System.currentTimeMillis()
                                            )
                                            SampleData.updateWebUrlContentInPlace(doc)
                                            Toast.makeText(context, "Theory published exclusively to $selectedAppId.", Toast.LENGTH_LONG).show()
                                            onDismiss()
                                        } else {
                                            val isAll = publishScope == GuidedPublishScope.ALL_APPS
                                            val candidate = ExternalArticleUtils.buildExternalArticleRecord(
                                                id = finalId,
                                                appId = if (isAll) "ALL" else resolvedTargetApps.first(),
                                                title = title.trim(),
                                                externalUrl = sourceUrl.trim(),
                                                sourceWebsiteName = sourceWebsiteName.ifBlank { ExternalArticleUtils.extractDisplayHost(sourceUrl) },
                                                category = caCategory.ifBlank { "General" },
                                                language = "English",
                                                month = caMonth,
                                                year = caYear,
                                                publishedDate = publishedDate,
                                                status = "PUBLISHED",
                                                summary = summary.trim(),
                                                content = bodyField.text,
                                                sourceContentHash = contentHash,
                                                fetchedAt = fetchedAt
                                            ).copy(
                                                authorName = authorName.trim(),
                                                discoveredSubLinks = subLinks,
                                                appId = if (isAll) "ALL" else resolvedTargetApps.first(),
                                                mappedAppIds = if (isAll) listOf("ALL") else resolvedTargetApps
                                            )
                                            val res = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(candidate)
                                            if (res.isSuccess && (isAll || resolvedTargetApps.size > 1)) {
                                                AdminContentLifecycleService.publishMultiAppContent(
                                                    contentType = "CURRENT_AFFAIRS_URL",
                                                    resourceId = candidate.id,
                                                    targetAppIds = resolvedTargetApps,
                                                    payload = mapOf(
                                                        "title" to candidate.title,
                                                        "summary" to candidate.summary,
                                                        "content" to candidate.content,
                                                        "externalUrl" to candidate.externalUrl,
                                                        "sourceWebsiteName" to candidate.sourceWebsiteName,
                                                        "authorName" to candidate.authorName,
                                                        "category" to candidate.category,
                                                        "month" to candidate.month,
                                                        "year" to candidate.year,
                                                        "publishedDate" to candidate.publishedDate,
                                                        "status" to "PUBLISHED",
                                                        "language" to "en"
                                                    ),
                                                    action = "UPSERT"
                                                )
                                            }
                                            if (res.isSuccess) {
                                                Toast.makeText(context, "Published to ${resolvedTargetApps.size} app(s).", Toast.LENGTH_LONG).show()
                                                onDismiss()
                                            } else {
                                                errorBanner = res.exceptionOrNull()?.message ?: "Publish failed."
                                            }
                                        }
                                    } catch (e: Exception) {
                                        errorBanner = e.localizedMessage ?: "Publish failed."
                                    } finally {
                                        isPublishing = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isPublishing) "Publishing..." else "Confirm & Publish", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                Spacer(Modifier.height(140.dp))
            }
        }
    }

    if (showFullEditor) {
        FullScreenArticleEditorDialog(
            initialTitle = title,
            initialSummary = summary,
            initialContent = bodyField.text,
            sourceUrl = sourceUrl,
            sourceWebsiteName = sourceWebsiteName,
            authorName = authorName,
            publishedDate = publishedDate,
            onDismiss = { showFullEditor = false },
            onSaveDraft = { t, s, c ->
                title = t; summary = s; bodyField = TextFieldValue(c)
                saveDraftNow(showToast = true)
                showFullEditor = false
            },
            onPublish = { t, s, c ->
                title = t; summary = s; bodyField = TextFieldValue(c)
                showFullEditor = false
                currentStep = GuidedStudioStep.PUBLISH
            }
        )
    }
}
