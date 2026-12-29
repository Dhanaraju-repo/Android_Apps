package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.*
import com.example.repository.FirebaseProjectRepository
import com.example.ui.theme.AdminPastelTokens
import com.example.util.AdminSessionManager
import kotlinx.coroutines.launch

/**
 * Central Admin Panel - Firebase Project Management & App-wise Mapping
 * Allows managing all 264 Android applications under one centralized dashboard:
 * - Register & edit Firebase Projects (with 30-app quota tracking)
 * - Activate/deactivate projects
 * - Assign apps to projects
 * - Manage Package Names, App IDs, and SHA-1/SHA-256 fingerprints
 * - Real-time validation and error diagnostics
 * - Generate/export google-services.json for any project
 */
@Composable
fun AdminFirebaseProjectManagerTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val isSuperAdmin = remember(context) { AdminSessionManager.isSingleAdminSession(context) }
    val projects by FirebaseProjectRepository.projectsFlow.collectAsStateWithLifecycle()
    val appMappings by FirebaseProjectRepository.appMappingsFlow.collectAsStateWithLifecycle()
    val isLoading by FirebaseProjectRepository.isLoadingFlow.collectAsStateWithLifecycle()
    val lastMessage by FirebaseProjectRepository.lastMessageFlow.collectAsStateWithLifecycle()

    var activeSubTab by remember { mutableIntStateOf(0) } // 0 = Firebase Projects, 1 = App Mappings, 2 = JSON Export & Diagnostics
    var searchQuery by remember { mutableStateOf("") }
    var selectedProjectFilter by remember { mutableStateOf("ALL") }
    var selectedStatusFilter by remember { mutableStateOf<FirebaseMappingStatus?>(null) }

    // Dialog states
    var showProjectDialog by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<FirebaseProjectConfig?>(null) }

    var showAppMappingDialog by remember { mutableStateOf(false) }
    var editingMapping by remember { mutableStateOf<AppFirebaseMapping?>(null) }

    var previewJsonProjectId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        FirebaseProjectRepository.initialize(context)
    }

    LaunchedEffect(lastMessage) {
        lastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    if (!isSuperAdmin) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.RoseBg),
            border = BorderStroke(1.dp, AdminPastelTokens.RoseBorder),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Access Restricted",
                    tint = AdminPastelTokens.RoseAccent,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Super-Admin Access Required",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = AdminPastelTokens.RoseAccent
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Firebase Project Management is restricted to the Primary Administrator. Please log in with administrator credentials.",
                    color = AdminPastelTokens.InkSecondary,
                    fontSize = 14.sp
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AdminPastelTokens.CanvasWarm)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // Header Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
            border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AdminPastelTokens.LavenderBg,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SettingsApplications,
                                contentDescription = "Firebase Projects",
                                tint = AdminPastelTokens.LavenderAccent
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Firebase Project Management",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = AdminPastelTokens.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "264 active apps across 9 Firebase projects (max 30/project)",
                            fontSize = 11.5.sp,
                            color = AdminPastelTokens.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = {
                        editingProject = null
                        showProjectDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.LavenderAccent),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .testTag("btn_register_firebase_project")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Register Project", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }

                // Stats Grid (2x2 on narrow mobile, 4x1 on wide)
                val activeCount = projects.count { it.isActive }
                val totalApps = appMappings.size
                val validApps = appMappings.count { it.status == FirebaseMappingStatus.VALID }
                val pendingApps = appMappings.count { it.status != FirebaseMappingStatus.VALID }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth < 520.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatChip(
                                    title = "Projects",
                                    value = "${projects.size} ($activeCount Active)",
                                    bgColor = AdminPastelTokens.LavenderBg,
                                    textColor = AdminPastelTokens.LavenderAccent,
                                    modifier = Modifier.weight(1f)
                                )
                                StatChip(
                                    title = "Catalog Apps",
                                    value = "$totalApps Apps",
                                    bgColor = AdminPastelTokens.SkyBg,
                                    textColor = AdminPastelTokens.SkyAccent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatChip(
                                    title = "Valid Mappings",
                                    value = "$validApps OK",
                                    bgColor = AdminPastelTokens.MintBg,
                                    textColor = AdminPastelTokens.MintAccent,
                                    modifier = Modifier.weight(1f)
                                )
                                StatChip(
                                    title = "Needs Action",
                                    value = "$pendingApps Pending",
                                    bgColor = if (pendingApps > 0) AdminPastelTokens.PeachBg else AdminPastelTokens.SageBg,
                                    textColor = if (pendingApps > 0) AdminPastelTokens.PeachAccent else AdminPastelTokens.SageAccent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatChip(
                                title = "Projects",
                                value = "${projects.size} ($activeCount Active)",
                                bgColor = AdminPastelTokens.LavenderBg,
                                textColor = AdminPastelTokens.LavenderAccent,
                                modifier = Modifier.weight(1f)
                            )
                            StatChip(
                                title = "Catalog Apps",
                                value = "$totalApps Apps",
                                bgColor = AdminPastelTokens.SkyBg,
                                textColor = AdminPastelTokens.SkyAccent,
                                modifier = Modifier.weight(1f)
                            )
                            StatChip(
                                title = "Valid Mappings",
                                value = "$validApps OK",
                                bgColor = AdminPastelTokens.MintBg,
                                textColor = AdminPastelTokens.MintAccent,
                                modifier = Modifier.weight(1f)
                            )
                            StatChip(
                                title = "Needs Action",
                                value = "$pendingApps Pending",
                                bgColor = if (pendingApps > 0) AdminPastelTokens.PeachBg else AdminPastelTokens.SageBg,
                                textColor = if (pendingApps > 0) AdminPastelTokens.PeachAccent else AdminPastelTokens.SageAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Navigation Sub-Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SubTabPill(
                title = "Firebase Projects (${projects.size})",
                selected = activeSubTab == 0,
                icon = Icons.Default.Cloud,
                onClick = { activeSubTab = 0 }
            )
            SubTabPill(
                title = "App Mappings (${appMappings.size})",
                selected = activeSubTab == 1,
                icon = Icons.Default.Apps,
                onClick = { activeSubTab = 1 }
            )
            SubTabPill(
                title = "Export & Verification",
                selected = activeSubTab == 2,
                icon = Icons.Default.Code,
                onClick = { activeSubTab = 2 }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Sub-Tab Content
        when (activeSubTab) {
            0 -> ProjectsListSection(
                projects = projects,
                onEdit = {
                    editingProject = it
                    showProjectDialog = true
                },
                onToggleActive = { projId, active ->
                    scope.launch {
                        FirebaseProjectRepository.toggleProjectActive(projectId = projId, isActive = active, context = context)
                    }
                },
                onViewApps = { projId ->
                    selectedProjectFilter = projId
                    activeSubTab = 1
                },
                onExportJson = { projId ->
                    previewJsonProjectId = projId
                    activeSubTab = 2
                }
            )
            1 -> AppMappingsSection(
                mappings = appMappings,
                projects = projects,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                selectedProjectFilter = selectedProjectFilter,
                onProjectFilterChange = { selectedProjectFilter = it },
                selectedStatusFilter = selectedStatusFilter,
                onStatusFilterChange = { selectedStatusFilter = it },
                onEditMapping = { mapping ->
                    editingMapping = mapping
                    showAppMappingDialog = true
                }
            )
            2 -> ExportAndVerificationSection(
                projects = projects,
                appMappings = appMappings,
                selectedProjectId = previewJsonProjectId,
                onSelectProject = { previewJsonProjectId = it },
                onCopy = { text ->
                    clipboard.setText(AnnotatedString(text))
                    Toast.makeText(context, "Copied google-services.json to clipboard", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    // Project Upsert Dialog
    if (showProjectDialog) {
        ProjectEditorDialog(
            initialProject = editingProject,
            onDismiss = { showProjectDialog = false },
            onSave = { updated ->
                scope.launch {
                    FirebaseProjectRepository.upsertProject(project = updated, context = context)
                    showProjectDialog = false
                }
            }
        )
    }

    // App Mapping Editor Dialog
    if (showAppMappingDialog && editingMapping != null) {
        AppMappingEditorDialog(
            mapping = editingMapping!!,
            projects = projects,
            onDismiss = { showAppMappingDialog = false },
            onSave = { updated ->
                scope.launch {
                    FirebaseProjectRepository.upsertAppMapping(mapping = updated, context = context)
                    showAppMappingDialog = false
                }
            }
        )
    }
}

@Composable
private fun StatChip(
    title: String,
    value: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = bgColor,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, fontSize = 11.sp, color = AdminPastelTokens.InkMuted, maxLines = 1)
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1)
        }
    }
}

@Composable
private fun SubTabPill(
    title: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) AdminPastelTokens.LavenderAccent else AdminPastelTokens.SurfaceElevated,
        border = BorderStroke(1.dp, if (selected) AdminPastelTokens.LavenderAccent else AdminPastelTokens.LavenderBorder),
        onClick = onClick,
        modifier = Modifier.height(38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else AdminPastelTokens.LavenderAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else AdminPastelTokens.InkPrimary
            )
        }
    }
}

