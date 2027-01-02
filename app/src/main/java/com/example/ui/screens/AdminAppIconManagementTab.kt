package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PublishedWithChanges
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppIconConfig
import com.example.model.AppIconTarget
import com.example.model.LauncherIconStatus
import com.example.model.PlayStoreIconStatus
import com.example.ui.components.AppIconPreviewStudioModal
import com.example.util.AppIconManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StudioQuickKpiFilter {
    ALL,
    WITH_ICONS,
    WITHOUT_ICONS,
    LIVE_RELEASED,
    PENDING_ACTION
}

private object IconStudioPalette {
    val CanvasBg = Color(0xFFF5F6FA)
    val CardBg = Color(0xFFF8F7FF)
    val SubtleSurface = Color(0xFFEEF2FF)
    val Border = Color(0xFFE2E8F0)
    val InkPrimary = Color(0xFF0F172A)
    val InkSecondary = Color(0xFF475569)
    val InkMuted = Color(0xFF64748B)
    val BrandIndigo = Color(0xFF4338CA)
    val BrandIndigoSoft = Color(0xFFEEF2FF)
    val StoreEmerald = Color(0xFF059669)
    val LauncherOrange = Color(0xFFC2410C)
}

/**
 * Centralized App Icon Studio for all 264 Android applications across 9 Firebase projects.
 * Unified single-scroll architecture so top hero, KPI quick-filters, search/filter dock,
 * dual-track app cards, and bottom footer scroll smoothly from top to bottom on all devices.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAppIconManagementTab(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    LaunchedEffect(Unit) {
        AppIconManager.initialize(context)
    }

    val appsList by AppIconManager.appIconsState.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedProjectFilter by remember { mutableStateOf("ALL") }
    var selectedLauncherFilter by remember { mutableStateOf<LauncherIconStatus?>(null) }
    var selectedPlayStoreFilter by remember { mutableStateOf<PlayStoreIconStatus?>(null) }
    var selectedAvailabilityFilter by remember { mutableStateOf("All icons") }
    var quickKpiFilter by remember { mutableStateOf(StudioQuickKpiFilter.ALL) }
    var sortAscending by remember { mutableStateOf(true) }
    var showStatusFilters by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedAppIds by remember { mutableStateOf(emptySet<String>()) }

    // Modal states (resolved live against appsList so deletions/updates reflect immediately)
    var previewStudioRequest by remember { mutableStateOf<Pair<AppIconConfig, AppIconTarget>?>(null) }
    var uploadTargetApp by remember { mutableStateOf<Pair<AppIconConfig, AppIconTarget>?>(null) }
    var historyModalApp by remember { mutableStateOf<AppIconConfig?>(null) }
    var initialSyncToBoth by remember { mutableStateOf(false) }
    var showBulkUploadModal by remember { mutableStateOf(false) }
    var showBulkApplyModal by remember { mutableStateOf(false) }
    var showExportModal by remember { mutableStateOf(false) }
    var confirmPublishApp by remember { mutableStateOf<AppIconConfig?>(null) }
    var confirmRemoveIcon by remember { mutableStateOf<Pair<AppIconConfig, AppIconTarget>?>(null) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var isUploadingIcon by remember { mutableStateOf(false) }
    var bulkApplyProgress by remember { mutableFloatStateOf(0f) }
    var isBulkApplying by remember { mutableStateOf(false) }

    val livePreviewStudioApp = previewStudioRequest?.let { (snap, target) ->
        (appsList.firstOrNull { it.appId == snap.appId } ?: AppIconManager.getConfigForApp(snap.appId)) to target
    }
    val liveUploadTargetApp = uploadTargetApp?.let { (snap, target) ->
        (appsList.firstOrNull { it.appId == snap.appId } ?: AppIconManager.getConfigForApp(snap.appId)) to target
    }
    val liveHistoryModalApp = historyModalApp?.let { snap ->
        appsList.firstOrNull { it.appId == snap.appId } ?: AppIconManager.getConfigForApp(snap.appId)
    }
    val liveConfirmRemoveIcon = confirmRemoveIcon?.let { (snap, target) ->
        (appsList.firstOrNull { it.appId == snap.appId } ?: AppIconManager.getConfigForApp(snap.appId)) to target
    }

    val filteredApps = remember(
        appsList,
        searchQuery,
        selectedProjectFilter,
        selectedLauncherFilter,
        selectedPlayStoreFilter,
        selectedAvailabilityFilter,
        quickKpiFilter,
        sortAscending
    ) {
        appsList.filter { app ->
            val matchesSearch = searchQuery.isBlank() ||
                app.appName.contains(searchQuery, ignoreCase = true) ||
                app.appId.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)

            val matchesProject = selectedProjectFilter == "ALL" || app.firebaseProjectId == selectedProjectFilter
            val matchesLauncher = selectedLauncherFilter == null || app.launcherStatus == selectedLauncherFilter
            val matchesPlayStore = selectedPlayStoreFilter == null || app.playStoreStatus == selectedPlayStoreFilter
            val hasIcon = app.hasCurrentIcon()
            val matchesAvailability = when (selectedAvailabilityFilter) {
                "With icons" -> hasIcon
                "Without icons" -> !hasIcon
                else -> true
            }
            val matchesQuickKpi = when (quickKpiFilter) {
                StudioQuickKpiFilter.ALL -> true
                StudioQuickKpiFilter.WITH_ICONS -> hasIcon
                StudioQuickKpiFilter.WITHOUT_ICONS -> !hasIcon
                StudioQuickKpiFilter.LIVE_RELEASED ->
                    app.launcherStatus == LauncherIconStatus.RELEASED ||
                        app.playStoreStatus == PlayStoreIconStatus.PUBLISHED
                StudioQuickKpiFilter.PENDING_ACTION ->
                    (app.hasLauncherIcon() && app.launcherStatus != LauncherIconStatus.RELEASED) ||
                        (app.hasPlayStoreIcon() && app.playStoreStatus != PlayStoreIconStatus.PUBLISHED)
            }

            matchesSearch && matchesProject && matchesLauncher && matchesPlayStore && matchesAvailability && matchesQuickKpi
        }.sortedBy { it.appName.lowercase(Locale.ROOT) }.let { sorted ->
            if (sortAscending) sorted else sorted.reversed()
        }
    }

    val totalAppsCount = appsList.size
    val appsWithIcons = appsList.count { it.hasCurrentIcon() }
    val appsWithoutIcons = totalAppsCount - appsWithIcons
    val successfullyUpdated = appsList.count {
        it.launcherStatus == LauncherIconStatus.RELEASED || it.playStoreStatus == PlayStoreIconStatus.PUBLISHED
    }
    val pendingUpdates = appsList.count { app ->
        (app.hasLauncherIcon() && app.launcherStatus != LauncherIconStatus.RELEASED) ||
            (app.hasPlayStoreIcon() && app.playStoreStatus != PlayStoreIconStatus.PUBLISHED)
    }

    val activeStatusFilterCount =
        (if (selectedLauncherFilter != null) 1 else 0) +
            (if (selectedPlayStoreFilter != null) 1 else 0)

    val hasAnyFilter = searchQuery.isNotBlank() ||
        selectedProjectFilter != "ALL" ||
        selectedLauncherFilter != null ||
        selectedPlayStoreFilter != null ||
        selectedAvailabilityFilter != "All icons" ||
        quickKpiFilter != StudioQuickKpiFilter.ALL

    val showBackToTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex >= 4 }
    }

    val projectOptions = remember {
        listOf("ALL" to "All projects") + (1..9).map { id -> "android-apps-%03d".format(id) to "P#$id" }
    }

    fun resetAllFilters() {
        searchQuery = ""
        selectedProjectFilter = "ALL"
        selectedLauncherFilter = null
        selectedPlayStoreFilter = null
        selectedAvailabilityFilter = "All icons"
        quickKpiFilter = StudioQuickKpiFilter.ALL
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(IconStudioPalette.CanvasBg)
            .testTag("admin_app_icon_management_tab")
    ) {
        val gridColumns = if (maxWidth >= 720.dp) 2 else 1

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(gridColumns),
            modifier = Modifier
                .fillMaxSize()
                .testTag("app_icon_studio_scroll_container"),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 12.dp,
                bottom = if (selectionMode) 116.dp else 88.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Studio Hero Header Banner
            item(key = "studio_hero_header", span = { GridItemSpan(maxLineSpan) }) {
                StudioHeroCommandHeader(
                    totalAppsCount = totalAppsCount,
                    appsWithIcons = appsWithIcons,
                    onRefresh = {
                        AppIconManager.refresh(context)
                        Toast.makeText(context, "Refreshed app icon inventory", Toast.LENGTH_SHORT).show()
                    },
                    onBulkUpload = { showBulkUploadModal = true },
                    onBulkApply = { showBulkApplyModal = true },
                    onExport = { showExportModal = true }
                )
            }

            // 2. Single-Row Horizontal Scrollable KPI Quick-Filter Strip
            item(key = "studio_kpi_strip", span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "kpi_all") {
                        StudioKpiPill(
                            label = "Registered",
                            value = totalAppsCount,
                            icon = Icons.Default.Android,
                            accent = Color(0xFF3B82F6),
                            selected = quickKpiFilter == StudioQuickKpiFilter.ALL && selectedAvailabilityFilter == "All icons",
                            onClick = {
                                quickKpiFilter = StudioQuickKpiFilter.ALL
                                selectedAvailabilityFilter = "All icons"
                            }
                        )
                    }
                    item(key = "kpi_with_icons") {
                        StudioKpiPill(
                            label = "With Icons",
                            value = appsWithIcons,
                            icon = Icons.Default.CheckCircle,
                            accent = Color(0xFF059669),
                            selected = quickKpiFilter == StudioQuickKpiFilter.WITH_ICONS,
                            onClick = {
                                quickKpiFilter = if (quickKpiFilter == StudioQuickKpiFilter.WITH_ICONS) {
                                    StudioQuickKpiFilter.ALL
                                } else {
                                    selectedAvailabilityFilter = "All icons"
                                    StudioQuickKpiFilter.WITH_ICONS
                                }
                            }
                        )
                    }
                    item(key = "kpi_missing") {
                        StudioKpiPill(
                            label = "Needs Icon",
                            value = appsWithoutIcons,
                            icon = Icons.Default.Warning,
                            accent = Color(0xFFD97706),
                            selected = quickKpiFilter == StudioQuickKpiFilter.WITHOUT_ICONS,
                            onClick = {
                                quickKpiFilter = if (quickKpiFilter == StudioQuickKpiFilter.WITHOUT_ICONS) {
                                    StudioQuickKpiFilter.ALL
                                } else {
                                    selectedAvailabilityFilter = "All icons"
                                    StudioQuickKpiFilter.WITHOUT_ICONS
                                }
                            }
                        )
                    }
                    item(key = "kpi_live") {
                        StudioKpiPill(
                            label = "Live / Released",
                            value = successfullyUpdated,
                            icon = Icons.Default.PublishedWithChanges,
                            accent = Color(0xFF7C3AED),
                            selected = quickKpiFilter == StudioQuickKpiFilter.LIVE_RELEASED,
                            onClick = {
                                quickKpiFilter = if (quickKpiFilter == StudioQuickKpiFilter.LIVE_RELEASED) {
                                    StudioQuickKpiFilter.ALL
                                } else {
                                    StudioQuickKpiFilter.LIVE_RELEASED
                                }
                            }
                        )
                    }
                    item(key = "kpi_pending") {
                        StudioKpiPill(
                            label = "Pending Action",
                            value = pendingUpdates,
                            icon = Icons.Default.History,
                            accent = Color(0xFFDB2777),
                            selected = quickKpiFilter == StudioQuickKpiFilter.PENDING_ACTION,
                            onClick = {
                                quickKpiFilter = if (quickKpiFilter == StudioQuickKpiFilter.PENDING_ACTION) {
                                    StudioQuickKpiFilter.ALL
                                } else {
                                    StudioQuickKpiFilter.PENDING_ACTION
                                }
                            }
                        )
                    }
                }
            }

            // 3. Search & Smart Filter Dock
            item(key = "studio_search_dock", span = { GridItemSpan(maxLineSpan) }) {
                StudioSearchAndFilterDock(
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    selectedAvailabilityFilter = selectedAvailabilityFilter,
                    onAvailabilityChange = {
                        selectedAvailabilityFilter = it
                        quickKpiFilter = StudioQuickKpiFilter.ALL
                    },
                    projectOptions = projectOptions,
                    selectedProjectFilter = selectedProjectFilter,
                    onProjectChange = { selectedProjectFilter = it },
                    sortAscending = sortAscending,
                    onToggleSort = { sortAscending = !sortAscending },
                    showStatusFilters = showStatusFilters,
                    onToggleStatusFilters = { showStatusFilters = !showStatusFilters },
                    activeStatusFilterCount = activeStatusFilterCount,
                    selectedLauncherFilter = selectedLauncherFilter,
                    onLauncherFilterChange = { selectedLauncherFilter = it },
                    selectedPlayStoreFilter = selectedPlayStoreFilter,
                    onPlayStoreFilterChange = { selectedPlayStoreFilter = it },
                    selectionMode = selectionMode,
                    selectedCount = selectedAppIds.size,
                    onToggleSelectionMode = {
                        selectionMode = !selectionMode
                        if (!selectionMode) selectedAppIds = emptySet()
                    },
                    filteredCount = filteredApps.size,
                    totalCount = totalAppsCount,
                    hasAnyFilter = hasAnyFilter,
                    onResetFilters = ::resetAllFilters
                )
            }

            // 4. Empty State OR App Studio Cards
            if (filteredApps.isEmpty()) {
                item(key = "studio_empty_state", span = { GridItemSpan(maxLineSpan) }) {
                    StudioEmptyStateCard(
                        hasAnyFilter = hasAnyFilter,
                        onResetFilters = ::resetAllFilters
                    )
                }
            } else {
                gridItems(filteredApps, key = { it.appId }) { appConfig ->
                    StudioAppIconCard(
                        config = appConfig,
                        selectionMode = selectionMode,
                        isSelected = appConfig.appId in selectedAppIds,
                        onSelectionChange = { selected ->
                            selectedAppIds = if (selected) {
                                selectedAppIds + appConfig.appId
                            } else {
                                selectedAppIds - appConfig.appId
                            }
                        },
                        onOpenStudio = { target ->
                            previewStudioRequest = appConfig to target
                        },
                        onUploadLauncher = {
                            initialSyncToBoth = false
                            uploadTargetApp = appConfig to AppIconTarget.LAUNCHER
                        },
                        onUploadPlayStore = {
                            initialSyncToBoth = false
                            uploadTargetApp = appConfig to AppIconTarget.PLAY_STORE
                        },
                        onPrepareLauncherAssets = {
                            scope.launchIconAdminAction(context, "Launcher asset preparation failed") {
                                AppIconManager.prepareLauncherAssets(appConfig.appId, context)
                                Toast.makeText(
                                    context,
                                    "Launcher assets prepared. Build required for ${appConfig.appName}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onMarkLauncherReleased = {
                            scope.launchIconAdminAction(context, "Could not update launcher status") {
                                AppIconManager.markLauncherReleased(appConfig.appId, context)
                                Toast.makeText(
                                    context,
                                    "Launcher marked released for ${appConfig.appName}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onValidatePlayStore = {
                            scope.launchIconAdminAction(context, "Play Store validation failed") {
                                val result = AppIconManager.validatePlayStoreAsset(appConfig.appId, context)
                                if (result.isValid) {
                                    Toast.makeText(context, "Play Store asset validated", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, result.errors.joinToString(), Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onReadyPlayStore = {
                            scope.launchIconAdminAction(context, "Could not update Play Store status") {
                                AppIconManager.markPlayStoreReadyToPublish(appConfig.appId, context)
                                Toast.makeText(
                                    context,
                                    "Marked ready to publish for ${appConfig.appName}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onConfirmPlayStorePublished = { confirmPublishApp = appConfig },
                        onViewHistory = { historyModalApp = appConfig },
                        onRemoveLauncher = { confirmRemoveIcon = appConfig to AppIconTarget.LAUNCHER },
                        onRemovePlayStore = { confirmRemoveIcon = appConfig to AppIconTarget.PLAY_STORE },
                        onSyncBoth = {
                            initialSyncToBoth = true
                            uploadTargetApp = appConfig to AppIconTarget.LAUNCHER
                        }
                    )
                }

                // 5. Scrollable Bottom Summary & Back-to-Top Footer
                item(key = "studio_bottom_footer", span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("app_icon_studio_bottom_footer"),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, IconStudioPalette.Border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Showing ${filteredApps.size} of $totalAppsCount apps",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = IconStudioPalette.InkPrimary
                                )
                                Text(
                                    text = "Dual-track Launcher & Play Store studio",
                                    fontSize = 11.sp,
                                    color = IconStudioPalette.InkMuted
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch { gridState.animateScrollToItem(0) }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Back to top", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Floating Multi-Select Bar (Bottom Anchored with navigationBarsPadding)
        AnimatedVisibility(
            visible = selectionMode,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = IconStudioPalette.InkPrimary,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth().testTag("studio_selection_floating_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${selectedAppIds.size} selected",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        val visibleIds = filteredApps.map { it.appId }.toSet()
                        val allVisibleSelected = visibleIds.isNotEmpty() && selectedAppIds.containsAll(visibleIds)
                        TextButton(
                            onClick = {
                                selectedAppIds = if (allVisibleSelected) {
                                    selectedAppIds - visibleIds
                                } else {
                                    selectedAppIds + visibleIds
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFA5B4FC))
                        ) {
                            Text(if (allVisibleSelected) "Deselect All" else "Select All", fontSize = 12.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { showBulkApplyModal = true },
                            enabled = selectedAppIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Bulk Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = {
                                selectionMode = false
                                selectedAppIds = emptySet()
                            }
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Exit selection mode", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Quick Scroll-to-Top FAB when scrolled down (and not in selection mode)
        AnimatedVisibility(
            visible = showBackToTop && !selectionMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            SmallFloatingActionButton(
                onClick = { scope.launch { gridState.animateScrollToItem(0) } },
                containerColor = IconStudioPalette.BrandIndigo,
                contentColor = Color.White,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Scroll to top")
            }
        }
    }

    // =========================================================================
    // DIALOGS & MODALS
    // =========================================================================

    livePreviewStudioApp?.let { (app, initialTarget) ->
        AppIconPreviewStudioModal(
            appConfig = app,
            initialTarget = initialTarget,
            onDismiss = { previewStudioRequest = null },
            onPublishInApp = {
                scope.launch {
                    val effectiveLauncher = AppIconManager.getEffectiveAppIconUrl(app, AppIconTarget.LAUNCHER)
                    AppIconManager.publishInApp(app.appId, effectiveLauncher, context)
                    Toast.makeText(context, "Published in-app branding for ${app.appName}", Toast.LENGTH_SHORT).show()
                }
            },
            onUploadNew = {
                previewStudioRequest = null
                initialSyncToBoth = false
                uploadTargetApp = Pair(app, initialTarget)
            },
            onUploadLauncherNew = {
                previewStudioRequest = null
                initialSyncToBoth = false
                uploadTargetApp = Pair(app, AppIconTarget.LAUNCHER)
            },
            onUploadPlayStoreNew = {
                previewStudioRequest = null
                initialSyncToBoth = false
                uploadTargetApp = Pair(app, AppIconTarget.PLAY_STORE)
            },
            onPrepareLauncherAssets = {
                scope.launchIconAdminAction(context, "Launcher asset preparation failed") {
                    AppIconManager.prepareLauncherAssets(app.appId, context)
                    Toast.makeText(context, "Launcher assets prepared for ${app.appName}", Toast.LENGTH_SHORT).show()
                }
            },
            onConfirmPlayStorePublished = {
                previewStudioRequest = null
                confirmPublishApp = app
            }
        )
    }

    liveUploadTargetApp?.let { (app, initialTarget) ->
        SingleAppIconUploadDialog(
            appConfig = app,
            initialTarget = initialTarget,
            initialSyncBoth = initialSyncToBoth,
            isUploading = isUploadingIcon,
            uploadProgress = uploadProgress,
            onDismiss = { uploadTargetApp = null },
            onSaveLauncher = { url, note ->
                scope.launch {
                    isUploadingIcon = true
                    uploadProgress = 0f
                    try {
                        checkNotNull(
                            AppIconManager.uploadLauncherIcon(
                                app.appId,
                                url,
                                note = note,
                                context = context,
                                onProgress = { uploadProgress = it }
                            )
                        )
                        deleteDroppedIconCache(context, url)
                        uploadTargetApp = null
                        Toast.makeText(context, "Launcher icon updated for ${app.appName}", Toast.LENGTH_SHORT).show()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Toast.makeText(
                            context,
                            "Icon upload failed: ${error.localizedMessage ?: "Please try again."}",
                            Toast.LENGTH_LONG
                        ).show()
                    } finally {
                        isUploadingIcon = false
                    }
                }
            },
            onSavePlayStore = { url, note ->
                scope.launch {
                    isUploadingIcon = true
                    uploadProgress = 0f
                    try {
                        checkNotNull(
                            AppIconManager.uploadPlayStoreIcon(
                                app.appId,
                                url,
                                note = note,
                                context = context,
                                onProgress = { uploadProgress = it }
                            )
                        )
                        deleteDroppedIconCache(context, url)
                        uploadTargetApp = null
                        Toast.makeText(context, "Play Store listing icon updated for ${app.appName}", Toast.LENGTH_SHORT).show()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Toast.makeText(
                            context,
                            "Icon upload failed: ${error.localizedMessage ?: "Please try again."}",
                            Toast.LENGTH_LONG
                        ).show()
                    } finally {
                        isUploadingIcon = false
                    }
                }
            },
            onSyncBoth = { url, note ->
                scope.launch {
                    isUploadingIcon = true
                    uploadProgress = 0f
                    try {
                        checkNotNull(
                            AppIconManager.syncArtworkToBoth(
                                app.appId,
                                url,
                                note = note,
                                context = context,
                                onProgress = { uploadProgress = it }
                            )
                        )
                        deleteDroppedIconCache(context, url)
                        uploadTargetApp = null
                        Toast.makeText(context, "Artwork synced to both tracks for ${app.appName}", Toast.LENGTH_SHORT).show()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Toast.makeText(
                            context,
                            "Icon upload failed: ${error.localizedMessage ?: "Please try again."}",
                            Toast.LENGTH_LONG
                        ).show()
                    } finally {
                        isUploadingIcon = false
                    }
                }
            }
        )
    }

    liveHistoryModalApp?.let { app ->
        AppIconVersionHistoryModal(
            appConfig = app,
            onDismiss = { historyModalApp = null },
            onRollbackLauncher = { ver ->
                scope.launch {
                    AppIconManager.rollbackLauncherVersion(app.appId, ver, context)
                    Toast.makeText(context, "Rolled back launcher icon to v$ver", Toast.LENGTH_SHORT).show()
                }
            },
            onRollbackPlayStore = { ver ->
                scope.launch {
                    AppIconManager.rollbackPlayStoreVersion(app.appId, ver, context)
                    Toast.makeText(context, "Rolled back Play Store icon to v$ver", Toast.LENGTH_SHORT).show()
                }
            },
            onDeleteLauncherVersion = { ver ->
                val ok = AppIconManager.deleteLauncherVersion(app.appId, ver, context)
                if (ok) Toast.makeText(context, "Deleted launcher v$ver", Toast.LENGTH_SHORT).show()
            },
            onDeletePlayStoreVersion = { ver ->
                val ok = AppIconManager.deletePlayStoreVersion(app.appId, ver, context)
                if (ok) Toast.makeText(context, "Deleted Play Store v$ver", Toast.LENGTH_SHORT).show()
            }
        )
    }

    confirmPublishApp?.let { app ->
        AlertDialog(
            onDismissRequest = { confirmPublishApp = null },
            icon = { Icon(Icons.Default.Verified, contentDescription = null, tint = IconStudioPalette.StoreEmerald) },
            title = { Text("Confirm Google Play Store Publication") },
            text = {
                Text(
                    "Are you sure Google Play Console has approved and published the new icon for ${app.appName}?\n\n" +
                        "Google Play Rule: Never mark an icon as published unless verified on the Play Store or confirmed via Play Console."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            AppIconManager.confirmPlayStorePublished(app.appId, context = context)
                            confirmPublishApp = null
                            Toast.makeText(
                                context,
                                "Confirmed PUBLISHED on Play Store for ${app.appName}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IconStudioPalette.StoreEmerald),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Yes, Confirmed Live")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { confirmPublishApp = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    liveConfirmRemoveIcon?.let { (app, target) ->
        AlertDialog(
            onDismissRequest = { confirmRemoveIcon = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626)) },
            title = { Text("Remove ${target.label}?") },
            text = { Text("This removes the ${target.label} asset and its version history for ${app.appName}. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                AppIconManager.removeIcon(app.appId, target, context)
                                Toast.makeText(context, "${target.label} removed for ${app.appName}", Toast.LENGTH_SHORT).show()
                                confirmRemoveIcon = null
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    "Could not remove icon: ${error.localizedMessage ?: "Please try again."}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { confirmRemoveIcon = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showBulkUploadModal) {
        BulkIconUploadModal(
            apps = appsList,
            onDismiss = { showBulkUploadModal = false },
            onComplete = { uploaded, failed ->
                if (failed == 0) showBulkUploadModal = false
                Toast.makeText(context, "Bulk upload: $uploaded uploaded, $failed failed", Toast.LENGTH_LONG).show()
            }
        )
    }

    if (showBulkApplyModal) {
        BulkApplySingleIconModal(
            apps = appsList,
            selectedAppIds = selectedAppIds,
            isApplying = isBulkApplying,
            progress = bulkApplyProgress,
            onDismiss = { showBulkApplyModal = false },
            onApply = { appIds, url, targetType ->
                scope.launch {
                    isBulkApplying = true
                    bulkApplyProgress = 0f
                    try {
                        val count = AppIconManager.applyIconToMultipleApps(
                            appIds,
                            url,
                            targetType,
                            context = context,
                            onProgress = { completed, total ->
                                bulkApplyProgress = if (total > 0) completed.toFloat() / total * 100f else 0f
                            }
                        )
                        deleteDroppedIconCache(context, url)
                        showBulkApplyModal = false
                        selectedAppIds = emptySet()
                        selectionMode = false
                        Toast.makeText(context, "Applied icon to $count applications", Toast.LENGTH_SHORT).show()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Toast.makeText(
                            context,
                            "Bulk icon apply failed: ${error.localizedMessage ?: "Please try again."}",
                            Toast.LENGTH_LONG
                        ).show()
                    } finally {
                        isBulkApplying = false
                    }
                }
            }
        )
    }

    if (showExportModal) {
        AppIconExportInventoryModal(
            apps = appsList,
            onDismiss = { showExportModal = false }
        )
    }
}

// =============================================================================
// REDESIGNED PREMIUM STUDIO COMPONENTS
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioHeroCommandHeader(
    totalAppsCount: Int,
    appsWithIcons: Int,
    onRefresh: () -> Unit,
    onBulkUpload: () -> Unit,
    onBulkApply: () -> Unit,
    onExport: () -> Unit
) {
    val readinessFraction = if (totalAppsCount > 0) {
        (appsWithIcons.toFloat() / totalAppsCount.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val readinessPercent = (readinessFraction * 100).toInt()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 3.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFE0F2FE),
                            Color(0xFFEDE9FE),
                            Color(0xFFFCE7F3)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFFFFF),
                            border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AppShortcut,
                                    contentDescription = null,
                                    tint = Color(0xFF3730A3),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App Icon Studio",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1E1B4B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Dual-track Launcher & Play Store 512px",
                                fontSize = 12.sp,
                                color = Color(0xFF4338CA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("btn_refresh_icon_inventory")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh icon inventory",
                            tint = Color(0xFF1E1B4B)
                        )
                    }
                }

                // Readiness Progress Strip
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$appsWithIcons of $totalAppsCount apps have custom icons",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF312E81)
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFDCFCE7),
                            border = BorderStroke(1.dp, Color(0xFF86EFAC))
                        ) {
                            Text(
                                text = "$readinessPercent%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { readinessFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = Color(0xFF059669),
                        trackColor = Color(0xFFC7D2FE)
                    )
                }

                // Primary Studio Actions (wrapping FlowRow with >= 48.dp touch height)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onBulkUpload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF1E1B4B)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_bulk_upload")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bulk Upload", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onBulkApply,
                        border = BorderStroke(1.dp, Color(0xFF6366F1)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFEEF2FF),
                            contentColor = Color(0xFF3730A3)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_bulk_apply")
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bulk Apply", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = onExport,
                        border = BorderStroke(1.dp, Color(0xFF6366F1)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFEEF2FF),
                            contentColor = Color(0xFF3730A3)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_export_inventory")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioKpiPill(
    label: String,
    value: Int,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .widthIn(min = 124.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.15f) else Color(0xFFF5F3FF),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else IconStudioPalette.Border
        ),
        shadowElevation = if (selected) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
            }
            Column {
                Text(
                    text = value.toString(),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (selected) accent else IconStudioPalette.InkPrimary,
                    lineHeight = 20.sp
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) accent else IconStudioPalette.InkSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioSearchAndFilterDock(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedAvailabilityFilter: String,
    onAvailabilityChange: (String) -> Unit,
    projectOptions: List<Pair<String, String>>,
    selectedProjectFilter: String,
    onProjectChange: (String) -> Unit,
    sortAscending: Boolean,
    onToggleSort: () -> Unit,
    showStatusFilters: Boolean,
    onToggleStatusFilters: () -> Unit,
    activeStatusFilterCount: Int,
    selectedLauncherFilter: LauncherIconStatus?,
    onLauncherFilterChange: (LauncherIconStatus?) -> Unit,
    selectedPlayStoreFilter: PlayStoreIconStatus?,
    onPlayStoreFilterChange: (PlayStoreIconStatus?) -> Unit,
    selectionMode: Boolean,
    selectedCount: Int,
    onToggleSelectionMode: () -> Unit,
    filteredCount: Int,
    totalCount: Int,
    hasAnyFilter: Boolean,
    onResetFilters: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF5F3FF),
        border = BorderStroke(1.dp, IconStudioPalette.Border),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Search Input Field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        "Search by app name, ID, or package…",
                        fontSize = 13.sp,
                        color = IconStudioPalette.InkMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = IconStudioPalette.BrandIndigo
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = IconStudioPalette.InkMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IconStudioPalette.BrandIndigo,
                    unfocusedBorderColor = IconStudioPalette.Border,
                    focusedContainerColor = Color(0xFFFAFAFC),
                    unfocusedContainerColor = Color(0xFFFAFAFC)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("input_search_apps")
            )

            // Quick Filter Chips Row (Horizontal scrollable, touch-friendly >= 48.dp)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    CompactDropdownChip(
                        value = selectedAvailabilityFilter,
                        values = listOf("All icons", "With icons", "Without icons"),
                        onValueChange = onAvailabilityChange
                    )
                }
                item {
                    CompactDropdownChip(
                        value = projectOptions.firstOrNull { it.first == selectedProjectFilter }?.second ?: "All projects",
                        values = projectOptions.map { it.second },
                        onValueChange = { label ->
                            onProjectChange(projectOptions.first { it.second == label }.first)
                        }
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = onToggleSort,
                        leadingIcon = {
                            Icon(
                                if (sortAscending) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (sortAscending) "A–Z" else "Z–A", fontSize = 12.sp) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
                item {
                    FilterChip(
                        selected = showStatusFilters || activeStatusFilterCount > 0,
                        onClick = onToggleStatusFilters,
                        leadingIcon = {
                            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                if (activeStatusFilterCount > 0) "Status ($activeStatusFilterCount)" else "Status",
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IconStudioPalette.BrandIndigoSoft,
                            selectedLabelColor = IconStudioPalette.BrandIndigo,
                            selectedLeadingIconColor = IconStudioPalette.BrandIndigo
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
                item {
                    FilterChip(
                        selected = selectionMode,
                        onClick = onToggleSelectionMode,
                        label = {
                            Text(
                                if (selectionMode) "Selecting ($selectedCount)" else "Select Apps",
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IconStudioPalette.BrandIndigoSoft,
                            selectedLabelColor = IconStudioPalette.BrandIndigo
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            // Expandable Track Status Filters Drawer
            AnimatedVisibility(visible = showStatusFilters) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IconStudioPalette.SubtleSurface,
                    border = BorderStroke(1.dp, IconStudioPalette.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Android Launcher Status",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = IconStudioPalette.InkPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StatusFilterChip("All", selectedLauncherFilter == null) {
                                onLauncherFilterChange(null)
                            }
                            LauncherIconStatus.entries.forEach { status ->
                                StatusFilterChip(status.label, selectedLauncherFilter == status) {
                                    onLauncherFilterChange(status)
                                }
                            }
                        }

                        HorizontalDivider(color = IconStudioPalette.Border)

                        Text(
                            "Google Play Store Status",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = IconStudioPalette.InkPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StatusFilterChip("All", selectedPlayStoreFilter == null) {
                                onPlayStoreFilterChange(null)
                            }
                            PlayStoreIconStatus.entries.forEach { status ->
                                StatusFilterChip(status.label, selectedPlayStoreFilter == status) {
                                    onPlayStoreFilterChange(status)
                                }
                            }
                        }
                    }
                }
            }

            // Footer count + Reset button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$filteredCount of $totalCount apps matching",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = IconStudioPalette.InkMuted
                )
                if (hasAnyFilter) {
                    TextButton(
                        onClick = onResetFilters,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Reset filters", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactDropdownChip(
    value: String,
    values: List<String>,
    onValueChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = false,
            onClick = { expanded = true },
            label = { Text(value, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.minimumInteractiveComponentSize()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option, fontSize = 13.sp) },
                    onClick = {
                        expanded = false
                        onValueChange(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 11.5.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = IconStudioPalette.BrandIndigoSoft,
            selectedLabelColor = IconStudioPalette.BrandIndigo
        ),
        modifier = Modifier.minimumInteractiveComponentSize()
    )
}

@Composable
private fun StudioEmptyStateCard(
    hasAnyFilter: Boolean,
    onResetFilters: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, IconStudioPalette.Border)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = IconStudioPalette.BrandIndigoSoft,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.AppShortcut,
                        contentDescription = null,
                        tint = IconStudioPalette.BrandIndigo,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = "No apps match your current filters",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = IconStudioPalette.InkPrimary
            )
            Text(
                text = "Try clearing your search query or switching to All Projects.",
                fontSize = 12.5.sp,
                color = IconStudioPalette.InkMuted
            )
            if (hasAnyFilter) {
                Button(
                    onClick = onResetFilters,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IconStudioPalette.BrandIndigo),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Show All Apps")
                }
            }
        }
    }
}

@Composable
private fun StudioAppIconCard(
    config: AppIconConfig,
    selectionMode: Boolean,
    isSelected: Boolean,
    onSelectionChange: (Boolean) -> Unit,
    onOpenStudio: (AppIconTarget) -> Unit,
    onUploadLauncher: () -> Unit,
    onUploadPlayStore: () -> Unit,
    onPrepareLauncherAssets: () -> Unit,
    onMarkLauncherReleased: () -> Unit,
    onValidatePlayStore: () -> Unit,
    onReadyPlayStore: () -> Unit,
    onConfirmPlayStorePublished: () -> Unit,
    onViewHistory: () -> Unit,
    onRemoveLauncher: () -> Unit,
    onRemovePlayStore: () -> Unit,
    onSyncBoth: () -> Unit
) {
    val updatedAt = remember(config.lastUpdatedAtMs) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(config.lastUpdatedAtMs))
    }
    var menuExpanded by remember { mutableStateOf(false) }

    val launcherUrl = AppIconManager.getEffectiveAppIconUrl(config, AppIconTarget.LAUNCHER)
    val playStoreUrl = AppIconManager.getEffectiveAppIconUrl(config, AppIconTarget.PLAY_STORE)
    val launcherCacheKey = "app_icon_${config.appId}_launcher_v${config.launcherVersion}_${config.launcherLastUpdatedAtMs}"
    val playStoreCacheKey = "app_icon_${config.appId}_playstore_v${config.playStoreVersion}_${config.playStoreLastUpdatedAtMs}"
    val projectShort = remember(config.firebaseProjectId) {
        val num = config.firebaseProjectId.substringAfterLast("-").toIntOrNull()
        if (num != null) "P#$num" else config.firebaseProjectId
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_icon_card_${config.appId}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFFF5F7FF) else Color.White
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) IconStudioPalette.BrandIndigo else IconStudioPalette.Border
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Identity Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = onSelectionChange
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = config.appName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = IconStudioPalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = IconStudioPalette.BrandIndigoSoft
                        ) {
                            Text(
                                text = projectShort,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = IconStudioPalette.BrandIndigo,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${config.appId} · Updated $updatedAt",
                        fontSize = 11.sp,
                        color = IconStudioPalette.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Studio & Secondary Actions Row (all >= 48.dp touch targets)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { onOpenStudio(AppIconTarget.LAUNCHER) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_studio_${config.appId}")
                    ) {
                        Icon(
                            Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = IconStudioPalette.BrandIndigo
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Studio", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IconStudioPalette.BrandIndigo)
                    }

                    IconButton(onClick = onViewHistory) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = "Version history for ${config.appName}",
                            tint = IconStudioPalette.InkSecondary
                        )
                    }

                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "More actions for ${config.appName}",
                                tint = IconStudioPalette.InkSecondary
                            )
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            AppIconActionsMenu(
                                config = config,
                                onClose = { menuExpanded = false },
                                onOpenStudio = { onOpenStudio(AppIconTarget.LAUNCHER) },
                                onUploadLauncher = onUploadLauncher,
                                onUploadPlayStore = onUploadPlayStore,
                                onPrepareLauncherAssets = onPrepareLauncherAssets,
                                onMarkLauncherReleased = onMarkLauncherReleased,
                                onValidatePlayStore = onValidatePlayStore,
                                onReadyPlayStore = onReadyPlayStore,
                                onConfirmPlayStorePublished = onConfirmPlayStorePublished,
                                onViewHistory = onViewHistory,
                                onRemoveLauncher = onRemoveLauncher,
                                onRemovePlayStore = onRemovePlayStore,
                                onSyncBoth = onSyncBoth
                            )
                        }
                    }
                }
            }

            // Visual Dual-Track Studio Tiles (Side-by-Side)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // TRACK 1: Android Launcher (Squircle Preview)
                val launcherCta: Pair<String, () -> Unit>? = when (config.launcherStatus) {
                    LauncherIconStatus.UPDATED -> "Prepare" to onPrepareLauncherAssets
                    LauncherIconStatus.BUILD_REQUIRED -> "Mark Live" to onMarkLauncherReleased
                    else -> null
                }
                StudioTrackPanel(
                    modifier = Modifier.weight(1f),
                    title = "Launcher",
                    versionLabel = "v${config.launcherVersion}",
                    statusLabel = config.launcherStatus.label,
                    statusColor = launcherStatusColor(config.launcherStatus),
                    iconUrl = launcherUrl,
                    cacheKey = launcherCacheKey,
                    thumbnailShape = RoundedCornerShape(16.dp),
                    fallbackIcon = Icons.Default.PhoneAndroid,
                    fallbackTint = IconStudioPalette.LauncherOrange,
                    uploadLabel = if (launcherUrl.isBlank()) "Upload" else "Replace",
                    onPreviewClick = { onOpenStudio(AppIconTarget.LAUNCHER) },
                    onUploadClick = onUploadLauncher,
                    nextStepCta = launcherCta
                )

                // TRACK 2: Google Play Store (512x512 Square Preview)
                val playStoreCta: Pair<String, () -> Unit>? = when (config.playStoreStatus) {
                    PlayStoreIconStatus.DRAFT -> if (playStoreUrl.isNotBlank()) "Validate" to onValidatePlayStore else null
                    PlayStoreIconStatus.VALIDATED -> "Ready" to onReadyPlayStore
                    PlayStoreIconStatus.READY_TO_PUBLISH -> "Confirm Live" to onConfirmPlayStorePublished
                    PlayStoreIconStatus.PUBLISHED -> null
                }
                StudioTrackPanel(
                    modifier = Modifier.weight(1f),
                    title = "Play Store",
                    versionLabel = "v${config.playStoreVersion}",
                    statusLabel = config.playStoreStatus.label,
                    statusColor = playStoreStatusColor(config.playStoreStatus),
                    iconUrl = playStoreUrl,
                    cacheKey = playStoreCacheKey,
                    thumbnailShape = RoundedCornerShape(10.dp),
                    fallbackIcon = Icons.Default.Shop,
                    fallbackTint = IconStudioPalette.StoreEmerald,
                    uploadLabel = if (playStoreUrl.isBlank()) "Upload" else "Replace",
                    onPreviewClick = { onOpenStudio(AppIconTarget.PLAY_STORE) },
                    onUploadClick = onUploadPlayStore,
                    nextStepCta = playStoreCta
                )
            }
        }
    }
}

@Composable
private fun StudioTrackPanel(
    modifier: Modifier = Modifier,
    title: String,
    versionLabel: String,
    statusLabel: String,
    statusColor: Color,
    iconUrl: String,
    cacheKey: String,
    thumbnailShape: Shape,
    fallbackIcon: ImageVector,
    fallbackTint: Color,
    uploadLabel: String,
    onPreviewClick: () -> Unit,
    onUploadClick: () -> Unit,
    nextStepCta: Pair<String, () -> Unit>?
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = IconStudioPalette.SubtleSurface,
        border = BorderStroke(1.dp, IconStudioPalette.Border)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = IconStudioPalette.InkPrimary,
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFE2E8F0)
                ) {
                    Text(
                        text = versionLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = IconStudioPalette.InkSecondary,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppIconThumbnail(
                    iconUrl = iconUrl,
                    shape = thumbnailShape,
                    fallbackIcon = fallbackIcon,
                    fallbackTint = fallbackTint,
                    cacheKey = cacheKey,
                    modifier = Modifier
                        .size(50.dp)
                        .clickable(onClick = onPreviewClick)
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = statusColor.copy(alpha = 0.13f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (iconUrl.isBlank()) "Tap to add" else "Tap icon to preview",
                        fontSize = 10.sp,
                        color = IconStudioPalette.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onUploadClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(uploadLabel, fontSize = 11.sp, maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
                if (nextStepCta != null) {
                    Button(
                        onClick = nextStepCta.second,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = statusColor),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(nextStepCta.first, fontSize = 10.5.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconThumbnail(
    iconUrl: String,
    shape: Shape,
    fallbackIcon: ImageVector,
    fallbackTint: Color,
    modifier: Modifier = Modifier,
    cacheKey: String = ""
) {
    val context = LocalContext.current
    val resolvedCacheKey = cacheKey.ifBlank { iconUrl }
    var loadFailed by remember(iconUrl, resolvedCacheKey) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFEEF2FF), Color(0xFFF5F3FF))
                )
            )
            .border(1.dp, Color(0xFFC7D2FE), shape),
        contentAlignment = Alignment.Center
    ) {
        if (iconUrl.isNotBlank() && !loadFailed) {
            val request = remember(context, iconUrl, resolvedCacheKey) {
                ImageRequest.Builder(context)
                    .data(iconUrl)
                    .memoryCacheKey(resolvedCacheKey)
                    .diskCacheKey(resolvedCacheKey)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = "Application icon preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                onSuccess = { loadFailed = false }
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = fallbackTint.copy(alpha = 0.65f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun AppIconActionsMenu(
    config: AppIconConfig,
    onClose: () -> Unit,
    onOpenStudio: () -> Unit,
    onUploadLauncher: () -> Unit,
    onUploadPlayStore: () -> Unit,
    onPrepareLauncherAssets: () -> Unit,
    onMarkLauncherReleased: () -> Unit,
    onValidatePlayStore: () -> Unit,
    onReadyPlayStore: () -> Unit,
    onConfirmPlayStorePublished: () -> Unit,
    onViewHistory: () -> Unit,
    onRemoveLauncher: () -> Unit,
    onRemovePlayStore: () -> Unit,
    onSyncBoth: () -> Unit
) {
    fun perform(callback: () -> Unit) {
        onClose()
        callback()
    }
    DropdownMenuItem(text = { Text("Open Preview Studio", fontSize = 13.sp) }, onClick = { perform(onOpenStudio) })
    DropdownMenuItem(text = { Text("Replace launcher icon", fontSize = 13.sp) }, onClick = { perform(onUploadLauncher) })
    DropdownMenuItem(text = { Text("Replace Play Store icon", fontSize = 13.sp) }, onClick = { perform(onUploadPlayStore) })
    DropdownMenuItem(text = { Text("Sync artwork to both tracks", fontSize = 13.sp) }, onClick = { perform(onSyncBoth) })
    DropdownMenuItem(text = { Text("Version history", fontSize = 13.sp) }, onClick = { perform(onViewHistory) })
    if (config.launcherStatus == LauncherIconStatus.UPDATED) {
        DropdownMenuItem(text = { Text("Prepare launcher assets", fontSize = 13.sp) }, onClick = { perform(onPrepareLauncherAssets) })
    }
    if (config.launcherStatus == LauncherIconStatus.BUILD_REQUIRED) {
        DropdownMenuItem(text = { Text("Mark launcher released", fontSize = 13.sp) }, onClick = { perform(onMarkLauncherReleased) })
    }
    if (config.playStoreStatus == PlayStoreIconStatus.DRAFT) {
        DropdownMenuItem(text = { Text("Validate Play Store icon", fontSize = 13.sp) }, onClick = { perform(onValidatePlayStore) })
    }
    if (config.playStoreStatus == PlayStoreIconStatus.VALIDATED) {
        DropdownMenuItem(text = { Text("Mark ready to publish", fontSize = 13.sp) }, onClick = { perform(onReadyPlayStore) })
    }
    if (config.playStoreStatus == PlayStoreIconStatus.READY_TO_PUBLISH) {
        DropdownMenuItem(text = { Text("Confirm published on Play Store", fontSize = 13.sp) }, onClick = { perform(onConfirmPlayStorePublished) })
    }
    if (AppIconManager.getEffectiveAppIconUrl(config, AppIconTarget.LAUNCHER).isNotBlank()) {
        DropdownMenuItem(
            text = { Text("Remove launcher icon", fontSize = 13.sp, color = Color(0xFFDC2626)) },
            onClick = { perform(onRemoveLauncher) }
        )
    }
    if (AppIconManager.getEffectiveAppIconUrl(config, AppIconTarget.PLAY_STORE).isNotBlank()) {
        DropdownMenuItem(
            text = { Text("Remove Play Store icon", fontSize = 13.sp, color = Color(0xFFDC2626)) },
            onClick = { perform(onRemovePlayStore) }
        )
    }
}

private fun CoroutineScope.launchIconAdminAction(
    context: android.content.Context,
    failureTitle: String,
    action: suspend () -> Unit
) {
    launch {
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Toast.makeText(
                context,
                "$failureTitle: ${error.localizedMessage ?: "Please try again."}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

private fun launcherStatusColor(status: LauncherIconStatus): Color = when (status) {
    LauncherIconStatus.DRAFT -> Color(0xFF64748B)
    LauncherIconStatus.UPDATED -> Color(0xFF2563EB)
    LauncherIconStatus.BUILD_REQUIRED -> Color(0xFFD97706)
    LauncherIconStatus.RELEASED -> Color(0xFF059669)
}

private fun playStoreStatusColor(status: PlayStoreIconStatus): Color = when (status) {
    PlayStoreIconStatus.DRAFT -> Color(0xFF64748B)
    PlayStoreIconStatus.VALIDATED -> Color(0xFF0284C7)
    PlayStoreIconStatus.READY_TO_PUBLISH -> Color(0xFF7C3AED)
    PlayStoreIconStatus.PUBLISHED -> Color(0xFF059669)
}

private fun AppIconConfig.hasCurrentIcon(): Boolean =
    hasLauncherIcon() || hasPlayStoreIcon()

private fun AppIconConfig.hasLauncherIcon(): Boolean =
    AppIconManager.getEffectiveAppIconUrl(this, AppIconTarget.LAUNCHER).isNotBlank()

private fun AppIconConfig.hasPlayStoreIcon(): Boolean =
    AppIconManager.getEffectiveAppIconUrl(this, AppIconTarget.PLAY_STORE).isNotBlank()
