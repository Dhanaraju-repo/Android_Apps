package com.example.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.SampleData
import com.example.model.AppStatus
import com.example.model.AppTenantModel
import com.example.repository.CentralizedAppManagementRepository
import com.example.ui.components.PremiumVisualColorPicker
import com.example.util.AdminSessionManager
import com.example.util.AppProfilePictureManager
import com.example.util.ValidatedProfileImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAppsManagementTab(
    onNavigateToTenantGenerator: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedSubTab by remember { mutableStateOf("All Apps") }
    val subTabs = listOf("All Apps", "Active Apps", "Inactive Apps", "Archived Apps")
    
    var selectedLanguageFilter by remember { mutableStateOf("All") }
    val languageFilters = listOf("All") + com.example.util.MediumStandardizer.STANDARDIZED_LANGUAGES

    var selectedAppForDetails by remember { mutableStateOf<AppTenantModel?>(null) }
    var pendingDeleteApp by remember { mutableStateOf<AppTenantModel?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageSize by remember { mutableIntStateOf(25) }
    var selectedAppIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingBulkStatus by remember { mutableStateOf<AppStatus?>(null) }
    var showBulkStatusMenu by remember { mutableStateOf(false) }
    var isStatusSyncing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val appsList = SampleData.appsListState
    val registeredAppIds = remember {
        com.example.data.ExamAppsData.allExams.mapTo(hashSetOf()) { it.id }
    }
    val appDefaultsMap by AppProfilePictureManager.appDefaultsMap.collectAsStateWithLifecycle()
    LaunchedEffect(appsList.map { it.id }) {
        selectedAppIds = selectedAppIds.intersect(registeredAppIds)
    }
    LaunchedEffect(appsList.size) {
        if (appsList.isNotEmpty()) {
            AppProfilePictureManager.refreshDefaultsForApps(appsList.map { it.id }, context)
        }
    }
    LaunchedEffect(appsList.size, AdminSessionManager.isSingleAdminSession(context)) {
        if (AdminSessionManager.isSingleAdminSession(context)) {
            CentralizedAppManagementRepository.refreshStatuses(context).onFailure { error ->
                Toast.makeText(
                    context,
                    error.message ?: "Unable to load synchronized app statuses.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    val filteredApps = remember(selectedSubTab, selectedLanguageFilter, searchQuery, appsList.toList()) {
        appsList.filter { app ->
            val matchesTab = when (selectedSubTab) {
                "Active Apps" -> app.status == AppStatus.ACTIVE
                "Inactive Apps" -> app.status == AppStatus.INACTIVE
                "Archived Apps" -> app.status == AppStatus.ARCHIVED
                else -> true
            }
            val cleanAppMedium = com.example.util.MediumStandardizer.standardizeLanguageName(app.medium)
            val matchesLang = selectedLanguageFilter == "All" || cleanAppMedium.equals(selectedLanguageFilter, ignoreCase = true)
            val matchesSearch = app.name.contains(searchQuery, ignoreCase = true) || 
                              app.id.contains(searchQuery, ignoreCase = true) ||
                              app.shortName.contains(searchQuery, ignoreCase = true) ||
                              cleanAppMedium.contains(searchQuery, ignoreCase = true)
            matchesTab && matchesLang && matchesSearch
        }
    }

    fun synchronizeStatus(targetApps: List<AppTenantModel>, status: AppStatus, clearSelection: Boolean = false) {
        if (isStatusSyncing || targetApps.isEmpty()) return
        coroutineScope.launch {
            isStatusSyncing = true
            try {
                val result = CentralizedAppManagementRepository.updateStatuses(
                    context = context,
                    targetApps = targetApps,
                    status = status
                )
                result.onSuccess { count ->
                    Toast.makeText(context, "Status synchronized to $count app(s).", Toast.LENGTH_LONG).show()
                    if (clearSelection) selectedAppIds = emptySet()
                }.onFailure { error ->
                    Toast.makeText(
                        context,
                        error.message ?: "Unable to synchronize app status.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isStatusSyncing = false
            }
        }
    }

    val totalPages = ((filteredApps.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, totalPages - 1)
    val pagedApps = remember(filteredApps, safePage, pageSize) {
        filteredApps.drop(safePage * pageSize).take(pageSize)
    }

    if (selectedAppForDetails != null) {
        AppDetailsView(
            app = selectedAppForDetails!!,
            onBack = { selectedAppForDetails = null },
            onUpdate = { updatedApp ->
                val cleanMedium = com.example.util.MediumStandardizer.standardizeLanguageName(updatedApp.medium)
                val cleanName = com.example.util.MediumStandardizer.standardizeAppName(updatedApp.name, cleanMedium, updatedApp.languageCode)
                val cleanApp = updatedApp.copy(
                    name = cleanName,
                    examName = cleanName,
                    shortName = cleanName,
                    medium = cleanMedium,
                    primaryLanguage = cleanMedium,
                    allowedLanguages = com.example.util.MediumStandardizer.standardizeLanguageList(updatedApp.allowedLanguages)
                )
                val index = SampleData.appsListState.indexOfFirst { it.id == cleanApp.id }
                if (index != -1) {
                    SampleData.appsListState[index] = cleanApp
                    
                    // Trigger dynamic sync if this is the currently active app context
                    if (cleanApp.id == SampleData.currentActiveAppId.value) {
                        com.example.repository.AppConfigRepository.getInstance().refreshCurrentConfig()
                    }

                    SampleData.logAction(
                        AdminSessionManager.ADMIN_ID,
                        AdminSessionManager.ADMIN_NAME,
                        "EDITED",
                        cleanApp.id,
                        cleanApp.name,
                        "Updated configuration (Medium: ${cleanApp.medium})"
                    )
                }
            }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFAF6EE))
        ) {
            // Sub-Navigation & Header (Warm Champagne Pastel)
            Surface(
                color = Color(0xFFF4E9D8),
                border = BorderStroke(1.dp, Color(0xFFE0D1B8))
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App Management",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1F2937),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Manage and configure ${appsList.size} app instances",
                                fontSize = 10.5.sp,
                                color = Color(0xFF6B543E),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = onNavigateToTenantGenerator,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add App Tenant",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    ScrollableTabRow(
                        selectedTabIndex = subTabs.indexOf(selectedSubTab),
                        containerColor = Color(0xFFF4E9D8),
                        contentColor = Color(0xFF0F766E),
                        edgePadding = 10.dp,
                        divider = {}
                    ) {
                        subTabs.forEach { tab ->
                            val isTabSelected = selectedSubTab == tab
                            Tab(
                                selected = isTabSelected,
                                onClick = { selectedSubTab = tab },
                                text = {
                                    Text(
                                        text = tab,
                                        fontSize = 12.sp,
                                        fontWeight = if (isTabSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (isTabSelected) Color(0xFF0F766E) else Color(0xFF57534E),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Compact Search Toolbar (language chips below provide instant filtering)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by name, ID or code...", fontSize = 12.sp, color = Color(0xFF6B5B45)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF0F766E), modifier = Modifier.size(16.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF6B5B45), modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFFFFBF4),
                        unfocusedContainerColor = Color(0xFFFFFBF4),
                        focusedBorderColor = Color(0xFF0F766E),
                        unfocusedBorderColor = Color(0xFFE0D1B8)
                    ),
                    singleLine = true
                )
            }

            // Standardized Language Filter Chips Row (No "Medium" Suffix)
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(languageFilters) { lang ->
                    FilterChip(
                        selected = selectedLanguageFilter == lang,
                        onClick = { selectedLanguageFilter = lang },
                        label = { Text(if (lang == "All") "All Languages" else lang, fontSize = 12.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val allAppIds = registeredAppIds
                val visibleAppIds = pagedApps.map { it.id }.filter { it in registeredAppIds }.toSet()
                val allSelected = allAppIds.isNotEmpty() && selectedAppIds.containsAll(allAppIds)
                val visibleSelected = visibleAppIds.isNotEmpty() && selectedAppIds.containsAll(visibleAppIds)

                FilterChip(
                    selected = visibleSelected,
                    onClick = {
                        selectedAppIds = if (visibleSelected) {
                            selectedAppIds - visibleAppIds
                        } else {
                            selectedAppIds + visibleAppIds
                        }
                    },
                    label = { Text("Select page (${visibleAppIds.size})", fontSize = 11.sp) },
                    modifier = Modifier.testTag("select_visible_apps")
                )
                FilterChip(
                    selected = allSelected,
                    onClick = {
                        selectedAppIds = if (allSelected) emptySet() else allAppIds
                    },
                    label = { Text("Select all (${registeredAppIds.size})", fontSize = 11.sp) },
                    modifier = Modifier.testTag("select_all_apps")
                )
                TextButton(
                    onClick = { selectedAppIds = emptySet() },
                    enabled = selectedAppIds.isNotEmpty(),
                    modifier = Modifier.testTag("clear_selected_apps")
                ) {
                    Text("Clear")
                }
                Text(
                    text = "${selectedAppIds.size} selected",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF334155),
                    modifier = Modifier.testTag("selected_app_count")
                )
                Box {
                    Button(
                        onClick = { showBulkStatusMenu = true },
                        enabled = selectedAppIds.isNotEmpty() && !isStatusSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                        modifier = Modifier.testTag("bulk_app_status_button")
                    ) {
                        if (isStatusSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(if (isStatusSyncing) "Syncing..." else "Set status")
                    }
                    DropdownMenu(
                        expanded = showBulkStatusMenu,
                        onDismissRequest = { showBulkStatusMenu = false }
                    ) {
                        AppStatus.entries.forEach { status ->
                            DropdownMenuItem(
                                text = {
                                    Text("Set ${status.name.lowercase().replaceFirstChar { it.uppercase() }}")
                                },
                                onClick = {
                                    showBulkStatusMenu = false
                                    pendingBulkStatus = status
                                }
                            )
                        }
                    }
                }
            }

            // Pagination Controls Bar (25-50 items per page)
            if (filteredApps.size > pageSize) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    com.example.ui.components.AdminPaginationControls(
                        currentPage = safePage,
                        totalItems = filteredApps.size,
                        pageSize = pageSize,
                        onPageChange = { currentPage = it },
                        onPageSizeChange = { pageSize = it }
                    )
                }
            }

            // Apps Grid/List with Adaptive Screen Widths
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
            ) {
                val isExpanded = maxWidth >= 600.dp

                if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.SearchOff,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = Color(0xFFCBD5E1)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No apps found matching your criteria",
                                color = Color(0xFF64748B),
                                fontSize = 13.sp
                            )
                        }
                    }
                } else if (isExpanded) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(pagedApps, key = { it.id }) { app ->
                            val appDefaultUrl = appDefaultsMap[app.id].orEmpty().ifBlank { app.defaultProfileImageUrl }
                            AppManagementCard(
                                app = app,
                                defaultProfileUrl = appDefaultUrl,
                                isSelected = app.id in selectedAppIds,
                                onSelectionChange = { checked ->
                                    if (app.id in registeredAppIds) {
                                        selectedAppIds = if (checked) selectedAppIds + app.id else selectedAppIds - app.id
                                    }
                                },
                                onClick = { selectedAppForDetails = app },
                                onStatusChange = { newStatus ->
                                    synchronizeStatus(listOf(app), newStatus)
                                },
                                onDuplicate = {
                                    val newId = "copy_${app.id}_${System.currentTimeMillis() % 1000}"
                                    val duplicatedApp = app.copy(
                                        id = newId,
                                        name = "${app.name} (Copy)",
                                        status = AppStatus.DRAFT,
                                        createdAt = System.currentTimeMillis(),
                                        updatedAt = System.currentTimeMillis()
                                    )
                                    SampleData.appsListState.add(duplicatedApp)
                                    Toast.makeText(context, "App Duplicated!", Toast.LENGTH_SHORT).show()
                                },
                                onDelete = {
                                    pendingDeleteApp = app
                                }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(pagedApps, key = { it.id }) { app ->
                            val appDefaultUrl = appDefaultsMap[app.id].orEmpty().ifBlank { app.defaultProfileImageUrl }
                            AppManagementCard(
                                app = app,
                                defaultProfileUrl = appDefaultUrl,
                                isSelected = app.id in selectedAppIds,
                                onSelectionChange = { checked ->
                                    if (app.id in registeredAppIds) {
                                        selectedAppIds = if (checked) selectedAppIds + app.id else selectedAppIds - app.id
                                    }
                                },
                                onClick = { selectedAppForDetails = app },
                                onStatusChange = { newStatus ->
                                    synchronizeStatus(listOf(app), newStatus)
                                },
                                onDuplicate = {
                                    val newId = "copy_${app.id}_${System.currentTimeMillis() % 1000}"
                                    val duplicatedApp = app.copy(
                                        id = newId,
                                        name = "${app.name} (Copy)",
                                        status = AppStatus.DRAFT,
                                        createdAt = System.currentTimeMillis(),
                                        updatedAt = System.currentTimeMillis()
                                    )
                                    SampleData.appsListState.add(duplicatedApp)
                                    Toast.makeText(context, "App Duplicated!", Toast.LENGTH_SHORT).show()
                                },
                                onDelete = {
                                    pendingDeleteApp = app
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingBulkStatus?.let { status ->
        val         selectedApps = appsList.filter { it.id in selectedAppIds && it.id in registeredAppIds }
        AlertDialog(
            onDismissRequest = { pendingBulkStatus = null },
            title = { Text("Confirm app status update") },
            text = {
                Text(
                    "Set ${status.name.lowercase().replaceFirstChar { it.uppercase() }} for " +
                        "${selectedApps.size} selected app(s)? Each app receives an independent, audited update."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingBulkStatus = null
                        synchronizeStatus(selectedApps, status, clearSelection = true)
                    },
                    enabled = selectedApps.isNotEmpty() && !isStatusSyncing
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBulkStatus = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingDeleteApp?.let { app ->
        val isOfficialApp = com.example.data.ExamAppsData.allExams.any { it.id == app.id }
        AlertDialog(
            onDismissRequest = { pendingDeleteApp = null },
            title = { Text(if (isOfficialApp) "Registered app protected" else "Remove app") },
            text = {
                Text(
                    if (isOfficialApp) {
                        "This app is part of the registered 264-app catalog and cannot be permanently removed. Archive it to preserve its identity and data."
                    } else {
                        "Remove '${app.name}' from this admin catalog? This does not delete Firebase users, content, or subscriptions."
                    }
                )
            },
            confirmButton = {
                if (!isOfficialApp) {
                    TextButton(
                        onClick = {
                            SampleData.appsListState.removeIf { it.id == app.id }
                            SampleData.logAction(
                                adminId = AdminSessionManager.ADMIN_ID,
                                adminName = AdminSessionManager.getAdminName(context),
                                action = "DELETED",
                                appId = app.id,
                                appName = app.name,
                                details = "Removed non-registered app entry from this admin catalog."
                            )
                            selectedAppIds = selectedAppIds - app.id
                            pendingDeleteApp = null
                        }
                    ) {
                        Text("Remove")
                    }
                } else {
                    TextButton(onClick = { pendingDeleteApp = null }) {
                        Text("Understood")
                    }
                }
            },
            dismissButton = {
                if (!isOfficialApp) {
                    TextButton(onClick = { pendingDeleteApp = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
fun AppManagementCard(
    app: AppTenantModel,
    defaultProfileUrl: String = app.defaultProfileImageUrl,
    isSelected: Boolean,
    onSelectionChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onStatusChange: (AppStatus) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val isActive = app.id == SampleData.currentActiveAppId.value
    val isRegisteredApp = com.example.data.ExamAppsData.allExams.any { it.id == app.id }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = if (isActive || isSelected) 1.5.dp else 1.dp,
            color = when {
                isSelected -> Color(0xFF0F766E)
                isActive -> Color(0xFF2563EB)
                else -> Color(0xFFE2E8F0)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = onSelectionChange,
                        enabled = isRegisteredApp,
                        modifier = Modifier.size(40.dp)
                    )
                    Box(modifier = Modifier.size(40.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(app.primaryColorHex)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = app.shortName.take(2),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        if (defaultProfileUrl.isNotBlank()) {
                            AsyncImage(
                                model = defaultProfileUrl,
                                contentDescription = "Default profile picture for ${app.name}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(18.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .border(1.5.dp, Color.White, CircleShape)
                                    .background(Color(0xFFE2E8F0), CircleShape)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = app.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isActive) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Surface(
                                    color = Color(0xFF2563EB).copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        color = Color(0xFF2563EB),
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        val cleanMedium = com.example.util.MediumStandardizer.standardizeLanguageName(app.medium)
                        Text(
                            text = "ID: ${app.id} • ${app.examName} • $cleanMedium",
                            fontSize = 10.5.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                
                Spacer(modifier = Modifier.width(4.dp))
                AppStatusBadge(status = app.status)
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricInfo(label = "Active Users", value = "${app.activeUsers}")
                    MetricInfo(label = "Subscriptions", value = "${app.subscriptionUsers}")
                    MetricInfo(label = "Content", value = "${app.contentCount}")
                }
                
                Row {
                    var showMenu by remember { mutableStateOf(false) }
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = Color(0xFF64748B))
                    }
                    
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        containerColor = Color.White,
                        modifier = Modifier.background(Color.White)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit Configuration") },
                            onClick = { showMenu = false; onClick() },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate App") },
                            onClick = { showMenu = false; onDuplicate() },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        
                        AppStatus.values().filter { it != app.status }.forEach { status ->
                            DropdownMenuItem(
                                text = { Text("Mark as $status") },
                                onClick = { showMenu = false; onStatusChange(status) },
                                leadingIcon = { 
                                    Icon(
                                        imageVector = when(status) {
                                            AppStatus.ACTIVE -> Icons.Default.CheckCircle
                                            AppStatus.INACTIVE -> Icons.Default.PauseCircle
                                            AppStatus.ARCHIVED -> Icons.Default.Archive
                                            AppStatus.MAINTENANCE -> Icons.Default.Settings
                                            AppStatus.DRAFT -> Icons.Default.Description
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }
                        
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        if (!isRegisteredApp) {
                            DropdownMenuItem(
                                text = { Text("Remove App", color = Color.Red) },
                                onClick = { showMenu = false; onDelete() },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red, modifier = Modifier.size(18.dp)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppStatusBadge(status: AppStatus) {
    val color = when (status) {
        AppStatus.ACTIVE -> Color(0xFF10B981)
        AppStatus.DRAFT -> Color(0xFF64748B)
        AppStatus.INACTIVE -> Color(0xFFF59E0B)
        AppStatus.MAINTENANCE -> Color(0xFF3B82F6)
        AppStatus.ARCHIVED -> Color(0xFFBE123C)
    }
    
    Surface(
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = status.name,
                color = color,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
fun MetricInfo(label: String, value: String) {
    Column {
        Text(text = label, fontSize = 10.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
        Text(text = value, fontSize = 14.sp, color = Color(0xFF1E293B), fontWeight = FontWeight.Black)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailsView(
    app: AppTenantModel,
    onBack: () -> Unit,
    onUpdate: (AppTenantModel) -> Unit
) {
    var editingApp by remember { mutableStateOf(app) }
    var activeSubTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("General", "Branding", "Contact & Support", "Audit Logs", "Auth & Branding")

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFFF8FAFC))) {
        // Detail Header
        Surface(color = Color.White, shadowElevation = 1.dp) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "App ID: ${app.id}",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val saveContext = androidx.compose.ui.platform.LocalContext.current
                    Button(
                        onClick = { onUpdate(editingApp); Toast.makeText(saveContext, "Changes Saved!", Toast.LENGTH_SHORT).show() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("Save", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
                
                ScrollableTabRow(
                    selectedTabIndex = activeSubTab,
                    containerColor = Color.White,
                    contentColor = Color(0xFF2563EB),
                    edgePadding = 8.dp,
                    divider = {}
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Tab(
                            selected = activeSubTab == index,
                            onClick = { activeSubTab = index },
                            text = { Text(text = tab, fontSize = 12.5.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }
        
        // Detail Content
        Box(modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)) {
            when (activeSubTab) {
                0 -> GeneralSettings(editingApp) { editingApp = it }
                1 -> BrandingSettings(editingApp) { editingApp = it }
                2 -> AppContactSupportSettings(editingApp) { editingApp = it }
                3 -> AppAuditLogs(editingApp.id)
                4 -> AppAuthAndBrandingTab(editingApp) { updated ->
                    editingApp = updated
                    onUpdate(updated)
                }
            }
        }
    }
}

@Composable
fun GeneralSettings(app: AppTenantModel, onUpdate: (AppTenantModel) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Identity & Info", fontWeight = FontWeight.Bold)
                OutlinedTextField(value = app.name, onValueChange = { onUpdate(app.copy(name = it)) }, label = { Text("App Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = app.shortName, onValueChange = { onUpdate(app.copy(shortName = it)) }, label = { Text("Short Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = app.examName, onValueChange = { onUpdate(app.copy(examName = it)) }, label = { Text("Exam Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = app.orgName, onValueChange = { onUpdate(app.copy(orgName = it)) }, label = { Text("Organization Name") }, modifier = Modifier.fillMaxWidth())
                
                Text("Language / Medium", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF64748B))
                val langOptions = com.example.util.MediumStandardizer.STANDARDIZED_LANGUAGES
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(langOptions) { lang ->
                        val cleanCurrent = com.example.util.MediumStandardizer.standardizeLanguageName(app.medium)
                        FilterChip(
                            selected = cleanCurrent.equals(lang, ignoreCase = true),
                            onClick = {
                                onUpdate(app.copy(
                                    medium = lang,
                                    primaryLanguage = lang,
                                    allowedLanguages = listOf(lang)
                                ))
                            },
                            label = { Text(lang, fontSize = 12.sp) }
                        )
                    }
                }

                OutlinedTextField(value = app.description, onValueChange = { onUpdate(app.copy(description = it)) }, label = { Text("App Description") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            }
        }
        
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Technical & Compliance", fontWeight = FontWeight.Bold)
                OutlinedTextField(value = app.packageName, onValueChange = { onUpdate(app.copy(packageName = it)) }, label = { Text("Android Package Name") }, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = app.versionName, onValueChange = { onUpdate(app.copy(versionName = it)) }, label = { Text("Version") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = app.versionCode.toString(), onValueChange = { onUpdate(app.copy(versionCode = it.toIntOrNull() ?: 1)) }, label = { Text("Code") }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun BrandingSettings(app: AppTenantModel, onUpdate: (AppTenantModel) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AdminDefaultProfilePictureCard(
            app = app,
            onDefaultUpdated = { newUrl ->
                onUpdate(app.copy(defaultProfileImageUrl = newUrl))
            }
        )

        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Primary Theme Colors", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                
                PremiumVisualColorPicker(
                    label = "Primary Brand Color",
                    selectedColor = app.primaryColorHex,
                    onColorSelected = { onUpdate(app.copy(primaryColorHex = it)) }
                )
                
                PremiumVisualColorPicker(
                    label = "Secondary Variant Color",
                    selectedColor = app.secondaryColorHex,
                    onColorSelected = { onUpdate(app.copy(secondaryColorHex = it)) }
                )
                
                PremiumVisualColorPicker(
                    label = "Accent / CTA Action Color",
                    selectedColor = app.accentColorHex,
                    onColorSelected = { onUpdate(app.copy(accentColorHex = it)) }
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Surface & Background Colors", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                PremiumVisualColorPicker(
                    label = "App Background Color",
                    selectedColor = app.backgroundColorHex,
                    onColorSelected = { onUpdate(app.copy(backgroundColorHex = it)) }
                )

                PremiumVisualColorPicker(
                    label = "Surface / Card Color",
                    selectedColor = app.surfaceColorHex,
                    onColorSelected = { onUpdate(app.copy(surfaceColorHex = it)) }
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Typography & Status Colors", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                PremiumVisualColorPicker(
                    label = "Main Text Color",
                    selectedColor = app.textColorHex,
                    onColorSelected = { onUpdate(app.copy(textColorHex = it)) }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        PremiumVisualColorPicker(
                            label = "Success Color",
                            selectedColor = app.successColorHex,
                            onColorSelected = { onUpdate(app.copy(successColorHex = it)) }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        PremiumVisualColorPicker(
                            label = "Error Color",
                            selectedColor = app.errorColorHex,
                            onColorSelected = { onUpdate(app.copy(errorColorHex = it)) }
                        )
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("App Typography", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                val fonts = listOf("Roboto", "Plus Jakarta Sans", "Montserrat", "Poppins", "Inter")
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fonts.forEach { font ->
                        FilterChip(
                            selected = app.fontFamily == font,
                            onClick = { onUpdate(app.copy(fontFamily = font)) },
                            label = { Text(font) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminDefaultProfilePictureCard(
    app: AppTenantModel,
    onDefaultUpdated: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appDefaultsMap by AppProfilePictureManager.appDefaultsMap.collectAsStateWithLifecycle()

    LaunchedEffect(app.id) {
        AppProfilePictureManager.startObservingAppDefault(app.id, context)
    }

    val currentDefaultUrl = appDefaultsMap[app.id].orEmpty().ifBlank { app.defaultProfileImageUrl }
    var stagedImage by remember(app.id) { mutableStateOf<ValidatedProfileImage?>(null) }
    var validationError by remember(app.id) { mutableStateOf<String?>(null) }
    var statusMessage by remember(app.id) { mutableStateOf<String?>(null) }
    var isProcessing by remember(app.id) { mutableStateOf(false) }
    var uploadProgress by remember(app.id) { mutableFloatStateOf(0f) }

    val stagedBitmap = remember(stagedImage) {
        stagedImage?.let { img ->
            runCatching { BitmapFactory.decodeByteArray(img.bytes, 0, img.bytes.size) }.getOrNull()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        validationError = null
        statusMessage = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AppProfilePictureManager.validatePickedImage(context, uri)
            }
            result.onSuccess { validated ->
                stagedImage = validated
            }.onFailure { err ->
                stagedImage = null
                validationError = err.message ?: "Unable to read selected image."
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = Color(app.primaryColorHex),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.admin_default_profile_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val isConfigured = currentDefaultUrl.isNotBlank()
                Surface(
                    color = if (isConfigured) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (isConfigured) "DEFAULT SET" else "NOT SET",
                        color = if (isConfigured) Color(0xFF166534) else Color(0xFF64748B),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "App-isolated for ${app.name} (${app.id}). Assigned to new users and default resets without overwriting existing custom user photos.",
                fontSize = 12.sp,
                color = Color(0xFF475569),
                lineHeight = 16.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(app.primaryColorHex).copy(alpha = 0.14f),
                                    Color(app.accentColorHex).copy(alpha = 0.18f)
                                )
                            )
                        )
                        .border(
                            width = 2.dp,
                            color = if (stagedBitmap != null) Color(0xFF2563EB) else Color(app.primaryColorHex).copy(alpha = 0.5f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        stagedBitmap != null -> {
                            Image(
                                bitmap = stagedBitmap.asImageBitmap(),
                                contentDescription = "Selected default profile preview for ${app.name}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        }
                        currentDefaultUrl.isNotBlank() -> {
                            AsyncImage(
                                model = currentDefaultUrl,
                                contentDescription = "Active default profile picture for ${app.name}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "No default profile image set",
                                tint = Color(app.primaryColorHex),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (stagedImage != null) {
                        val img = stagedImage!!
                        Text(
                            text = "Ready to upload: ${img.extension.uppercase()} • ${img.width}×${img.height} • ${img.formattedSize}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1D4ED8)
                        )
                    } else if (currentDefaultUrl.isNotBlank()) {
                        Text(
                            text = "Active cloud default configured for this app.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F172A)
                        )
                    } else {
                        Text(
                            text = "No default photo uploaded yet.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155)
                        )
                    }
                    Text(
                        text = "Formats: JPEG, PNG, WebP • Max 5 MB",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }

            if (isProcessing) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { uploadProgress.coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = Color(app.primaryColorHex)
                    )
                    Text(
                        text = "Updating ${app.name} default profile picture...",
                        fontSize = 11.sp,
                        color = Color(0xFF475569)
                    )
                }
            }

            if (!validationError.isNullOrBlank()) {
                Surface(
                    color = Color(0xFFFEF2F2),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                        Text(
                            text = validationError!!,
                            color = Color(0xFF991B1B),
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    color = Color(0xFFF0FDF4),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                        Text(
                            text = statusMessage!!,
                            color = Color(0xFF166534),
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_choose_default_profile_${app.id}")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (currentDefaultUrl.isBlank() && stagedImage == null) "Upload Photo" else "Change Photo",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (stagedImage != null) {
                    Button(
                        onClick = {
                            val selected = stagedImage ?: return@Button
                            isProcessing = true
                            uploadProgress = 0.05f
                            validationError = null
                            statusMessage = null
                            scope.launch {
                                val res = AppProfilePictureManager.uploadAndSetAdminDefault(
                                    context = context,
                                    targetAppId = app.id,
                                    validated = selected,
                                    onProgress = { uploadProgress = it }
                                )
                                isProcessing = false
                                res.onSuccess { url ->
                                    stagedImage = null
                                    onDefaultUpdated(url)
                                    statusMessage = "Saved default profile picture for ${app.name}."
                                    Toast.makeText(context, "Default profile updated for ${app.name}", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    validationError = err.message ?: "Failed to upload default profile picture."
                                }
                            }
                        },
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_save_default_profile_${app.id}")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Default", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = {
                            stagedImage = null
                            validationError = null
                        },
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_cancel_default_profile_${app.id}")
                    ) {
                        Text("Cancel", fontSize = 12.sp)
                    }
                } else if (currentDefaultUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            isProcessing = true
                            uploadProgress = 0.3f
                            validationError = null
                            statusMessage = null
                            scope.launch {
                                val res = AppProfilePictureManager.removeAdminDefault(
                                    context = context,
                                    targetAppId = app.id
                                )
                                isProcessing = false
                                res.onSuccess {
                                    onDefaultUpdated("")
                                    statusMessage = "Removed default profile picture for ${app.name}."
                                    Toast.makeText(context, "Default profile removed for ${app.name}", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    validationError = err.message ?: "Failed to remove default profile picture."
                                }
                            }
                        },
                        enabled = !isProcessing,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_remove_default_profile_${app.id}")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove Default", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun AppAuditLogs(appId: String) {
    val logs = remember(appId, SampleData.auditLogsState.size) {
        SampleData.auditLogsState.filter { it.appId == appId }
    }
    var logPage by remember { mutableIntStateOf(0) }
    val pageSize = 25
    val totalPages = ((logs.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = logPage.coerceIn(0, totalPages - 1)
    val pagedLogs = remember(logs, safePage) {
        logs.drop(safePage * pageSize).take(pageSize)
    }
    
    if (logs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No activity logs recorded for this app yet.", color = Color(0xFF64748B))
        }
    } else {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (logs.size > pageSize) {
                com.example.ui.components.AdminPaginationControls(
                    currentPage = safePage,
                    totalItems = logs.size,
                    pageSize = pageSize,
                    onPageChange = { logPage = it }
                )
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(pagedLogs) { log ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFF1F5F9)), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when(log.action) {
                                        "CREATED" -> Icons.Default.Add
                                        "EDITED" -> Icons.Default.Edit
                                        "STATUS_CHANGE" -> Icons.Default.Sync
                                        else -> Icons.Default.History
                                    },
                                    contentDescription = null,
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(text = "${log.action}: ${log.details ?: ""}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(text = "By ${log.adminName} • ${java.text.SimpleDateFormat("MMM dd, yyyy HH:mm").format(java.util.Date(log.timestamp))}", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppContactSupportSettings(app: AppTenantModel, onUpdate: (AppTenantModel) -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Support Email Configuration", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Email Support", fontSize = 14.sp)
                    Switch(
                        checked = app.isEmailSupportEnabled,
                        onCheckedChange = { onUpdate(app.copy(isEmailSupportEnabled = it)) }
                    )
                }
                OutlinedTextField(
                    value = app.supportEmail,
                    onValueChange = { onUpdate(app.copy(supportEmail = it)) },
                    label = { Text("Support Email Address") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = app.isEmailSupportEnabled
                )
                if (app.supportEmail.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            if (!app.supportEmail.contains("@") || !app.supportEmail.contains(".")) {
                                Toast.makeText(context, "Invalid email format", Toast.LENGTH_SHORT).show()
                                return@OutlinedButton
                            }
                            try {
                                val intent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:${app.supportEmail}")
                                    putExtra(Intent.EXTRA_SUBJECT, "Test Support Inquiry")
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                uriHandler.openUri("mailto:${app.supportEmail}")
                            }
                        }
                    ) {
                        Text("Test Email Configuration")
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("WhatsApp Support Configuration", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable WhatsApp Support", fontSize = 14.sp)
                    Switch(
                        checked = app.isWhatsAppEnabled,
                        onCheckedChange = { onUpdate(app.copy(isWhatsAppEnabled = it)) }
                    )
                }
                OutlinedTextField(
                    value = app.whatsappNumber,
                    onValueChange = { onUpdate(app.copy(whatsappNumber = it)) },
                    label = { Text("WhatsApp Number (e.g. +919876543210)") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = app.isWhatsAppEnabled
                )
                OutlinedTextField(
                    value = app.whatsappLink,
                    onValueChange = { onUpdate(app.copy(whatsappLink = it)) },
                    label = { Text("WhatsApp Link (Optional override)") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = app.isWhatsAppEnabled
                )
                if (app.whatsappNumber.isNotBlank() || app.whatsappLink.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val target = app.whatsappLink.ifBlank { "https://wa.me/${app.whatsappNumber.replace(Regex("[^0-9+]"), "")}" }
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                uriHandler.openUri(target)
                            }
                        }
                    ) {
                        Text("Test WhatsApp Link")
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Telegram Support Configuration", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Telegram Support", fontSize = 14.sp)
                    Switch(
                        checked = app.isTelegramEnabled,
                        onCheckedChange = { onUpdate(app.copy(isTelegramEnabled = it)) }
                    )
                }
                OutlinedTextField(
                    value = app.telegramId,
                    onValueChange = { onUpdate(app.copy(telegramId = it)) },
                    label = { Text("Telegram ID / Username (e.g. @support)") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = app.isTelegramEnabled
                )
                OutlinedTextField(
                    value = app.telegramLink,
                    onValueChange = { onUpdate(app.copy(telegramLink = it)) },
                    label = { Text("Telegram Link (Optional override)") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = app.isTelegramEnabled
                )
                if (app.telegramId.isNotBlank() || app.telegramLink.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val target = app.telegramLink.ifBlank { "https://t.me/${app.telegramId.removePrefix("@")}" }
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                uriHandler.openUri(target)
                            }
                        }
                    ) {
                        Text("Test Telegram Link")
                    }
                }
            }
        }
    }
}

@Composable
fun AppAuthAndBrandingTab(
    app: AppTenantModel,
    onUpdate: (AppTenantModel) -> Unit
) {
    val context = LocalContext.current
    val isAuthorizedAdmin = remember(context) {
        AdminSessionManager.isAdminLoggedIn(context) ||
            SampleData.userProfileState.value.role == com.example.model.UserRole.ADMIN
    }

    if (!isAuthorizedAdmin) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = "Admin Required", tint = Color(0xFFDC2626))
                Column {
                    Text(
                        text = "Admin Authorization Required",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF991B1B),
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Sign in through Admin OTP/Session to inspect or modify tenant authentication and branding mappings.",
                        color = Color(0xFF7F1D1D),
                        fontSize = 12.sp
                    )
                }
            }
        }
        return
    }

    val initialBinding = remember(app.id, app.firebaseAuthTenantId) {
        com.example.util.TenantAuthManager.resolveBindingForAppModel(app)
    }

    var firebaseAuthTenantId by remember(app.id) { mutableStateOf(initialBinding.firebaseAuthTenantId) }
    var isTenantAuthEnabled by remember(app.id) { mutableStateOf(initialBinding.isTenantAuthEnabled) }
    var identityPlatformProvisioned by remember(app.id) { mutableStateOf(initialBinding.identityPlatformProvisioned) }
    var enablePasswordProvider by remember(app.id) { mutableStateOf(initialBinding.authProviders.contains("password")) }
    var enableGoogleProvider by remember(app.id) { mutableStateOf(initialBinding.authProviders.contains("google.com")) }
    var isSyncing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val normalizedAppId = remember(app.id) {
        com.example.util.TenantAuthManager.normalizeInternalAppId(app.id)
    }
    val tenantUsersCount = remember(normalizedAppId, SampleData.adminUsersState.size) {
        SampleData.adminUsersState.count {
            com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == normalizedAppId
        }
    }

    val resolvedTitle = app.name.ifBlank { initialBinding.appName.ifBlank { "Exam Prep" } }
    val resolvedSubtitle = "${app.medium.ifBlank { "English" }} Medium • ${app.examName.ifBlank { app.region.ifBlank { "Exam Prep" } }}"
    val tenantIdValid = remember(firebaseAuthTenantId) {
        val clean = firebaseAuthTenantId.trim()
        clean.isNotBlank() && clean.length <= 64 && clean.matches(Regex("^[A-Za-z0-9-]+$"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Identity Platform Multi-Tenancy Mapping Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                        Text(
                            text = "Identity Platform Tenant Binding",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = if (identityPlatformProvisioned) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (identityPlatformProvisioned) "PROVISIONED" else "CHECK GCP",
                            color = if (identityPlatformProvisioned) Color(0xFF166534) else Color(0xFF92400E),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Parent Firebase Project: ${com.example.model.TenantAuthBinding.DEFAULT_FIREBASE_PROJECT_ID}",
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )
                Text(
                    text = buildString {
                        append("Internal Tenant ID: ${app.id}\n")
                        val tenantDisplayName = initialBinding.firebaseAuthTenantDisplayName
                        if (!tenantDisplayName.isNullOrBlank()) {
                            append("Identity Platform Display Name: $tenantDisplayName\n")
                        }
                        append("Package Name: ${app.packageName.ifBlank { "N/A" }}\n")
                        append("Registered Tenant Users: $tenantUsersCount")
                    },
                    fontSize = 12.sp,
                    color = Color(0xFF334155)
                )

                OutlinedTextField(
                    value = firebaseAuthTenantId,
                    onValueChange = { firebaseAuthTenantId = it.filter { ch -> ch.isLetterOrDigit() || ch == '-' } },
                    label = { Text("Firebase Auth Tenant ID (Identity Platform)") },
                    supportingText = {
                        Text(
                            text = if (tenantIdValid) "Slug valid ([A-Za-z0-9-], <= 64 chars)" else "Must be 1-64 letters, digits, or hyphens",
                            color = if (tenantIdValid) Color(0xFF059669) else Color(0xFFDC2626)
                        )
                    },
                    isError = !tenantIdValid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enforce Isolated Auth Context", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Rejects null/mismatched FirebaseAuth.tenantId on client", fontSize = 11.sp, color = Color(0xFF64748B))
                    }
                    Switch(
                        checked = isTenantAuthEnabled,
                        onCheckedChange = { isTenantAuthEnabled = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Identity Platform Provisioned in GCP", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Mark true once tenant slug exists under Firebase Auth -> Tenants", fontSize = 11.sp, color = Color(0xFF64748B))
                    }
                    Switch(
                        checked = identityPlatformProvisioned,
                        onCheckedChange = { identityPlatformProvisioned = it }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = enablePasswordProvider,
                        onClick = { enablePasswordProvider = !enablePasswordProvider },
                        label = { Text("Email/Password") },
                        leadingIcon = if (enablePasswordProvider) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                    FilterChip(
                        selected = enableGoogleProvider,
                        onClick = { enableGoogleProvider = !enableGoogleProvider },
                        label = { Text("Google Sign-In") },
                        leadingIcon = if (enableGoogleProvider) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (!tenantIdValid) {
                                Toast.makeText(context, "Invalid Firebase Auth Tenant ID slug.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isSyncing = true
                            val providers = buildList {
                                if (enablePasswordProvider) add("password")
                                if (enableGoogleProvider) add("google.com")
                                if (isEmpty()) add("password")
                            }
                            val newBinding = initialBinding.copy(
                                internalAppTenantId = normalizedAppId,
                                packageName = app.packageName,
                                appName = app.name,
                                shortName = app.shortName,
                                medium = app.medium,
                                languageCode = app.languageCode,
                                firebaseAuthTenantId = firebaseAuthTenantId.trim(),
                                authProviders = providers,
                                isTenantAuthEnabled = isTenantAuthEnabled,
                                identityPlatformProvisioned = identityPlatformProvisioned,
                                updatedAt = System.currentTimeMillis()
                            )
                            com.example.util.TenantAuthManager.updateAdminOverride(newBinding)
                            val updatedModel = app.copy(firebaseAuthTenantId = newBinding.firebaseAuthTenantId)
                            onUpdate(updatedModel)

                            val adminEmail = SampleData.userProfileState.value.email
                                .ifBlank { com.example.util.FirebaseSyncManager.ADMIN_EMAIL }
                            com.example.util.FirebaseSyncManager.syncTenantAuthConfigToFirestore(
                                binding = newBinding,
                                adminEmail = adminEmail,
                                onSuccess = {
                                    isSyncing = false
                                    statusMessage = "✅ Synced auth config for ${newBinding.firebaseAuthTenantId} to Firestore"
                                },
                                onFailure = { err ->
                                    isSyncing = false
                                    statusMessage = "⚠️ Saved locally; cloud sync pending: ${err.message}"
                                }
                            )
                        },
                        enabled = !isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isSyncing) "Syncing..." else "Save & Sync Config", maxLines = 1, softWrap = false)
                    }

                    OutlinedButton(
                        onClick = {
                            firebaseAuthTenantId = com.example.util.TenantAuthManager.deriveDeterministicFirebaseTenantId(app.id)
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Reset Slug", maxLines = 1, softWrap = false)
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage!!,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (statusMessage!!.startsWith("✅")) Color(0xFF15803D) else Color(0xFFB45309)
                    )
                }
            }
        }

        // 2. Dynamic Branding Live Preview Card (Zero Hardcoded APPSC Leakage)
        val appDefaultsMap by AppProfilePictureManager.appDefaultsMap.collectAsStateWithLifecycle()
        LaunchedEffect(app.id) {
            AppProfilePictureManager.startObservingAppDefault(app.id, context)
        }
        val previewDefaultAvatar = appDefaultsMap[app.id].orEmpty().ifBlank { app.defaultProfileImageUrl }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Dynamic Tenant Branding Preview", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    text = "Verifies how Login, TopBar, Profile, Subscription & Legal screens render when built or previewed for this tenant.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(app.primaryColorHex),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (previewDefaultAvatar.isNotBlank()) {
                                    AsyncImage(
                                        model = previewDefaultAvatar,
                                        contentDescription = "Default profile avatar for $resolvedTitle",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = resolvedTitle,
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = resolvedSubtitle,
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Profile Badge: $resolvedTitle Aspirant",
                            color = Color(0xFFFDE047),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "Default Avatar: ${if (previewDefaultAvatar.isNotBlank()) "Custom App Default Active" else "App Initials Fallback"}",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 11.sp
                        )
                        Text(
                            text = "Support Email: ${app.supportEmail.ifBlank { "sobhadhanaraju1@gmail.com" }}",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 11.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        SampleData.setActiveApp(app.id, preserveAdminSession = true)
                        Toast.makeText(
                            context,
                            "Switched live preview to $resolvedTitle (${app.id})",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Preview App Branding & Switch Tenant Context")
                }
            }
        }
    }
}