@Composable
private fun ProjectsListSection(
    projects: List<FirebaseProjectConfig>,
    onEdit: (FirebaseProjectConfig) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onViewApps: (String) -> Unit,
    onExportJson: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(projects, key = { it.projectId }) { project ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                border = BorderStroke(1.dp, if (project.isActive) AdminPastelTokens.LavenderBorder else Color.LightGray),
                shape = RoundedCornerShape(12.dp)
            ) {
                BoxWithConstraints {
                    val isWide = maxWidth >= 520.dp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isWide) {
                                Text(
                                    text = project.projectName,
                                    modifier = Modifier.weight(1f),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AdminPastelTokens.InkPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                ProjectStatusBadges(project)
                            } else {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = project.projectName,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AdminPastelTokens.InkPrimary
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    ProjectStatusBadges(project)
                                }
                            }

                            Switch(
                                checked = project.isActive,
                                onCheckedChange = { onToggleActive(project.projectId, it) }
                            )
                        }

                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = "Project ID: ${project.projectId}",
                                    modifier = Modifier.weight(1f),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AdminPastelTokens.InkSecondary
                                )
                                Text(
                                    text = "Number: ${project.projectNumber}",
                                    modifier = Modifier.weight(1f),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AdminPastelTokens.InkSecondary
                                )
                            }
                        } else {
                            Text(
                                text = "Project ID: ${project.projectId}",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = AdminPastelTokens.InkSecondary
                            )
                            Text(
                                text = "Number: ${project.projectNumber}",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = AdminPastelTokens.InkSecondary
                            )
                        }

                        if (project.defaultStorageBucket.isNotEmpty()) {
                            Text(
                                text = "Bucket: ${project.defaultStorageBucket}",
                                fontSize = 11.sp,
                                color = AdminPastelTokens.InkMuted
                            )
                        }

                        val quotaFraction =
                            (project.assignedAppCount.toFloat() / project.maxAllowedApps.toFloat()).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "App Capacity Quota",
                                fontSize = 11.sp,
                                color = AdminPastelTokens.InkMuted
                            )
                            Text(
                                text = "${project.assignedAppCount} / ${project.maxAllowedApps} apps (${(quotaFraction * 100).toInt()}%)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (quotaFraction >= 1f) AdminPastelTokens.RoseAccent else AdminPastelTokens.InkPrimary
                            )
                        }

                        LinearProgressIndicator(
                            progress = { quotaFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = if (quotaFraction >= 1f) AdminPastelTokens.RoseAccent else AdminPastelTokens.LavenderAccent,
                            trackColor = Color(0xFFE2E8F0)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onViewApps(project.projectId) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("View Apps", fontSize = 10.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = { onExportJson(project.projectId) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Export JSON", fontSize = 10.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }

                            Button(
                                onClick = { onEdit(project) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.LavenderAccent),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.weight(0.8f).height(36.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Edit", fontSize = 10.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectStatusBadges(project: FirebaseProjectConfig) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (project.isActive) AdminPastelTokens.MintBg else Color(0xFFF1F5F9)
        ) {
            Text(
                text = if (project.isActive) "ACTIVE" else "INACTIVE",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (project.isActive) AdminPastelTokens.MintAccent else Color.Gray,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = AdminPastelTokens.SkyBg
        ) {
            Text(
                text = project.environment.name,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = AdminPastelTokens.SkyAccent,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun AppMappingsSection(
    mappings: List<AppFirebaseMapping>,
    projects: List<FirebaseProjectConfig>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedProjectFilter: String,
    onProjectFilterChange: (String) -> Unit,
    selectedStatusFilter: FirebaseMappingStatus?,
    onStatusFilterChange: (FirebaseMappingStatus?) -> Unit,
    onEditMapping: (AppFirebaseMapping) -> Unit
) {
    val filtered = remember(mappings, searchQuery, selectedProjectFilter, selectedStatusFilter) {
        val q = searchQuery.trim().lowercase()
        mappings.filter { m ->
            val matchSearch = q.isEmpty() ||
                m.appName.lowercase().contains(q) ||
                m.appId.lowercase().contains(q) ||
                m.packageName.lowercase().contains(q) ||
                m.firebaseProjectId.lowercase().contains(q)

            val matchProject = selectedProjectFilter == "ALL" || m.firebaseProjectId.equals(selectedProjectFilter, ignoreCase = true)
            val matchStatus = selectedStatusFilter == null || m.status == selectedStatusFilter

            matchSearch && matchProject && matchStatus
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search & Filters Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search by name, package or app ID...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(10.dp),
                singleLine = true
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Filter chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedProjectFilter == "ALL",
                onClick = { onProjectFilterChange("ALL") },
                label = { Text("All Projects", fontSize = 12.sp) }
            )
            projects.forEach { proj ->
                FilterChip(
                    selected = selectedProjectFilter == proj.projectId,
                    onClick = { onProjectFilterChange(proj.projectId) },
                    label = { Text(proj.projectName, fontSize = 12.sp) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Showing ${filtered.size} of ${mappings.size} applications",
            fontSize = 12.sp,
            color = AdminPastelTokens.InkMuted
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.appId }) { mapping ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                    border = BorderStroke(1.dp, when (mapping.status) {
                        FirebaseMappingStatus.VALID -> AdminPastelTokens.MintBorder
                        FirebaseMappingStatus.PENDING -> AdminPastelTokens.ButterBorder
                        else -> AdminPastelTokens.RoseBorder
                    }),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mapping.appName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AdminPastelTokens.InkPrimary
                                )
                                Text(
                                    text = mapping.packageName,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AdminPastelTokens.InkSecondary
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = when (mapping.status) {
                                    FirebaseMappingStatus.VALID -> AdminPastelTokens.MintBg
                                    FirebaseMappingStatus.PENDING -> AdminPastelTokens.ButterBg
                                    else -> AdminPastelTokens.RoseBg
                                }
                            ) {
                                Text(
                                    text = mapping.status.name,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when (mapping.status) {
                                        FirebaseMappingStatus.VALID -> AdminPastelTokens.MintAccent
                                        FirebaseMappingStatus.PENDING -> AdminPastelTokens.ButterAccent
                                        else -> AdminPastelTokens.RoseAccent
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Project: ${mapping.firebaseProjectId}",
                                fontSize = 11.sp,
                                color = AdminPastelTokens.LavenderAccent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (mapping.firebaseAppId.isBlank()) {
                                    "App ID: Not assigned"
                                } else {
                                    "App ID: ${mapping.firebaseAppId.take(18)}..."
                                },
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = AdminPastelTokens.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!mapping.validationMessage.isNullOrEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = mapping.validationMessage,
                                fontSize = 11.sp,
                                color = if (mapping.status == FirebaseMappingStatus.VALID) AdminPastelTokens.MintAccent else AdminPastelTokens.RoseAccent
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = { onEditMapping(mapping) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.LavenderAccent),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Configure Mappings & Keys", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportAndVerificationSection(
    projects: List<FirebaseProjectConfig>,
    appMappings: List<AppFirebaseMapping>,
    selectedProjectId: String?,
    onSelectProject: (String) -> Unit,
    onCopy: (String) -> Unit
) {
    var activeProjectId by remember(selectedProjectId, projects) {
        mutableStateOf(selectedProjectId ?: projects.firstOrNull()?.projectId ?: "")
    }

    val jsonOutput = remember(activeProjectId, projects, appMappings) {
        if (activeProjectId.isEmpty()) "" else FirebaseProjectRepository.generateGoogleServicesJson(activeProjectId)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
            border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Automated google-services.json Generator",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = AdminPastelTokens.InkPrimary
                )
                Text(
                    text = "Generates multi-client google-services.json containing all registered package names for the selected project.",
                    fontSize = 12.sp,
                    color = AdminPastelTokens.InkMuted
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    projects.forEach { proj ->
                        FilterChip(
                            selected = activeProjectId == proj.projectId,
                            onClick = {
                                activeProjectId = proj.projectId
                                onSelectProject(proj.projectId)
                            },
                            label = { Text(proj.projectName, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Target Project: $activeProjectId",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = AdminPastelTokens.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Button(
                onClick = { onCopy(jsonOutput) },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.MintAccent),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy JSON", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFF8FAFC),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1))
        ) {
            LazyColumn(modifier = Modifier.padding(14.dp)) {
                item {
                    Text(
                        text = jsonOutput,
                        color = Color(0xFF0F172A),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectEditorDialog(
    initialProject: FirebaseProjectConfig?,
    onDismiss: () -> Unit,
    onSave: (FirebaseProjectConfig) -> Unit
) {
    var projectId by remember { mutableStateOf(initialProject?.projectId ?: "") }
    var projectName by remember { mutableStateOf(initialProject?.projectName ?: "") }
    var projectNumber by remember { mutableStateOf(initialProject?.projectNumber ?: "") }
    var storageBucket by remember { mutableStateOf(initialProject?.defaultStorageBucket ?: "") }
    var webClientId by remember { mutableStateOf(initialProject?.defaultWebClientId ?: "") }
    var authDomain by remember { mutableStateOf(initialProject?.authDomain ?: "") }
    var notes by remember { mutableStateOf(initialProject?.description ?: "") }
    var environment by remember { mutableStateOf(initialProject?.environment ?: FirebaseEnvironment.PRODUCTION) }

    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialProject == null) "Register Firebase Project" else "Edit Firebase Project",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 450.dp)
            ) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        OutlinedTextField(
                            value = projectId,
                            onValueChange = {
                                projectId = it.trim().lowercase()
                                if (storageBucket.isBlank() && it.isNotBlank()) {
                                    storageBucket = "$it.firebasestorage.app"
                                }
                            },
                            label = { Text("Project ID (e.g. android-apps-001)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            enabled = initialProject == null
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = projectName,
                            onValueChange = { projectName = it },
                            label = { Text("Project Display Name") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = projectNumber,
                            onValueChange = { projectNumber = it.trim() },
                            label = { Text("Project Number (10-14 digits)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = storageBucket,
                            onValueChange = { storageBucket = it.trim() },
                            label = { Text("Default Storage Bucket") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = webClientId,
                            onValueChange = { webClientId = it.trim() },
                            label = { Text("OAuth 2.0 Web Client ID (Optional)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Region & Notes (e.g. AP State Exams)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = false,
                            maxLines = 2
                        )
                    }

                    if (errorMsg != null) {
                        item {
                            Text(errorMsg!!, color = AdminPastelTokens.RoseAccent, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!FirebaseProjectValidator.isValidProjectId(projectId)) {
                        errorMsg = "Invalid Project ID: must be 6-30 lowercase letters/digits/hyphens."
                        return@Button
                    }
                    if (!FirebaseProjectValidator.isValidProjectNumber(projectNumber)) {
                        errorMsg = "Invalid Project Number: must be 10-14 digits."
                        return@Button
                    }
                    errorMsg = null
                    onSave(
                        FirebaseProjectConfig(
                            projectId = projectId,
                            projectName = projectName.ifBlank { projectId },
                            projectNumber = projectNumber,
                            defaultStorageBucket = storageBucket.ifBlank { "$projectId.firebasestorage.app" },
                            defaultWebClientId = webClientId,
                            authDomain = authDomain.ifBlank { "$projectId.firebaseapp.com" },
                            environment = environment,
                            isActive = initialProject?.isActive ?: true,
                            description = notes,
                            assignedAppCount = initialProject?.assignedAppCount ?: 0
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.LavenderAccent)
            ) {
                Text("Save Project")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun AppMappingEditorDialog(
    mapping: AppFirebaseMapping,
    projects: List<FirebaseProjectConfig>,
    onDismiss: () -> Unit,
    onSave: (AppFirebaseMapping) -> Unit
) {
    var selectedProjectId by remember { mutableStateOf(mapping.firebaseProjectId) }
    var packageName by remember { mutableStateOf(mapping.packageName) }
    var firebaseAppId by remember { mutableStateOf(mapping.firebaseAppId) }
    var debugSha1 by remember { mutableStateOf(mapping.sha1Debug) }
    var debugSha256 by remember { mutableStateOf(mapping.sha256Debug) }
    var releaseSha1 by remember { mutableStateOf(mapping.sha1Release) }
    var releaseSha256 by remember { mutableStateOf(mapping.sha256Release) }

    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Configure App Firebase Mapping", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(mapping.appName, fontSize = 13.sp, color = AdminPastelTokens.InkMuted)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
            ) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Text("Assigned Firebase Project:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            projects.forEach { p ->
                                FilterChip(
                                    selected = selectedProjectId == p.projectId,
                                    onClick = { selectedProjectId = p.projectId },
                                    label = { Text(p.projectName, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = packageName,
                            onValueChange = { packageName = it.trim() },
                            label = { Text("Android Package Name") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = firebaseAppId,
                            onValueChange = { firebaseAppId = it.trim() },
                            label = { Text("Firebase Android App ID (1:num:android:id)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = debugSha1,
                            onValueChange = { debugSha1 = it.trim() },
                            label = { Text("Debug SHA-1 (40 Hex digits)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = debugSha256,
                            onValueChange = { debugSha256 = it.trim() },
                            label = { Text("Debug SHA-256 (64 Hex digits)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = releaseSha1,
                            onValueChange = { releaseSha1 = it.trim() },
                            label = { Text("Release / Play Signing SHA-1") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = releaseSha256,
                            onValueChange = { releaseSha256 = it.trim() },
                            label = { Text("Release / Play Signing SHA-256") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    if (errorMsg != null) {
                        item {
                            Text(errorMsg!!, color = AdminPastelTokens.RoseAccent, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!FirebaseProjectValidator.isValidPackageName(packageName)) {
                        errorMsg = "Invalid Package Name format."
                        return@Button
                    }
                    if (firebaseAppId.isNotBlank() && !FirebaseProjectValidator.isValidFirebaseAppId(firebaseAppId)) {
                        errorMsg = "Invalid Firebase App ID: format must be 1:number:android:hash."
                        return@Button
                    }
                    if (debugSha1.isNotBlank() && !FirebaseProjectValidator.isValidSha1(debugSha1)) {
                        errorMsg = "Invalid Debug SHA-1 format."
                        return@Button
                    }
                    if (debugSha256.isNotBlank() && !FirebaseProjectValidator.isValidSha256(debugSha256)) {
                        errorMsg = "Invalid Debug SHA-256 format."
                        return@Button
                    }

                    val chosenProject = projects.firstOrNull { it.projectId == selectedProjectId }
                    val status = if (chosenProject == null || !chosenProject.isActive) {
                        FirebaseMappingStatus.PROJECT_INACTIVE
                    } else if (firebaseAppId.isBlank()) {
                        FirebaseMappingStatus.MISSING_APP_ID
                    } else {
                        FirebaseMappingStatus.VALID
                    }

                    errorMsg = null
                    onSave(
                        mapping.copy(
                            firebaseProjectId = selectedProjectId,
                            firebaseProjectNumber = chosenProject?.projectNumber ?: mapping.firebaseProjectNumber,
                            packageName = packageName,
                            firebaseAppId = firebaseAppId,
                            sha1Debug = debugSha1,
                            sha256Debug = debugSha256,
                            sha1Release = releaseSha1,
                            sha256Release = releaseSha256,
                            status = status,
                            validationMessage = if (status == FirebaseMappingStatus.VALID) "Valid configuration" else "Action required: $status"
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.LavenderAccent)
            ) {
                Text("Save Mapping")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
