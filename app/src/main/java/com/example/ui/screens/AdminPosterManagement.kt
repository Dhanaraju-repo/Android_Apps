package com.example.ui.screens

import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.SampleData
import com.example.model.PosterBottomHeadlineModel
import com.example.model.PromotionalPosterModel
import com.example.model.PromotionStatus
import com.example.ui.components.AdminPaginationControls
import com.example.model.Subject
import com.example.ui.components.ImageUploadGuidelinesDialog
import com.example.ui.components.PosterFhdCardImage
import com.example.ui.components.RecommendedImageSizeHelper
import com.example.ui.components.UploadImageType
import com.example.ui.components.posterColorFromHex
import com.example.ui.components.rememberAdminImageCropPicker
import com.example.util.AdminContentLifecycleService
import com.example.util.AdminFirebaseAuthManager
import com.example.util.FirebaseSyncManager
import com.example.util.ImageStorageManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * Destination categories for promotional posters
 */
enum class PosterDestinationType(
    val title: String,
    val subtitle: String,
    val destinationKey: String,
    val posterTypeTag: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val primaryColor: Color,
    val lightBg: Color,
    val allowAdminCreation: Boolean = true
) {
    MOCK_TESTS(
        title = "Mock Tests Series",
        subtitle = "Legacy destination (handled automatically by User App Mock Tests banner)",
        destinationKey = "mock_tests",
        posterTypeTag = "Exam Update",
        icon = Icons.Default.School,
        primaryColor = Color(0xFFEA580C),
        lightBg = Color(0xFFFFEDD5),
        allowAdminCreation = false
    ),
    SUBSCRIPTION(
        title = "Subscription & Pro Plans",
        subtitle = "Directs students to membership tiers, pass discounts & offers",
        destinationKey = "subscription",
        posterTypeTag = "Subscription Poster",
        icon = Icons.Default.WorkspacePremium,
        primaryColor = Color(0xFF2563EB),
        lightBg = Color(0xFFDBEAFE)
    ),
    DAILY_QUIZ(
        title = "Daily Speed Quiz",
        subtitle = "Directs students to today's speed quiz arena",
        destinationKey = "daily_quiz",
        posterTypeTag = "Daily Quiz",
        icon = Icons.Default.Quiz,
        primaryColor = Color(0xFF7C3AED),
        lightBg = Color(0xFFEDE9FE)
    ),
    CURRENT_AFFAIRS(
        title = "Current Affairs Capsule",
        subtitle = "Directs students to monthly & weekly current affairs digest",
        destinationKey = "current_affairs",
        posterTypeTag = "Current Affairs Poster",
        icon = Icons.Default.Article,
        primaryColor = Color(0xFF0D9488),
        lightBg = Color(0xFFCCFBF1)
    ),
    SUBJECT(
        title = "Subject Syllabus & MCQs",
        subtitle = "Directs students to a specific subject module",
        destinationKey = "subject",
        posterTypeTag = "Study Material Banner",
        icon = Icons.Default.Book,
        primaryColor = Color(0xFF059669),
        lightBg = Color(0xFFD1FAE5)
    ),
    NONE(
        title = "None / No Redirect",
        subtitle = "Display-only poster without click navigation or redirection",
        destinationKey = "none",
        posterTypeTag = "Informational Banner",
        icon = Icons.Default.Block,
        primaryColor = Color(0xFF64748B),
        lightBg = Color(0xFFF1F5F9)
    )
}

/**
 * Modern, Full-Featured Poster Management System
 */
