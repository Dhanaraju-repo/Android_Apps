package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.components.MathAndHighlightText
import com.example.model.HighlightRange
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.PracticeSetModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.ui.theme.PremiumCardColorSystem
import com.example.model.UnitModel
import com.example.ui.components.AdminPaginationControls
import com.example.ui.components.AppFhdImage
import com.example.ui.components.ImageUploadGuidelinesDialog
import com.example.ui.components.RecommendedImageSizeHelper
import com.example.ui.components.UploadImageType
import com.example.ui.components.AdminImageCropEditor
import com.example.util.ImageStorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Admin Syllabus Hub
 * Implements strict hierarchical management:
 * 1. Subjects (with Prelims/Mains/Both category, name, and Image URL)
 * 2. Units (strictly created under an existing Subject, with unit number, name, and Image URL)
 * 3. Topics (strictly created under an existing Unit of a Subject, with name, Image URL, and MCQs count)
 */
@Composable
fun AdminSyllabusManagementView(
    onOpenUnifiedContentUpload: (appId: String, subjectId: String, unitId: String, topicId: String, level: com.example.model.ContentLevel) -> Unit = { _, _, _, _, _ -> }
) {
    val context = LocalContext.current

    // App Tenant Context for Admin Management
    var selectedAdminAppId by remember { mutableStateOf(SampleData.currentActiveAppId.value) }
    var showAppDropdown by remember { mutableStateOf(false) }
    val currentSelectedApp = SampleData.appsListState.find { it.id == selectedAdminAppId } ?: SampleData.getActiveApp()

    LaunchedEffect(selectedAdminAppId) {
        com.example.util.FirebaseSyncManager.observeSyllabusForApp(selectedAdminAppId)
            .catch { error ->
                android.util.Log.e(
                    "AdminSyllabusManagement",
                    "Unable to load syllabus for app $selectedAdminAppId",
                    error
                )
            }
            .collect { remoteSubjects ->
                SampleData.mergeRemoteSubjectsForApp(selectedAdminAppId, remoteSubjects, preserveLocalDirty = true)
            }
    }

    // Hierarchy Navigation State
    var selectedSubjectId by remember { mutableStateOf<String?>(null) }
    var selectedUnitId by remember { mutableStateOf<String?>(null) }
    var selectedTopicId by remember { mutableStateOf<String?>(null) }

    // Dynamic Reactive lookup from SampleData (strictly isolated to selectedAdminAppId)
    val selectedSubject = SampleData.subjectsState.find { it.id == selectedSubjectId && it.appId == selectedAdminAppId }
    val selectedUnit = selectedSubject?.units?.find { it.id == selectedUnitId }
    val selectedTopic = selectedUnit?.topics?.find { it.id == selectedTopicId }

    // If a selected subject/unit/topic was deleted, reset selection
    LaunchedEffect(SampleData.subjectsState.size, selectedSubject?.units?.size, selectedUnit?.topics?.size) {
        if (selectedSubjectId != null && selectedSubject == null) {
            selectedSubjectId = null
            selectedUnitId = null
            selectedTopicId = null
        } else if (selectedUnitId != null && selectedUnit == null) {
            selectedUnitId = null
            selectedTopicId = null
        } else if (selectedTopicId != null && selectedTopic == null) {
            selectedTopicId = null
        }
    }

    // Dialog States
    var showSubjectDialog by remember { mutableStateOf(false) }
    var subjectToEdit by remember { mutableStateOf<Subject?>(null) }

    var showUnitDialog by remember { mutableStateOf(false) }
    var unitToEdit by remember { mutableStateOf<UnitModel?>(null) }

    var showTopicDialog by remember { mutableStateOf(false) }
    var topicToEdit by remember { mutableStateOf<TopicModel?>(null) }

    var questionToEdit by remember { mutableStateOf<Question?>(null) }
    var questionToDelete by remember { mutableStateOf<Question?>(null) }
    var pendingSubjectId by remember { mutableStateOf<String?>(null) }
    var pendingUnitId by remember { mutableStateOf<String?>(null) }
    var pendingTopicId by remember { mutableStateOf<String?>(null) }
    var syllabusSaveInProgress by remember { mutableStateOf(false) }
    val adminScope = rememberCoroutineScope()

    fun saveSyllabusSubject(
        subject: Subject,
        successMessage: String,
        syncCategoryCounts: Boolean = false,
        onSaved: () -> Unit
    ) {
        if (syllabusSaveInProgress) return
        syllabusSaveInProgress = true
        adminScope.launch {
            // Persist locally in SampleData + Room immediately so uploaded subjects, units, topics, and images
            // never disappear in debug/offline builds even if remote sync lags or fails.
            SampleData.updateSubject(subject)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestoreAndAwait(subject)
                val syllabusSubjects = SampleData.getSyllabusSubjectsForApp(subject.appId)
                com.example.util.FirebaseSyncManager.syncCategoryContentCountsToFirestore(
                    appId = subject.appId,
                    counts = com.example.model.CategoryContentCounts(
                        prelimsCount = syllabusSubjects.count { it.matchesCategoryFilter("PRELIMS") },
                        mainsCount = syllabusSubjects.count { it.matchesCategoryFilter("MAINS") },
                        generalCount = syllabusSubjects.count { it.matchesCategoryFilter("GENERAL") },
                        allCount = syllabusSubjects.size
                    ),
                    onFailure = { error ->
                        android.util.Log.w(
                            "AdminSyllabusManagement",
                            "Unable to update category counts for app ${subject.appId}",
                            error
                        )
                    }
                )
                Toast.makeText(context, successMessage, Toast.LENGTH_LONG).show()
                onSaved()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("AdminSyllabusManagement", "Cloud sync deferred for subject ${subject.id}: ${error.message}")
                Toast.makeText(
                    context,
                    "$successMessage (Saved locally on device)",
                    Toast.LENGTH_LONG
                ).show()
                onSaved()
            } finally {
                syllabusSaveInProgress = false
            }
        }
    }

    // Quick Image URL Update Dialog State
    var quickImageTarget by remember { mutableStateOf<ImageUpdateTarget?>(null) }

    // Delete Confirmation Dialog State
    var deleteConfirmation by remember { mutableStateOf<DeleteTarget?>(null) }

    // Search and Category Filter State (for Subjects)
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("ALL") } // "ALL", "PRELIMS", "MAINS", "BOTH"
    var showGlobalGuidelines by remember { mutableStateOf(false) }

    if (showGlobalGuidelines) {
        ImageUploadGuidelinesDialog(
            currentSpec = UploadImageType.SUBJECT_IMAGE,
            onDismiss = { showGlobalGuidelines = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        // Individual Question Editor Dialog
        questionToEdit?.let { q ->
            QuestionEditDialog(
                question = q,
                onDismiss = { questionToEdit = null },
                onSave = { updated ->
                    SampleData.updateQuestion(updated)
                    Toast.makeText(context, "Question updated successfully", Toast.LENGTH_SHORT).show()
                    questionToEdit = null
                }
            )
        }

        // Individual Question Delete Confirmation
        questionToDelete?.let { q ->
            QuestionDeleteConfirmDialog(
                question = q,
                onDismiss = { questionToDelete = null },
                onConfirm = {
                    SampleData.deleteQuestion(q.id)
                    Toast.makeText(context, "Question deleted", Toast.LENGTH_SHORT).show()
                    questionToDelete = null
                }
            )
        }
        // =========================================================================
        // TOP BREADCRUMB / HIERARCHY NAVIGATION BAR
        // =========================================================================
        Surface(
            color = Color.White,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // 1. Independent App Selector & Current Config Indicator
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "SELECT APP TO CONFIGURE SYLLABUS",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = currentSelectedApp.name,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box {
                            Surface(
                                onClick = { showAppDropdown = true },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFE4F4F0),
                                border = BorderStroke(1.2.dp, Color(0xFF0F766E))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "Switch App",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF064E3B),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = if (showAppDropdown) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                        contentDescription = "Switch App",
                                        tint = Color(0xFF0F766E),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            com.example.ui.components.PremiumAdminAppDropdownMenu(
                                expanded = showAppDropdown,
                                onDismissRequest = { showAppDropdown = false },
                                apps = SampleData.appsListState,
                                selectedAppId = selectedAdminAppId,
                                onSelectApp = { app ->
                                    selectedAdminAppId = app.id
                                    selectedSubjectId = null
                                    selectedUnitId = null
                                    selectedTopicId = null
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. Individual Dashboard Card Visibility Controls (All, Prelims, Mains)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF1F5F9),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Dashboard Card Visibility",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }
                            Text(
                                text = "App: ${currentSelectedApp.shortName}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // 4 Toggle Controls: All, Prelims, Mains, General
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // All Card Toggle
                            AdminCardVisibilityToggleItem(
                                title = "All",
                                icon = Icons.Default.Apps,
                                isEnabled = currentSelectedApp.isAllCardEnabled,
                                onToggle = { isChecked ->
                                    SampleData.updateAppCardVisibility(
                                        appId = selectedAdminAppId,
                                        isPrelims = currentSelectedApp.isPrelimsCardEnabled,
                                        isMains = currentSelectedApp.isMainsCardEnabled,
                                        isAll = isChecked,
                                        isGeneral = currentSelectedApp.isGeneralCardEnabled
                                    )
                                    Toast.makeText(context, "${currentSelectedApp.shortName}: 'All' filter ${if (isChecked) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            )

                            // Prelims Card Toggle
                            AdminCardVisibilityToggleItem(
                                title = "Prelims",
                                icon = Icons.Default.School,
                                isEnabled = currentSelectedApp.isPrelimsCardEnabled,
                                onToggle = { isChecked ->
                                    SampleData.updateAppCardVisibility(
                                        appId = selectedAdminAppId,
                                        isPrelims = isChecked,
                                        isMains = currentSelectedApp.isMainsCardEnabled,
                                        isAll = currentSelectedApp.isAllCardEnabled,
                                        isGeneral = currentSelectedApp.isGeneralCardEnabled
                                    )
                                    Toast.makeText(context, "${currentSelectedApp.shortName}: 'Prelims' filter ${if (isChecked) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            )

                            // Mains Card Toggle
                            AdminCardVisibilityToggleItem(
                                title = "Mains",
                                icon = Icons.Default.WorkspacePremium,
                                isEnabled = currentSelectedApp.isMainsCardEnabled,
                                onToggle = { isChecked ->
                                    SampleData.updateAppCardVisibility(
                                        appId = selectedAdminAppId,
                                        isPrelims = currentSelectedApp.isPrelimsCardEnabled,
                                        isMains = isChecked,
                                        isAll = currentSelectedApp.isAllCardEnabled,
                                        isGeneral = currentSelectedApp.isGeneralCardEnabled
                                    )
                                    Toast.makeText(context, "${currentSelectedApp.shortName}: 'Mains' filter ${if (isChecked) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            )

                            // General Card Toggle
                            AdminCardVisibilityToggleItem(
                                title = "General",
                                icon = Icons.Default.Public,
                                isEnabled = currentSelectedApp.isGeneralCardEnabled,
                                onToggle = { isChecked ->
                                    SampleData.updateAppCardVisibility(
                                        appId = selectedAdminAppId,
                                        isPrelims = currentSelectedApp.isPrelimsCardEnabled,
                                        isMains = currentSelectedApp.isMainsCardEnabled,
                                        isAll = currentSelectedApp.isAllCardEnabled,
                                        isGeneral = isChecked
                                    )
                                    Toast.makeText(context, "${currentSelectedApp.shortName}: 'General' filter ${if (isChecked) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Top Level Title & Add Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedSubjectId != null) {
                            IconButton(
                                onClick = {
                                    if (selectedTopicId != null) {
                                        selectedTopicId = null // Back to Topics level
                                    } else if (selectedUnitId != null) {
                                        selectedUnitId = null // Back to Units level
                                    } else {
                                        selectedSubjectId = null // Back to Subjects level
                                    }
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF1F5F9))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color(0xFF1E293B),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val stageTitle = when {
                                selectedTopic != null -> "Topic Sets & Subtopics"
                                selectedUnit != null -> "Topic Management (Level 3)"
                                selectedSubject != null -> "Unit Management (Level 2)"
                                else -> "Subject Management (Level 1)"
                            }
                            Text(
                                text = stageTitle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    selectedTopic != null -> selectedTopic.name
                                    selectedUnit != null -> "Topics Management"
                                    selectedSubject != null -> "Units Management"
                                    else -> "Syllabus Structure & Coverage"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Action Buttons (Guidelines + Dynamically adapts to hierarchy)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { showGlobalGuidelines = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF2563EB))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Guidelines", 
                                fontSize = 11.sp, 
                                color = Color(0xFF2563EB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (selectedTopic == null) {
                            Button(
                                onClick = {
                                    when {
                                        selectedUnit != null && selectedSubject != null -> {
                                            // Add Topic strictly under this Unit
                                            topicToEdit = null
                                            showTopicDialog = true
                                        }
                                        selectedSubject != null -> {
                                            // Add Unit strictly under this Subject
                                            unitToEdit = null
                                            showUnitDialog = true
                                        }
                                        else -> {
                                            // Add Subject
                                            subjectToEdit = null
                                            showSubjectDialog = true
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = when {
                                        selectedUnit != null -> Color(0xFF059669) // Emerald for topics
                                        selectedSubject != null -> Color(0xFFD97706) // Amber for units
                                        else -> Color(0xFF2563EB) // Royal Blue for subjects
                                    }
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = when {
                                        selectedUnit != null -> "New Topic"
                                        selectedSubject != null -> "New Unit"
                                        else -> "New Subject"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Interactive Breadcrumb Trail
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Breadcrumb 1: All Subjects
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selectedSubjectId == null) Color(0xFFEFF6FF) else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (selectedSubjectId == null) Color(0xFFBFDBFE) else Color(0xFFE2E8F0)),
                        modifier = Modifier.clickable {
                            selectedSubjectId = null
                            selectedUnitId = null
                            selectedTopicId = null
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.MenuBook,
                                contentDescription = null,
                                tint = if (selectedSubjectId == null) Color(0xFF2563EB) else Color(0xFF64748B),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "All Subjects",
                                fontSize = 11.sp,
                                fontWeight = if (selectedSubjectId == null) FontWeight.Bold else FontWeight.Medium,
                                color = if (selectedSubjectId == null) Color(0xFF2563EB) else Color(0xFF64748B)
                            )
                        }
                    }

                    if (selectedSubject != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(12.dp)
                        )

                        // Breadcrumb 2: Selected Subject
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selectedUnitId == null) Color(0xFFFEF3C7) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (selectedUnitId == null) Color(0xFFFDE68A) else Color(0xFFE2E8F0)),
                            modifier = Modifier.clickable {
                                selectedUnitId = null
                                selectedTopicId = null
                            }
                        ) {
                            Text(
                                text = selectedSubject.name,
                                fontSize = 11.sp,
                                fontWeight = if (selectedUnitId == null) FontWeight.Bold else FontWeight.Medium,
                                color = if (selectedUnitId == null) Color(0xFFB45309) else Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (selectedUnit != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(12.dp)
                        )

                        // Breadcrumb 3: Selected Unit
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selectedTopicId == null) Color(0xFFD1FAE5) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (selectedTopicId == null) Color(0xFFA7F3D0) else Color(0xFFE2E8F0)),
                            modifier = Modifier.clickable {
                                selectedTopicId = null
                            }
                        ) {
                            Text(
                                text = "Unit ${selectedUnit.unitNumber} • ${selectedUnit.name}",
                                fontSize = 11.sp,
                                fontWeight = if (selectedTopicId == null) FontWeight.Bold else FontWeight.Medium,
                                color = if (selectedTopicId == null) Color(0xFF047857) else Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (selectedTopic != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(12.dp)
                        )

                        // Breadcrumb 4: Selected Topic
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFEDE9FE),
                            border = BorderStroke(1.dp, Color(0xFFDDD6FE))
                        ) {
                            Text(
                                text = selectedTopic.name,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7C3AED),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // =========================================================================
        // BODY CONTENT BASED ON DRILL-DOWN LEVEL (BOUNDED SCROLLABLE CONTAINER)
        // =========================================================================
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                // ---------------------------------------------------------------------
                // LEVEL 4: TOPIC DETAILS (SETS | SUBTOPICS SIDE-BY-SIDE)
                // ---------------------------------------------------------------------
                selectedSubject != null && selectedUnit != null && selectedTopic != null -> {
                    AdminTopicDetailsView(
                        subject = selectedSubject,
                        unit = selectedUnit,
                        topic = selectedTopic,
                        onBack = { selectedTopicId = null },
                        onEditQuestion = { questionToEdit = it },
                        onDeleteQuestion = { questionToDelete = it },
                        onUploadContent = {
                            onOpenUnifiedContentUpload(
                                selectedAdminAppId,
                                selectedSubject.id,
                                selectedUnit.id,
                                selectedTopic.id,
                                com.example.model.ContentLevel.TOPIC
                            )
                        }
                    )
                }

                // ---------------------------------------------------------------------
                // LEVEL 3: TOPICS OF THE SELECTED UNIT
                // ---------------------------------------------------------------------
                selectedSubject != null && selectedUnit != null -> {
                    AdminTopicsLevelView(
                        subject = selectedSubject,
                        unit = selectedUnit,
                        onSelectTopic = { topic ->
                            selectedTopicId = topic.id
                        },
                        onAddTopic = {
                            topicToEdit = null
                            showTopicDialog = true
                        },
                        onEditTopic = { topic ->
                            topicToEdit = topic
                            showTopicDialog = true
                        },
                        onDeleteTopic = { topic ->
                            deleteConfirmation = DeleteTarget.Topic(selectedSubject.id, selectedUnit.id, topic)
                        },
                        onQuickUpdateImage = { topic ->
                            quickImageTarget = ImageUpdateTarget.Topic(
                                subjectId = selectedSubject.id,
                                unitId = selectedUnit.id,
                                topicId = topic.id,
                                title = topic.name,
                                currentUrl = topic.imageUrl ?: ""
                            )
                        },
                        onUploadUnitContent = {
                            onOpenUnifiedContentUpload(
                                selectedAdminAppId,
                                selectedSubject.id,
                                selectedUnit.id,
                                "",
                                com.example.model.ContentLevel.UNIT
                            )
                        },
                        onUploadTopicContent = { topic ->
                            onOpenUnifiedContentUpload(
                                selectedAdminAppId,
                                selectedSubject.id,
                                selectedUnit.id,
                                topic.id,
                                com.example.model.ContentLevel.TOPIC
                            )
                        },
                        onToggleNameVisibility = { topic ->
                            val nextVisible = !topic.showNameOnHomeCard
                            SampleData.updateTopicNameVisibility(selectedSubject.id, selectedUnit.id, topic.id, nextVisible)
                            Toast.makeText(
                                context,
                                if (nextVisible) "Topic name shown on Home cards" else "Topic name hidden on Home cards (kept in Stats & Mock Tests)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }

                // ---------------------------------------------------------------------
                // LEVEL 2: UNITS OF THE SELECTED SUBJECT
                // ---------------------------------------------------------------------
                selectedSubject != null -> {
                    AdminUnitsLevelView(
                        subject = selectedSubject,
                        onSelectUnit = { unit ->
                            selectedUnitId = unit.id
                        },
                        onAddUnit = {
                            unitToEdit = null
                            showUnitDialog = true
                        },
                        onEditUnit = { unit ->
                            unitToEdit = unit
                            showUnitDialog = true
                        },
                        onDeleteUnit = { unit ->
                            deleteConfirmation = DeleteTarget.Unit(selectedSubject.id, unit)
                        },
                        onQuickUpdateImage = { unit ->
                            quickImageTarget = ImageUpdateTarget.Unit(
                                subjectId = selectedSubject.id,
                                unitId = unit.id,
                                title = unit.name,
                                currentUrl = unit.imageUrl ?: ""
                            )
                        },
                        onEditSubject = {
                            subjectToEdit = selectedSubject
                            showSubjectDialog = true
                        },
                        onUploadSubjectContent = {
                            onOpenUnifiedContentUpload(
                                selectedAdminAppId,
                                selectedSubject.id,
                                "",
                                "",
                                com.example.model.ContentLevel.SUBJECT
                            )
                        },
                        onUploadUnitContent = { unit ->
                            onOpenUnifiedContentUpload(
                                selectedAdminAppId,
                                selectedSubject.id,
                                unit.id,
                                "",
                                com.example.model.ContentLevel.UNIT
                            )
                        },
                        onToggleNameVisibility = { unit ->
                            val nextVisible = !unit.showNameOnHomeCard
                            SampleData.updateUnitNameVisibility(selectedSubject.id, unit.id, nextVisible)
                            Toast.makeText(
                                context,
                                if (nextVisible) "Unit name shown on Home cards" else "Unit name hidden on Home cards (kept in Stats & Mock Tests)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }

                // ---------------------------------------------------------------------
                // LEVEL 1: ALL SUBJECTS
                // ---------------------------------------------------------------------
                else -> {
                    AdminSubjectsLevelView(
                        selectedAppId = selectedAdminAppId,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        categoryFilter = selectedCategoryFilter,
                        onCategoryFilterChange = { selectedCategoryFilter = it },
                        onSelectSubject = { subject ->
                            selectedSubjectId = subject.id
                        },
                        onAddSubject = {
                            subjectToEdit = null
                            showSubjectDialog = true
                        },
                        onEditSubject = { subject ->
                            subjectToEdit = subject
                            showSubjectDialog = true
                        },
                        onDeleteSubject = { subject ->
                            deleteConfirmation = DeleteTarget.Subject(subject)
                        },
                        onQuickUpdateImage = { subject ->
                            quickImageTarget = ImageUpdateTarget.Subject(
                                subjectId = subject.id,
                                title = subject.name,
                                currentUrl = subject.imageUrl
                            )
                        },
                        onUploadSubjectContent = { subject ->
                            onOpenUnifiedContentUpload(
                                selectedAdminAppId,
                                subject.id,
                                "",
                                "",
                                com.example.model.ContentLevel.SUBJECT
                            )
                        },
                        onToggleNameVisibility = { subject ->
                            val nextVisible = !subject.showNameOnHomeCard
                            SampleData.updateSubjectNameVisibility(subject.id, nextVisible)
                            Toast.makeText(
                                context,
                                if (nextVisible) "Subject name shown on Home cards" else "Subject name hidden on Home cards (kept in Stats & Mock Tests)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }
            }
        }
    }

    // =============================================================================
    // MODAL DIALOGS
    // =============================================================================

    // 1. Subject Dialog (Add / Edit) with Prelims / Mains / General multi-category + Image URL
    if (showSubjectDialog) {
        SubjectEditDialog(
            appId = selectedAdminAppId,
            initialSubject = subjectToEdit,
            saving = syllabusSaveInProgress,
            onDismiss = {
                if (!syllabusSaveInProgress) {
                    showSubjectDialog = false
                    if (subjectToEdit == null) pendingSubjectId = null
                }
            },
            onSave = { name, category, categories, imageUrl, heroQuote, displayOrder, showNameOnHomeCard, cardThemeName, nameFontSizeSp ->
                val subject = if (subjectToEdit != null) {
                    subjectToEdit!!.copy(
                        name = name,
                        category = category,
                        categories = categories,
                        imageUrl = imageUrl,
                        heroQuote = heroQuote,
                        displayOrder = displayOrder,
                        showNameOnHomeCard = showNameOnHomeCard,
                        cardThemeName = cardThemeName,
                        nameFontSizeSp = nameFontSizeSp
                    )
                } else {
                    Subject(
                        id = pendingSubjectId ?: "subj-${UUID.randomUUID()}".also {
                            pendingSubjectId = it
                        },
                        appId = selectedAdminAppId,
                        name = name,
                        category = category,
                        categories = categories,
                        imageUrl = imageUrl,
                        heroQuote = heroQuote.ifBlank { "Comprehensive study sets for ${categories.joinToString(" & ") { it.uppercase() }}" },
                        units = emptyList(),
                        showNameOnHomeCard = showNameOnHomeCard,
                        cardThemeName = cardThemeName,
                        nameFontSizeSp = nameFontSizeSp
                    )
                }
                saveSyllabusSubject(
                    subject,
                    if (subjectToEdit != null) "Subject '$name' updated successfully"
                    else "Subject '$name' created for ${currentSelectedApp.shortName}.",
                    syncCategoryCounts = subjectToEdit == null,
                    onSaved = {
                        showSubjectDialog = false
                        subjectToEdit = null
                        pendingSubjectId = null
                    }
                )
            }
        )
    }

    // 2. Unit Dialog (Add / Edit strictly under selected Subject)
    if (showUnitDialog && selectedSubject != null) {
        UnitEditDialog(
            appId = selectedAdminAppId,
            subjectName = selectedSubject.name,
            initialUnit = unitToEdit,
            suggestedUnitNumber = (selectedSubject.units.maxOfOrNull { it.unitNumber } ?: 0) + 1,
            saving = syllabusSaveInProgress,
            onDismiss = {
                if (!syllabusSaveInProgress) {
                    showUnitDialog = false
                    if (unitToEdit == null) pendingUnitId = null
                }
            },
            onSave = { unitNumber, name, imageUrl, subtitle, displayOrder, showNameOnHomeCard, cardThemeName, nameFontSizeSp ->
                val unit = if (unitToEdit != null) {
                    unitToEdit!!.copy(
                        unitNumber = unitNumber,
                        name = name,
                        imageUrl = imageUrl.ifBlank { null },
                        subtitle = subtitle.ifBlank { null },
                        displayOrder = displayOrder,
                        showNameOnHomeCard = showNameOnHomeCard,
                        cardThemeName = cardThemeName,
                        nameFontSizeSp = nameFontSizeSp
                    )
                } else {
                    UnitModel(
                        id = pendingUnitId ?: "unit-${UUID.randomUUID()}".also {
                            pendingUnitId = it
                        },
                        appId = selectedSubject.appId,
                        name = name,
                        unitNumber = unitNumber,
                        imageUrl = imageUrl.ifBlank { null },
                        subtitle = subtitle.ifBlank { null },
                        topics = emptyList(),
                        displayOrder = displayOrder,
                        showNameOnHomeCard = showNameOnHomeCard,
                        cardThemeName = cardThemeName,
                        nameFontSizeSp = nameFontSizeSp
                    )
                }
                val updatedSubject = selectedSubject.copy(
                    units = if (unitToEdit == null) {
                        selectedSubject.units + unit
                    } else {
                        selectedSubject.units.map { if (it.id == unit.id) unit else it }
                    }
                )
                saveSyllabusSubject(
                    updatedSubject,
                    if (unitToEdit != null) "Unit '$name' updated successfully"
                    else "Unit $unitNumber created. You can now add topics to it!",
                    onSaved = {
                        showUnitDialog = false
                        unitToEdit = null
                        pendingUnitId = null
                    }
                )
            }
        )
    }

    // 3. Topic Dialog (Add / Edit strictly under selected Unit under Subject)
    if (showTopicDialog && selectedSubject != null && selectedUnit != null) {
        TopicEditDialog(
            appId = selectedAdminAppId,
            subjectName = selectedSubject.name,
            unitName = selectedUnit.name,
            unitNumber = selectedUnit.unitNumber,
            initialTopic = topicToEdit,
            saving = syllabusSaveInProgress,
            onDismiss = {
                if (!syllabusSaveInProgress) {
                    showTopicDialog = false
                    if (topicToEdit == null) pendingTopicId = null
                }
            },
            onSave = { name, imageUrl, estimatedMcqs, difficulty, subtitle, displayOrder, showMcq, showTheory, showPdf, theoryTitle, theoryUrl, theoryContent, showNameOnHomeCard, cardThemeName, nameFontSizeSp ->
                val topic = if (topicToEdit != null) {
                    topicToEdit!!.copy(
                        name = name,
                        imageUrl = imageUrl.ifBlank { null },
                        estimatedMcqs = estimatedMcqs.ifBlank { null },
                        difficulty = difficulty,
                        subtitle = subtitle.ifBlank { null },
                        displayOrder = displayOrder,
                        showMcq = showMcq,
                        showTheory = showTheory,
                        showPdf = showPdf,
                        theoryTitle = theoryTitle,
                        theoryUrl = theoryUrl,
                        theoryContent = theoryContent,
                        showNameOnHomeCard = showNameOnHomeCard,
                        cardThemeName = cardThemeName,
                        nameFontSizeSp = nameFontSizeSp
                    )
                } else {
                    TopicModel(
                        id = pendingTopicId ?: "topic-${UUID.randomUUID()}".also {
                            pendingTopicId = it
                        },
                        appId = selectedSubject.appId,
                        name = name,
                        imageUrl = imageUrl.ifBlank { null },
                        estimatedMcqs = estimatedMcqs.ifBlank { "50 MCQs" },
                        difficulty = difficulty,
                        subtitle = subtitle.ifBlank { null },
                        practiceSetsCount = 3,
                        displayOrder = displayOrder,
                        showMcq = showMcq,
                        showTheory = showTheory,
                        showPdf = showPdf,
                        theoryTitle = theoryTitle,
                        theoryUrl = theoryUrl,
                        theoryContent = theoryContent,
                        showNameOnHomeCard = showNameOnHomeCard,
                        cardThemeName = cardThemeName,
                        nameFontSizeSp = nameFontSizeSp
                    )
                }
                val updatedSubject = selectedSubject.copy(
                    units = selectedSubject.units.map { unit ->
                        if (unit.id != selectedUnit.id) {
                            unit
                        } else {
                            unit.copy(
                                topics = if (topicToEdit == null) {
                                    unit.topics + topic
                                } else {
                                    unit.topics.map { if (it.id == topic.id) topic else it }
                                }
                            )
                        }
                    }
                )
                saveSyllabusSubject(
                    updatedSubject,
                    if (topicToEdit != null) "Topic '$name' updated successfully"
                    else "Topic '$name' added to Unit ${selectedUnit.unitNumber}!",
                    onSaved = {
                        showTopicDialog = false
                        topicToEdit = null
                        pendingTopicId = null
                    }
                )
            }
        )
    }

    // 4. Quick Image URL Update Dialog
    quickImageTarget?.let { target ->
        val entityType = when (target) {
            is ImageUpdateTarget.Subject -> "subject"
            is ImageUpdateTarget.Unit -> "unit"
            is ImageUpdateTarget.Topic -> "topic"
        }
        QuickImageUpdateDialog(
            appId = selectedAdminAppId,
            targetTitle = target.title,
            currentUrl = target.currentUrl,
            entityType = entityType,
            onDismiss = { quickImageTarget = null },
            onSave = { newUrl ->
                val updatedSubject: Subject? = when (target) {
                    is ImageUpdateTarget.Subject -> SampleData.updateSubjectImage(target.subjectId, newUrl)
                    is ImageUpdateTarget.Unit -> SampleData.updateUnitImage(target.subjectId, target.unitId, newUrl.ifBlank { null })
                    is ImageUpdateTarget.Topic -> SampleData.updateTopicImage(target.subjectId, target.unitId, target.topicId, newUrl.ifBlank { null })
                }
                val label = when (target) {
                    is ImageUpdateTarget.Subject -> "Subject"
                    is ImageUpdateTarget.Unit -> "Unit"
                    is ImageUpdateTarget.Topic -> "Topic"
                }
                quickImageTarget = null
                adminScope.launch {
                    if (updatedSubject != null) {
                        runCatching {
                            com.example.util.FirebaseSyncManager.syncSubjectToFirestoreAndAwait(updatedSubject)
                            SampleData.syncCategoryCountsForApp(updatedSubject.appId)
                        }
                    }
                    Toast.makeText(context, "$label image updated & synced", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // 5. Delete Confirmation Dialog
    deleteConfirmation?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmation = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFEE2E2)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(24.dp)
                    )
                }
            },
            title = {
                Text(
                    text = when (target) {
                        is DeleteTarget.Subject -> "Delete Subject '${target.subject.name}'?"
                        is DeleteTarget.Unit -> "Delete Unit '${target.unit.name}'?"
                        is DeleteTarget.Topic -> "Delete Topic '${target.topic.name}'?"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = when (target) {
                        is DeleteTarget.Subject -> "Are you sure? Deleting this subject will permanently remove all ${target.subject.units.size} unit(s) and their associated topics."
                        is DeleteTarget.Unit -> "Are you sure? Deleting this unit will permanently remove all ${target.unit.topics.size} topic(s) inside it."
                        is DeleteTarget.Topic -> "Are you sure you want to delete this topic from the syllabus?"
                    },
                    fontSize = 13.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (target) {
                            is DeleteTarget.Subject -> {
                                SampleData.deleteSubject(target.subject.id)
                                Toast.makeText(context, "Subject deleted", Toast.LENGTH_SHORT).show()
                            }
                            is DeleteTarget.Unit -> {
                                SampleData.deleteUnitFromSubject(target.subjectId, target.unit.id)
                                Toast.makeText(context, "Unit deleted", Toast.LENGTH_SHORT).show()
                            }
                            is DeleteTarget.Topic -> {
                                SampleData.deleteTopicFromUnit(target.subjectId, target.unitId, target.topic.id)
                                Toast.makeText(context, "Topic deleted", Toast.LENGTH_SHORT).show()
                            }
                        }
                        deleteConfirmation = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Yes, Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { deleteConfirmation = null },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

// =============================================================================
// DASHBOARD CARD VISIBILITY TOGGLE ITEM
// =============================================================================
@Composable
private fun AdminCardVisibilityToggleItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isEnabled) Color.White else Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, if (isEnabled) Color(0xFF10B981) else Color(0xFFE2E8F0)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isEnabled) Color(0xFF0F172A) else Color(0xFF94A3B8),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isEnabled) Color(0xFF0F172A) else Color(0xFF64748B)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Switch(
                checked = isEnabled,
                onCheckedChange = onToggle,
                modifier = Modifier
                    .scale(0.75f)
                    .height(26.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF10B981),
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFFCBD5E1)
                )
            )
            Text(
                text = if (isEnabled) "ENABLED" else "DISABLED",
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                color = if (isEnabled) Color(0xFF059669) else Color(0xFF94A3B8)
            )
        }
    }
}

// =============================================================================
// LEVEL 1: ALL SUBJECTS VIEW
// =============================================================================
@Composable
private fun AdminSubjectsLevelView(
    selectedAppId: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    categoryFilter: String,
    onCategoryFilterChange: (String) -> Unit,
    onSelectSubject: (Subject) -> Unit,
    onAddSubject: () -> Unit,
    onEditSubject: (Subject) -> Unit,
    onDeleteSubject: (Subject) -> Unit,
    onQuickUpdateImage: (Subject) -> Unit,
    onUploadSubjectContent: (Subject) -> Unit = {},
    onToggleNameVisibility: (Subject) -> Unit = {}
) {
    val subjectsSize = SampleData.subjectsState.size
    val subjectRev = SampleData.subjectUpdateRevision.intValue
    val cardImagesRev = SampleData.cardImagesUpdateRevision.intValue
    val subjects = remember(selectedAppId, subjectsSize, subjectRev) {
        SampleData.subjectsState.filter { it.appId == selectedAppId }
    }
    val cardStats = remember(selectedAppId, subjects, cardImagesRev) {
        val syllabusSubjects = subjects.filterNot { SampleData.isExcludedFromSubjectCount(it) }.distinctBy { it.id }
        val allUnits = syllabusSubjects.flatMap { it.units }.distinctBy { it.id }
        val allTopics = allUnits.flatMap { it.topics }.distinctBy { it.id }
        val subjWithImg = syllabusSubjects.count { it.imageUrl.trim().isNotBlank() }
        val unitWithImg = allUnits.count { !it.imageUrl.isNullOrBlank() }
        val topicWithImg = allTopics.count { !it.imageUrl.isNullOrBlank() }
        val promoImageCards = SampleData.cardImagesState.count {
            it.imageUrl.trim().isNotBlank() &&
                (it.mappedAppIds.isEmpty() || it.mappedAppIds.contains(selectedAppId) || it.mappedAppIds.contains("ALL"))
        }
        listOf(
            Triple("Subject Cards", "${syllabusSubjects.size}", "$subjWithImg img"),
            Triple("Image Cards", "${promoImageCards + subjWithImg + unitWithImg + topicWithImg}", "$promoImageCards promo"),
            Triple("Topic Cards", "${allTopics.size}", "$topicWithImg img")
        )
    }

    // Filter by search query and category (Prelims, Mains, General, All)
    val filteredSubjects = remember(subjects, searchQuery, categoryFilter) {
        subjects.filter { subj ->
            val matchesCategory = subj.matchesCategoryFilter(categoryFilter)
            val matchesSearch = searchQuery.isBlank() ||
                    subj.name.contains(searchQuery, ignoreCase = true) ||
                    subj.getAssignedCategories().any { it.contains(searchQuery, ignoreCase = true) }
            matchesCategory && matchesSearch
        }
    }

    val categoryFilters = remember(subjects) {
        listOf(
            "ALL" to "All (${subjects.size})",
            "PRELIMS" to "Prelims (${subjects.count { it.matchesCategoryFilter("PRELIMS") }})",
            "MAINS" to "Mains (${subjects.count { it.matchesCategoryFilter("MAINS") }})",
            "GENERAL" to "General (${subjects.count { it.matchesCategoryFilter("GENERAL") }})"
        )
    }

    val sortedFilteredSubjects = remember(filteredSubjects) {
        filteredSubjects.sortedBy { it.displayOrder }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "live_card_stats_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cardStats.forEach { (label, countText, subText) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = countText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = label,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subText,
                                fontSize = 9.5.sp,
                                color = Color(0xFF2563EB),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Search & Filter Header
        item(key = "search_filter_header", contentType = "search_filter_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Search Input
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search subjects by name...", fontSize = 13.5.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF64748B))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFF64748B))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = Color(0xFF2563EB),
                        unfocusedBorderColor = Color(0xFFCBD5E1)
                    )
                )

                // Category Filter Chips: All, Prelims, Mains, General
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categoryFilters.forEach { (key, label) ->
                        val isSelected = categoryFilter == key
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) Color(0xFF2563EB) else Color.White,
                            border = BorderStroke(1.dp, if (isSelected) Color(0xFF2563EB) else Color(0xFFCBD5E1)),
                            modifier = Modifier.clickable { onCategoryFilterChange(key) }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF475569),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Info Banner: Sequential Creation Rule
        item(key = "info_banner", contentType = "info_banner") {
            Surface(
                color = Color(0xFFEFF6FF),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = Color(0xFF2563EB),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Hierarchy: First create Subjects > then create Units > then create Topics under those Units. Tap 'Manage Units' on any subject to drill down.",
                        fontSize = 12.sp,
                        color = Color(0xFF1E40AF),
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Empty State
        if (sortedFilteredSubjects.isEmpty()) {
            item(key = "empty_subjects_state", contentType = "empty_state") {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.LibraryBooks,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Subjects Found",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = if (searchQuery.isNotEmpty()) "No subjects match '$searchQuery'" else "Create your first subject to begin building syllabus units and topics.",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onAddSubject,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Subject", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // Subject Cards
            items(
                items = sortedFilteredSubjects,
                key = { it.id },
                contentType = { "subject_admin_card" }
            ) { subject ->
                AdminSubjectCard(
                    subject = subject,
                    onSelect = { onSelectSubject(subject) },
                    onEdit = { onEditSubject(subject) },
                    onDelete = { onDeleteSubject(subject) },
                    onQuickUpdateImage = { onQuickUpdateImage(subject) },
                    onUploadContent = { onUploadSubjectContent(subject) },
                    onToggleNameVisibility = { onToggleNameVisibility(subject) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AdminSubjectCard(
    subject: Subject,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onQuickUpdateImage: () -> Unit,
    onUploadContent: () -> Unit = {},
    onToggleNameVisibility: () -> Unit = {}
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFF2563EB)),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Top Row: Compact Thumbnail + Single-Line Info + Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Compact Thumbnail (52.dp) with quick image edit overlay
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F5F9))
                        .clickable { onQuickUpdateImage() }
                ) {
                    AppFhdImage(
                        imageUrl = subject.imageUrl,
                        imageRes = subject.imageRes,
                        contentDescription = subject.name,
                        themeCategory = subject.name,
                        title = subject.name,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(17.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "Edit Image",
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                // Title + Compact Non-Wrapping Badges
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val assignedCategories = subject.getAssignedCategories().take(2)
                        assignedCategories.forEach { cat ->
                            val (catText, catBg, catColor) = when (cat.lowercase()) {
                                "prelims" -> Triple("PRELIMS", Color(0xFFFEF3C7), Color(0xFFB45309))
                                "mains" -> Triple("MAINS", Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                                "general" -> Triple("GENERAL", Color(0xFFECFDF5), Color(0xFF059669))
                                else -> Triple(cat.uppercase(), Color(0xFFF5F3FF), Color(0xFF6D28D9))
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = catBg
                            ) {
                                Text(
                                    text = catText,
                                    color = catColor,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                )
                            }
                        }

                        // Compact Free or Premium Status Badge ("FREE" instead of long wrapping string)
                        val isCompletelyFree = SampleData.isSubjectCompletelyFree(subject.id)
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = if (isCompletelyFree) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = if (isCompletelyFree) "FREE" else "PREMIUM",
                                color = if (isCompletelyFree) Color(0xFF15803D) else Color(0xFFB45309),
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }

                        // Units count badge
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xFFF1F5F9)
                        ) {
                            Text(
                                text = "${subject.units.size} Units",
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = subject.name,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!subject.showNameOnHomeCard) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(0.8.dp, Color(0xFFFECACA))
                        ) {
                            Text(
                                text = "NAME HIDDEN ON HOME",
                                color = Color(0xFFB91C1C),
                                fontWeight = FontWeight.Black,
                                fontSize = 8.5.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    val totalTopics = subject.units.sumOf { it.topics.size }
                    Text(
                        text = if (totalTopics > 0) "$totalTopics topics • ${subject.units.size} units" else "No topics added yet",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Visibility, Edit & Delete Icon Buttons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleNameVisibility,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_subject_name_visibility_${subject.id}")
                    ) {
                        Icon(
                            imageVector = if (subject.showNameOnHomeCard) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (subject.showNameOnHomeCard) "Hide subject name on Home cards" else "Show subject name on Home cards",
                            tint = if (subject.showNameOnHomeCard) Color(0xFF059669) else Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit",
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Compact Bottom Row: "Manage Units" + "Upload Content"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Layers,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Manage Units (${subject.units.size})",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                        }

                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFECFDF5),
                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                    modifier = Modifier.clickable { onUploadContent() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CloudUpload,
                            contentDescription = "Upload Subject Content",
                            tint = Color(0xFF047857),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Upload Content",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF065F46)
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// LEVEL 2: UNITS OF SELECTED SUBJECT
// =============================================================================
@Composable
private fun AdminUnitsLevelView(
    subject: Subject,
    onSelectUnit: (UnitModel) -> Unit,
    onAddUnit: () -> Unit,
    onEditUnit: (UnitModel) -> Unit,
    onDeleteUnit: (UnitModel) -> Unit,
    onQuickUpdateImage: (UnitModel) -> Unit,
    onEditSubject: () -> Unit,
    onUploadSubjectContent: () -> Unit = {},
    onUploadUnitContent: (UnitModel) -> Unit = {},
    onToggleNameVisibility: (UnitModel) -> Unit = {}
) {
    val sortedUnits = remember(subject.units) {
        subject.units.sortedBy { it.displayOrder }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Parent Subject Summary Card
        item(key = "parent_subject_summary", contentType = "parent_subject_summary") {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFFED7AA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                    ) {
                        AppFhdImage(
                            imageUrl = subject.imageUrl,
                            contentDescription = subject.name,
                            themeCategory = "history",
                            title = subject.name,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACTIVE SUBJECT (LEVEL 1 PARENT)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFEA580C)
                        )
                        Text(
                            text = subject.name,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "${subject.category.uppercase()} • ${subject.units.size} Units total",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onUploadSubjectContent,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color(0xFF047857))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Upload", fontSize = 11.sp, color = Color(0xFF047857), fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onEditSubject,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit Subject", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Subheader: Units count & Add Unit
        item(key = "units_subheader", contentType = "units_subheader") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Subject Units (${subject.units.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Units belonging exclusively to '${subject.name}'",
                        fontSize = 11.5.sp,
                        color = Color(0xFF64748B)
                    )
                }

                Button(
                    onClick = onAddUnit,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Unit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Empty state for Units
        if (sortedUnits.isEmpty()) {
            item(key = "empty_units_state", contentType = "empty_state") {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.LayersClear,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Units in ${subject.name}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Create units first before you can add topics. For example: 'Unit 1: Ancient History'.",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onAddUnit,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Unit 1", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // Units list
            items(
                items = sortedUnits,
                key = { it.id },
                contentType = { "unit_admin_card" }
            ) { unit ->
                AdminUnitCard(
                    unit = unit,
                    onSelect = { onSelectUnit(unit) },
                    onEdit = { onEditUnit(unit) },
                    onDelete = { onDeleteUnit(unit) },
                    onQuickUpdateImage = { onQuickUpdateImage(unit) },
                    onUploadContent = { onUploadUnitContent(unit) },
                    onToggleNameVisibility = { onToggleNameVisibility(unit) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AdminUnitCard(
    unit: UnitModel,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onQuickUpdateImage: () -> Unit,
    onUploadContent: () -> Unit = {},
    onToggleNameVisibility: () -> Unit = {}
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF7C3AED)),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Thumbnail with edit image badge
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F5F9))
                        .clickable { onQuickUpdateImage() }
                ) {
                    AppFhdImage(
                        imageUrl = unit.imageUrl,
                        imageRes = unit.imageRes,
                        contentDescription = unit.name,
                        themeCategory = unit.name,
                        title = unit.name,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(18.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "Edit Image",
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
                        ) {
                            Text(
                                text = "UNIT ${unit.unitNumber}",
                                color = Color(0xFFB45309),
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFF0FDF4)
                        ) {
                            Text(
                                text = "${unit.topics.size} Topics",
                                color = Color(0xFF15803D),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (!unit.showNameOnHomeCard) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(0.8.dp, Color(0xFFFECACA))
                            ) {
                                Text(
                                    text = "NAME HIDDEN",
                                    color = Color(0xFFB91C1C),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 8.5.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = unit.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    unit.subtitle?.let {
                        Text(
                            text = it,
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Visibility, Edit & Delete Icon Buttons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleNameVisibility,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_unit_name_visibility_${unit.id}")
                    ) {
                        Icon(
                            imageVector = if (unit.showNameOnHomeCard) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (unit.showNameOnHomeCard) "Hide unit name on Home cards" else "Show unit name on Home cards",
                            tint = if (unit.showNameOnHomeCard) Color(0xFF059669) else Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Action: "Manage Topics" + "Upload JSON"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.FormatListBulleted,
                                contentDescription = null,
                                tint = Color(0xFF059669),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Manage Topics (${unit.topics.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                        }

                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color(0xFF059669),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFECFDF5),
                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                    modifier = Modifier.clickable { onUploadContent() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = Color(0xFF047857),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Upload Content",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF065F46)
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// LEVEL 3: TOPICS OF SELECTED UNIT
// =============================================================================
@Composable
private fun AdminTopicsLevelView(
    subject: Subject,
    unit: UnitModel,
    onSelectTopic: (TopicModel) -> Unit,
    onAddTopic: () -> Unit,
    onEditTopic: (TopicModel) -> Unit,
    onDeleteTopic: (TopicModel) -> Unit,
    onQuickUpdateImage: (TopicModel) -> Unit,
    onUploadUnitContent: () -> Unit = {},
    onUploadTopicContent: (TopicModel) -> Unit = {},
    onToggleNameVisibility: (TopicModel) -> Unit = {}
) {
    val sortedTopics = remember(unit.topics) {
        unit.topics.sortedBy { it.displayOrder }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Parent Context Card (Subject + Unit)
        item(key = "parent_unit_summary", contentType = "parent_unit_summary") {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                    ) {
                        AppFhdImage(
                            imageUrl = unit.imageUrl,
                            contentDescription = unit.name,
                            themeCategory = "history",
                            title = unit.name,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${subject.name.uppercase()} • UNIT ${unit.unitNumber}",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF059669)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = unit.name,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${unit.topics.size} Topics configured for MCQs",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }
        }

        // Subheader: Topics count & Add Topic
        item(key = "topics_subheader", contentType = "topics_subheader") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Topics (${unit.topics.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        maxLines = 1
                    )
                    Text(
                        text = "Auto-generated Sets & Subtopics",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onUploadUnitContent,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF047857))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Upload Content", fontSize = 11.sp, color = Color(0xFF047857), fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    Button(
                        onClick = onAddTopic,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Add Topic", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }

        // Empty state for Topics
        if (sortedTopics.isEmpty()) {
            item(key = "empty_topics_state", contentType = "empty_state") {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = Color(0xFF059669),
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Topics in Unit ${unit.unitNumber}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Create the first topic for '${unit.name}' or upload Unit JSON / PDF content in Unified Content Upload.",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onUploadUnitContent,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFF047857))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Upload Content", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF047857), maxLines = 1, softWrap = false)
                            }

                            Button(
                                onClick = onAddTopic,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Create Topic", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        } else {
            // Topics list
            items(
                items = sortedTopics,
                key = { it.id },
                contentType = { "topic_admin_card" }
            ) { topic ->
                AdminTopicCard(
                    subject = subject,
                    unit = unit,
                    topic = topic,
                    onSelect = { onSelectTopic(topic) },
                    onEdit = { onEditTopic(topic) },
                    onDelete = { onDeleteTopic(topic) },
                    onQuickUpdateImage = { onQuickUpdateImage(topic) },
                    onUploadContent = { onUploadTopicContent(topic) },
                    onToggleNameVisibility = { onToggleNameVisibility(topic) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AdminTopicCard(
    subject: Subject,
    unit: UnitModel,
    topic: TopicModel,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onQuickUpdateImage: () -> Unit,
    onUploadContent: () -> Unit = {},
    onToggleNameVisibility: () -> Unit = {}
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Thumbnail with edit image badge
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F5F9))
                        .clickable { onQuickUpdateImage() }
                ) {
                    AppFhdImage(
                        imageUrl = topic.imageUrl,
                        contentDescription = topic.name,
                        themeCategory = "history",
                        title = topic.name,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .size(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "Edit Image",
                                tint = Color.White,
                                modifier = Modifier.size(9.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = topic.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    val activeQSignature = SampleData.activeQuestionSignature()
                    val topicSetsList = remember(subject.id, unit.id, topic.id, activeQSignature) {
                        SampleData.getPracticeSetsForTopic(subject.id, unit, topic)
                    }
                    val topicSets = if (topicSetsList.isNotEmpty()) topicSetsList.size else topic.practiceSetsCount
                    val topicSubtopics = SampleData.getSubtopicCount(topic.appId, topic.id, topic.subtopics)
                    val activeTopicMcqCount = remember(subject.id, unit.id, topic.id, topic.appId, activeQSignature) {
                        SampleData.getQuestionsCountForTopic(subject.id, unit.id, topic.id, topic.appId)
                    }
                    val topicMcqs = "$activeTopicMcqCount MCQs"

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Sets – Number of Sets
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = "$topicSets Sets",
                                color = Color(0xFFB45309),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // 2. Subtopics – Number of Subtopics
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFF3E8FF)
                        ) {
                            Text(
                                text = "$topicSubtopics Subtopics",
                                color = Color(0xFF7C3AED),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // 3. MCQs – Number of MCQs
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFEFF6FF)
                        ) {
                            Text(
                                text = topicMcqs,
                                color = Color(0xFF2563EB),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (!topic.showNameOnHomeCard) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(0.8.dp, Color(0xFFFECACA))
                        ) {
                            Text(
                                text = "NAME HIDDEN ON HOME",
                                color = Color(0xFFB91C1C),
                                fontWeight = FontWeight.Black,
                                fontSize = 8.5.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                }

                // Visibility, Edit & Delete actions
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleNameVisibility,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_topic_name_visibility_${topic.id}")
                    ) {
                        Icon(
                            imageVector = if (topic.showNameOnHomeCard) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (topic.showNameOnHomeCard) "Hide topic name on Home cards" else "Show topic name on Home cards",
                            tint = if (topic.showNameOnHomeCard) Color(0xFF059669) else Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = Color(0xFFF1F5F9))
            Spacer(modifier = Modifier.height(6.dp))

            // Footer row to view side-by-side Sets & Subtopics + Upload Content
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("View Sets & Subtopics", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C3AED))
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFECFDF5),
                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                    modifier = Modifier.clickable { onUploadContent() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload Content", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF065F46))
                    }
                }
            }
        }
    }
}

// =============================================================================
// LEVEL 4: TOPIC DETAILS SCREEN (SETS | SUBTOPICS SIDE-BY-SIDE)
// =============================================================================
@Composable
private fun AdminTopicDetailsView(
    subject: Subject,
    unit: UnitModel,
    topic: TopicModel,
    onBack: () -> Unit,
    onEditQuestion: (Question) -> Unit,
    onDeleteQuestion: (Question) -> Unit,
    onUploadContent: () -> Unit = {}
) {
    val activeQSignature = SampleData.activeQuestionSignature()
    val sets: List<PracticeSetModel> = remember(topic.id, activeQSignature) {
        val topicSets = SampleData.getPracticeSetsForTopic(subject.id, unit, topic)
        topicSets
    }

    val topicQuestions: List<Question> = remember(subject.appId, subject.id, unit.id, topic.id, activeQSignature) {
        SampleData.questionsState.filter {
            SampleData.isValidActiveQuestion(it) &&
                it.subjectId == subject.id &&
                it.unitId == unit.id &&
                it.topicId == topic.id &&
                SampleData.matchesStrictAppId(it.appId, subject.appId)
        }
    }

    // Determine subtopics as List<String>
    val subtopicsList: List<String> = remember(topic.subtopics, topicQuestions) {
        val fromQuestions = topicQuestions.map { it.subtopic }.filter { it.isNotBlank() }
        val combined = (topic.subtopics + fromQuestions).distinct()
        if (combined.isNotEmpty()) {
            combined
        } else {
            listOf("General")
        }
    }

    var selectedSetForDetail by remember { mutableStateOf<String?>(null) }
    var selectedSubtopicForDetail by remember { mutableStateOf<String?>(null) }
    var adminSelectedTab by remember { mutableStateOf("SETS") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // TOPIC CONTEXT HEADER CARD
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    AppFhdImage(
                        imageUrl = topic.imageUrl,
                        contentDescription = topic.name,
                        themeCategory = "history",
                        title = topic.name,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${subject.name.uppercase()} • UNIT ${unit.unitNumber}",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF7C3AED)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = topic.name,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFEFF6FF)) {
                            Text(
                                text = "${topicQuestions.size} Total MCQs",
                                color = Color(0xFF2563EB),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFFEF3C7)) {
                            Text(
                                text = "${sets.size} Auto Sets",
                                color = Color(0xFFB45309),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFECFDF5)) {
                            Text(
                                text = "${subtopicsList.size} Subtopics",
                                color = Color(0xFF059669),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF047857),
                            modifier = Modifier.clickable { onUploadContent() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Upload Content", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // SIDE-BY-SIDE TAB BUTTONS: "SETS" & "SUBTOPICS" (ONLY ONE VISIBLE AT A TIME)
        // =========================================================================
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isSystemInDarkTheme()) Color(0xFF1E293B) else Color(0xFFEFF6FF),
            border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // TAB 1: SETS
                val isSetsActive = adminSelectedTab == "SETS"
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSetsActive) Color(0xFF2563EB) else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { adminSelectedTab = "SETS" }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = "SETS",
                            tint = if (isSetsActive) Color.White else Color(0xFF1E40AF),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "SETS",
                            color = if (isSetsActive) Color.White else Color(0xFF1E40AF),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (isSetsActive) Color.White.copy(alpha = 0.25f) else Color(0xFFDBEAFE),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = "${sets.size}",
                                color = if (isSetsActive) Color.White else Color(0xFF1D4ED8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // TAB 2: SUBTOPICS
                val isSubtopicsActive = adminSelectedTab == "SUBTOPICS"
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSubtopicsActive) Color(0xFF059669) else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { adminSelectedTab = "SUBTOPICS" }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountTree,
                            contentDescription = "SUBTOPICS",
                            tint = if (isSubtopicsActive) Color.White else Color(0xFF065F46),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "SUBTOPICS",
                            color = if (isSubtopicsActive) Color.White else Color(0xFF065F46),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (isSubtopicsActive) Color.White.copy(alpha = 0.25f) else Color(0xFFA7F3D0),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = "${subtopicsList.size}",
                                color = if (isSubtopicsActive) Color.White else Color(0xFF065F46),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // ONLY ONE TAB'S CONTENT IS DISPLAYED AT A TIME
        if (adminSelectedTab == "SETS") {
            // ---------------------------------------------------------------------
            // DISPLAY ONLY SETS (MAX 10 MCQS EACH • DYNAMIC RANGE)
            // ---------------------------------------------------------------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color(0xFFEFF6FF),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Layers, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sets", fontWeight = FontWeight.Black, fontSize = 14.sp, color = Color(0xFF1E40AF))
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF2563EB)
                        ) {
                            Text(
                                text = "${sets.size}",
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (sets.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.HourglassEmpty, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No Sets Generated", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF475569))
                            Text("Upload MCQs in Admin panel to auto-generate sets.", fontSize = 11.sp, color = Color.Gray, textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(sets, key = { _, itemSet -> itemSet.id }) { index, set ->
                            val isExpanded = selectedSetForDetail == set.id
                            val isDarkMode = isSystemInDarkTheme()
                            val palette = remember(index, isDarkMode) { PremiumCardColorSystem.getSetPalette(index + 1, isDarkMode) }
                            val setQuestions: List<Question> = remember(set.id, set.questions.size, activeQSignature, topicQuestions) {
                                if (set.questions.isNotEmpty()) {
                                    set.questions.filter {
                                        it.isActive &&
                                            it.subjectId == subject.id &&
                                            it.unitId == unit.id &&
                                            it.topicId == topic.id &&
                                            (it.appId == subject.appId || it.appId == "ALL")
                                    }
                                } else {
                                    topicQuestions.take(set.questionsCount)
                                }
                            }

                            Surface(
                                color = palette.cardBgGradientStart,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, if (isExpanded) palette.mainAccent else palette.borderColor),
                                shadowElevation = if (isDarkMode) 0.dp else 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSetForDetail = if (isExpanded) null else set.id
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = palette.mainAccent
                                            ) {
                                                Text(
                                                    text = "Set ${index + 1}",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 11.5.sp,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${setQuestions.size} Questions",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = palette.textPrimary
                                            )
                                        }

                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Q${set.startQuestionNumber} – Q${set.endQuestionNumber}  •  ${set.durationMinutes} Mins",
                                        fontSize = 10.5.sp,
                                        color = palette.textSecondary
                                    )

                                    if (isExpanded) {
                                        var setQPage by remember(set.id) { mutableIntStateOf(0) }
                                        val qPageSize = 25
                                        val totalQPages = ((setQuestions.size + qPageSize - 1) / qPageSize).coerceAtLeast(1)
                                        val safeQPage = setQPage.coerceIn(0, totalQPages - 1)
                                        val pagedSetQuestions = remember(setQuestions, safeQPage) {
                                            setQuestions.drop(safeQPage * qPageSize).take(qPageSize)
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))
                                        HorizontalDivider(color = palette.borderColor)
                                        Spacer(modifier = Modifier.height(8.dp))

                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (setQuestions.size > qPageSize) {
                                                com.example.ui.components.AdminPaginationControls(
                                                    currentPage = safeQPage,
                                                    totalItems = setQuestions.size,
                                                    pageSize = qPageSize,
                                                    onPageChange = { setQPage = it }
                                                )
                                            }
                                            pagedSetQuestions.forEachIndexed { localIdx, q ->
                                                val qIdx = safeQPage * qPageSize + localIdx
                                                Surface(
                                                    color = palette.pillBg.copy(alpha = 0.5f),
                                                    shape = RoundedCornerShape(6.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                        Row(
                                                            modifier = Modifier.padding(8.dp),
                                                            verticalAlignment = Alignment.Top,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                MathAndHighlightText(
                                                                    text = "Q${qIdx + 1}. ${q.questionText}",
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = palette.textPrimary
                                                                )
                                                                Spacer(modifier = Modifier.height(2.dp))
                                                                Text(
                                                                    text = "Ans: Option ${q.correctOption} (${q.options[q.correctOption] ?: ""})",
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = palette.mainAccent
                                                                )
                                                            }
                                                            
                                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                IconButton(
                                                                    onClick = { onEditQuestion(q) },
                                                                    modifier = Modifier.size(24.dp)
                                                                ) {
                                                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = palette.mainAccent, modifier = Modifier.size(14.dp))
                                                                }
                                                                IconButton(
                                                                    onClick = { onDeleteQuestion(q) },
                                                                    modifier = Modifier.size(24.dp)
                                                                ) {
                                                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                                                                }
                                                            }
                                                        }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        } else {
            // ---------------------------------------------------------------------
            // DISPLAY ONLY SUBTOPICS (NO DURATION TEXT)
            // ---------------------------------------------------------------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color(0xFFECFDF5),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountTree, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Subtopics", fontWeight = FontWeight.Black, fontSize = 14.sp, color = Color(0xFF065F46))
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF059669)
                        ) {
                            Text(
                                text = "${subtopicsList.size}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (subtopicsList.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.HourglassEmpty, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No Subtopics Added", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF475569))
                            Text("Subtopics are automatically mapped from JSON hierarchy.", fontSize = 11.sp, color = Color.Gray, textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(subtopicsList, key = { index, sub -> "sub_${index}_$sub" }) { index, subtopicName ->
                            val isExpanded = selectedSubtopicForDetail == subtopicName
                            val isDarkMode = isSystemInDarkTheme()
                            val palette = remember(index, subtopicName, isDarkMode) { PremiumCardColorSystem.getSubtopicPalette(index + 1, isDarkMode, subtopicName) }
                            val subQuestions: List<Question> = remember(subtopicName, topicQuestions) {
                                topicQuestions.filter { q ->
                                    val qSub = q.subtopic.trim()
                                    if (qSub.isNotBlank()) {
                                        qSub.equals(subtopicName.trim(), ignoreCase = true)
                                    } else {
                                        subtopicName.equals("General", ignoreCase = true) ||
                                        subtopicName.equals("Unassigned", ignoreCase = true)
                                    }
                                }
                            }

                            Surface(
                                color = palette.cardBgGradientStart,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, if (isExpanded) palette.mainAccent else palette.borderColor),
                                shadowElevation = if (isDarkMode) 0.dp else 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSubtopicForDetail = if (isExpanded) null else subtopicName
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = palette.mainAccent
                                            ) {
                                                Text(
                                                    text = "Subtopic ${index + 1}",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = subtopicName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${subQuestions.size} Questions",
                                        fontSize = 10.5.sp,
                                        color = palette.textSecondary,
                                        fontWeight = FontWeight.Medium
                                    )

                                    if (isExpanded) {
                                        var subQPage by remember(subtopicName) { mutableIntStateOf(0) }
                                        val qPageSize = 25
                                        val totalQPages = ((subQuestions.size + qPageSize - 1) / qPageSize).coerceAtLeast(1)
                                        val safeQPage = subQPage.coerceIn(0, totalQPages - 1)
                                        val pagedSubQuestions = remember(subQuestions, safeQPage) {
                                            subQuestions.drop(safeQPage * qPageSize).take(qPageSize)
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))
                                        HorizontalDivider(color = palette.borderColor)
                                        Spacer(modifier = Modifier.height(8.dp))

                                        if (subQuestions.isEmpty()) {
                                            Text(
                                                text = "No direct MCQs attached to this subtopic yet.",
                                                fontSize = 11.sp,
                                                color = Color.Gray
                                            )
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (subQuestions.size > qPageSize) {
                                                    com.example.ui.components.AdminPaginationControls(
                                                        currentPage = safeQPage,
                                                        totalItems = subQuestions.size,
                                                        pageSize = qPageSize,
                                                        onPageChange = { subQPage = it }
                                                    )
                                                }
                                                pagedSubQuestions.forEachIndexed { localIdx, q ->
                                                    val qIdx = safeQPage * qPageSize + localIdx
                                                    Surface(
                                                        color = palette.pillBg.copy(alpha = 0.5f),
                                                        shape = RoundedCornerShape(6.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(8.dp),
                                                            verticalAlignment = Alignment.Top,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                MathAndHighlightText(
                                                                    text = "Q${qIdx + 1}. ${q.questionText}",
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = palette.textPrimary
                                                                )
                                                                Spacer(modifier = Modifier.height(2.dp))
                                                                Text(
                                                                    text = "Correct: Option ${q.correctOption}",
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = palette.mainAccent
                                                                )
                                                            }

                                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                IconButton(
                                                                    onClick = { onEditQuestion(q) },
                                                                    modifier = Modifier.size(24.dp)
                                                                ) {
                                                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = palette.mainAccent, modifier = Modifier.size(14.dp))
                                                                }
                                                                IconButton(
                                                                    onClick = { onDeleteQuestion(q) },
                                                                    modifier = Modifier.size(24.dp)
                                                                ) {
                                                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// REUSABLE IMAGE THUMBNAIL SELECTOR & LIVE PREVIEW COMPONENT
// =============================================================================
@Composable
private fun AdminImageThumbnailSelector(
    label: String,
    imageUrl: String,
    onImageUrlChange: (String) -> Unit,
    entityType: String,
    titleForArtwork: String,
    themeCategory: String = "history",
    appId: String = SampleData.currentActiveAppId.value
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val imageUploadStatus by ImageStorageManager.uploadStatusState
    var isUploading by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        pendingCropUri = uri
    }

    pendingCropUri?.let { selectedUri ->
        val cropType = when (entityType.lowercase()) {
            "subject" -> UploadImageType.SUBJECT_IMAGE
            "unit" -> UploadImageType.UNIT_IMAGE
            "topic" -> UploadImageType.TOPIC_IMAGE
            else -> UploadImageType.POSTER_BANNER
        }
        AdminImageCropEditor(
            sourceUri = selectedUri,
            spec = cropType,
            onDismiss = { pendingCropUri = null },
            onCropped = { croppedUri ->
                pendingCropUri = null
                coroutineScope.launch {
                    isUploading = true
                    try {
                        val persistedUri = ImageStorageManager.persistPickedImage(
                            context = context,
                            sourceUri = croppedUri,
                            entityType = entityType,
                            awaitCloudSync = true,
                            appId = appId
                        )
                        onImageUrlChange(persistedUri)
                        Toast.makeText(
                            context,
                            "Image uploaded successfully",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (e: Exception) {
                        Toast.makeText(
                            context,
                            "Image upload failed: ${e.message ?: "Please try again."}",
                            Toast.LENGTH_LONG
                        ).show()
                    } finally {
                        isUploading = false
                    }
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF334155)
            )

            // Button to upload / pick from device gallery
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFEFF6FF),
                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                modifier = Modifier.clickable {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "Upload from device",
                        tint = Color(0xFF2563EB),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Upload Image",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2563EB)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Small Thumbnail Preview Card (Before Saving / Updating)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFF8FAFC),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Small Thumbnail (60dp x 60dp)
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFE2E8F0))
                        .border(1.5.dp, if (imageUrl.isNotBlank()) Color(0xFF2563EB) else Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isUploading) {
                        com.example.ui.components.PremiumRainbowLoader(
                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                            customDiameter = 22.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Uploading thumbnail"
                        )
                    } else if (imageUrl.isNotBlank()) {
                        AppFhdImage(
                            imageUrl = imageUrl,
                            contentDescription = "Thumbnail Preview",
                            themeCategory = themeCategory,
                            title = titleForArtwork.ifBlank { "Preview" },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Add image",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Add Image",
                                fontSize = 8.5.sp,
                                color = Color(0xFF64748B),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Metadata and Preview Status
                Column(modifier = Modifier.weight(1f)) {
                    val (statusText, statusBg, statusColor) = when {
                        isUploading -> Triple("Saving image...", Color(0xFFFEF3C7), Color(0xFFD97706))
                        imageUrl.startsWith("file://") -> Triple("Local Storage Image", Color(0xFFECFDF5), Color(0xFF059669))
                        imageUrl.startsWith("http") -> Triple("Web Image URL", Color(0xFFEFF6FF), Color(0xFF2563EB))
                        imageUrl.isNotBlank() -> Triple("Custom Image Set", Color(0xFFEFF6FF), Color(0xFF2563EB))
                        else -> Triple("No Image Selected", Color(0xFFF1F5F9), Color(0xFF64748B))
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusBg
                    ) {
                        Text(
                            text = statusText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = if (imageUrl.isNotBlank()) "Thumbnail preview ready to save" else "Tap thumbnail or button to pick photo",
                        fontSize = 11.5.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (imageUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Change",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB),
                                modifier = Modifier.clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            Text(
                                text = "•",
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1)
                            )
                            Text(
                                text = "Remove",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEF4444),
                                modifier = Modifier.clickable { onImageUrlChange("") }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (isUploading) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { imageUploadStatus?.progress ?: 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = imageUploadStatus?.message ?: "Preparing image upload...",
                    fontSize = 10.sp,
                    color = Color(0xFF0369A1),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Image URL input field with "Choose from Device" button right next to it
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = imageUrl,
                onValueChange = onImageUrlChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("https://... or choose photo", fontSize = 12.sp) },
                trailingIcon = {
                    if (imageUrl.isNotEmpty()) {
                        IconButton(onClick = { onImageUrlChange("") }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFF64748B), modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp)
            )

            // Dedicated "Choose from Device" / "Upload Image" Button right next to the Image URL field
            Button(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2563EB),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("btn_choose_from_device")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "Upload Image from Device",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "Choose from",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFDBEAFE),
                            lineHeight = 11.sp
                        )
                        Text(
                            text = "Device",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            lineHeight = 12.sp
                        )
                    }
                }
            }
        }

        // Recommended Dimensions Helper & Container Preview
        Spacer(modifier = Modifier.height(10.dp))
        val uploadSpec = when (entityType.lowercase()) {
            "subject" -> UploadImageType.SUBJECT_IMAGE
            "unit" -> UploadImageType.UNIT_IMAGE
            "topic" -> UploadImageType.TOPIC_IMAGE
            else -> UploadImageType.SUBJECT_IMAGE
        }
        RecommendedImageSizeHelper(
            spec = uploadSpec,
            imageSource = imageUrl,
            showContainerPreview = true
        )
    }
}

// =============================================================================
// SUBJECT EDIT / CREATE DIALOG
// =============================================================================
@Composable
private fun HomeNameVisibilityToggleCard(
    entityLabel: String,
    showNameOnHomeCard: Boolean,
    accentColor: Color,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (showNameOnHomeCard) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
        border = BorderStroke(
            1.dp,
            if (showNameOnHomeCard) Color(0xFFBBF7D0) else Color(0xFFFECACA)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (showNameOnHomeCard) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showNameOnHomeCard) Color(0xFF059669) else Color(0xFFDC2626),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Show $entityLabel Name on Home Screen Card",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = if (showNameOnHomeCard) {
                            "Visible on Home cards. Also always available in Statistics & Mock Tests."
                        } else {
                            "Hidden on Home cards only. Still available in Statistics, Mock Test Creation & Attempts."
                        },
                        fontSize = 10.5.sp,
                        color = Color(0xFF475569),
                        lineHeight = 14.sp
                    )
                }
            }
            Switch(
                checked = showNameOnHomeCard,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accentColor
                )
            )
        }
    }
}

@Composable
private fun SubjectEditDialog(
    appId: String,
    initialSubject: Subject?,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, category: String, categories: List<String>, imageUrl: String, heroQuote: String, displayOrder: Int, showNameOnHomeCard: Boolean, cardThemeName: String, nameFontSizeSp: Float) -> Unit
) {
    var name by remember { mutableStateOf(initialSubject?.name ?: "") }
    var selectedCategories by remember {
        val initialList = initialSubject?.getAssignedCategories() ?: listOf("prelims")
        mutableStateOf(initialList.toSet())
    }
    var imageUrl by remember { mutableStateOf(initialSubject?.imageUrl ?: "") }
    var cardThemeName by remember { mutableStateOf(initialSubject?.cardThemeName ?: "") }
    var nameFontSizeSp by remember { mutableStateOf(initialSubject?.nameFontSizeSp ?: 0f) }
    var heroQuote by remember { mutableStateOf(initialSubject?.heroQuote ?: "") }
    var displayOrder by remember { mutableStateOf((initialSubject?.displayOrder ?: 0).toString()) }
    var showNameOnHomeCard by remember { mutableStateOf(initialSubject?.showNameOnHomeCard ?: true) }
    var showPreview by remember { mutableStateOf(false) }

    if (showPreview) {
        val previewPreset = com.example.util.ContentDesignStudioManager.resolvePremiumGradientPreset(
            selectedThemeName = cardThemeName,
            fallbackSeed = initialSubject?.id ?: name,
            defaultIndex = displayOrder.toIntOrNull() ?: 0
        )
        AlertDialog(
            onDismissRequest = { showPreview = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Subject Preview (Unsaved Changes)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.example.ui.components.EntityGradientCardPreview(
                        cardTitle = name.ifBlank { "Untitled Subject" },
                        imageUrl = imageUrl,
                        preset = previewPreset,
                        statsPills = listOf(
                            "${initialSubject?.units?.size ?: 0} Units",
                            "${initialSubject?.units?.sumOf { it.topics.size } ?: 0} Topics"
                        )
                    )
                    Text("Display Order: ${displayOrder.ifBlank { "0" }}", fontSize = 12.sp, color = Color(0xFF334155))
                    Text("Categories: ${selectedCategories.joinToString(", ").uppercase()}", fontSize = 12.sp, color = Color(0xFF2563EB), fontWeight = FontWeight.Bold)
                    Text("Card Theme: ${cardThemeName.ifBlank { "Default (${previewPreset.name})" }}", fontSize = 12.sp, color = Color(0xFFBE185D), fontWeight = FontWeight.SemiBold)
                    if (heroQuote.isNotBlank()) {
                        Text("Tagline: $heroQuote", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showPreview = false }, shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))) {
                    Text("Close Preview")
                }
            }
        )
    }

    val canSaveSubject = (name.isNotBlank() || imageUrl.isNotBlank()) && selectedCategories.isNotEmpty()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Header (Fixed)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialSubject != null) "Edit Subject" else "Create New Subject",
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = Color(0xFF0F172A)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Form Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Subject Name
                    Column {
                        Text(
                            if (imageUrl.isNotBlank()) "Subject Name (optional with image)" else "Subject Name *",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Indian History / General Science") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    // Serial Order
                    Column {
                        Text("Display Order (1 is first)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = displayOrder,
                            onValueChange = { displayOrder = it.filter { ch -> ch.isDigit() } },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. 1") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    // Multi-Category Selection: Prelims, Mains, General
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Assign Categories (Select 1 or more) *",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF334155)
                            )
                            Text(
                                "${selectedCategories.size} selected",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedCategories.isNotEmpty()) Color(0xFF2563EB) else Color(0xFFDC2626)
                            )
                        }
                        Text(
                            "Subject will appear in the selected filter tabs in the User App.",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                        )

                        val categoryOptions = listOf(
                            Triple("prelims", "Prelims", Color(0xFFD97706)),
                            Triple("mains", "Mains", Color(0xFF2563EB)),
                            Triple("general", "General", Color(0xFF059669))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categoryOptions.forEach { (catKey, catLabel, catAccent) ->
                                val isChecked = selectedCategories.contains(catKey)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChecked) catAccent.copy(alpha = 0.12f) else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        if (isChecked) 1.5.dp else 1.dp,
                                        if (isChecked) catAccent else Color(0xFFE2E8F0)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            val newSet = selectedCategories.toMutableSet()
                                            if (isChecked) {
                                                if (newSet.size > 1) {
                                                    newSet.remove(catKey)
                                                }
                                            } else {
                                                newSet.add(catKey)
                                            }
                                            selectedCategories = newSet
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = if (isChecked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (isChecked) catAccent else Color(0xFF94A3B8),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = catLabel,
                                            fontWeight = if (isChecked) FontWeight.Black else FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = if (isChecked) catAccent else Color(0xFF475569)
                                        )
                                    }
                                }
                            }
                        }

                        // Quick Select All preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = if (selectedCategories.size == 3) "Clear Selection" else "Select All (Prelims + Mains + General)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB),
                                modifier = Modifier
                                    .clickable {
                                        if (selectedCategories.size == 3) {
                                            selectedCategories = setOf("prelims")
                                        } else {
                                            selectedCategories = setOf("prelims", "mains", "general")
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Subject Image & Small Thumbnail Preview
                    AdminImageThumbnailSelector(
                        label = "Subject Image / Artwork (Optional)",
                        imageUrl = imageUrl,
                        onImageUrlChange = { imageUrl = it },
                        entityType = "subject",
                        titleForArtwork = name.ifBlank { "Subject" },
                        themeCategory = "history",
                        appId = appId
                    )

                    com.example.ui.components.PremiumCardThemeSelector(
                        entityLabel = "Subject",
                        cardTitle = name.ifBlank { "Untitled Subject" },
                        imageUrl = imageUrl,
                        selectedThemeName = cardThemeName,
                        onThemeSelected = { cardThemeName = it },
                        defaultIndex = displayOrder.toIntOrNull() ?: 0,
                        statsPills = listOf(
                            "${initialSubject?.units?.size ?: 0} Units",
                            "${initialSubject?.units?.sumOf { it.topics.size } ?: 0} Topics"
                        ),
                        nameFontSizeSp = nameFontSizeSp,
                        onNameFontSizeChange = { nameFontSizeSp = it }
                    )

                    // Hero Quote / Subtitle
                    Column {
                        Text("Tagline / Subtitle", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = heroQuote,
                            onValueChange = { heroQuote = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Master APPSC History with 1,000+ MCQs") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    HomeNameVisibilityToggleCard(
                        entityLabel = "Subject",
                        showNameOnHomeCard = showNameOnHomeCard,
                        accentColor = Color(0xFF2563EB),
                        testTag = "subject_home_name_visibility_switch",
                        onCheckedChange = { showNameOnHomeCard = it }
                    )
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Sticky Bottom Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showPreview = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF2563EB))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview", color = Color(0xFF2563EB), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (canSaveSubject) {
                                    val catList = selectedCategories.toList()
                                    val primaryCategory = catList.joinToString(",")
                                    onSave(name.trim(), primaryCategory, catList, imageUrl.trim(), heroQuote.trim(), displayOrder.toIntOrNull() ?: 0, showNameOnHomeCard, cardThemeName.trim(), nameFontSizeSp)
                                }
                            },
                            enabled = canSaveSubject && !saving,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (saving) "Saving..." else if (initialSubject != null) "Apply Changes" else "Create Subject", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// UNIT EDIT / CREATE DIALOG
// =============================================================================
@Composable
private fun UnitEditDialog(
    appId: String,
    subjectName: String,
    initialUnit: UnitModel?,
    suggestedUnitNumber: Int,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (unitNumber: Int, name: String, imageUrl: String, subtitle: String, displayOrder: Int, showNameOnHomeCard: Boolean, cardThemeName: String, nameFontSizeSp: Float) -> Unit
) {
    var unitNumberText by remember { mutableStateOf((initialUnit?.unitNumber ?: suggestedUnitNumber).toString()) }
    var name by remember { mutableStateOf(initialUnit?.name ?: "") }
    var imageUrl by remember { mutableStateOf(initialUnit?.imageUrl ?: "") }
    var cardThemeName by remember { mutableStateOf(initialUnit?.cardThemeName ?: "") }
    var nameFontSizeSp by remember { mutableStateOf(initialUnit?.nameFontSizeSp ?: 0f) }
    var subtitle by remember { mutableStateOf(initialUnit?.subtitle ?: "") }
    var displayOrder by remember { mutableStateOf((initialUnit?.displayOrder ?: 0).toString()) }
    var showNameOnHomeCard by remember { mutableStateOf(initialUnit?.showNameOnHomeCard ?: true) }
    var showPreview by remember { mutableStateOf(false) }

    if (showPreview) {
        AlertDialog(
            onDismissRequest = { showPreview = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Unit Preview (Unsaved Changes)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Unit ${unitNumberText.ifBlank { "1" }}: ${name.ifBlank { "(Untitled Unit)" }}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                    Text("Parent Subject: $subjectName", fontSize = 12.sp, color = Color(0xFFD97706), fontWeight = FontWeight.SemiBold)
                    Text("Display Order: ${displayOrder.ifBlank { "0" }}", fontSize = 13.sp, color = Color(0xFF334155))
                    if (subtitle.isNotBlank()) {
                        Text("Subtitle: $subtitle", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                    if (imageUrl.isNotBlank()) {
                        Text("Image URL: $imageUrl", fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showPreview = false }, shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))) {
                    Text("Close Preview")
                }
            }
        )
    }

    val canSaveUnit = (name.isNotBlank() || imageUrl.isNotBlank()) && unitNumberText.toIntOrNull()?.let { it > 0 } == true
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Header (Fixed)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (initialUnit != null) "Edit Unit" else "Create New Unit",
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Parent: $subjectName",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD97706)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Form Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Unit Number
                    Column {
                        Text("Unit Number *", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = unitNumberText,
                            onValueChange = { unitNumberText = it.filter { ch -> ch.isDigit() } },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. 1, 2, 3") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    // Unit Name
                    Column {
                        Text(
                            if (imageUrl.isNotBlank()) "Unit Name (optional with image)" else "Unit Name *",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Ancient Indian History") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    // Serial Order
                    Column {
                        Text("Display Order (1 is first)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = displayOrder,
                            onValueChange = { displayOrder = it.filter { ch -> ch.isDigit() } },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. 1") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    // Unit Image & Small Thumbnail Preview
                    AdminImageThumbnailSelector(
                        label = "Unit Image / Artwork (Optional)",
                        imageUrl = imageUrl,
                        onImageUrlChange = { imageUrl = it },
                        entityType = "unit",
                        titleForArtwork = name.ifBlank { "Unit $unitNumberText" },
                        themeCategory = "history",
                        appId = appId
                    )

                    com.example.ui.components.PremiumCardThemeSelector(
                        entityLabel = "Unit",
                        cardTitle = name.ifBlank { "Unit $unitNumberText" },
                        imageUrl = imageUrl,
                        selectedThemeName = cardThemeName,
                        onThemeSelected = { cardThemeName = it },
                        defaultIndex = unitNumberText.toIntOrNull() ?: 0,
                        statsPills = listOf("${initialUnit?.topics?.size ?: 0} Topics"),
                        nameFontSizeSp = nameFontSizeSp,
                        onNameFontSizeChange = { nameFontSizeSp = it }
                    )

                    // Subtitle
                    Column {
                        Text("Subtitle / Description", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = subtitle,
                            onValueChange = { subtitle = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Indus Valley, Vedic Era, and Mauryan Empire") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    HomeNameVisibilityToggleCard(
                        entityLabel = "Unit",
                        showNameOnHomeCard = showNameOnHomeCard,
                        accentColor = Color(0xFFD97706),
                        testTag = "unit_home_name_visibility_switch",
                        onCheckedChange = { showNameOnHomeCard = it }
                    )
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Sticky Bottom Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showPreview = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFD97706))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview", color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                val unitNumber = unitNumberText.toIntOrNull()
                                if (canSaveUnit && unitNumber != null) {
                                    onSave(unitNumber, name.trim(), imageUrl.trim(), subtitle.trim(), displayOrder.toIntOrNull() ?: 0, showNameOnHomeCard, cardThemeName.trim(), nameFontSizeSp)
                                }
                            },
                            enabled = canSaveUnit && !saving,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (saving) "Saving..." else if (initialUnit != null) "Apply Changes" else "Create Unit", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// TOPIC EDIT / CREATE DIALOG
// =============================================================================
@Composable
private fun TopicEditDialog(
    appId: String,
    subjectName: String,
    unitName: String,
    unitNumber: Int,
    initialTopic: TopicModel?,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        imageUrl: String,
        estimatedMcqs: String,
        difficulty: String,
        subtitle: String,
        displayOrder: Int,
        showMcq: Boolean,
        showTheory: Boolean,
        showPdf: Boolean,
        theoryTitle: String,
        theoryUrl: String,
        theoryContent: String,
        showNameOnHomeCard: Boolean,
        cardThemeName: String,
        nameFontSizeSp: Float
    ) -> Unit
) {
    var name by remember { mutableStateOf(initialTopic?.name ?: "") }
    var imageUrl by remember { mutableStateOf(initialTopic?.imageUrl ?: "") }
    var cardThemeName by remember { mutableStateOf(initialTopic?.cardThemeName ?: "") }
    var nameFontSizeSp by remember { mutableStateOf(initialTopic?.nameFontSizeSp ?: 0f) }
    var estimatedMcqs by remember { mutableStateOf(initialTopic?.estimatedMcqs ?: "50 MCQs") }
    var difficulty by remember { mutableStateOf(initialTopic?.difficulty ?: "Medium") }
    var subtitle by remember { mutableStateOf(initialTopic?.subtitle ?: "") }
    var displayOrder by remember { mutableStateOf((initialTopic?.displayOrder ?: 0).toString()) }
    var showNameOnHomeCard by remember { mutableStateOf(initialTopic?.showNameOnHomeCard ?: true) }

    // Three Independent Content Formats & Visibility Toggles
    var showMcq by remember { mutableStateOf(initialTopic?.showMcq ?: true) }
    var showTheory by remember { mutableStateOf(initialTopic?.showTheory ?: true) }
    var showPdf by remember { mutableStateOf(initialTopic?.showPdf ?: true) }
    var theoryTitle by remember { mutableStateOf(initialTopic?.theoryTitle ?: "") }
    var theoryUrl by remember { mutableStateOf(initialTopic?.theoryUrl ?: "") }
    var theoryContent by remember { mutableStateOf(initialTopic?.theoryContent ?: "") }

    var showPreview by remember { mutableStateOf(false) }

    if (showPreview) {
        AlertDialog(
            onDismissRequest = { showPreview = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Topic Preview (Unsaved Changes)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Topic: ${name.ifBlank { "(Untitled Topic)" }}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                    Text("Parent: $subjectName • Unit $unitNumber", fontSize = 12.sp, color = Color(0xFF059669), fontWeight = FontWeight.SemiBold)
                    Text("Formats Enabled -> MCQ: $showMcq | Theory: $showTheory | PDF: $showPdf", fontSize = 11.sp, color = Color(0xFF2563EB))
                    Text("Display Order: ${displayOrder.ifBlank { "0" }}", fontSize = 13.sp, color = Color(0xFF334155))
                }
            },
            confirmButton = {
                Button(onClick = { showPreview = false }, shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))) {
                    Text("Close Preview")
                }
            }
        )
    }

    val canSaveTopic = name.isNotBlank() || imageUrl.isNotBlank()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Header (Fixed)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (initialTopic != null) "Edit Topic & Multi-Format Content" else "Create New Topic",
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "$subjectName  •  Unit $unitNumber",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF059669)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Form Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Topic Name
                    Column {
                        Text(
                            if (imageUrl.isNotBlank()) "Topic Name (optional with image)" else "Topic Name *",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Indus Valley Civilization & Harappan Culture") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    // Serial Order
                    Column {
                        Text("Display Order (1 is first)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = displayOrder,
                            onValueChange = { displayOrder = it.filter { ch -> ch.isDigit() } },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. 1") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    // Topic Image & Small Thumbnail Preview
                    AdminImageThumbnailSelector(
                        label = "Topic Image / Artwork (Optional)",
                        imageUrl = imageUrl,
                        onImageUrlChange = { imageUrl = it },
                        entityType = "topic",
                        titleForArtwork = name.ifBlank { "Topic" },
                        themeCategory = "history",
                        appId = appId
                    )

                    com.example.ui.components.PremiumCardThemeSelector(
                        entityLabel = "Topic",
                        cardTitle = name.ifBlank { "Untitled Topic" },
                        imageUrl = imageUrl,
                        selectedThemeName = cardThemeName,
                        onThemeSelected = { cardThemeName = it },
                        defaultIndex = displayOrder.toIntOrNull() ?: 0,
                        statsPills = listOf(estimatedMcqs.ifBlank { "50 MCQs" }),
                        nameFontSizeSp = nameFontSizeSp,
                        onNameFontSizeChange = { nameFontSizeSp = it }
                    )

                    // Estimated MCQs & Difficulty Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Estimated MCQs", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = estimatedMcqs,
                                onValueChange = { estimatedMcqs = it },
                                placeholder = { Text("e.g. 60 MCQs") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text("Difficulty", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf("Easy", "Medium", "Hard").forEach { diff ->
                                    val isSelected = difficulty.equals(diff, ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isSelected) Color(0xFF059669) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { difficulty = diff }
                                    ) {
                                        Text(
                                            text = diff,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else Color(0xFF475569),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Subtitle
                    Column {
                        Text("Subtitle / Description", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = subtitle,
                            onValueChange = { subtitle = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Key archaeological sites & chronological timeline") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    HomeNameVisibilityToggleCard(
                        entityLabel = "Topic",
                        showNameOnHomeCard = showNameOnHomeCard,
                        accentColor = Color(0xFF059669),
                        testTag = "topic_home_name_visibility_switch",
                        onCheckedChange = { showNameOnHomeCard = it }
                    )

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    // ==========================================================
                    // 3 INDEPENDENT CONTENT FORMATS & VISIBILITY CONTROLS
                    // ==========================================================
                    Text(
                        text = "Independent Content Formats & Visibility",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Enable/disable content formats independently without overwriting each other.",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = showMcq,
                            onClick = { showMcq = !showMcq },
                            label = { Text("MCQ Practice", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                        FilterChip(
                            selected = showTheory,
                            onClick = { showTheory = !showTheory },
                            label = { Text("Theory Learning", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                        FilterChip(
                            selected = showPdf,
                            onClick = { showPdf = !showPdf },
                            label = { Text("PDF Materials", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }

                    // Theory Content Management Section (always editable — decoupled from visibility toggle)
                    run {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Theory Learning Content Management",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF2563EB)
                                )

                                Column {
                                    Text("Theory Title / Heading", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    OutlinedTextField(
                                        value = theoryTitle,
                                        onValueChange = { theoryTitle = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("e.g. Comprehensive Notes on Indus Valley Civilization") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }

                                Column {
                                    Text("Theory URL / Website Import Link", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    OutlinedTextField(
                                        value = theoryUrl,
                                        onValueChange = { theoryUrl = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("https://example.com/educational-article") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }

                                Column {
                                    Text("Theory Notes / Manual Content", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    OutlinedTextField(
                                        value = theoryContent,
                                        onValueChange = { theoryContent = it },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp),
                                        placeholder = { Text("Enter formatted educational content, bullet points, definitions, and explanations...") },
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Sticky Bottom Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showPreview = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF059669))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview", color = Color(0xFF059669), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (canSaveTopic) {
                                    onSave(
                                        name.trim(),
                                        imageUrl.trim(),
                                        estimatedMcqs.trim(),
                                        difficulty,
                                        subtitle.trim(),
                                        displayOrder.toIntOrNull() ?: 0,
                                        showMcq,
                                        showTheory,
                                        showPdf,
                                        theoryTitle.trim(),
                                        theoryUrl.trim(),
                                        theoryContent.trim(),
                                        showNameOnHomeCard,
                                        cardThemeName.trim(),
                                        nameFontSizeSp
                                    )
                                }
                            },
                            enabled = canSaveTopic && !saving,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (saving) "Saving..." else if (initialTopic != null) "Apply Changes" else "Create Topic", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// QUICK IMAGE URL UPDATE DIALOG
// =============================================================================
@Composable
private fun QuickImageUpdateDialog(
    appId: String,
    targetTitle: String,
    currentUrl: String,
    entityType: String,
    onDismiss: () -> Unit,
    onSave: (newUrl: String) -> Unit
) {
    var urlInput by remember { mutableStateOf(currentUrl) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Update Image",
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = targetTitle,
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                // Interactive Image Selector & Small Thumbnail Preview
                AdminImageThumbnailSelector(
                    label = "Image Source & Live Preview",
                    imageUrl = urlInput,
                    onImageUrlChange = { urlInput = it },
                    entityType = entityType,
                    titleForArtwork = targetTitle,
                    themeCategory = "history",
                    appId = appId
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF64748B))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(urlInput.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save Image", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Helper Sealed Classes for State Management
private sealed class ImageUpdateTarget(val title: String, val currentUrl: String) {
    class Subject(val subjectId: String, title: String, currentUrl: String) : ImageUpdateTarget(title, currentUrl)
    class Unit(val subjectId: String, val unitId: String, title: String, currentUrl: String) : ImageUpdateTarget(title, currentUrl)
    class Topic(val subjectId: String, val unitId: String, val topicId: String, title: String, currentUrl: String) : ImageUpdateTarget(title, currentUrl)
}

private sealed class DeleteTarget {
    class Subject(val subject: com.example.model.Subject) : DeleteTarget()
    class Unit(val subjectId: String, val unit: com.example.model.UnitModel) : DeleteTarget()
    class Topic(val subjectId: String, val unitId: String, val topic: com.example.model.TopicModel) : DeleteTarget()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionEditDialog(
    question: Question,
    onDismiss: () -> Unit,
    onSave: (Question) -> Unit
) {
    var questionText by remember { mutableStateOf(question.questionText) }
    var optionA by remember { mutableStateOf(question.options["A"] ?: "") }
    var optionB by remember { mutableStateOf(question.options["B"] ?: "") }
    var optionC by remember { mutableStateOf(question.options["C"] ?: "") }
    var optionD by remember { mutableStateOf(question.options["D"] ?: "") }
    var correctOption by remember { mutableStateOf(question.correctOption) }
    var explanationText by remember { mutableStateOf(question.explanation ?: "") }
    var questionHighlights by remember { mutableStateOf(question.questionHighlights) }
    var explanationHighlights by remember { mutableStateOf(question.explanationHighlights) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Edit Question & Highlights",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = Color(0xFF1E293B)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = questionText,
                    onValueChange = { questionText = it },
                    label = { Text("Question Text (Supports LaTeX)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = optionA,
                        onValueChange = { optionA = it },
                        label = { Text("Option A") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    OutlinedTextField(
                        value = optionB,
                        onValueChange = { optionB = it },
                        label = { Text("Option B") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = optionC,
                        onValueChange = { optionC = it },
                        label = { Text("Option C") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    OutlinedTextField(
                        value = optionD,
                        onValueChange = { optionD = it },
                        label = { Text("Option D") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    )
                }

                Text("Correct Option:", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("A", "B", "C", "D").forEach { opt ->
                        FilterChip(
                            selected = correctOption == opt,
                            onClick = { correctOption = opt },
                            label = { Text(opt) }
                        )
                    }
                }

                OutlinedTextField(
                    value = explanationText,
                    onValueChange = { explanationText = it },
                    label = { Text("Explanation (Supports LaTeX)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val updated = question.copy(
                                questionText = questionText,
                                options = mapOf("A" to optionA, "B" to optionB, "C" to optionC, "D" to optionD),
                                correctOption = correctOption,
                                explanation = explanationText,
                                questionHighlights = questionHighlights,
                                explanationHighlights = explanationHighlights
                            )
                            onSave(updated)
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Save Changes")
                    }
                }
            }
        }
    }
}

@Composable
fun QuestionDeleteConfirmDialog(
    question: Question,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete Question?") },
        text = { Text("Are you sure you want to delete this question? This action cannot be undone.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
            ) {
                Text("Delete", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
