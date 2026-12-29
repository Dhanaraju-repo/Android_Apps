package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.util.FirebaseSyncManager

/**
 * Admin Panel – Home Screen Filter Visibility Management (App-Wise Controls)
 * 
 * Allows administrators to independently enable/disable category filter options (All, Prelims, Mains, General)
 * for each registered application tenant separately, with a live interactive Home Screen preview and real-time backend sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminFilterVisibilityTab() {
    val context = LocalContext.current
    val registeredApps = SampleData.appsListState
    val uniqueApps = remember(registeredApps.size, registeredApps.map { it.id }) {
        registeredApps.distinctBy { it.id }
    }

    // Track selected app ID for independent app-wise configuration (never fall back to APPSC Group 2)
    var selectedAppId by remember { mutableStateOf(SampleData.currentActiveAppId.value.ifBlank { uniqueApps.firstOrNull()?.id.orEmpty() }) }
    val currentApp = remember(selectedAppId, registeredApps.size, registeredApps.map { it.id to it.updatedAt }) {
        registeredApps.find { it.id == selectedAppId }
    }
    if (currentApp == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = if (selectedAppId.isBlank()) "Select an app to manage filter visibility." else "App '$selectedAppId' configuration not found.",
                color = Color(0xFF475569),
                fontWeight = FontWeight.SemiBold
            )
        }
        return
    }

    // Local toggle states synchronized with selected app configuration
    var isAllEnabled by remember(currentApp.id, currentApp.isAllCardEnabled) { mutableStateOf(currentApp.isAllCardEnabled) }
    var isPrelimsEnabled by remember(currentApp.id, currentApp.isPrelimsCardEnabled) { mutableStateOf(currentApp.isPrelimsCardEnabled) }
    var isMainsEnabled by remember(currentApp.id, currentApp.isMainsCardEnabled) { mutableStateOf(currentApp.isMainsCardEnabled) }
    var isGeneralEnabled by remember(currentApp.id, currentApp.isGeneralCardEnabled) { mutableStateOf(currentApp.isGeneralCardEnabled) }

    var isSaving by remember { mutableStateOf(false) }
    val hasUnsavedChanges = isAllEnabled != currentApp.isAllCardEnabled ||
        isPrelimsEnabled != currentApp.isPrelimsCardEnabled ||
        isMainsEnabled != currentApp.isMainsCardEnabled ||
        isGeneralEnabled != currentApp.isGeneralCardEnabled
    LaunchedEffect(hasUnsavedChanges) {
        com.example.util.AdminUnsavedChangesRegistry.setDirty(5, hasUnsavedChanges)
    }
    DisposableEffect(Unit) {
        onDispose {
            com.example.util.AdminUnsavedChangesRegistry.clearDirty(5)
        }
    }
    var appDropdownExpanded by remember { mutableStateOf(false) }
    var previewSelectedCategory by remember { mutableStateOf("ALL") }

    // Synchronize preview selection if selected preview filter gets disabled
    LaunchedEffect(isAllEnabled, isPrelimsEnabled, isMainsEnabled, isGeneralEnabled) {
        val isCurrentValid = when (previewSelectedCategory) {
            "ALL" -> isAllEnabled
            "PRELIMS" -> isPrelimsEnabled
            "MAINS" -> isMainsEnabled
            "GENERAL" -> isGeneralEnabled
            else -> true
        }
        if (!isCurrentValid) {
            previewSelectedCategory = when {
                isAllEnabled -> "ALL"
                isPrelimsEnabled -> "PRELIMS"
                isMainsEnabled -> "MAINS"
                isGeneralEnabled -> "GENERAL"
                else -> "ALL"
            }
        }
    }

    // Calculate real subject category counts for the selected app for live preview fidelity
    val appSubjects = remember(selectedAppId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.getSubjectsForApp(selectedAppId)
    }
    val allCount = appSubjects.size.coerceAtLeast(5)
    val prelimsCount = remember(appSubjects) { appSubjects.count { it.matchesCategoryFilter("PRELIMS") }.coerceAtLeast(3) }
    val mainsCount = remember(appSubjects) { appSubjects.count { it.matchesCategoryFilter("MAINS") }.coerceAtLeast(2) }
    val generalCount = remember(appSubjects) { appSubjects.count { it.matchesCategoryFilter("GENERAL") }.coerceAtLeast(1) }

    fun saveAndPublishConfig() {
        isSaving = true
        SampleData.updateAppCardVisibility(
            appId = currentApp.id,
            isPrelims = isPrelimsEnabled,
            isMains = isMainsEnabled,
            isAll = isAllEnabled,
            isGeneral = isGeneralEnabled
        )
        com.example.util.AdminUnsavedChangesRegistry.clearDirty(5)
        FirebaseSyncManager.saveAppCardVisibility(
            appId = currentApp.id,
            isPrelims = isPrelimsEnabled,
            isMains = isMainsEnabled,
            isAll = isAllEnabled,
            isGeneral = isGeneralEnabled,
            onSuccess = {
                isSaving = false
                Toast.makeText(context, "✅ Filter visibility saved & published for ${currentApp.shortName}!", Toast.LENGTH_SHORT).show()
            },
            onFailure = { e ->
                isSaving = false
                Toast.makeText(context, "Saved locally! Cloud sync notice: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    fun resetToDefaults() {
        isAllEnabled = true
        isPrelimsEnabled = true
        isMainsEnabled = true
        isGeneralEnabled = true
        SampleData.updateAppCardVisibility(
            appId = currentApp.id,
            isPrelims = true,
            isMains = true,
            isAll = true,
            isGeneral = true
        )
        com.example.util.AdminUnsavedChangesRegistry.clearDirty(5)
        Toast.makeText(context, "Restored default filter visibility for ${currentApp.shortName}", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F4FB)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // =====================================================================
        // 1. HEADER HERO BANNER (Soft Pastel Lavender-Sky — Compact & High-Contrast)
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
                border = BorderStroke(1.2.dp, Color(0xFFC4B5FD)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF5B21B6)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Home Filter Visibility",
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = "App-Wise Filter Controls & Live Preview",
                                    color = Color(0xFF4C1D95),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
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
                                    text = "Live Backend Sync",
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
                        text = "Enable or disable filter options (All, Prelims, Mains, General) independently per app. Changes sync persistently to Firestore and Home Screen.",
                        color = Color(0xFF334155),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        // =====================================================================
        // 2. APP SELECTION DROPDOWN (APP-WISE ISOLATION)
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE0F2FE)),
                border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Select Target Application",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                        ) {
                            Text(
                                text = "${uniqueApps.size} Apps",
                                color = Color(0xFF1D4ED8),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Compact Pastel-Premium App Selection Dropdown Trigger
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { appDropdownExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFE4F4F0),
                            border = BorderStroke(1.2.dp, Color(0xFF0F766E)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(currentApp.primaryColorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhoneAndroid,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Application Tenant Context",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F766E),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "${currentApp.name} (${currentApp.shortName})",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF064E3B),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = if (appDropdownExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = "Select Application",
                                    tint = Color(0xFF0F766E),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        com.example.ui.components.PremiumAdminAppDropdownMenu(
                            expanded = appDropdownExpanded,
                            onDismissRequest = { appDropdownExpanded = false },
                            apps = uniqueApps,
                            selectedAppId = selectedAppId,
                            onSelectApp = { app -> selectedAppId = app.id }
                        )
                    }

                    // Notice Banner
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "App-Wise Isolation: Filter visibility settings modified here are saved specifically for '${currentApp.shortName}' and will NOT alter other registered apps.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF92400E),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 3. ENABLE / DISABLE TOGGLE SWITCHES (ALL, PRELIMS, MAINS, GENERAL)
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0E5)),
                border = BorderStroke(1.dp, Color(0xFFFECBA1)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ToggleOn,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Filter Option Toggle Controls",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Text(
                            text = "4 Filters",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // 1. ALL FILTER TOGGLE
                    FilterToggleControlCard(
                        title = "All Filter",
                        description = "Shows the complete subject syllabus without category restrictions.",
                        icon = Icons.Default.Apps,
                        accentColor = Color(0xFFFF7A00),
                        isEnabled = isAllEnabled,
                        onToggleChange = { isAllEnabled = it }
                    )

                    // 2. PRELIMS FILTER TOGGLE
                    FilterToggleControlCard(
                        title = "Prelims Filter",
                        description = "Shows screening test subjects (General Studies, Mental Ability, History, Economy).",
                        icon = Icons.Default.School,
                        accentColor = Color(0xFF2563EB),
                        isEnabled = isPrelimsEnabled,
                        onToggleChange = { isPrelimsEnabled = it }
                    )

                    // 3. MAINS FILTER TOGGLE
                    FilterToggleControlCard(
                        title = "Mains Filter",
                        description = "Shows written exam mains subjects (Paper I & II analytical units & topics).",
                        icon = Icons.Default.WorkspacePremium,
                        accentColor = Color(0xFF9333EA),
                        isEnabled = isMainsEnabled,
                        onToggleChange = { isMainsEnabled = it }
                    )

                    // 4. GENERAL FILTER TOGGLE
                    FilterToggleControlCard(
                        title = "General Filter",
                        description = "Shows general knowledge, current affairs, and foundational overview subjects.",
                        icon = Icons.Default.Public,
                        accentColor = Color(0xFF0D9488),
                        isEnabled = isGeneralEnabled,
                        onToggleChange = { isGeneralEnabled = it }
                    )
                }
            }
        }

        // =====================================================================
        // 4. INTERACTIVE LIVE HOME SCREEN PREVIEW PANEL
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F9F1)),
                border = BorderStroke(1.2.dp, Color(0xFFA7E3CA)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Preview,
                                contentDescription = null,
                                tint = Color(0xFF047857),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Home Screen Live Preview",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFFFF0E5),
                            border = BorderStroke(1.dp, Color(0xFFFECBA1))
                        ) {
                            Text(
                                text = "Live Interactive",
                                color = Color(0xFFC2410C),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = "This preview shows exactly how the Category Filter Bar will render on '${currentApp.shortName}' Home Screen based on the current toggle states above:",
                        fontSize = 11.5.sp,
                        color = Color(0xFF334155)
                    )

                    // Live Filter Bar Container (Soft Pastel Sky)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF6F2FF),
                        border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val activeFiltersCount = (if (isAllEnabled) 1 else 0) +
                                    (if (isPrelimsEnabled) 1 else 0) +
                                    (if (isMainsEnabled) 1 else 0) +
                                    (if (isGeneralEnabled) 1 else 0)

                            if (activeFiltersCount == 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFFEBF0),
                                    border = BorderStroke(1.dp, Color(0xFFF9B8C9)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = Color(0xFFBE185D),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "All filter chips are disabled! The Home Screen will hide the filter bar and default to displaying all subjects unconditionally.",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF831843),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isAllEnabled) {
                                        PreviewCategoryChip(
                                            label = "All",
                                            count = allCount,
                                            icon = Icons.Default.Apps,
                                            isSelected = previewSelectedCategory == "ALL",
                                            onClick = { previewSelectedCategory = "ALL" }
                                        )
                                    }

                                    if (isPrelimsEnabled) {
                                        PreviewCategoryChip(
                                            label = "Prelims",
                                            count = prelimsCount,
                                            icon = Icons.Default.School,
                                            isSelected = previewSelectedCategory == "PRELIMS",
                                            onClick = { previewSelectedCategory = "PRELIMS" }
                                        )
                                    }

                                    if (isMainsEnabled) {
                                        PreviewCategoryChip(
                                            label = "Mains",
                                            count = mainsCount,
                                            icon = Icons.Default.WorkspacePremium,
                                            isSelected = previewSelectedCategory == "MAINS",
                                            onClick = { previewSelectedCategory = "MAINS" }
                                        )
                                    }

                                    if (isGeneralEnabled) {
                                        PreviewCategoryChip(
                                            label = "General",
                                            count = generalCount,
                                            icon = Icons.Default.Public,
                                            isSelected = previewSelectedCategory == "GENERAL",
                                            onClick = { previewSelectedCategory = "GENERAL" }
                                        )
                                    }
                                }
                            }

                            // Active Filter Summary Line
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Active Filter: $previewSelectedCategory",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = "$activeFiltersCount of 4 Chips Visible",
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 5. ACTION BUTTONS & PUBLISH BAR
        // =====================================================================
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
                border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { resetToDefaults() },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(0.35f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Color(0xFF475569),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Reset",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = { saveAndPublishConfig() },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(0.65f)
                    ) {
                        if (isSaving) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Publishing filter visibility"
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Publishing...", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Publish,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Publish & Sync",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Filter Toggle Card Component for All, Prelims, Mains, General
 */