@Composable
fun AdminPosterManagement(
    onNavigateToSubscription: () -> Unit = {},
    onSwitchToUserHome: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val posters = SampleData.postersState

    var selectedFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }

    var showCreateOrEditDialog by remember { mutableStateOf(false) }
    var posterToEdit by remember { mutableStateOf<PromotionalPosterModel?>(null) }
    var posterToPreview by remember { mutableStateOf<PromotionalPosterModel?>(null) }
    var posterToDelete by remember { mutableStateOf<PromotionalPosterModel?>(null) }
    var showGlobalGuidelines by remember { mutableStateOf(false) }

    if (showGlobalGuidelines) {
        ImageUploadGuidelinesDialog(
            currentSpec = UploadImageType.POSTER_BANNER,
            onDismiss = { showGlobalGuidelines = false }
        )
    }

    // Filter posters based on selected tab and search, sorted by priority
    val filteredPosters by remember(selectedFilter, searchQuery) {
        derivedStateOf {
            posters.filter { poster ->
                val matchesFilter = when (selectedFilter) {
                    "Active" -> poster.isActive && poster.getStatus() == PromotionStatus.ACTIVE
                    "Scheduled" -> poster.getStatus() == PromotionStatus.SCHEDULED
                    "Inactive" -> !poster.isActive || poster.getStatus() == PromotionStatus.INACTIVE || poster.getStatus() == PromotionStatus.EXPIRED
                    else -> true
                }
                val matchesSearch = if (searchQuery.isBlank()) true else {
                    poster.title.contains(searchQuery, ignoreCase = true) ||
                        poster.promotionalText.contains(searchQuery, ignoreCase = true) ||
                        poster.offerDetails.contains(searchQuery, ignoreCase = true)
                }
                matchesFilter && matchesSearch
            }.sortedBy { it.priorityOrder }
        }
    }

    var posterPage by remember(selectedFilter, searchQuery) { mutableIntStateOf(0) }
    var posterPageSize by remember { mutableIntStateOf(25) }
    val pagedPosters = remember(filteredPosters, posterPage, posterPageSize) {
        val start = (posterPage * posterPageSize).coerceAtMost(filteredPosters.size)
        val end = (start + posterPageSize).coerceAtMost(filteredPosters.size)
        filteredPosters.subList(start, end)
    }

    val totalCount = posters.size
    val activeCount = posters.count { it.isActive }
    val scheduledCount = posters.count { it.getStatus() == PromotionStatus.SCHEDULED }
    val inactiveCount = posters.count { !it.isActive || it.getStatus() == PromotionStatus.INACTIVE || it.getStatus() == PromotionStatus.EXPIRED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Header Card matching reference screenshot
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, Color(0xFFF1F5F9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF3E8FF), // Light purple icon box
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Collections,
                                    contentDescription = null,
                                    tint = Color(0xFF7E22CE), // Purple
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Poster Management",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0F172A),
                                letterSpacing = (-0.3).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Create, edit, schedule and manage app banners & posters.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 4 Stat Cards: Total (Blue), Active (Green), Scheduled (Orange), Inactive (Red)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Total
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFEFF6FF), // Soft Blue
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = totalCount.toString(),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF2563EB)
                                )
                                Text(
                                    text = "Total",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF2563EB)
                                )
                            }
                        }

                        // Active
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFDCFCE7), // Soft Green
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = activeCount.toString(),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF16A34A)
                                )
                                Text(
                                    text = "Active",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF16A34A)
                                )
                            }
                        }

                        // Scheduled
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFEDD5), // Soft Orange
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = scheduledCount.toString(),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFFEA580C)
                                )
                                Text(
                                    text = "Scheduled",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFEA580C)
                                )
                            }
                        }

                        // Inactive
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFEE2E2), // Soft Red
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = inactiveCount.toString(),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFFDC2626)
                                )
                                Text(
                                    text = "Inactive",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFDC2626)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Action Buttons: "+ Create New Poster" (Purple) & "Bulk Upload" (White Outlined)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        posterToEdit = null
                        showCreateOrEditDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B21A8)), // Purple
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Create New Poster",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.2.dp, Color(0xFF6B21A8)),
                    modifier = Modifier
                        .weight(0.85f)
                        .height(44.dp)
                        .clickable {
                            Toast.makeText(context, "Bulk Upload opened: Select multiple banner posters to import", Toast.LENGTH_SHORT).show()
                            posterToEdit = null
                            showCreateOrEditDialog = true
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Upload,
                            contentDescription = null,
                            tint = Color(0xFF6B21A8),
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Bulk Upload",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6B21A8),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. Search Bar + Filter Icon Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Search posters by title...",
                            fontSize = 13.5.sp,
                            color = Color(0xFF64748B)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF64748B), modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = Color(0xFF6B21A8),
                        unfocusedBorderColor = Color(0xFFE2E8F0)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.2.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .size(50.dp)
                        .clickable {
                            showGlobalGuidelines = true
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = "Filter",
                            tint = Color(0xFF0F172A),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 4. Tabs: All (12), Active (8), Scheduled (2), Inactive (2)
        item {
            val filterOptions = listOf(
                "All" to "All ($totalCount)",
                "Active" to "Active ($activeCount)",
                "Scheduled" to "Scheduled ($scheduledCount)",
                "Inactive" to "Inactive ($inactiveCount)"
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filterOptions) { (key, label) ->
                    val isSelected = selectedFilter == key
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) Color(0xFF7E22CE) else Color.White, // Purple when selected
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) Color(0xFF7E22CE) else Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier
                            .height(38.dp)
                            .clickable { selectedFilter = key }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF0F172A)
                            )
                        }
                    }
                }
            }
        }

        // 3. Posters List
        if (filteredPosters.isEmpty()) {
            item {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = null,
                            tint = Color(0xFFCBD5E1),
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Banners Found",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF334155)
                        )
                        Text(
                            text = if (searchQuery.isNotEmpty()) "Try changing your search query" else "Tap 'Create New Poster' above to add one",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            item {
                AdminPaginationControls(
                    currentPage = posterPage,
                    totalItems = filteredPosters.size,
                    pageSize = posterPageSize,
                    onPageChange = { posterPage = it },
                    onPageSizeChange = {
                        posterPageSize = it
                        posterPage = 0
                    }
                )
            }
            items(pagedPosters, key = { it.id }) { poster ->
                PosterManagementCard(
                    poster = poster,
                    onToggleActive = { isChecked ->
                        val idx = SampleData.postersState.indexOfFirst { it.id == poster.id }
                        if (idx != -1) {
                            val updatedPoster = poster.copy(isActive = isChecked)
                            coroutineScope.launch {
                                try {
                                    val targetApps = updatedPoster.mappedAppIds
                                        .filter { !it.equals("ALL", ignoreCase = true) }
                                        .ifEmpty { listOf(SampleData.currentActiveAppId.value) }
                                    val primaryAppId = targetApps.firstOrNull() ?: SampleData.currentActiveAppId.value
                                    AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                        context = context,
                                        appId = primaryAppId
                                    ).getOrElse { err ->
                                        Toast.makeText(context, err.message ?: "Admin cloud auth required.", Toast.LENGTH_LONG).show()
                                        return@launch
                                    }
                                    SampleData.postersState[idx] = updatedPoster
                                    if (targetApps.size > 1) {
                                        AdminContentLifecycleService.publishMultiAppContent(
                                            contentType = "POSTER",
                                            resourceId = updatedPoster.id,
                                            targetAppIds = targetApps,
                                            payload = FirebaseSyncManager.posterToMap(updatedPoster)
                                        )
                                    } else {
                                        FirebaseSyncManager.syncPosterToFirestoreAndAwait(updatedPoster)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (isChecked) "Banner activated on Home carousel" else "Banner deactivated",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Cloud toggle failed: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    onPreview = {
                        posterToPreview = poster
                    },
                    onEdit = {
                        posterToEdit = poster
                        showCreateOrEditDialog = true
                    },
                    onDelete = {
                        posterToDelete = poster
                    },
                    onMoveUp = {
                        SampleData.reorderPosterMoveUp(poster.id)
                    },
                    onMoveDown = {
                        SampleData.reorderPosterMoveDown(poster.id)
                    }
                )
            }
        }
    }

    // =========================================================================
    // DIALOGS: Create/Edit Poster, Live Preview, and Delete Confirmation
    // =========================================================================

    // 1. Create or Edit Poster Dialog
    if (showCreateOrEditDialog) {
        val posterCoroutineScope = rememberCoroutineScope()
        PosterEditorDialog(
            existingPoster = posterToEdit,
            onDismiss = {
                showCreateOrEditDialog = false
                posterToEdit = null
            },
            onSave = { updatedPoster ->
                posterCoroutineScope.launch {
                    try {
                        val targetApps = updatedPoster.mappedAppIds
                            .filter { !it.equals("ALL", ignoreCase = true) }
                            .ifEmpty { listOf(SampleData.currentActiveAppId.value) }
                        val primaryAppId = targetApps.firstOrNull() ?: SampleData.currentActiveAppId.value
                        AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                            context = context,
                            appId = primaryAppId
                        ).getOrElse { err ->
                            Toast.makeText(context, err.message ?: "Admin cloud auth required.", Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        if (targetApps.size > 1) {
                            AdminContentLifecycleService.publishMultiAppContent(
                                contentType = "POSTER",
                                resourceId = updatedPoster.id,
                                targetAppIds = targetApps,
                                payload = FirebaseSyncManager.posterToMap(updatedPoster)
                            )
                            SampleData.upsertPosterLocalOnly(updatedPoster)
                        } else {
                            SampleData.publishPosterToAppsAndAwait(updatedPoster, targetApps)
                        }
                        Toast.makeText(context, "Poster published to ${targetApps.size} app(s)!", Toast.LENGTH_SHORT).show()
                        showCreateOrEditDialog = false
                        posterToEdit = null
                    } catch (e: Exception) {
                        Toast.makeText(context, "Poster publish failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onTestRedirection = { destination ->
                when {
                    destination.contains("mock", ignoreCase = true) -> {
                        Toast.makeText(context, "Note: Mock Test management has been removed from Admin Panel. This will work in User App.", Toast.LENGTH_LONG).show()
                    }
                    destination.contains("sub", ignoreCase = true) -> onNavigateToSubscription()
                    else -> onSwitchToUserHome()
                }
            }
        )
    }

    // 2. Full Student Carousel Live Preview Modal
    if (posterToPreview != null) {
        val previewItem = posterToPreview!!
        Dialog(
            onDismissRequest = { posterToPreview = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .padding(vertical = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFEFF6FF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Student Preview", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("Exact view rendered on Home Screen", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }

                        IconButton(onClick = { posterToPreview = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                        }
                    }

                    // Render the exact Student Home Screen Poster card (15% smaller than Subjects Card)
                    val isMockDest = com.example.ui.components.isMockTestPosterDestination(previewItem.destinationPage)
                    val hasRedirect = previewItem.hasRedirect
                    InteractiveStudentPosterCard(
                        poster = previewItem,
                        onTestClick = { clickedDestination ->
                            val destName = when {
                                clickedDestination.contains("sub", ignoreCase = true) -> "👑 Subscription & Pro Plans"
                                clickedDestination.contains("current", ignoreCase = true) -> "📰 Current Affairs"
                                clickedDestination.contains("daily", ignoreCase = true) || clickedDestination.contains("quiz", ignoreCase = true) -> "⚡ Daily Quiz"
                                else -> "📚 $clickedDestination"
                            }
                            Toast.makeText(context, "✅ Verified! Redirection option opens: $destName", Toast.LENGTH_LONG).show()
                        }
                    )

                    // Destination Info Card
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Target Redirection Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Destination Key: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                Surface(
                                    color = if (isMockDest) Color(0xFFFEE2E2) else Color(0xFFEFF6FF),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        when {
                                            !hasRedirect -> "None / No Redirect"
                                            isMockDest -> "Removed (Mock Tests excluded)"
                                            else -> previewItem.destinationPage
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            !hasRedirect -> Color(0xFF475569)
                                            isMockDest -> Color(0xFFB91C1C)
                                            else -> Color(0xFF2563EB)
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Target Screen: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                val screenLabel = when {
                                    !hasRedirect -> "Display only — no navigation"
                                    isMockDest -> "Disabled on Home Screen Poster"
                                    previewItem.destinationPage.contains("sub", ignoreCase = true) -> "Subscription & Pricing Plans 👑"
                                    previewItem.destinationPage.contains("current", ignoreCase = true) -> "Current Affairs 📰"
                                    previewItem.destinationPage.contains("daily", ignoreCase = true) -> "Daily Quiz ⚡"
                                    else -> "Subject / Feature Screen 📚"
                                }
                                Text(screenLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                            }
                        }
                    }

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { posterToPreview = null },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Dismiss")
                        }

                        if (hasRedirect && !isMockDest) {
                            Button(
                                onClick = {
                                    posterToPreview = null
                                    when {
                                        previewItem.destinationPage.contains("sub", ignoreCase = true) -> onNavigateToSubscription()
                                        else -> onSwitchToUserHome()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Jump to Screen", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. Delete Confirmation Dialog
    if (posterToDelete != null) {
        val toDelete = posterToDelete!!
        AlertDialog(
            onDismissRequest = { posterToDelete = null },
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFEE2E2)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(24.dp))
                }
            },
            title = {
                Text("Delete Banner Poster?", fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center)
            },
            text = {
                Text(
                    "Are you sure you want to delete \"${toDelete.title}\"? This will permanently remove it from the home carousel.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF475569),
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            try {
                                val isAllAppsPoster = toDelete.mappedAppIds.any { it.equals("ALL", ignoreCase = true) }
                                val targetApps = if (isAllAppsPoster) {
                                    com.example.data.ExamAppsData.allExams.map { it.id }.distinct()
                                } else {
                                    toDelete.mappedAppIds
                                        .filter { !it.equals("ALL", ignoreCase = true) }
                                        .ifEmpty { listOf(SampleData.currentActiveAppId.value) }
                                }
                                val primaryAppId = SampleData.currentActiveAppId.value.ifBlank {
                                    targetApps.firstOrNull() ?: "andhra-pradesh-appsc-group-2"
                                }
                                AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                    context = context,
                                    appId = primaryAppId
                                ).getOrElse { err ->
                                    Toast.makeText(context, err.message ?: "Admin cloud auth required.", Toast.LENGTH_LONG).show()
                                    return@launch
                                }
                                if (targetApps.size > 1) {
                                    AdminContentLifecycleService.publishMultiAppContent(
                                        contentType = "POSTER",
                                        resourceId = toDelete.id,
                                        targetAppIds = targetApps,
                                        action = "DELETE"
                                    )
                                    SampleData.deletePosterAndAwait(toDelete.id, primaryAppId)
                                } else {
                                    SampleData.deletePosterAndAwait(toDelete.id, targetApps.first())
                                }
                                if (toDelete.imageUrl.isNotBlank()) {
                                    val r2Key = com.example.util.CdnConfigManager.extractManagedAssetPath(toDelete.imageUrl)
                                    if (!r2Key.isNullOrBlank()) {
                                        runCatching {
                                            com.example.util.CloudflareR2Client.deleteObject(
                                                bucket = "learning-app-assets",
                                                objectKey = r2Key,
                                                appId = primaryAppId
                                            )
                                        }
                                    }
                                    ImageStorageManager.invalidateImageCache(context, toDelete.imageUrl)
                                }
                                posterToDelete = null
                                Toast.makeText(context, "Banner deleted successfully", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Poster delete failed: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Yes, Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { posterToDelete = null }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White
        )
    }
}

/**
 * Individual Poster Card in Admin List
 */
@Composable
private fun PosterManagementCard(
    poster: PromotionalPosterModel,
    onToggleActive: (Boolean) -> Unit,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    var showMoreMenu by remember { mutableStateOf(false) }
    val status = poster.getStatus()

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, Color(0xFFE2E8F0)),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Wide Rectangular Banner Preview (matches Subject Card width, balanced height, no cropping/stretching)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 128.dp, max = 188.dp)
                    .aspectRatio(com.example.ui.components.HomePosterDesignTokens.WIDE_ASPECT_RATIO)
                    .background(Color(0xFF0F172A))
                    .clickable { onPreview() }
            ) {
                PosterFhdCardImage(
                    poster = poster,
                    contentScale = ContentScale.Fit,
                    useFixedContainerSize = false,
                    modifier = Modifier.fillMaxSize()
                )

                val statusDotColor = when (status) {
                    PromotionStatus.ACTIVE -> Color(0xFF16A34A)
                    PromotionStatus.SCHEDULED -> Color(0xFFEA580C)
                    PromotionStatus.EXPIRED -> Color(0xFF64748B)
                    PromotionStatus.INACTIVE -> Color(0xFF64748B)
                }
                val statusBgColor = when (status) {
                    PromotionStatus.ACTIVE -> Color(0xFFDCFCE7)
                    PromotionStatus.SCHEDULED -> Color(0xFFFFEDD5)
                    PromotionStatus.EXPIRED -> Color(0xFFF1F5F9)
                    PromotionStatus.INACTIVE -> Color(0xFFF1F5F9)
                }
                Surface(
                    color = statusBgColor.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(8.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = status.name.lowercase().replaceFirstChar { it.uppercase() },
                            color = statusDotColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    color = Color(0xFF0F172A).copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "#${poster.priorityOrder}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                    )
                }
            }

            // 2. Clean Footer: Title, Schedule, and Action Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = poster.title.ifBlank { "Untitled Banner" },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (poster.startDate.isNotBlank() && poster.endDate.isNotBlank()) {
                                "${poster.startDate} – ${poster.endDate}"
                            } else {
                                "Always Active"
                            },
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // 3. Action Buttons: Edit, Delete, More Options
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier
                            .size(34.dp)
                            .clickable { onEdit() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit",
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFEE2E2),
                        modifier = Modifier
                            .size(34.dp)
                            .clickable { onDelete() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Actions",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = Color.White
                        ) {
                            DropdownMenuItem(
                                text = { Text("Preview Banner") },
                                leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onPreview()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (poster.isActive) "Disable Banner" else "Activate Banner") },
                                leadingIcon = { Icon(if (poster.isActive) Icons.Default.Block else Icons.Default.CheckCircle, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onToggleActive(!poster.isActive)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Move Priority Up") },
                                leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onMoveUp()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Move Priority Down") },
                                leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onMoveDown()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Comprehensive Create / Edit Poster Dialog with Image URL / Local Storage Upload and Live Preview
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosterEditorDialog(
    existingPoster: PromotionalPosterModel?,
    onDismiss: () -> Unit,
    onSave: (PromotionalPosterModel) -> Unit,
    onTestRedirection: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var title by remember { mutableStateOf(existingPoster?.title ?: "") }
    var promotionalText by remember { mutableStateOf(existingPoster?.promotionalText ?: "") }
    var offerDetails by remember { mutableStateOf(existingPoster?.offerDetails ?: "") }
    var ctaText by remember { mutableStateOf(existingPoster?.ctaText ?: "Claim Offer") }
    var imageUrl by remember {
        mutableStateOf(
            existingPoster?.imageUrl ?: "https://images.unsplash.com/photo-1516321318423-f06f85e504b3?auto=format&fit=crop&w=1200&q=80"
        )
    }
    var priorityOrder by remember { mutableIntStateOf(existingPoster?.priorityOrder ?: 1) }
    var showFooter by remember { mutableStateOf(existingPoster?.showFooter ?: true) }
    var footerBackgroundEnabled by remember { mutableStateOf(existingPoster?.footerBackgroundEnabled ?: true) }
    var footerBackgroundColorHex by remember { mutableStateOf(existingPoster?.footerBackgroundColorHex ?: "#0F172A") }
    var footerBackgroundOpacity by remember { mutableFloatStateOf(existingPoster?.footerBackgroundOpacity?.toFloat() ?: 1f) }
    var footerGradientEnabled by remember { mutableStateOf(existingPoster?.footerGradientEnabled ?: true) }
    var footerGradientEndColorHex by remember { mutableStateOf(existingPoster?.footerGradientEndColorHex ?: "#1E293B") }
    var footerTextColorHex by remember { mutableStateOf(existingPoster?.footerTextColorHex ?: "#FFFBEB") }
    var footerAccentColorHex by remember { mutableStateOf(existingPoster?.footerAccentColorHex ?: "#F59E0B") }
    var footerButtonTextColorHex by remember { mutableStateOf(existingPoster?.footerButtonTextColorHex ?: "#0F172A") }
    var footerBorderColorHex by remember { mutableStateOf(existingPoster?.footerBorderColorHex ?: "#D4AF37") }
    var footerBorderThicknessDp by remember { mutableFloatStateOf(existingPoster?.footerBorderThicknessDp?.toFloat() ?: 0f) }
    var footerCornerRadiusDp by remember { mutableFloatStateOf(existingPoster?.footerCornerRadiusDp?.toFloat() ?: 0f) }
    var footerPaddingDp by remember { mutableFloatStateOf(existingPoster?.footerPaddingDp?.toFloat() ?: 6f) }
    var showFooterLabel by remember { mutableStateOf(existingPoster?.showFooterLabel ?: true) }
    var showFooterTitle by remember { mutableStateOf(existingPoster?.showFooterTitle ?: true) }
    var showFooterDescription by remember { mutableStateOf(existingPoster?.showFooterDescription ?: true) }
    var showFooterButton by remember { mutableStateOf(existingPoster?.showFooterButton ?: true) }
    var posterImageBackgroundColorHex by remember {
        mutableStateOf(existingPoster?.posterImageBackgroundColorHex ?: "#FFF7ED")
    }
    var posterImageAspectRatio by remember { mutableStateOf(existingPoster?.posterImageAspectRatio ?: "AUTO") }
    var posterImageAlignment by remember { mutableStateOf(existingPoster?.posterImageAlignment ?: "CENTER") }

    // Optional Poster Bottom Headlines
    var showBottomHeadlines by remember { mutableStateOf(existingPoster?.showBottomHeadlines ?: false) }
    var headlineStripBackgroundColorHex by remember { mutableStateOf(existingPoster?.headlineStripBackgroundColorHex ?: "#FFFDF5") }
    var headlineSeparatorText by remember { mutableStateOf(existingPoster?.headlineSeparatorText ?: "•") }
    val bottomHeadlines = remember {
        mutableStateListOf<PosterBottomHeadlineModel>().apply {
            addAll(existingPoster?.bottomHeadlines ?: emptyList())
        }
    }
    var showHeadlineDialog by remember { mutableStateOf(false) }
    var editingHeadline by remember { mutableStateOf<PosterBottomHeadlineModel?>(null) }
    var editingHeadlineIndex by remember { mutableIntStateOf(-1) }

    // Activation Type: 0 = Instant, 1 = Scheduled
    var activationType by remember { mutableIntStateOf(if (existingPoster?.startDate.isNullOrBlank()) 0 else 1) }
    var startDate by remember { mutableStateOf(existingPoster?.startDate ?: "") }
    var startTime by remember { mutableStateOf(existingPoster?.startTime ?: "00:00") }
    var endDate by remember { mutableStateOf(existingPoster?.endDate ?: "") }
    var endTime by remember { mutableStateOf(existingPoster?.endTime ?: "23:59") }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    // Image source mode: 0 = URL, 1 = Local Device Storage
    var imageSourceTab by remember { mutableIntStateOf(if (existingPoster?.imageUrl?.startsWith("file://") == true) 1 else 0) }

    // Destination Selection (Mock Test Series creation removed from Admin Panel)
    var selectedDestinationType by remember {
        mutableStateOf(
            when {
                existingPoster != null && !existingPoster.hasRedirect -> PosterDestinationType.NONE
                existingPoster?.destinationPage.isNullOrBlank() -> PosterDestinationType.NONE
                existingPoster?.destinationPage.equals("none", ignoreCase = true) -> PosterDestinationType.NONE
                existingPoster?.destinationPage?.contains("sub", ignoreCase = true) == true -> PosterDestinationType.SUBSCRIPTION
                existingPoster?.destinationPage?.contains("daily", ignoreCase = true) == true -> PosterDestinationType.DAILY_QUIZ
                existingPoster?.destinationPage?.contains("current", ignoreCase = true) == true -> PosterDestinationType.CURRENT_AFFAIRS
                existingPoster?.destinationPage?.startsWith("subj-", ignoreCase = true) == true -> PosterDestinationType.SUBJECT
                else -> PosterDestinationType.NONE
            }
        )
    }

    // Selected Subject if SUBJECT destination chosen
    var selectedSubject by remember { mutableStateOf(SampleData.defaultSubjects.firstOrNull()?.id ?: "subj-ap-history") }

    // Target App Distribution State (Shared + Individual Upload)
    val allAvailableApps = SampleData.appsListState
    var selectedAppIdsForPoster by remember {
        mutableStateOf(
            existingPoster?.mappedAppIds?.toSet() ?: setOf(SampleData.currentActiveAppId.value)
        )
    }
    var isUploadingPosterImage by remember { mutableStateOf(false) }
    val imageUploadStatus by ImageStorageManager.uploadStatusState

    // Crop-enforced Image Picker using Android Photo Picker + AdminImageCropEditor (zero runtime permissions)
    val launchPosterCropPicker = rememberAdminImageCropPicker(
        spec = UploadImageType.POSTER_BANNER
    ) { croppedUri ->
        coroutineScope.launch {
            isUploadingPosterImage = true
            try {
                val uploadAppId = selectedAppIdsForPoster.firstOrNull { !it.equals("ALL", ignoreCase = true) }
                    ?: existingPoster?.mappedAppIds?.firstOrNull { !it.equals("ALL", ignoreCase = true) }
                    ?: SampleData.currentActiveAppId.value
                imageUrl = ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "poster",
                    awaitCloudSync = true,
                    appId = uploadAppId
                )
                Toast.makeText(context, "Cropped poster uploaded successfully", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Image upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isUploadingPosterImage = false
            }
        }
    }

    // Current computed target destination key
    val finalDestinationPage = remember(selectedDestinationType, selectedSubject) {
        if (selectedDestinationType == PosterDestinationType.SUBJECT) selectedSubject else selectedDestinationType.destinationKey
    }

    // Active Editor Tab: 0 = Form, 1 = Live Preview Before Confirm
    var activeEditorTab by remember { mutableIntStateOf(0) }

    // Curated High-Yield Presets for 1-Tap URL Loading
    val curatedPresets = listOf(
        Pair("🎯 Mock Exam Desk", "https://images.unsplash.com/photo-1434030216411-0b793f4b4173?auto=format&fit=crop&w=1200&q=80"),
        Pair("👑 Gold Pro Pass", "https://images.unsplash.com/photo-1579546929518-9e396f3cc809?auto=format&fit=crop&w=1200&q=80"),
        Pair("📚 Study Library", "https://images.unsplash.com/photo-1497633762265-9d179a990aa6?auto=format&fit=crop&w=1200&q=80"),
        Pair("📰 Current Affairs", "https://images.unsplash.com/photo-1504711434969-e33886168f5c?auto=format&fit=crop&w=1200&q=80"),
        Pair("🎆 Festival Dhamaka", "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?auto=format&fit=crop&w=1200&q=80")
    )

    // Construct preview poster object
    val previewPoster = remember(
        title, promotionalText, offerDetails, ctaText, imageUrl, finalDestinationPage, priorityOrder,
        selectedDestinationType, activationType, startDate, startTime, endDate, endTime, selectedAppIdsForPoster,
        showFooter, footerBackgroundEnabled, footerBackgroundColorHex, footerBackgroundOpacity,
        footerGradientEnabled, footerGradientEndColorHex, footerTextColorHex, footerAccentColorHex,
        footerButtonTextColorHex,
        footerBorderColorHex, footerBorderThicknessDp, footerCornerRadiusDp, footerPaddingDp,
        showFooterLabel, showFooterTitle, showFooterDescription, showFooterButton,
        posterImageBackgroundColorHex, posterImageAspectRatio, posterImageAlignment,
        showBottomHeadlines, headlineStripBackgroundColorHex, headlineSeparatorText,
        bottomHeadlines.toList()
    ) {
        val finalStartDate = if (activationType == 0) "" else startDate
        val finalStartTime = if (activationType == 0) "00:00" else startTime
        val finalEndDate = if (activationType == 0 || endDate.isBlank()) "9999-12-31" else endDate
        val finalEndTime = if (activationType == 0) "23:59" else endTime
        val targetList = selectedAppIdsForPoster.toList().ifEmpty { listOf(SampleData.currentActiveAppId.value) }

        PromotionalPosterModel(
            id = existingPoster?.id ?: "banner-${UUID.randomUUID().toString().take(6)}",
            appId = targetList.first(),
            mappedAppIds = targetList,
            isSharedMultiApp = targetList.size > 1,
            posterType = selectedDestinationType.posterTypeTag,
            title = title.ifBlank { "✨ Enter Poster Title" },
            imageUrl = imageUrl,
            promotionalText = promotionalText.ifBlank { "Enter promotional description or syllabus details" },
            ctaText = ctaText.ifBlank { "Claim Offer" },
            offerDetails = offerDetails,
            destinationPage = finalDestinationPage,
            redirectEnabled = selectedDestinationType != PosterDestinationType.NONE,
            priorityOrder = priorityOrder,
            startDate = finalStartDate,
            startTime = finalStartTime,
            endDate = finalEndDate,
            endTime = finalEndTime,
            isActive = existingPoster?.isActive ?: true,
            showFooter = showFooter,
            footerBackgroundEnabled = footerBackgroundEnabled,
            footerBackgroundColorHex = footerBackgroundColorHex,
            footerBackgroundOpacity = footerBackgroundOpacity.toDouble(),
            footerGradientEnabled = footerGradientEnabled,
            footerGradientEndColorHex = footerGradientEndColorHex,
            footerTextColorHex = footerTextColorHex,
            footerAccentColorHex = footerAccentColorHex,
            footerButtonTextColorHex = footerButtonTextColorHex,
            footerBorderColorHex = footerBorderColorHex,
            footerBorderThicknessDp = footerBorderThicknessDp.toDouble(),
            footerCornerRadiusDp = footerCornerRadiusDp.toDouble(),
            footerPaddingDp = footerPaddingDp.toDouble(),
            showFooterLabel = showFooterLabel,
            showFooterTitle = showFooterTitle,
            showFooterDescription = showFooterDescription,
            showFooterButton = showFooterButton,
            posterImageBackgroundColorHex = posterImageBackgroundColorHex,
            posterImageAspectRatio = posterImageAspectRatio,
            posterImageAlignment = posterImageAlignment,
            showBottomHeadlines = showBottomHeadlines,
            bottomHeadlines = bottomHeadlines.toList(),
            headlineStripBackgroundColorHex = headlineStripBackgroundColorHex,
            headlineSeparatorText = headlineSeparatorText
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (existingPoster != null) "Edit Banner Poster" else "Create New Banner Poster",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Target Subscriptions, Current Affairs or Subjects with full preview",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tab Switcher: "Details & Image" vs "Live Preview Before Confirm"
                TabRow(
                    selectedTabIndex = activeEditorTab,
                    containerColor = Color(0xFFF1F5F9),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .fillMaxWidth()
                ) {
                    Tab(
                        selected = activeEditorTab == 0,
                        onClick = { activeEditorTab = 0 },
                        text = { Text("1. Details & Image", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    )
                    Tab(
                        selected = activeEditorTab == 1,
                        onClick = { activeEditorTab = 1 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("2. Preview & Confirm", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Content Area
                Box(modifier = Modifier.weight(1f)) {
                    if (activeEditorTab == 0) {
                        // Form Tab
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // 0. Target Apps Distribution Mode (Upload to All Apps / Selective / Individual)
                            Surface(
                                color = Color(0xFFF0F9FF),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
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
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Language, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "🌐 Poster Distribution Scope",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = Color(0xFF0369A1)
                                            )
                                        }

                                        Text(
                                            text = "${selectedAppIdsForPoster.size}/${allAvailableApps.size} Apps",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0284C7)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        // Upload to All Apps Button
                                        Button(
                                            onClick = {
                                                selectedAppIdsForPoster = allAvailableApps.map { it.id }.toSet()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (selectedAppIdsForPoster.size == allAvailableApps.size) Color(0xFF0284C7) else Color(0xFFE0F2FE)
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                "Upload to All",
                                                fontSize = 11.sp,
                                                color = if (selectedAppIdsForPoster.size == allAvailableApps.size) Color.White else Color(0xFF0369A1),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        // Individual Upload Button (Selected App Only)
                                        Button(
                                            onClick = {
                                                selectedAppIdsForPoster = setOf(SampleData.currentActiveAppId.value)
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (selectedAppIdsForPoster.size == 1 && selectedAppIdsForPoster.contains(SampleData.currentActiveAppId.value)) Color(0xFF0284C7) else Color(0xFFE0F2FE)
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                "Current App Only",
                                                fontSize = 11.sp,
                                                color = if (selectedAppIdsForPoster.size == 1 && selectedAppIdsForPoster.contains(SampleData.currentActiveAppId.value)) Color.White else Color(0xFF0369A1),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Text(
                                        text = "Selective Upload (Check target apps):",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF475569)
                                    )

                                    var posterAppSearch by remember { mutableStateOf("") }
                                    var posterAppPage by remember(posterAppSearch) { mutableIntStateOf(0) }
                                    val filteredPosterApps = remember(allAvailableApps.size, posterAppSearch) {
                                        val q = posterAppSearch.trim().lowercase()
                                        if (q.isEmpty()) allAvailableApps.toList()
                                        else allAvailableApps.filter {
                                            it.name.lowercase().contains(q) ||
                                                it.code.lowercase().contains(q) ||
                                                it.examCategory.lowercase().contains(q)
                                        }
                                    }
                                    val pagedPosterApps = remember(filteredPosterApps, posterAppPage) {
                                        val start = (posterAppPage * 25).coerceAtMost(filteredPosterApps.size)
                                        val end = (start + 25).coerceAtMost(filteredPosterApps.size)
                                        filteredPosterApps.subList(start, end)
                                    }

                                    OutlinedTextField(
                                        value = posterAppSearch,
                                        onValueChange = { posterAppSearch = it },
                                        placeholder = { Text("Search apps...", fontSize = 11.5.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    AdminPaginationControls(
                                        currentPage = posterAppPage,
                                        totalItems = filteredPosterApps.size,
                                        pageSize = 25,
                                        onPageChange = { posterAppPage = it }
                                    )

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        pagedPosterApps.forEach { appItem ->
                                            val isChecked = selectedAppIdsForPoster.contains(appItem.id)
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isChecked) Color.White else Color(0xFFF1F5F9),
                                                border = BorderStroke(1.dp, if (isChecked) Color(0xFF0284C7) else Color(0xFFCBD5E1)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        selectedAppIdsForPoster = if (isChecked) {
                                                            if (selectedAppIdsForPoster.size > 1) selectedAppIdsForPoster - appItem.id else selectedAppIdsForPoster
                                                        } else {
                                                            selectedAppIdsForPoster + appItem.id
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = isChecked,
                                                        onCheckedChange = { checked ->
                                                            selectedAppIdsForPoster = if (checked) {
                                                                selectedAppIdsForPoster + appItem.id
                                                            } else {
                                                                if (selectedAppIdsForPoster.size > 1) selectedAppIdsForPoster - appItem.id else selectedAppIdsForPoster
                                                            }
                                                        },
                                                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0284C7))
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = appItem.name,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF0F172A)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 1. Destination / Concerned Redirection Type (CORE USER REQUIREMENT)
                            Text(
                                text = "🎯 Target Destination (Concerned Page When Clicked)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF1E293B)
                            )

                            // Quick Choice Chips (Mock Test Series creation removed from Admin Panel)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PosterDestinationType.values().filter { it.allowAdminCreation }.forEach { destType ->
                                    val isSelected = selectedDestinationType == destType
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) destType.lightBg else Color(0xFFF8FAFC),
                                        border = BorderStroke(1.2.dp, if (isSelected) destType.primaryColor else Color(0xFFE2E8F0)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedDestinationType = destType }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = isSelected,
                                                onClick = { selectedDestinationType = destType },
                                                colors = RadioButtonDefaults.colors(selectedColor = destType.primaryColor)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = destType.icon,
                                                contentDescription = null,
                                                tint = destType.primaryColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = destType.title,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isSelected) destType.primaryColor else Color(0xFF0F172A)
                                                )
                                                Text(
                                                    text = destType.subtitle,
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF64748B)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Recommended Dimensions Banner for selected category
                            val categorySpec = when (selectedDestinationType) {
                                PosterDestinationType.MOCK_TESTS -> "1200 × 600 px (2:1 Aspect Ratio) • Full simulation banners"
                                PosterDestinationType.SUBSCRIPTION -> "1200 × 630 px (1.91:1 Aspect Ratio) • Membership & discount passes"
                                PosterDestinationType.DAILY_QUIZ -> "1080 × 540 px (2:1 Aspect Ratio) • Daily challenge cards"
                                PosterDestinationType.CURRENT_AFFAIRS -> "1080 × 608 px (16:9 Aspect Ratio) • News & monthly digests"
                                PosterDestinationType.SUBJECT -> "1200 × 600 px (2:1 Aspect Ratio) • Syllabus & study materials"
                                PosterDestinationType.NONE -> "1200 × 600 px (2:1 Aspect Ratio) • Display-only banner (no navigation)"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = selectedDestinationType.lightBg,
                                border = BorderStroke(1.dp, selectedDestinationType.primaryColor.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.AspectRatio, contentDescription = null, tint = selectedDestinationType.primaryColor, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text("Recommended Specs for ${selectedDestinationType.title}:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = selectedDestinationType.primaryColor)
                                        Text(categorySpec, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                                    }
                                }
                            }

                            // 2. Title and Description
                            Text(
                                text = "📝 Title & Description",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF1E293B)
                            )

                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = { Text("Poster Title *") },
                                placeholder = {
                                    Text(
                                        if (selectedDestinationType == PosterDestinationType.MOCK_TESTS)
                                            "e.g. 🎯 APPSC Group 2 Complete Study Bundle"
                                        else
                                            "e.g. 👑 Flat 50% Off 1-Year Unlimited Pro Pass"
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = promotionalText,
                                onValueChange = { promotionalText = it },
                                label = { Text("Promotional Description / Subtitle *") },
                                placeholder = { Text("e.g. 150 Full-Length Simulation MCQs with Instant State Ranking & Analytics") },
                                maxLines = 3,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = offerDetails,
                                    onValueChange = { offerDetails = it },
                                    label = { Text("Offer Badge (Optional)") },
                                    placeholder = { Text("e.g. FLAT 50% OFF") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedTextField(
                                    value = ctaText,
                                    onValueChange = { ctaText = it },
                                    label = { Text("Button Text") },
                                    placeholder = { Text("e.g. Attempt Test") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // 3. Image Upload: Local Storage vs URL (USER REQUIREMENT)
                            Text(
                                text = "🖼️ Poster Image (Upload or Web URL)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF1E293B)
                            )

                            // Image Source Selector
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (imageSourceTab == 1) Color(0xFFDBEAFE) else Color(0xFFF1F5F9),
                                    border = BorderStroke(1.dp, if (imageSourceTab == 1) Color(0xFF2563EB) else Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { imageSourceTab = 1 }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            Icons.Default.PhotoLibrary,
                                            contentDescription = null,
                                            tint = if (imageSourceTab == 1) Color(0xFF2563EB) else Color(0xFF64748B),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            "Local Storage Image",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (imageSourceTab == 1) Color(0xFF2563EB) else Color(0xFF475569)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (imageSourceTab == 0) Color(0xFFDBEAFE) else Color(0xFFF1F5F9),
                                    border = BorderStroke(1.dp, if (imageSourceTab == 0) Color(0xFF2563EB) else Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { imageSourceTab = 0 }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Link,
                                            contentDescription = null,
                                            tint = if (imageSourceTab == 0) Color(0xFF2563EB) else Color(0xFF64748B),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            "Web Image URL",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (imageSourceTab == 0) Color(0xFF2563EB) else Color(0xFF475569)
                                        )
                                    }
                                }
                            }

                            if (imageSourceTab == 1) {
                                // Option A: Pick from Local Device Storage
                                Surface(
                                    color = Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Upload Image from Device Storage / Gallery",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF334155)
                                        )
                                        if (isUploadingPosterImage) {
                                            LinearProgressIndicator(
                                                progress = { imageUploadStatus?.progress ?: 0f },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text(
                                                text = imageUploadStatus?.message ?: "Preparing image upload...",
                                                fontSize = 11.sp,
                                                color = Color(0xFF0369A1),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Button(
                                            onClick = { if (!isUploadingPosterImage) launchPosterCropPicker() },
                                            enabled = !isUploadingPosterImage,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                if (isUploadingPosterImage) "Uploading..." else "Choose from Device Gallery",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }

                                        if (imageUrl.isNotBlank() && imageUrl.startsWith("file://")) {
                                            Surface(
                                                color = Color(0xFFDCFCE7),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Local Image Attached & Saved", fontSize = 11.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Option B: Paste Web URL + Presets
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = imageUrl,
                                        onValueChange = { imageUrl = it },
                                        label = { Text("Image Web URL (https://...)") },
                                        placeholder = { Text("Paste banner image URL here") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Text(
                                        text = "⚡ Quick Curated Presets (1-Tap):",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF64748B)
                                    )

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(curatedPresets) { (label, presetUrl) ->
                                            SuggestionChip(
                                                onClick = { imageUrl = presetUrl },
                                                label = { Text(label, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                            }

                            // Recommended Dimensions Helper & App Container Preview
                            Spacer(modifier = Modifier.height(10.dp))
                            RecommendedImageSizeHelper(
                                spec = UploadImageType.POSTER_BANNER,
                                imageSource = imageUrl,
                                showContainerPreview = true
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            if (selectedDestinationType == PosterDestinationType.CURRENT_AFFAIRS) {
                                Surface(
                                    color = Color(0xFFFFFBEB),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Current Affairs Poster Design",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = Color(0xFF1F2937)
                                        )
                                        PosterAdminSwitchRow("Show Poster Footer", showFooter) { showFooter = it }
                                        PosterAdminSwitchRow("Footer background", footerBackgroundEnabled) {
                                            footerBackgroundEnabled = it
                                        }
                                        if (footerBackgroundEnabled) {
                                            PosterHexColorInput(
                                                label = "Footer background colour",
                                                value = footerBackgroundColorHex,
                                                onValueChange = { footerBackgroundColorHex = it }
                                            )
                                            PosterAdminSwitchRow("Use gradient background", footerGradientEnabled) {
                                                footerGradientEnabled = it
                                            }
                                            if (footerGradientEnabled) {
                                                PosterHexColorInput(
                                                    label = "Gradient end colour",
                                                    value = footerGradientEndColorHex,
                                                    onValueChange = { footerGradientEndColorHex = it }
                                                )
                                            }
                                            Text(
                                                text = "Background opacity: ${(footerBackgroundOpacity * 100).toInt()}%",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF475569)
                                            )
                                            Slider(
                                                value = footerBackgroundOpacity,
                                                onValueChange = { footerBackgroundOpacity = it },
                                                valueRange = 0f..1f,
                                                steps = 9
                                            )
                                        }
                                        PosterHexColorInput(
                                            label = "Footer text colour",
                                            value = footerTextColorHex,
                                            onValueChange = { footerTextColorHex = it }
                                        )
                                        PosterHexColorInput(
                                            label = "Footer button / label colour",
                                            value = footerAccentColorHex,
                                            onValueChange = { footerAccentColorHex = it }
                                        )
                                        PosterHexColorInput(
                                            label = "Footer button / label text colour",
                                            value = footerButtonTextColorHex,
                                            onValueChange = { footerButtonTextColorHex = it }
                                        )
                                        PosterHexColorInput(
                                            label = "Footer border colour",
                                            value = footerBorderColorHex,
                                            onValueChange = { footerBorderColorHex = it }
                                        )
                                        Text(
                                            text = "Border thickness: ${footerBorderThicknessDp.toInt()} dp",
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569)
                                        )
                                        Slider(
                                            value = footerBorderThicknessDp,
                                            onValueChange = { footerBorderThicknessDp = it },
                                            valueRange = 0f..8f,
                                            steps = 15
                                        )
                                        Text(
                                            text = "Corner radius: ${footerCornerRadiusDp.toInt()} dp",
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569)
                                        )
                                        Slider(
                                            value = footerCornerRadiusDp,
                                            onValueChange = { footerCornerRadiusDp = it },
                                            valueRange = 0f..32f,
                                            steps = 15
                                        )
                                        Text(
                                            text = "Footer padding: ${footerPaddingDp.toInt()} dp",
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569)
                                        )
                                        Slider(
                                            value = footerPaddingDp,
                                            onValueChange = { footerPaddingDp = it },
                                            valueRange = 0f..32f,
                                            steps = 15
                                        )
                                        Text(
                                            text = "Footer content visibility",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569)
                                        )
                                        PosterAdminSwitchRow("Poster label", showFooterLabel) { showFooterLabel = it }
                                        PosterAdminSwitchRow("Poster title", showFooterTitle) { showFooterTitle = it }
                                        PosterAdminSwitchRow("Description / ticker", showFooterDescription) {
                                            showFooterDescription = it
                                        }
                                        PosterAdminSwitchRow("Read Capsule button", showFooterButton) {
                                            showFooterButton = it
                                        }
                                        PosterHexColorInput(
                                            label = "Image background (visible around image)",
                                            value = posterImageBackgroundColorHex,
                                            onValueChange = { posterImageBackgroundColorHex = it }
                                        )
                                        Text(
                                            text = "Image aspect ratio",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569)
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(listOf("AUTO", "1090:454", "16:9", "4:3", "1:1")) { ratio ->
                                                FilterChip(
                                                    selected = posterImageAspectRatio == ratio,
                                                    onClick = { posterImageAspectRatio = ratio },
                                                    label = { Text(if (ratio == "AUTO") "Original" else if (ratio == "1090:454") "1090×454 (Banner)" else ratio) }
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Image positioning",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569)
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(
                                                listOf(
                                                    "CENTER" to "Center",
                                                    "TOP" to "Top",
                                                    "BOTTOM" to "Bottom",
                                                    "START" to "Left",
                                                    "END" to "Right"
                                                )
                                            ) { (alignment, label) ->
                                                FilterChip(
                                                    selected = posterImageAlignment == alignment,
                                                    onClick = { posterImageAlignment = alignment },
                                                    label = { Text(label) }
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Changes are shown in Preview & Confirm before publishing.",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            // 3.5. Optional Poster Bottom Headlines
                            Surface(
                                color = Color(0xFFFFFBEB),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFFDE68A)),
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Campaign,
                                                contentDescription = null,
                                                tint = Color(0xFFD97706),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = "Poster Bottom Headlines (Optional)",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = Color(0xFF78350F)
                                                )
                                                Text(
                                                    text = "Compact, straight text-only headline strip directly at the bottom of the poster",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF92400E)
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = showBottomHeadlines,
                                            onCheckedChange = { showBottomHeadlines = it }
                                        )
                                    }

                                    if (showBottomHeadlines) {
                                        HorizontalDivider(color = Color(0xFFFDE68A))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Strip Background Hex", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF78350F))
                                                Spacer(modifier = Modifier.height(4.dp))
                                                OutlinedTextField(
                                                    value = headlineStripBackgroundColorHex,
                                                    onValueChange = { headlineStripBackgroundColorHex = it },
                                                    placeholder = { Text("#FFFDF5", fontSize = 11.sp) },
                                                    textStyle = TextStyle(fontSize = 12.sp),
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Default Separator", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF78350F))
                                                Spacer(modifier = Modifier.height(4.dp))
                                                OutlinedTextField(
                                                    value = headlineSeparatorText,
                                                    onValueChange = { headlineSeparatorText = it },
                                                    placeholder = { Text("•", fontSize = 11.sp) },
                                                    textStyle = TextStyle(fontSize = 12.sp),
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Configured Headlines (${bottomHeadlines.size})",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF78350F)
                                            )
                                            Button(
                                                onClick = {
                                                    editingHeadline = PosterBottomHeadlineModel(order = bottomHeadlines.size + 1)
                                                    editingHeadlineIndex = -1
                                                    showHeadlineDialog = true
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Add Headline", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        if (bottomHeadlines.isEmpty()) {
                                            Text(
                                                text = "No headlines configured. Tap \"Add Headline\" to attach clickable headlines to this poster.",
                                                fontSize = 11.5.sp,
                                                color = Color(0xFF92400E),
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            )
                                        } else {
                                            bottomHeadlines.forEachIndexed { idx, headline ->
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color.White,
                                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Surface(
                                                                shape = CircleShape,
                                                                color = Color(0xFFF1F5F9),
                                                                modifier = Modifier.size(22.dp)
                                                            ) {
                                                                Box(contentAlignment = Alignment.Center) {
                                                                    Text("${idx + 1}", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                }
                                                            }
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Icon(
                                                                imageVector = resolveHeadlineIcon(headline.iconName),
                                                                contentDescription = null,
                                                                tint = posterColorFromHex(headline.iconColorHex, Color(0xFFD97706)),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Column {
                                                                Text(
                                                                    text = headline.text.ifBlank { "Untitled Headline" },
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontSize = 12.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = "Destination: ${headline.destination}",
                                                                    fontSize = 10.sp,
                                                                    color = Color(0xFF64748B)
                                                                )
                                                            }
                                                        }

                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            if (idx > 0) {
                                                                IconButton(
                                                                    onClick = {
                                                                        val item = bottomHeadlines.removeAt(idx)
                                                                        bottomHeadlines.add(idx - 1, item)
                                                                    },
                                                                    modifier = Modifier.size(26.dp)
                                                                ) {
                                                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(14.dp))
                                                                }
                                                            }
                                                            if (idx < bottomHeadlines.lastIndex) {
                                                                IconButton(
                                                                    onClick = {
                                                                        val item = bottomHeadlines.removeAt(idx)
                                                                        bottomHeadlines.add(idx + 1, item)
                                                                    },
                                                                    modifier = Modifier.size(26.dp)
                                                                ) {
                                                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(14.dp))
                                                                }
                                                            }
                                                            IconButton(
                                                                onClick = {
                                                                    editingHeadline = headline
                                                                    editingHeadlineIndex = idx
                                                                    showHeadlineDialog = true
                                                                },
                                                                modifier = Modifier.size(26.dp)
                                                            ) {
                                                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF2563EB), modifier = Modifier.size(14.dp))
                                                            }
                                                            IconButton(
                                                                onClick = {
                                                                    bottomHeadlines.removeAt(idx)
                                                                },
                                                                modifier = Modifier.size(26.dp)
                                                            ) {
                                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(14.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Activation Settings (Instant vs Scheduled)
                            Surface(
                                color = Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Timer, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Activation Settings", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            onClick = { activationType = 0 },
                                            color = if (activationType == 0) Color(0xFFEFF6FF) else Color.White,
                                            border = BorderStroke(1.dp, if (activationType == 0) Color(0xFF2563EB) else Color(0xFFE2E8F0)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(Icons.Default.FlashOn, contentDescription = null, tint = if (activationType == 0) Color(0xFF2563EB) else Color(0xFF64748B))
                                                Text("Instant", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (activationType == 0) Color(0xFF2563EB) else Color(0xFF64748B))
                                            }
                                        }

                                        Surface(
                                            onClick = { activationType = 1 },
                                            color = if (activationType == 1) Color(0xFFEDE9FE) else Color.White,
                                            border = BorderStroke(1.dp, if (activationType == 1) Color(0xFF7C3AED) else Color(0xFFE2E8F0)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(Icons.Default.Schedule, contentDescription = null, tint = if (activationType == 1) Color(0xFF7C3AED) else Color(0xFF64748B))
                                                Text("Scheduled", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (activationType == 1) Color(0xFF7C3AED) else Color(0xFF64748B))
                                            }
                                        }
                                    }

                                    if (activationType == 1) {
                                        Spacer(modifier = Modifier.height(10.dp))

                                        Text("Start Date & Time", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = startDate,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Start Date") },
                                                modifier = Modifier.weight(1f).clickable { showStartDatePicker = true },
                                                enabled = false,
                                                colors = OutlinedTextFieldDefaults.colors(disabledTextColor = Color.Black, disabledBorderColor = Color(0xFFE2E8F0), disabledLabelColor = Color(0xFF64748B))
                                            )
                                            OutlinedTextField(
                                                value = startTime,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Start Time") },
                                                modifier = Modifier.weight(1f).clickable { showStartTimePicker = true },
                                                enabled = false,
                                                colors = OutlinedTextFieldDefaults.colors(disabledTextColor = Color.Black, disabledBorderColor = Color(0xFFE2E8F0), disabledLabelColor = Color(0xFF64748B))
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Text("End Date & Time", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = endDate,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("End Date") },
                                                modifier = Modifier.weight(1f).clickable { showEndDatePicker = true },
                                                enabled = false,
                                                colors = OutlinedTextFieldDefaults.colors(disabledTextColor = Color.Black, disabledBorderColor = Color(0xFFE2E8F0), disabledLabelColor = Color(0xFF64748B))
                                            )
                                            OutlinedTextField(
                                                value = endTime,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("End Time") },
                                                modifier = Modifier.weight(1f).clickable { showEndTimePicker = true },
                                                enabled = false,
                                                colors = OutlinedTextFieldDefaults.colors(disabledTextColor = Color.Black, disabledBorderColor = Color(0xFFE2E8F0), disabledLabelColor = Color(0xFF64748B))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Live Preview Before Confirm Tab (USER REQUIREMENT)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                color = Color(0xFFFEF3C7),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFFDE047)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Exact live preview of the Home Screen Poster (15% smaller than Subjects Cards, edge-to-edge image with bottom title & redirection pills).",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF92400E)
                                    )
                                }
                            }

                            // Interactive Student Card Preview
                            InteractiveStudentPosterCard(
                                poster = previewPoster,
                                onTestClick = { clickedDest ->
                                    Toast.makeText(context, "✅ Redirection Verified! Opens: $clickedDest", Toast.LENGTH_LONG).show()
                                }
                            )

                            // Verification Summary
                            Surface(
                                color = Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Verification Summary", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))

                                    Row {
                                        Text("• Target Destination: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                        Text(selectedDestinationType.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = selectedDestinationType.primaryColor)
                                    }
                                    Row {
                                        Text("• Action on Click: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                        Text("Redirects to ${finalDestinationPage}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                                    }
                                    Row {
                                        Text("• Carousel Priority: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                        Text("#$priorityOrder (Immediate Top Banner)", fontSize = 12.sp, color = Color(0xFF0F172A))
                                    }
                                }
                            }

                            // Test Jump Button
                            OutlinedButton(
                                onClick = { onTestRedirection(finalDestinationPage) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2563EB)),
                                border = BorderStroke(1.dp, Color(0xFF93C5FD))
                            ) {
                                Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Test Immediate Redirection Jump to Target Screen", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Action Bar (Cancel, Switch to Preview, Confirm & Publish)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }

                    if (activeEditorTab == 0) {
                        OutlinedButton(
                            onClick = { activeEditorTab = 1 },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2563EB)),
                            border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview First", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                val colors = listOf(
                                    footerBackgroundColorHex,
                                    footerGradientEndColorHex,
                                    footerTextColorHex,
                                    footerAccentColorHex,
                                    footerButtonTextColorHex,
                                    footerBorderColorHex,
                                    posterImageBackgroundColorHex
                                )
                                if (colors.all(::isPosterHexColor)) {
                                    onSave(previewPoster)
                                } else {
                                    Toast.makeText(context, "Use a valid HEX colour in #RRGGBB format.", Toast.LENGTH_LONG).show()
                                }
                            } else {
                                Toast.makeText(context, "Please enter a banner title", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = title.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (existingPoster != null) "Update Banner" else "Confirm & Publish",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
    }

    if (showHeadlineDialog && editingHeadline != null) {
        HeadlineEditorDialog(
            initialHeadline = editingHeadline!!,
            onDismiss = {
                showHeadlineDialog = false
                editingHeadline = null
                editingHeadlineIndex = -1
            },
            onSave = { savedHeadline ->
                if (editingHeadlineIndex in bottomHeadlines.indices) {
                    bottomHeadlines[editingHeadlineIndex] = savedHeadline
                } else {
                    bottomHeadlines.add(savedHeadline.copy(order = bottomHeadlines.size + 1))
                }
                showHeadlineDialog = false
                editingHeadline = null
                editingHeadlineIndex = -1
            }
        )
    }
}

@Composable
fun HeadlineEditorDialog(
    initialHeadline: PosterBottomHeadlineModel,
    onDismiss: () -> Unit,
    onSave: (PosterBottomHeadlineModel) -> Unit
) {
    var text by remember { mutableStateOf(initialHeadline.text) }
    var iconName by remember { mutableStateOf(initialHeadline.iconName) }
    var textColorHex by remember { mutableStateOf(initialHeadline.textColorHex) }
    var iconColorHex by remember { mutableStateOf(initialHeadline.iconColorHex) }
    var destination by remember { mutableStateOf(initialHeadline.destination) }
    var separatorText by remember { mutableStateOf(initialHeadline.separatorText) }
    var isEnabled by remember { mutableStateOf(initialHeadline.isEnabled) }

    val availableIcons = listOf(
        "TrendingUp" to "Trending",
        "Campaign" to "Announcement",
        "LocalFireDepartment" to "Hot / Fire",
        "AutoAwesome" to "Special / AI",
        "WorkspacePremium" to "Premium",
        "Quiz" to "Quiz",
        "MenuBook" to "Syllabus / Book",
        "Notifications" to "Alert / Bell",
        "Article" to "Current Affairs",
        "School" to "Exams",
        "Lightbulb" to "Tip / Insight",
        "CheckCircle" to "Verified"
    )

    val availableDestinations = listOf(
        "current_affairs" to "Current Affairs Capsule",
        "subscription" to "Subscription & Pro Plans",
        "daily_quiz" to "Daily Speed Quiz",
        "performance" to "Performance Analytics",
        "profile" to "Candidate Profile",
        "subj-ap-history" to "AP History",
        "subj-economy" to "Economy & Survey",
        "subj-constitution" to "Polity & Constitution",
        "subj-geography" to "Geography"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialHeadline.text.isBlank()) "Add Bottom Headline" else "Edit Bottom Headline",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(color = Color(0xFFF1F5F9))

                // Headline text
                Column {
                    Text("Headline Text", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("e.g. Daily Current Affairs Capsule 2026", fontSize = 12.sp) },
                        textStyle = TextStyle(fontSize = 13.sp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    )
                }

                // Icon selection
                Column {
                    Text("Headline Icon", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableIcons) { (iconKey, label) ->
                            val isSel = iconName.equals(iconKey, ignoreCase = true)
                            FilterChip(
                                selected = isSel,
                                onClick = { iconName = iconKey },
                                leadingIcon = {
                                    Icon(resolveHeadlineIcon(iconKey), contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Colors
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Text Color (Hex)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = textColorHex,
                            onValueChange = { textColorHex = it },
                            placeholder = { Text("#0F172A", fontSize = 12.sp) },
                            textStyle = TextStyle(fontSize = 12.sp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Icon Color (Hex)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = iconColorHex,
                            onValueChange = { iconColorHex = it },
                            placeholder = { Text("#D97706", fontSize = 12.sp) },
                            textStyle = TextStyle(fontSize = 12.sp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }

                // Click destination
                Column {
                    Text("Click Destination Screen", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableDestinations) { (destKey, label) ->
                            val isSel = destination.equals(destKey, ignoreCase = true)
                            FilterChip(
                                selected = isSel,
                                onClick = { destination = destKey },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Separator
                Column {
                    Text("Separator (After this headline)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = separatorText,
                        onValueChange = { separatorText = it },
                        placeholder = { Text("•", fontSize = 12.sp) },
                        textStyle = TextStyle(fontSize = 12.sp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    )
                }

                // Enabled switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Headline Active", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                    Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
                }

                // Action buttons
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (text.isBlank()) {
                                return@Button
                            }
                            onSave(
                                initialHeadline.copy(
                                    text = text.trim(),
                                    iconName = iconName,
                                    textColorHex = textColorHex.trim().ifBlank { "#0F172A" },
                                    iconColorHex = iconColorHex.trim().ifBlank { "#D97706" },
                                    destination = destination,
                                    separatorText = separatorText.ifBlank { "•" },
                                    isEnabled = isEnabled
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Save Headline", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterAdminSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = Color(0xFF334155), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PosterHexColorInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    val fallbackColor = 0xFFFFF7EDL
    com.example.ui.components.PremiumVisualColorPicker(
        label = label,
        selectedColor = posterHexColorLong(value, fallbackColor),
        onColorSelected = { selected ->
            onValueChange(String.format(Locale.US, "#%06X", selected.toInt() and 0xFFFFFF))
        }
    )
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            val clean = input.trim().uppercase(Locale.US)
            onValueChange(if (clean.startsWith("#")) clean else "#$clean")
        },
        label = { Text("Custom HEX") },
        placeholder = { Text("#FFF7ED") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

private fun isPosterHexColor(value: String): Boolean =
    value.matches(Regex("^#[0-9A-Fa-f]{6}$"))

private fun posterHexColorLong(value: String, fallback: Long): Long {
    if (!isPosterHexColor(value)) return fallback
    val rgb = value.substring(1).toLongOrNull(16) ?: return fallback
    return 0xFF000000L or rgb
}

@Composable
private fun InteractiveStudentPosterCard(
    poster: PromotionalPosterModel,
    onTestClick: (String) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        PromotionalPosterCard(
            poster = poster,
            modifier = Modifier.fillMaxWidth(),
            onPosterClick = onTestClick
        )
    }
}

/**
 * Metric summary card for admin dashboard
 */
@Composable
private fun MetricMiniCard(
    title: String,
    count: String,
    color: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count,
                fontWeight = FontWeight.Black,
                fontSize = 17.sp,
                color = color
            )
            Text(
                text = title,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
    }
}
