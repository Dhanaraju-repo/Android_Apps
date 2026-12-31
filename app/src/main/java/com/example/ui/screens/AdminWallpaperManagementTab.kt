package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.SampleData
import com.example.model.AppWallpaperModel
import com.example.model.AppTenantModel
import com.example.ui.components.AdminPaginationControls
import com.example.ui.components.ImageUploadGuidelinesDialog
import com.example.ui.components.RecommendedImageSizeHelper
import com.example.ui.components.UploadImageType
import com.example.util.ImageStorageManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminWallpaperManagementTab() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val wallpapers = SampleData.appWallpapersState

    var showCreateOrEditDialog by remember { mutableStateOf(false) }
    var wallpaperToEdit by remember { mutableStateOf<AppWallpaperModel?>(null) }
    var wallpaperToDelete by remember { mutableStateOf<AppWallpaperModel?>(null) }
    var showGlobalGuidelines by remember { mutableStateOf(false) }
    var isUploadingWallpaperImage by remember { mutableStateOf(false) }
    var wallpaperUploadStatusText by remember { mutableStateOf("") }
    var wallpaperUploadError by remember { mutableStateOf<String?>(null) }
    var wallpaperUploadSuccess by remember { mutableStateOf(false) }
    var isSavingWallpaper by remember { mutableStateOf(false) }
    var isDeletingWallpaper by remember { mutableStateOf(false) }

    if (showGlobalGuidelines) {
        ImageUploadGuidelinesDialog(
            currentSpec = UploadImageType.APP_WALLPAPER,
            onDismiss = { showGlobalGuidelines = false }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_wallpaper_management_tab"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Section Description Header
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9)),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDBEAFE)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Wallpaper,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "App Screen Wallpapers",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                        Text(
                            text = "Customize backgrounds for individual student-facing screens in real time.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569),
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // Action controls bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallpaper_action_bar"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Configured Wallpapers (${wallpapers.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF334155),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showGlobalGuidelines = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFF2563EB))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Guidelines", fontSize = 12.sp, color = Color(0xFF2563EB), maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = {
                            wallpaperToEdit = null
                            showCreateOrEditDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Wallpaper", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Wallpapers List
        if (wallpapers.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallpaper_empty_state"),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Wallpaper,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            "No Custom Wallpapers",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            color = Color(0xFF475569)
                        )
                        Text(
                            "Using default luminous canvas backgrounds.",
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = wallpapers.sortedBy { it.order },
                key = { _, item -> item.id }
            ) { index, wallpaper ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallpaper_card_${wallpaper.id}"),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Compact Reorder Column
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { SampleData.reorderWallpaperMoveUp(wallpaper.id) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Default.KeyboardArrowUp,
                                        contentDescription = "Move Up",
                                        tint = if (index > 0) Color(0xFF2563EB) else Color(0xFFCBD5E1),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = "#${wallpaper.order + 1}",
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { SampleData.reorderWallpaperMoveDown(wallpaper.id) },
                                    enabled = index < wallpapers.size - 1,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Move Down",
                                        tint = if (index < wallpapers.size - 1) Color(0xFF2563EB) else Color(0xFFCBD5E1),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Thumbnail Preview
                        Card(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            com.example.ui.components.AppFhdImage(
                                imageUrl = wallpaper.url,
                                contentDescription = "Wallpaper thumbnail for ${wallpaper.screenName}",
                                contentScale = ContentScale.Crop,
                                cacheBustKey = "admin_wp_thumb_${wallpaper.id}_${wallpaper.url.hashCode()}",
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Details Column (compact vertical arrangement, no dead Switch spacer)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .background(
                                            if (wallpaper.screenName == "Global Default") Color(0xFFFEF3C7) else Color(0xFFECFDF5),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = wallpaper.screenName,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (wallpaper.screenName == "Global Default") Color(0xFFD97706) else Color(0xFF059669),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (wallpaper.isEnabled) Color(0xFFECFDF5) else Color(0xFFF1F5F9),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (wallpaper.isEnabled) "Active" else "Disabled",
                                        fontSize = 9.5.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (wallpaper.isEnabled) Color(0xFF059669) else Color(0xFF64748B),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            // Targeted Apps
                            if (wallpaper.mappedAppIds.isEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(11.dp), tint = Color(0xFF64748B))
                                    Text("All Apps", fontSize = 10.5.sp, lineHeight = 14.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(11.dp), tint = Color(0xFF2563EB))
                                    Text(
                                        text = wallpaper.mappedAppIds.map { id -> SampleData.appsListState.find { it.id == id }?.name ?: id }.joinToString(", "),
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        color = Color(0xFF2563EB),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Text(
                                text = wallpaper.url,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Right Controls Column: Switch + Edit/Delete
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Switch(
                                    checked = wallpaper.isEnabled,
                                    onCheckedChange = { isChecked ->
                                        val updatedWp = wallpaper.copy(
                                            isEnabled = isChecked,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                        SampleData.upsertAppWallpaperLocalOnly(updatedWp)
                                        coroutineScope.launch {
                                            try {
                                                com.example.util.FirebaseSyncManager
                                                    .syncWallpaperToFirestoreAndAwait(updatedWp)
                                                Toast.makeText(
                                                    context,
                                                    if (isChecked) "Wallpaper enabled on ${updatedWp.screenName}" else "Wallpaper disabled",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } catch (e: Exception) {
                                                SampleData.upsertAppWallpaperLocalOnly(wallpaper)
                                                Toast.makeText(
                                                    context,
                                                    "Could not sync wallpaper status: ${e.localizedMessage ?: "Please try again."}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF10B981)
                                    ),
                                    modifier = Modifier
                                        .scale(0.8f)
                                        .testTag("wallpaper_switch_${wallpaper.id}")
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            wallpaperToEdit = wallpaper
                                            showCreateOrEditDialog = true
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF475569), modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { wallpaperToDelete = wallpaper },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dedicated state holder for the dialog to avoid capture issues with launchers
    val dialogState = remember { mutableStateOf<DialogState?>(null) }

    // PHOTO PICKER LAUNCHERS
    val launchWallpaperCropPicker = com.example.ui.components.rememberAdminImageCropPicker(
        spec = UploadImageType.APP_WALLPAPER
    ) { croppedUri ->
        val previousLocal = dialogState.value?.localImageUriString.orEmpty()
        val currentState = dialogState.value
        val uploadTargetAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(
            if (currentState?.appTargetMode == "One App" && currentState.mappedAppIds.size == 1) {
                currentState.mappedAppIds.first()
            } else {
                SampleData.currentActiveAppId.value
            }
        )
        // Show immediate local preview right after cropping while cloud upload completes
        dialogState.value = dialogState.value?.copy(
            localImageUriString = croppedUri.toString(),
            isLocalMode = true
        )
        coroutineScope.launch {
            isUploadingWallpaperImage = true
            wallpaperUploadError = null
            wallpaperUploadSuccess = false
            wallpaperUploadStatusText = "Validating & uploading wallpaper to Cloudflare R2 ($uploadTargetAppId)..."
            try {
                val uploadedUrl = ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "wallpaper",
                    awaitCloudSync = true,
                    appId = uploadTargetAppId
                )
                if (!uploadedUrl.startsWith("http://", ignoreCase = true) &&
                    !uploadedUrl.startsWith("https://", ignoreCase = true)
                ) {
                    throw java.io.IOException("Cloud upload returned an invalid non-HTTPS URL: $uploadedUrl")
                }
                if (previousLocal.isNotBlank() && previousLocal != uploadedUrl) {
                    ImageStorageManager.invalidateImageCache(context, previousLocal)
                }
                dialogState.value = dialogState.value?.copy(
                    localImageUriString = uploadedUrl,
                    isLocalMode = true
                )
                wallpaperUploadSuccess = true
                wallpaperUploadStatusText = "Uploaded & verified on CDN. Tap 'Apply Change' to publish."
                Toast.makeText(context, "Wallpaper uploaded & preview ready", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                dialogState.value = dialogState.value?.copy(
                    localImageUriString = previousLocal
                )
                val msg = e.localizedMessage ?: "Cloud upload failed. Please check network/admin sign-in and retry."
                wallpaperUploadError = msg
                wallpaperUploadStatusText = ""
                Toast.makeText(
                    context,
                    "Wallpaper image upload failed: $msg",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isUploadingWallpaperImage = false
            }
        }
    }

    if (showCreateOrEditDialog && dialogState.value == null) {
        val existingUrl = wallpaperToEdit?.url.orEmpty()
        val isRemoteUrl = existingUrl.startsWith("http://", ignoreCase = true) || existingUrl.startsWith("https://", ignoreCase = true)
        val existingMapped = wallpaperToEdit?.mappedAppIds ?: emptyList()
        dialogState.value = DialogState(
            screenName = wallpaperToEdit?.screenName ?: "Global Default",
            mappedAppIds = existingMapped,
            isLocalMode = wallpaperToEdit == null || !isRemoteUrl,
            url = if (isRemoteUrl) existingUrl else "",
            localImageUriString = if (!isRemoteUrl) existingUrl else existingUrl,
            isEnabled = wallpaperToEdit?.isEnabled ?: true,
            appTargetMode = when {
                wallpaperToEdit == null || existingMapped.isEmpty() -> "All Apps"
                existingMapped.size == 1 -> "One App"
                else -> "Multiple Apps"
            }
        )
    }

    // CREATE OR EDIT DIALOG
    if (showCreateOrEditDialog && dialogState.value != null) {
        val state = dialogState.value!!
        var screenDropdownExpanded by remember { mutableStateOf(false) }
        val apps = SampleData.appsListState
        val screens = listOf(
            "Entire App", "Global Default", "Login Screen", "OTP Screen", "Home Screen",
            "Syllabus Explorer", "Mock Test Series", "Current Affairs",
            "Saved Questions", "Performance Board", "Topic Sets", "Practice Arena"
        )

        Dialog(
            onDismissRequest = { 
                showCreateOrEditDialog = false
                dialogState.value = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .wrapContentHeight()
                    .padding(12.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (wallpaperToEdit == null) "Configure New Background" else "Update Background Target",
                        fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A)
                    )

                    // 1. Target Apps
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("1. Target Apps", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF475569))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("One App", "Multiple Apps", "All Apps").forEach { mode ->
                                val isSelected = state.appTargetMode == mode
                                Box(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) Color(0xFF2563EB) else Color(0xFFF1F5F9))
                                        .clickable {
                                            dialogState.value = state.copy(
                                                appTargetMode = mode,
                                                mappedAppIds = if (mode == "All Apps") emptyList() else state.mappedAppIds
                                            )
                                        }.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(mode, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else Color(0xFF475569))
                                }
                            }
                        }

                        if (state.appTargetMode != "All Apps") {
                            var wpAppSearch by remember { mutableStateOf("") }
                            var wpAppPage by remember(wpAppSearch) { mutableIntStateOf(0) }
                            val filteredWpApps = remember(apps.size, wpAppSearch) {
                                val q = wpAppSearch.trim().lowercase()
                                if (q.isEmpty()) apps.toList()
                                else apps.filter { it.name.lowercase().contains(q) || it.code.lowercase().contains(q) }
                            }
                            val pagedWpApps = remember(filteredWpApps, wpAppPage) {
                                val start = (wpAppPage * 25).coerceAtMost(filteredWpApps.size)
                                val end = (start + 25).coerceAtMost(filteredWpApps.size)
                                filteredWpApps.subList(start, end)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedTextField(
                                    value = wpAppSearch,
                                    onValueChange = { wpAppSearch = it },
                                    placeholder = { Text("Search apps (${state.mappedAppIds.size} selected)...", fontSize = 11.5.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                AdminPaginationControls(
                                    currentPage = wpAppPage,
                                    totalItems = filteredWpApps.size,
                                    pageSize = 25,
                                    onPageChange = { wpAppPage = it }
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 200.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    pagedWpApps.forEach { app ->
                                        val isChecked = state.mappedAppIds.contains(app.id)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().clickable {
                                                val newList = if (state.appTargetMode == "One App") listOf(app.id) else {
                                                    if (isChecked) state.mappedAppIds.filter { it != app.id } else state.mappedAppIds + app.id
                                                }
                                                dialogState.value = state.copy(mappedAppIds = newList)
                                            }.padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(checked = isChecked, onCheckedChange = { checked ->
                                                val newList = if (state.appTargetMode == "One App") listOf(app.id) else {
                                                    if (checked) state.mappedAppIds + app.id else state.mappedAppIds.filter { it != app.id }
                                                }
                                                dialogState.value = state.copy(mappedAppIds = newList)
                                            }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF2563EB)))
                                            Text(app.name, fontSize = 13.sp, color = Color(0xFF334155))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Target Screen
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("2. Target Screen", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF475569))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = state.screenName, onValueChange = {}, readOnly = true,
                                trailingIcon = { IconButton(onClick = { screenDropdownExpanded = true }) { Icon(Icons.Default.ArrowDropDown, null) } },
                                modifier = Modifier.fillMaxWidth().clickable { screenDropdownExpanded = true },
                                shape = RoundedCornerShape(10.dp)
                            )
                            DropdownMenu(
                                expanded = screenDropdownExpanded,
                                onDismissRequest = { screenDropdownExpanded = false },
                                containerColor = Color.White,
                                modifier = Modifier.fillMaxWidth(0.8f)
                            ) {
                                screens.forEach { s -> DropdownMenuItem(text = { Text(s, fontSize = 14.sp) }, onClick = { dialogState.value = state.copy(screenName = s); screenDropdownExpanded = false }) }
                            }
                        }
                    }

                    // 3. Source Selection
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("3. Background Source", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF475569))
                        Row(modifier = Modifier.fillMaxWidth().background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp)).padding(4.dp)) {
                            listOf("Image URL" to false, "Local Storage" to true).forEach { (label, isLocal) ->
                                Box(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                                        .background(if (state.isLocalMode == isLocal) Color.White else Color.Transparent)
                                        .clickable { dialogState.value = state.copy(isLocalMode = isLocal) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (state.isLocalMode == isLocal) Color(0xFF1E293B) else Color(0xFF64748B))
                                }
                            }
                        }

                        if (!state.isLocalMode) {
                            OutlinedTextField(value = state.url, onValueChange = { dialogState.value = state.copy(url = it) }, label = { Text("Enter Image URL") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp))
                        } else {
                            Button(
                                onClick = { launchWallpaperCropPicker() },
                                enabled = !isUploadingWallpaperImage && !isSavingWallpaper,
                                modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF1F5F9), contentColor = Color(0xFF334155)),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)), shape = RoundedCornerShape(8.dp)
                            ) {
                                if (isUploadingWallpaperImage) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 18.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Uploading wallpaper image"
                                    )
                                } else {
                                    Icon(Icons.Default.Upload, null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    when {
                                        isUploadingWallpaperImage -> "Uploading to Cloudflare R2..."
                                        state.localImageUriString.isNotEmpty() -> "Change Image"
                                        else -> "Select from Device"
                                    }
                                )
                            }
                            if (isUploadingWallpaperImage) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                                    color = Color(0xFF2563EB)
                                )
                                Text(
                                    text = wallpaperUploadStatusText.ifBlank { "Uploading wallpaper..." },
                                    fontSize = 11.sp,
                                    color = Color(0xFF1D4ED8),
                                    fontWeight = FontWeight.Medium
                                )
                            } else if (wallpaperUploadSuccess && wallpaperUploadStatusText.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFECFDF5),
                                    border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "✓ $wallpaperUploadStatusText",
                                        fontSize = 11.sp,
                                        color = Color(0xFF065F46),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            wallpaperUploadError?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Upload failed: $err",
                                        fontSize = 11.sp,
                                        color = Color(0xFF991B1B),
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 4. Recommended Dimensions, Helper & Preview
                    val activeUrl = if (state.isLocalMode) state.localImageUriString else state.url
                    val wallpaperSpec = when {
                        state.screenName.contains("Tablet", ignoreCase = true) -> UploadImageType.TABLET_WALLPAPER
                        state.screenName.contains("Mobile", ignoreCase = true) -> UploadImageType.MOBILE_WALLPAPER
                        else -> UploadImageType.APP_WALLPAPER
                    }

                    RecommendedImageSizeHelper(
                        spec = wallpaperSpec,
                        imageSource = activeUrl,
                        showContainerPreview = true
                    )

                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Status", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF334155))
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(checked = state.isEnabled, onCheckedChange = { dialogState.value = state.copy(isEnabled = it) })
                        }
                        Row {
                            TextButton(onClick = { showCreateOrEditDialog = false; dialogState.value = null }) { Text("Cancel", color = Color(0xFF64748B)) }
                            Button(
                                onClick = {
                                    val targetUrl = (if (state.isLocalMode) state.localImageUriString else state.url).trim()
                                    if (targetUrl.isEmpty()) {
                                        wallpaperUploadError = "Please upload or enter a wallpaper image URL."
                                        Toast.makeText(context, "Provide an image", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    if (isUploadingWallpaperImage || isSavingWallpaper) return@Button
                                    if (!targetUrl.startsWith("http://", ignoreCase = true) &&
                                        !targetUrl.startsWith("https://", ignoreCase = true)
                                    ) {
                                        val msg = "Please wait for cloud upload to complete or provide a valid https:// URL (local device URIs cannot be shown to other users)."
                                        wallpaperUploadError = msg
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        return@Button
                                    }
                                    val effectiveMappedApps = if (state.appTargetMode == "All Apps") {
                                        emptyList()
                                    } else {
                                        state.mappedAppIds.map { com.example.util.TenantAuthManager.normalizeInternalAppId(it) }.distinct()
                                    }
                                    if (state.appTargetMode != "All Apps" && effectiveMappedApps.isEmpty()) {
                                        wallpaperUploadError = "Please select at least one target app."
                                        Toast.makeText(context, "Please select at least one target app.", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val nowTs = System.currentTimeMillis()
                                    val isNewWallpaper = wallpaperToEdit == null
                                    // Only shift existing wallpapers for the same target screen & overlapping app scope.
                                    val existingToShift = if (isNewWallpaper) {
                                        SampleData.appWallpapersState
                                            .filter { existing ->
                                                existing.screenName.equals(state.screenName, ignoreCase = true) &&
                                                    (effectiveMappedApps.isEmpty() ||
                                                        existing.mappedAppIds.isEmpty() ||
                                                        existing.mappedAppIds.any { it in effectiveMappedApps })
                                            }
                                            .sortedBy { it.order }
                                            .mapIndexed { idx, item -> item.copy(order = idx + 1) }
                                    } else {
                                        emptyList()
                                    }
                                    val newWallpaper = wallpaperToEdit?.copy(
                                        url = targetUrl,
                                        screenName = state.screenName,
                                        isEnabled = state.isEnabled,
                                        mappedAppIds = effectiveMappedApps,
                                        updatedAt = nowTs
                                    ) ?: AppWallpaperModel(
                                        url = targetUrl,
                                        screenName = state.screenName,
                                        isEnabled = state.isEnabled,
                                        order = 0,
                                        mappedAppIds = effectiveMappedApps,
                                        updatedAt = nowTs
                                    )
                                    val oldUrl = wallpaperToEdit?.url.orEmpty()
                                    coroutineScope.launch {
                                        isSavingWallpaper = true
                                        try {
                                            com.example.util.FirebaseSyncManager
                                                .syncWallpaperToFirestoreAndAwait(newWallpaper)
                                            existingToShift.forEach { shifted ->
                                                runCatching {
                                                    com.example.util.FirebaseSyncManager
                                                        .syncWallpaperToFirestoreAndAwait(shifted)
                                                }
                                                SampleData.upsertAppWallpaperLocalOnly(shifted)
                                            }
                                            if (oldUrl.isNotBlank() && oldUrl != newWallpaper.url) {
                                                ImageStorageManager.invalidateImageCache(context, oldUrl)
                                            }
                                            SampleData.upsertAppWallpaperLocalOnly(newWallpaper)
                                            Toast.makeText(
                                                context,
                                                "Wallpaper published & live on ${newWallpaper.screenName}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            showCreateOrEditDialog = false
                                            dialogState.value = null
                                        } catch (e: Exception) {
                                            Toast.makeText(
                                                context,
                                                "Wallpaper was not published: ${e.localizedMessage ?: "Please try again."}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } finally {
                                            isSavingWallpaper = false
                                        }
                                    }
                                },
                                enabled = !isUploadingWallpaperImage && !isSavingWallpaper,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)), shape = RoundedCornerShape(8.dp)
                            ) {
                                if (isSavingWallpaper) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 18.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Publishing wallpaper"
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(if (isSavingWallpaper) "Publishing..." else "Apply Change")
                            }
                        }
                    }
                }
            }
        }
    }

    // DELETE CONFIRMATION DIALOG
    if (wallpaperToDelete != null) {
        AlertDialog(
            onDismissRequest = { wallpaperToDelete = null }, containerColor = Color.White, shape = RoundedCornerShape(16.dp),
            title = { Row { Icon(Icons.Default.Warning, null, tint = Color(0xFFEF4444)); Spacer(modifier = Modifier.width(8.dp)); Text("Delete Wallpaper?", fontWeight = FontWeight.Bold, fontSize = 16.sp) } },
            text = { Text("Are you sure you want to delete the wallpaper for \"${wallpaperToDelete?.screenName}\"?") },
            confirmButton = {
                Button(
                    enabled = !isDeletingWallpaper,
                    onClick = {
                        if (isDeletingWallpaper) return@Button
                        val wallpaperId = wallpaperToDelete?.id ?: return@Button
                        coroutineScope.launch {
                            isDeletingWallpaper = true
                            try {
                                com.example.util.FirebaseSyncManager
                                    .deleteWallpaperFromFirestoreAndAwait(wallpaperId)
                                wallpaperToDelete?.url?.takeIf { it.isNotBlank() }?.let { oldUrl ->
                                    val r2Key = com.example.util.CdnConfigManager.extractManagedAssetPath(oldUrl)
                                    if (!r2Key.isNullOrBlank()) {
                                        runCatching {
                                            com.example.util.CloudflareR2Client.deleteObject(
                                                bucket = "learning-app-assets",
                                                objectKey = r2Key,
                                                appId = wallpaperToDelete?.mappedAppIds?.firstOrNull()?.takeIf { !it.equals("ALL", ignoreCase = true) }
                                            )
                                        }
                                    }
                                    ImageStorageManager.invalidateImageCache(context, oldUrl)
                                }
                                SampleData.removeAppWallpaperLocalOnly(wallpaperId)
                                wallpaperToDelete = null
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "Wallpaper was not deleted: ${e.localizedMessage ?: "Please try again."}",
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                isDeletingWallpaper = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (isDeletingWallpaper) {
                        com.example.ui.components.PremiumRainbowLoader(
                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                            customDiameter = 18.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Deleting wallpaper"
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(if (isDeletingWallpaper) "Deleting..." else "Delete")
                }
            },
            dismissButton = { TextButton(onClick = { wallpaperToDelete = null }) { Text("Cancel", color = Color(0xFF64748B)) } }
        )
    }
}

data class DialogState(
    val screenName: String,
    val mappedAppIds: List<String>,
    val isLocalMode: Boolean,
    val url: String,
    val localImageUriString: String,
    val isEnabled: Boolean,
    val appTargetMode: String
)