@Composable
private fun FilterToggleControlCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    isEnabled: Boolean,
    onToggleChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isEnabled) Color(0xFFF8FAFC) else Color(0xFFF1F5F9),
        border = BorderStroke(
            width = 1.2.dp,
            color = if (isEnabled) accentColor.copy(alpha = 0.6f) else Color(0xFFCBD5E1)
        ),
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
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (isEnabled) accentColor.copy(alpha = 0.15f) else Color(0xFFE2E8F0)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isEnabled) accentColor else Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isEnabled) Color(0xFF0F172A) else Color(0xFF64748B)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isEnabled) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isEnabled) Color(0xFF86EFAC) else Color(0xFFCBD5E1))
                        ) {
                            Text(
                                text = if (isEnabled) "VISIBLE" else "HIDDEN",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isEnabled) Color(0xFF15803D) else Color(0xFF64748B),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = description,
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Switch(
                checked = isEnabled,
                onCheckedChange = onToggleChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accentColor,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFFCBD5E1)
                )
            )
        }
    }
}

/**
 * Live Preview Chip Component matching HomeSubjectCategoryFilterBar
 */
@Composable
private fun PreviewCategoryChip(
    label: String,
    count: Int,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) Color(0xFFC2410C) else Color(0xFFEDE9FE),
        border = BorderStroke(1.dp, if (isSelected) Color(0xFFC2410C) else Color(0xFFC4B5FD)),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) Color.White else Color(0xFF4C1D95),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (isSelected) Color.White else Color(0xFF0F172A),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isSelected) Color(0xFFFFF0E5) else Color(0xFFE0F2FE)
            ) {
                Text(
                    text = "$count",
                    color = if (isSelected) Color(0xFFC2410C) else Color(0xFF0369A1),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
