package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.model.CulturalCarouselItem
import com.example.repository.CulturalCarouselRepository
import com.example.data.SampleData
import com.example.ui.components.AuthHeritageCarouselSection
import com.example.ui.components.LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS
import com.example.ui.components.loginScreenCarouselHeight
import com.example.ui.components.loginScreenCarouselWidth
import com.example.util.AdminContentLifecycleService
import com.example.util.AdminFirebaseAuthManager
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Admin Cultural Carousel Management Screen.
 * Allows administrators to add, edit, reorder, toggle, and synchronize
 * Andhra Pradesh cultural hero carousel images dynamically without requiring app updates.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCulturalCarouselTab(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val coroutineScope = rememberCoroutineScope()
    val currentAppId by SampleData.currentActiveAppId
    val repository = remember(currentAppId) { CulturalCarouselRepository.getInstance(context, currentAppId) }
    DisposableEffect(repository) {
        repository.acquire()
        onDispose { repository.release() }
    }
    val carouselViewportWidth = configuration.screenWidthDp.dp
    val carouselViewportHeight = configuration.screenHeightDp.dp

    val allItems by repository.allItems.collectAsState()
    val enabledItems by repository.enabledItems.collectAsState()
    val isLoading by repository.isLoading.collectAsState()

    var showEditDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CulturalCarouselItem?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf<CulturalCarouselItem?>(null) }
    var showClearAllConfirmDialog by remember { mutableStateOf(false) }
    var previewMode by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(12.dp)
            .testTag("admin_cultural_carousel_screen"),
        contentPadding = PaddingValues(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
        // 1. HEADER CARD: Title + Actions (Pastel Peach)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFFFF3EB),
            border = BorderStroke(1.dp, Color(0xFFFED7AA)),
            shadowElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Cultural Carousel Manager",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(0.5.dp, Color(0xFFA7F3D0))
                            ) {
                                Text(
                                    text = "LIVE CLOUD SYNC",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF047857),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "ఆంధ్రప్రదేశ్ సాంస్కృతిక దృశ్యమాల నిర్వహణ • Login & OTP Hero",
                            fontSize = 11.5.sp,
                            color = Color(0xFFB45309),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Total Active Slides counter
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(0.5.dp, Color(0xFFBFDBFE))
                    ) {
                        Text(
                            text = "${enabledItems.size}/${allItems.size} Active",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1D4ED8),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Recommended Dimensions Banner (16:9, minimum 1080 × 608)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFEFF6FF),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AspectRatio, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Recommended: 16:9 Aspect Ratio • Minimum 1080 × 608 px",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1E40AF)
                        )
                    }
                }

                // Action Buttons Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            editingItem = CulturalCarouselItem(id = UUID.randomUUID().toString())
                            showEditDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_add_slide_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add Slide",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    OutlinedButton(
                        onClick = { previewMode = !previewMode },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2563EB)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = if (previewMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (previewMode) "Hide Preview" else "Show Preview",
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    OutlinedButton(
                        onClick = { showClearAllConfirmDialog = true },
                        enabled = allItems.isNotEmpty(),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB91C1C)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(0.85f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_clear_all_slides_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Clear All",
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        }

        item {
        // 2. LIVE INTERACTIVE CAROUSEL PREVIEW (Collapsible)
        AnimatedVisibility(visible = previewMode && enabledItems.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIVE CANDIDATE VIEW PREVIEW",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155),
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "Auto-advancing ${LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS / 1000}s • Ken Burns",
                        fontSize = 10.5.sp,
                        color = Color(0xFF64748B)
                    )
                }

                AuthHeritageCarouselSection(
                    appId = currentAppId,
                    modifier = Modifier
                        .widthIn(max = loginScreenCarouselWidth(carouselViewportWidth))
                        .align(Alignment.CenterHorizontally),
                    carouselHeight = loginScreenCarouselHeight(
                        carouselViewportWidth,
                        carouselViewportHeight
                    ),
                    compactMode = false,
                    initialPageIndex = 0,
                    referenceStyle = true,
                    autoScrollDelayMs = LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS
                )
            }
        }
        }

        // 3. SLIDES LIST
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MANAGE SLIDES & REORDER (${allItems.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "Instant Backend Sync",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF059669)
                )
            }
        }

        if (allItems.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFFBF2),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_carousel_empty_state")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No Admin Carousel Slides Uploaded",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E)
                        )
                        Text(
                            text = "The login screen carousel only displays images uploaded and enabled by an Admin. Tap \"Add Slide\" above to upload approved carousel images.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF78350F)
                        )
                    }
                }
            }
        }
        itemsIndexed(
            items = allItems,
            key = { _, item -> item.id }
        ) { index, item ->
            AdminCulturalSlideCard(
                item = item,
                index = index,
                totalCount = allItems.size,
                onToggleEnabled = { enabled ->
                    coroutineScope.launch {
                        val result = repository.toggleItemEnabled(item.id, enabled)
                        result.onSuccess {
                            Toast.makeText(context, "${item.title} ${if (enabled) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "Toggle failed: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onMoveUp = {
                    if (index > 0) {
                        coroutineScope.launch {
                            val mutable = allItems.toMutableList()
                            java.util.Collections.swap(mutable, index, index - 1)
                            repository.reorderItems(mutable).onFailure { err ->
                                Toast.makeText(context, "Reorder failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                },
                onMoveDown = {
                    if (index < allItems.size - 1) {
                        coroutineScope.launch {
                            val mutable = allItems.toMutableList()
                            java.util.Collections.swap(mutable, index, index + 1)
                            repository.reorderItems(mutable).onFailure { err ->
                                Toast.makeText(context, "Reorder failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                },
                onEdit = {
                    editingItem = item
                    showEditDialog = true
                },
                onDelete = {
                    showDeleteConfirmDialog = item
                }
            )
        }
    }

    // 4. ADD / EDIT DIALOG
    if (showEditDialog && editingItem != null) {
        AdminSlideEditDialog(
            initialItem = editingItem!!,
            currentAppId = currentAppId,
            onDismiss = {
                showEditDialog = false
                editingItem = null
            },
            onSaveWithScope = { updated, targetAppIds ->
                coroutineScope.launch {
                    val appsToPublish = if (targetAppIds.isEmpty()) listOf(currentAppId) else targetAppIds.distinct()
                    if (appsToPublish.size == 1 && appsToPublish.first() == currentAppId) {
                        val exists = repository.allItems.value.any { it.id == updated.id }
                        val itemForApp = updated.copy(appId = currentAppId)
                        val result = if (exists) repository.updateItem(itemForApp) else repository.addItem(itemForApp)
                        result.onSuccess {
                            Toast.makeText(context, "✅ Slide saved to cloud!", Toast.LENGTH_SHORT).show()
                            showEditDialog = false
                            editingItem = null
                        }.onFailure { err ->
                            Toast.makeText(context, "Slide save failed: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        try {
                            val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                context = context,
                                appId = currentAppId
                            )
                            authCheck.getOrElse { err ->
                                Toast.makeText(context, err.message ?: "Administrator authorization required for multi-app carousel publish.", Toast.LENGTH_LONG).show()
                                return@launch
                            }
                            val nowUpdated = System.currentTimeMillis()
                            val normalizedTargets = appsToPublish.map {
                                com.example.repository.CulturalCarouselRepository.normalizeAppId(it)
                            }.distinct()
                            val normalizedCurrent = com.example.repository.CulturalCarouselRepository.normalizeAppId(currentAppId)
                            val normalizedSlide = updated.copy(
                                appId = normalizedCurrent,
                                updatedAt = nowUpdated
                            )
                            AdminContentLifecycleService.publishMultiAppContent(
                                contentType = "CAROUSEL_ITEM",
                                resourceId = normalizedSlide.id,
                                targetAppIds = normalizedTargets,
                                payload = normalizedSlide.toFirestoreMap(normalizedCurrent)
                            )
                            if (normalizedTargets.contains(normalizedCurrent)) {
                                val existsLocally = allItems.any { it.id == normalizedSlide.id }
                                if (existsLocally) {
                                    repository.updateItem(normalizedSlide)
                                } else {
                                    repository.addItem(normalizedSlide)
                                }
                            }
                            Toast.makeText(
                                context,
                                "✅ Slide Published to ${normalizedTargets.size} App(s)!",
                                Toast.LENGTH_SHORT
                            ).show()
                            showEditDialog = false
                            editingItem = null
                        } catch (e: Exception) {
                            Toast.makeText(context, "Multi-app carousel publish failed: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        )
    }

    // 5. DELETE CONFIRMATION DIALOG
    if (showDeleteConfirmDialog != null) {
        val itemToDelete = showDeleteConfirmDialog!!
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = null },
            title = { Text("Delete Cultural Slide?", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Are you sure you want to remove \"${itemToDelete.title}\" from the candidate carousel? This action will remove it from both local cache and Cloud Firestore.",
                    color = Color(0xFF475569)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.deleteItem(itemToDelete.id)
                                .onSuccess {
                                    Toast.makeText(context, "Slide deleted from cloud", Toast.LENGTH_SHORT).show()
                                    showDeleteConfirmDialog = null
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, "Delete failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = null }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            },
            containerColor = Color(0xFFFFECEF)
        )
    }

    // 6. CLEAR ALL SLIDES CONFIRMATION DIALOG
    if (showClearAllConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirmDialog = false },
            title = { Text("Remove All Carousel Slides?", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This permanently deletes all uploaded login carousel slides for this app from Cloud Firestore, storage, and device cache. The login carousel will remain hidden until you upload and enable new Admin slides.",
                    color = Color(0xFF475569)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.clearAllSlides()
                                .onSuccess {
                                    Toast.makeText(context, "All carousel slides removed and caches cleared", Toast.LENGTH_SHORT).show()
                                    showClearAllConfirmDialog = false
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, "Clear failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Clear All Slides", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirmDialog = false }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            },
            containerColor = Color(0xFFFFECEF)
        )
    }
}

/**
 * Individual Slide Management Card
 */
@Composable
private fun AdminCulturalSlideCard(
    item: CulturalCarouselItem,
    index: Int,
    totalCount: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF6F9FC),
        border = BorderStroke(
            width = 1.dp,
            color = if (item.isEnabled) Color(0xFFCBD5E1) else Color(0xFFE2E8F0)
        ),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_slide_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Reorder Column (Move Up / Down)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = index > 0,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Move Up",
                        tint = if (index > 0) Color(0xFF2563EB) else Color(0xFFCBD5E1)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color(0xFFF1F5F9),
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${index + 1}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155)
                        )
                    }
                }

                IconButton(
                    onClick = onMoveDown,
                    enabled = index < totalCount - 1,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Move Down",
                        tint = if (index < totalCount - 1) Color(0xFF2563EB) else Color(0xFFCBD5E1)
                    )
                }
            }

            // Thumbnail Image
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                if (item.imageUrl.isNotBlank()) {
                    com.example.ui.components.AppFhdImage(
                        imageUrl = item.imageUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        cacheBustKey = "admin_carousel_${item.id}_${item.imageUrl.hashCode()}_${item.updatedAt}",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(Icons.Default.Landscape, contentDescription = null, tint = Color(0xFF94A3B8))
                    }
                }
            }

            // Slide Info Column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Badge + Status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(0.8.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = item.badgeText.uppercase(),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xFFF1F5F9)
                    ) {
                        Text(
                            text = item.tag,
                            fontSize = 9.sp,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                // English Title
                Text(
                    text = item.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (item.isEnabled) Color(0xFF0F172A) else Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Telugu Cultural Title
                if (item.teluguTitle.isNotBlank()) {
                    Text(
                        text = item.teluguTitle,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (item.isEnabled) Color(0xFFD97706) else Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Subtitle
                Text(
                    text = item.subtitle,
                    fontSize = 11.sp,
                    color = Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Enable Toggle + Edit + Delete Column
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Enable/Disable Switch
                Switch(
                    checked = item.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF10B981)
                    ),
                    modifier = Modifier.scale(0.85f)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Slide",
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete Slide",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dialog for Adding or Editing an Andhra Cultural Carousel Slide
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminSlideEditDialog(
    initialItem: CulturalCarouselItem,
    currentAppId: String,
    onDismiss: () -> Unit,
    onSaveWithScope: (CulturalCarouselItem, List<String>) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allApps = SampleData.appsListState

    var title by remember(initialItem.id) { mutableStateOf(initialItem.title) }
    var teluguTitle by remember(initialItem.id) { mutableStateOf(initialItem.teluguTitle) }
    var subtitle by remember(initialItem.id) { mutableStateOf(initialItem.subtitle) }
    var badgeText by remember(initialItem.id) { mutableStateOf(initialItem.badgeText) }
    var tag by remember(initialItem.id) { mutableStateOf(initialItem.tag) }
    var imageUrl by remember(initialItem.id) { mutableStateOf(initialItem.imageUrl) }
    var description by remember(initialItem.id) { mutableStateOf(initialItem.description) }
    var isEnabled by remember(initialItem.id) { mutableStateOf(initialItem.isEnabled) }
    var isUploadingImage by remember(initialItem.id) { mutableStateOf(false) }
    var uploadErrorMessage by remember(initialItem.id) { mutableStateOf<String?>(null) }
    var previewRevision by remember(initialItem.id) { mutableIntStateOf(0) }
    val imageUploadStatus by com.example.util.ImageStorageManager.uploadStatusState

    // App Targeting Mode: 0 = Single App (Active), 1 = Selective Apps, 2 = All Apps
    var targetScopeMode by remember(initialItem.id) { mutableIntStateOf(0) }
    var selectedTargetAppIds by remember(initialItem.id, currentAppId) { mutableStateOf(setOf(currentAppId)) }

    // Zero-permission Android Photo Picker (Google Play Policy Compliant)
    val launchCarouselCropPicker = com.example.ui.components.rememberAdminImageCropPicker(
        spec = com.example.ui.components.UploadImageType.LOGIN_CAROUSEL
    ) { croppedUri ->
        isUploadingImage = true
        uploadErrorMessage = null
        val previousUrl = imageUrl
        // Show immediate local preview before upload finishes
        imageUrl = croppedUri.toString()
        previewRevision += 1
        coroutineScope.launch {
            try {
                val savedPath = com.example.util.ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "carousel_slide",
                    awaitCloudSync = true,
                    appId = currentAppId,
                    contentRelationId = initialItem.id
                )
                if (previousUrl.isNotBlank() && previousUrl != savedPath) {
                    com.example.util.ImageStorageManager.invalidateImageCache(context, previousUrl)
                }
                imageUrl = savedPath
                previewRevision += 1
                Toast.makeText(context, "Image uploaded & verified for carousel", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                imageUrl = previousUrl
                previewRevision += 1
                uploadErrorMessage = e.message ?: "Image upload failed"
                Toast.makeText(context, "Image upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isUploadingImage = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFF6F9FC),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (initialItem.title.isBlank()) "Add Cultural Carousel Slide" else "Edit Cultural Slide",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Recommended: 16:9 Aspect Ratio • Minimum 1080 × 608 px",
                            fontSize = 11.5.sp,
                            color = Color(0xFFB45309),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Form Fields
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 16:9 Cropped Image Preview & Upload Row
                    Text(
                        text = "LIVE 16:9 CROPPED PREVIEW (1080 × 608)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0284C7)
                    )
                    if (isUploadingImage) {
                        LinearProgressIndicator(
                            progress = { imageUploadStatus?.progress ?: 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = imageUploadStatus?.message ?: "Preparing image upload...",
                            fontSize = 11.sp,
                            color = Color(0xFF0369A1),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    uploadErrorMessage?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFFECEF),
                            border = BorderStroke(1.dp, Color(0xFFFDA4AF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                fontSize = 11.sp,
                                color = Color(0xFF9F1239),
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFEDF2F7),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (imageUrl.isNotBlank()) {
                                com.example.ui.components.AppFhdImage(
                                    imageUrl = imageUrl,
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    cacheBustKey = "admin_carousel_preview_${imageUrl.hashCode()}_$previewRevision",
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        "No Image Selected • Enter URL or Upload Local Image (16:9, min 1080×608)",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF64748B),
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }

                            // Pick / Replace button overlay
                            Button(
                                onClick = {
                                    if (!isUploadingImage) launchCarouselCropPicker()
                                },
                                enabled = !isUploadingImage,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .heightIn(min = 48.dp)
                                    .testTag("carousel_pick_image_button")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isUploadingImage) "Uploading..." else if (imageUrl.isBlank()) "Upload Local Image" else "Replace Image",
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Image URL Input
                    OutlinedTextField(
                        value = imageUrl,
                        onValueChange = { imageUrl = it },
                        label = { Text("Image URL or Local Path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedBorderColor = Color(0xFF0284C7),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    // Target Apps Selection (Single App / Selective Apps / All Apps)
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
                                text = "Target Apps Distribution",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0 to "Single App",
                                    1 to "Selective Apps",
                                    2 to "All Apps (${allApps.size})"
                                ).forEach { (mode, label) ->
                                    val selected = targetScopeMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            targetScopeMode = mode
                                            when (mode) {
                                                0 -> selectedTargetAppIds = setOf(currentAppId)
                                                2 -> selectedTargetAppIds = allApps.map { it.id }.toSet()
                                            }
                                        },
                                        label = { Text(label, fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0284C7),
                                            selectedLabelColor = Color.White,
                                            containerColor = Color.White,
                                            labelColor = Color(0xFF475569)
                                        )
                                    )
                                }
                            }

                            if (targetScopeMode == 1) {
                                Text(
                                    text = "Select Apps (${selectedTargetAppIds.size} selected):",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 140.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    allApps.forEach { app ->
                                        val isChecked = selectedTargetAppIds.contains(app.id)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedTargetAppIds = if (isChecked) {
                                                        selectedTargetAppIds - app.id
                                                    } else {
                                                        selectedTargetAppIds + app.id
                                                    }
                                                }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    selectedTargetAppIds = if (checked) {
                                                        selectedTargetAppIds + app.id
                                                    } else {
                                                        selectedTargetAppIds - app.id
                                                    }
                                                }
                                            )
                                            Text(
                                                text = app.name,
                                                fontSize = 12.sp,
                                                color = Color(0xFF1E293B)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Title (English)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Slide Title (English)") },
                        placeholder = { Text("e.g. Araku Valley & Coffee Plantations") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedBorderColor = Color(0xFFD97706),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    // Telugu Title
                    OutlinedTextField(
                        value = teluguTitle,
                        onValueChange = { teluguTitle = it },
                        label = { Text("తెలుగు శీర్షిక (Telugu Cultural Title)") },
                        placeholder = { Text("e.g. అరకు లోయ & కాఫీ తోటలు") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedBorderColor = Color(0xFFD97706),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    // Subtitle / Location
                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("Subtitle / Geographic Location") },
                        placeholder = { Text("e.g. Lush Terraced Hills • Eastern Ghats, Visakhapatnam") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedBorderColor = Color(0xFF10B981),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    // Badge Text & Category Tag
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = badgeText,
                            onValueChange = { badgeText = it },
                            label = { Text("Badge Text") },
                            placeholder = { Text("e.g. NATURAL WONDER") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color(0xFF0F172A),
                                unfocusedTextColor = Color(0xFF0F172A),
                                focusedBorderColor = Color(0xFFD97706),
                                unfocusedBorderColor = Color(0xFFCBD5E1),
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            )
                        )

                        OutlinedTextField(
                            value = tag,
                            onValueChange = { tag = it },
                            label = { Text("Tag Category") },
                            placeholder = { Text("e.g. Landscape, Dance") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color(0xFF0F172A),
                                unfocusedTextColor = Color(0xFF0F172A),
                                focusedBorderColor = Color(0xFF0284C7),
                                unfocusedBorderColor = Color(0xFFCBD5E1),
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            )
                        )
                    }

                    // Description
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Cultural Description (Optional)") },
                        placeholder = { Text("Brief historical or cultural context for aspirants...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedBorderColor = Color(0xFF0284C7),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    // Enabled Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF8FAFC))
                            .border(BorderStroke(1.dp, Color(0xFFE2E8F0)), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Active in Candidate Carousel", fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                            Text("When turned on, this slide appears on Login and OTP screens.", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { isEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF10B981),
                                checkedTrackColor = Color(0xFFD1FAE5)
                            )
                        )
                    }
                }

                // Action Buttons (Cancel / Publish)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                    ) {
                        Text("Cancel", color = Color(0xFF475569))
                    }

                    Button(
                        onClick = {
                            if (!isUploadingImage && title.isNotBlank()) {
                                val resolvedTargets = when (targetScopeMode) {
                                    0 -> listOf(currentAppId)
                                    2 -> allApps.map { it.id }
                                    else -> selectedTargetAppIds.toList().ifEmpty { listOf(currentAppId) }
                                }
                                onSaveWithScope(
                                    initialItem.copy(
                                        title = title.trim(),
                                        teluguTitle = teluguTitle.trim(),
                                        subtitle = subtitle.trim(),
                                        badgeText = badgeText.trim().ifBlank { "ANDHRA HERITAGE" },
                                        tag = tag.trim().ifBlank { "Culture" },
                                        imageUrl = imageUrl.trim(),
                                        description = description.trim(),
                                        isEnabled = isEnabled,
                                        updatedAt = System.currentTimeMillis()
                                    ),
                                    resolvedTargets
                                )
                            }
                        },
                        enabled = !isUploadingImage && title.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("carousel_publish_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Publish Slide", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
