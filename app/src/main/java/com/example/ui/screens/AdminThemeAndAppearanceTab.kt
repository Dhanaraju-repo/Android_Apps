package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.CardBorderConfig
import com.example.model.DynamicThemeConfigModel
import com.example.model.TargetScopeType
import com.example.ui.components.AdminPaginationControls

private fun themeColorLong(hex: String, fallback: Color): Long =
    com.example.model.parseHexColor(hex, fallback).toArgb().toLong() and 0xFFFFFFFFL

private fun themeColorHex(color: Long): String =
    String.format("#%06X", color and 0xFFFFFFL)

/**
 * Centralized Theme & Appearance Manager
 * Combines Card Borders, Dynamic Theme Colors (Sets, Subtopics, Monthly Cards),
 * and Styling across all tenant apps with live preview and real-time Firebase sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminThemeAndAppearanceTab(
    initialSubTab: Int = 0
) {
    val context = LocalContext.current
    val activeApp = SampleData.getActiveApp()
    val currentBorderConfig = SampleData.getCardBorderConfigForApp(activeApp.id)
    val currentThemeConfig = SampleData.getDynamicThemeConfigForApp(activeApp.id, includePersonalOverrides = false)
    val appsList = SampleData.appsListState
    var activeSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) } // 0 = Card Design Studio, 1 = Theme, Borders & Sets

    // Border states
    var topBorderColorHex by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.topBorderColorHex) }
    var otherBorderColorHex by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.otherBorderColorHex) }
    var topBorderWidthDp by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.topBorderWidthDp) }
    var otherBorderWidthDp by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.otherBorderWidthDp) }
    var cornerRadiusDp by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.cornerRadiusDp) }
    var subjectAppearance by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.subjectAppearance) }
    var unitAppearance by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.unitAppearance) }
    var topicAppearance by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.topicAppearance) }
    var selectedCardType by remember(activeApp.id) { mutableStateOf("SUBJECT") }

    fun selectedAppearance() = when (selectedCardType) {
        "UNIT" -> unitAppearance
        "TOPIC" -> topicAppearance
        else -> subjectAppearance
    }

    fun updateSelectedAppearance(updated: com.example.model.CardTypeAppearanceConfig) {
        when (selectedCardType) {
            "UNIT" -> unitAppearance = updated
            "TOPIC" -> topicAppearance = updated
            else -> subjectAppearance = updated
        }
    }

    // Dynamic Theme Color states
    var themeConfig by remember(activeApp.id, currentThemeConfig) { mutableStateOf(currentThemeConfig) }

    var targetScope by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.targetScope) }
    var selectedAppIds by remember(activeApp.id, currentBorderConfig) { mutableStateOf(currentBorderConfig.selectedAppIds) }
    var typographyConfig by remember { mutableStateOf(com.example.util.TypographyStudioManager.config.value) }

    var saveState by remember { mutableStateOf<com.example.ui.components.AdminSaveState>(com.example.ui.components.AdminSaveState.Idle) }
    var showGlobalConfirmation by remember { mutableStateOf(false) }

    val savedTypography = remember { com.example.util.TypographyStudioManager.config.value }
    var baselineSignature by remember(activeApp.id, currentBorderConfig, currentThemeConfig, savedTypography) {
        mutableStateOf(
            listOf(
                currentBorderConfig.topBorderColorHex,
                currentBorderConfig.otherBorderColorHex,
                currentBorderConfig.topBorderWidthDp,
                currentBorderConfig.otherBorderWidthDp,
                currentBorderConfig.cornerRadiusDp,
                currentBorderConfig.subjectAppearance,
                currentBorderConfig.unitAppearance,
                currentBorderConfig.topicAppearance,
                currentBorderConfig.targetScope,
                currentBorderConfig.selectedAppIds,
                currentThemeConfig,
                savedTypography
            )
        )
    }
    val currentSignature = listOf(
        topBorderColorHex,
        otherBorderColorHex,
        topBorderWidthDp,
        otherBorderWidthDp,
        cornerRadiusDp,
        subjectAppearance,
        unitAppearance,
        topicAppearance,
        targetScope,
        selectedAppIds,
        themeConfig,
        typographyConfig
    )
    val hasUnsavedChanges = currentSignature != baselineSignature
    LaunchedEffect(hasUnsavedChanges) {
        com.example.util.AdminUnsavedChangesRegistry.setDirty(9, hasUnsavedChanges)
    }
    DisposableEffect(Unit) {
        onDispose {
            com.example.util.AdminUnsavedChangesRegistry.clearDirty(9)
        }
    }

    fun executeSaveConfig() {
        if (saveState is com.example.ui.components.AdminSaveState.Processing) return
        val targetList = when (targetScope) {
            "ALL" -> appsList.map { it.id }.ifEmpty { listOf(activeApp.id) }
            "SELECTED" -> selectedAppIds.ifEmpty { listOf(activeApp.id) }
            else -> listOf(activeApp.id)
        }.distinct()

        fun appearanceHexes(cfg: com.example.model.CardTypeAppearanceConfig): List<String> {
            val colors = listOf(
                cfg.fontColorHex,
                cfg.titleBackgroundColorHex,
                cfg.shadowColorHex,
                cfg.cardBackgroundColorHex,
                cfg.cardGradientEndHex,
                cfg.borderColorHex,
                cfg.cardShadowColorHex,
                cfg.titleBorderColorHex,
                cfg.titleBackgroundShadowColorHex,
                cfg.textHighlightColorHex
            )
            return cfg.statisticsBackgroundColorHex.orEmpty()
                .takeIf { it.isNotBlank() }
                ?.let { colors + it }
                ?: colors
        }

        if (!com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
            com.example.util.AdminSessionManager.isReviewerSession(context)
        ) {
            saveState = com.example.ui.components.AdminSaveState.Error(
                "Only an authenticated Administrator can modify and synchronize Card Design settings."
            )
            return
        }

        // Validate all hex color fields for dynamic theme and advanced card designs
        val allHexes = com.example.model.DynamicThemeColorField.entries.map { it.read(themeConfig) } +
            appearanceHexes(subjectAppearance) +
            appearanceHexes(unitAppearance) +
            appearanceHexes(topicAppearance)
        val hasInvalidHex = allHexes.any { !it.matches(Regex("^#([A-Fa-f0-9]{6}|[A-Fa-f0-9]{8})$")) }
        if (hasInvalidHex) {
            saveState = com.example.ui.components.AdminSaveState.ValidationError(
                "Invalid color hex code detected. Please use format #RRGGBB (e.g. #D97706)."
            )
            return
        }

        saveState = com.example.ui.components.AdminSaveState.Processing(
            "Saving & synchronizing theme settings across ${targetList.size} apps..."
        )

        val updatedBorder = CardBorderConfig(
            topBorderColorHex = topBorderColorHex,
            otherBorderColorHex = otherBorderColorHex,
            topBorderWidthDp = topBorderWidthDp,
            otherBorderWidthDp = otherBorderWidthDp,
            cornerRadiusDp = cornerRadiusDp,
            targetScope = targetScope,
            selectedAppIds = targetList,
            subjectAppearance = subjectAppearance,
            unitAppearance = unitAppearance,
            topicAppearance = topicAppearance,
            updatedAt = System.currentTimeMillis()
        )
        val updatedTheme = themeConfig.copy(
            targetScope = targetScope,
            selectedAppIds = targetList
        )

        val scopeType = when (targetScope) {
            "ALL" -> TargetScopeType.ALL_APPS
            "SELECTED" -> TargetScopeType.SELECT_APPS
            else -> TargetScopeType.SINGLE_APP
        }
        val syncTargets = when (targetScope) {
            "ALL" -> listOf("global", activeApp.id).distinct()
            else -> targetList
        }
        // Apply locally and persist to disk immediately so Admin Preview & User App reflect changes live
        SampleData.updateCardBorderConfig(updatedBorder, targetList)
        SampleData.updateDynamicThemeConfig(
            updatedTheme,
            scope = scopeType,
            selectedAppIds = targetList
        )
        themeConfig = updatedTheme
        baselineSignature = listOf(
            topBorderColorHex,
            otherBorderColorHex,
            topBorderWidthDp,
            otherBorderWidthDp,
            cornerRadiusDp,
            subjectAppearance,
            unitAppearance,
            topicAppearance,
            targetScope,
            selectedAppIds,
            updatedTheme,
            typographyConfig
        )
        com.example.util.AdminUnsavedChangesRegistry.clearDirty(9)

        val pendingWrites = java.util.concurrent.atomic.AtomicInteger(syncTargets.size * 2 + 1)
        val borderWriteFailed = java.util.concurrent.atomic.AtomicBoolean(false)
        val otherWriteFailed = java.util.concurrent.atomic.AtomicBoolean(false)
        val writeErrors = java.util.concurrent.ConcurrentLinkedQueue<String>()

        fun finishWrite() {
            if (pendingWrites.decrementAndGet() == 0) {
                if (!borderWriteFailed.get() && !otherWriteFailed.get()) {
                    saveState = com.example.ui.components.AdminSaveState.Success(
                        "Subjects, Units & Topics Design Studio saved and synced across ${targetList.size} app(s)."
                    )
                    Toast.makeText(context, "✨ Design Studio saved & synced live!", Toast.LENGTH_SHORT).show()
                } else if (!borderWriteFailed.get()) {
                    saveState = com.example.ui.components.AdminSaveState.Success(
                        "Card Design Studio synced across ${targetList.size} app(s) (secondary sync note: ${writeErrors.firstOrNull() ?: "retrying"})."
                    )
                    Toast.makeText(context, "✨ Card Design Studio saved & synced!", Toast.LENGTH_SHORT).show()
                } else {
                    saveState = com.example.ui.components.AdminSaveState.Error(
                        "Saved locally, but Firebase sync reported: ${writeErrors.firstOrNull() ?: "network/permission error"}"
                    )
                    Toast.makeText(context, "Design saved locally; cloud sync needs retry.", Toast.LENGTH_LONG).show()
                }
            }
        }

        com.example.util.TypographyStudioManager.saveConfig(
            context,
            typographyConfig,
            onSuccess = ::finishWrite,
            onFailure = { error ->
                otherWriteFailed.set(true)
                writeErrors.add(error.message ?: "Typography sync pending.")
                finishWrite()
            }
        )

        syncTargets.forEach { targetId ->
            val appBorderConfig = updatedBorder
            val appThemeConfig = updatedTheme.copy(appId = targetId)
            com.example.util.FirebaseSyncManager.syncCardBorderConfigToFirestore(
                targetId,
                appBorderConfig,
                onSuccess = ::finishWrite,
                onFailure = { error ->
                    borderWriteFailed.set(true)
                    android.util.Log.w("AdminThemeAppearance", "Cloud sync note for $targetId card border: ${error.message}")
                    writeErrors.add(error.message ?: "offline")
                    finishWrite()
                }
            )
            com.example.util.FirebaseSyncManager.syncDynamicThemeConfigToFirestore(
                targetId,
                appThemeConfig,
                onSuccess = ::finishWrite,
                onFailure = { error ->
                    otherWriteFailed.set(true)
                    android.util.Log.w("AdminThemeAppearance", "Cloud sync note for $targetId dynamic theme: ${error.message}")
                    writeErrors.add(error.message ?: "offline")
                    finishWrite()
                }
            )
        }
    }

    fun saveConfig() {
        if (targetScope == "ALL") {
            showGlobalConfirmation = true
        } else {
            executeSaveConfig()
        }
    }

    fun resetConfig() {
        val resetAll = (targetScope == "ALL")
        val freshBorder = CardBorderConfig(
            targetScope = if (resetAll) "ALL" else "CURRENT",
            updatedAt = System.currentTimeMillis()
        )
        val freshTheme = DynamicThemeConfigModel(appId = activeApp.id)
        val resetTargets = if (resetAll) listOf("global", activeApp.id).distinct() else listOf(activeApp.id)
        val remainingWrites = java.util.concurrent.atomic.AtomicInteger(resetTargets.size * 2 + 1)
        val resetFailed = java.util.concurrent.atomic.AtomicBoolean(false)
        val resetErrors = java.util.concurrent.ConcurrentLinkedQueue<String>()

        fun completeResetWrite() {
            if (remainingWrites.decrementAndGet() != 0) return
            if (resetFailed.get()) {
                saveState = com.example.ui.components.AdminSaveState.Error(
                    "Firebase rejected the reset: ${resetErrors.firstOrNull() ?: "unknown error"}"
                )
                Toast.makeText(context, "Settings were not reset in Firebase.", Toast.LENGTH_LONG).show()
                return
            }

            SampleData.resetCardBorderConfig(appId = activeApp.id, resetAll = resetAll)
            SampleData.resetDynamicThemeConfig(appId = activeApp.id, resetAll = resetAll)
            topBorderColorHex = freshBorder.topBorderColorHex
            otherBorderColorHex = freshBorder.otherBorderColorHex
            topBorderWidthDp = freshBorder.topBorderWidthDp
            otherBorderWidthDp = freshBorder.otherBorderWidthDp
            cornerRadiusDp = freshBorder.cornerRadiusDp
            subjectAppearance = freshBorder.subjectAppearance
            unitAppearance = freshBorder.unitAppearance
            topicAppearance = freshBorder.topicAppearance
            targetScope = freshBorder.targetScope
            selectedAppIds = freshBorder.selectedAppIds
            themeConfig = freshTheme
            typographyConfig = com.example.util.TypographyStudioManager.config.value
            baselineSignature = listOf(
                topBorderColorHex,
                otherBorderColorHex,
                topBorderWidthDp,
                otherBorderWidthDp,
                cornerRadiusDp,
                subjectAppearance,
                unitAppearance,
                topicAppearance,
                targetScope,
                selectedAppIds,
                freshTheme,
                typographyConfig
            )
            com.example.util.AdminUnsavedChangesRegistry.clearDirty(9)
            saveState = com.example.ui.components.AdminSaveState.Success(
                "Theme & Appearance reset in Firebase."
            )
            Toast.makeText(context, "Theme & Appearance reset to default.", Toast.LENGTH_SHORT).show()
        }

        saveState = com.example.ui.components.AdminSaveState.Processing("Resetting settings in Firebase...")
        com.example.util.TypographyStudioManager.saveConfig(
            context,
            com.example.util.TypographyStudioConfig(),
            onSuccess = ::completeResetWrite,
            onFailure = { error ->
                resetFailed.set(true)
                resetErrors.add(error.message ?: "Typography reset failed.")
                completeResetWrite()
            }
        )
        resetTargets.forEach { tid ->
            com.example.util.FirebaseSyncManager.syncCardBorderConfigToFirestore(
                tid,
                freshBorder,
                onSuccess = ::completeResetWrite,
                onFailure = { error ->
                    resetFailed.set(true)
                    resetErrors.add(error.message ?: "Card border reset failed.")
                    completeResetWrite()
                }
            )
            com.example.util.FirebaseSyncManager.syncDynamicThemeConfigToFirestore(
                tid,
                freshTheme.copy(appId = tid),
                onSuccess = ::completeResetWrite,
                onFailure = { error ->
                    resetFailed.set(true)
                    resetErrors.add(error.message ?: "Dynamic theme reset failed.")
                    completeResetWrite()
                }
            )
        }
    }

    if (showGlobalConfirmation) {
        AlertDialog(
            onDismissRequest = { showGlobalConfirmation = false },
            title = {
                Text(
                    text = "Apply Changes to All ${appsList.size} Apps?",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
            },
            text = {
                Text(
                    text = "You are about to synchronize card borders, dynamic theme colors, and typography across all ${appsList.size} tenant applications. Do you want to proceed?",
                    color = Color(0xFF475569),
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGlobalConfirmation = false
                        executeSaveConfig()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("Yes, Apply to All Apps", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showGlobalConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFDF6EC)), // Warm Champagne plain canvas
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            com.example.ui.components.AdminSaveStatusBanner(
                state = saveState,
                onDismiss = { saveState = com.example.ui.components.AdminSaveState.Idle },
                onRetry = ::executeSaveConfig
            )
        }
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF4E6D2),
                border = BorderStroke(1.2.dp, Color(0xFFDEC6A3)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFE7CEAC),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = Color(0xFF6B3E11),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Card Design & Appearance Studio",
                                color = Color(0xFF2D1E12),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Admin controls for Subjects, Units & Topics cards plus app theme borders",
                                color = Color(0xFF6B543E),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Compact 2-Tab Switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            0 to "Card Design Studio",
                            1 to "Theme, Borders & Sets"
                        ).forEach { (tabIdx, tabLabel) ->
                            val isSelected = activeSubTab == tabIdx
                            Surface(
                                onClick = { activeSubTab = tabIdx },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFF8A4F17) else Color(0xFFFBF4E9),
                                border = BorderStroke(1.dp, if (isSelected) Color(0xFF6B3E11) else Color(0xFFDCC6A6)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tabLabel,
                                        color = if (isSelected) Color(0xFFFFFDF7) else Color(0xFF4A3118),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sub-tab 0: Dedicated Subjects, Units & Topics Card Design Studio right at the top
        if (activeSubTab == 0) {
            item {
                com.example.ui.components.AdminCardDesignStudio(
                    selectedType = selectedCardType,
                    appearance = selectedAppearance(),
                    onSelectedType = { selectedCardType = it },
                    onAppearanceChanged = { updateSelectedAppearance(it) },
                    onCopyToAllTypes = {
                        val current = selectedAppearance()
                        subjectAppearance = current
                        unitAppearance = current
                        topicAppearance = current
                        Toast.makeText(
                            context,
                            "Applied ${selectedCardType.lowercase()} style to Subjects, Units & Topics cards. Tap Save & Apply to sync.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onResetSelectedType = {
                        updateSelectedAppearance(com.example.model.CardTypeAppearanceConfig())
                        Toast.makeText(
                            context,
                            "Reset ${selectedCardType.lowercase()} card style to default.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    appId = activeApp.id
                )
            }
        }

        // Live Card Preview Section (Theme, Borders & Sets sub-tab)
        if (activeSubTab == 1) item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE4F4F0)),
                border = BorderStroke(1.2.dp, Color(0xFFADD9CE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "LIVE SETS & SUBTOPICS CARD PREVIEW",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = Color(0xFF0F766E)
                    )

                    val setsPreviewShape = RoundedCornerShape(cornerRadiusDp.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(4.dp, setsPreviewShape)
                            .border(
                                BorderStroke(otherBorderWidthDp.dp, Color(themeColorLong(themeConfig.setsBorderColorHex, Color(0xFFD4AF37)))),
                                setsPreviewShape
                            )
                            .clip(setsPreviewShape)
                            .background(com.example.model.parseHexColor(themeConfig.setsBgColorHex, Color(0xFFFFC000)))
                            .padding(14.dp)
                    ) {
                        Column {
                            Text(
                                text = "Sample Practice Set Card",
                                color = com.example.model.parseHexColor(themeConfig.setsTextColorHex, Color(0xFF0F172A)),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Admin default style for Practice Sets cards",
                                color = Color(0xFF334155),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(4.dp, setsPreviewShape)
                            .border(
                                BorderStroke(otherBorderWidthDp.dp, Color(themeColorLong(themeConfig.subtopicsBorderColorHex, Color(0xFFD4AF37)))),
                                setsPreviewShape
                            )
                            .clip(setsPreviewShape)
                            .background(com.example.model.parseHexColor(themeConfig.subtopicsBgColorHex, Color(0xFFFFC000)))
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Sample Subtopic Card",
                                color = com.example.model.parseHexColor(themeConfig.subtopicsTitleColorHex, Color(0xFF0F172A)),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            )
                            Text(
                                text = "Question count and progress preview",
                                color = com.example.model.parseHexColor(themeConfig.subtopicsSubtitleColorHex, Color(0xFF0F172A)),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }
        }

        // Card Border Properties
        if (activeSubTab == 1) item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEFE2)),
                border = BorderStroke(1.2.dp, Color(0xFFF3C69F)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("CARD BORDER & RADIUS PROPERTIES", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF9A3412))

                    Text("Top Accent Color", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B3E11))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0xFFFFD700L to "Gold", 0xFFF59E0BL to "Amber", 0xFFF97316L to "Orange", 0xFF2563EBL to "Blue", 0xFF10B981L to "Emerald").forEach { (hex, _) ->
                            Surface(
                                onClick = { topBorderColorHex = hex },
                                color = Color(hex),
                                shape = CircleShape,
                                modifier = Modifier.size(34.dp),
                                border = BorderStroke(if (topBorderColorHex == hex) 2.5.dp else 1.dp, Color(0xFF1F2937))
                            ) {}
                        }
                    }

                    Text("Corner Radius: $cornerRadiusDp dp", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B3E11))
                    Slider(value = cornerRadiusDp.toFloat(), onValueChange = { cornerRadiusDp = it.toInt() }, valueRange = 4f..28f, steps = 24)
                }
            }
        }

        // Sets & Subtopics Color Customization
        if (activeSubTab == 1) item {
            com.example.ui.components.DynamicThemeColorsEditor(
                config = themeConfig,
                onConfigChanged = { updated ->
                    themeConfig = updated
                    SampleData.setsCardBgColorState.value =
                        com.example.model.parseHexColor(updated.setsBgColorHex, Color(0xFFFFC000))
                    SampleData.subtopicsCardBgColorState.value =
                        com.example.model.parseHexColor(updated.subtopicsBgColorHex, Color(0xFFFFC000))
                }
            )
        }

        // Target Scope Selection
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF9EFE0),
                border = BorderStroke(1.dp, Color(0xFFDFCAA9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("TARGET APP SCOPE", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, color = Color(0xFF5C3A16))

                    listOf(
                        "CURRENT" to "Current App Only (${activeApp.name})",
                        "SELECTED" to "Selected Apps (${selectedAppIds.size})",
                        "ALL" to "All Active Apps (${appsList.size})"
                    ).forEach { (key, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { targetScope = key }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = targetScope == key, onClick = { targetScope = key })
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF1E293B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (targetScope == "SELECTED") {
                        Spacer(modifier = Modifier.height(4.dp))
                        var themeAppSearch by remember { mutableStateOf("") }
                        var themeAppPage by remember(themeAppSearch) { mutableIntStateOf(0) }
                        val filteredThemeApps = remember(appsList.size, themeAppSearch) {
                            val q = themeAppSearch.trim().lowercase()
                            if (q.isEmpty()) appsList.toList()
                            else appsList.filter { it.name.lowercase().contains(q) || it.code.lowercase().contains(q) }
                        }
                        val pagedThemeApps = remember(filteredThemeApps, themeAppPage) {
                            val start = (themeAppPage * 25).coerceAtMost(filteredThemeApps.size)
                            val end = (start + 25).coerceAtMost(filteredThemeApps.size)
                            filteredThemeApps.subList(start, end)
                        }
                        OutlinedTextField(
                            value = themeAppSearch,
                            onValueChange = { themeAppSearch = it },
                            placeholder = { Text("Search apps...", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        AdminPaginationControls(
                            currentPage = themeAppPage,
                            totalItems = filteredThemeApps.size,
                            pageSize = 25,
                            onPageChange = { themeAppPage = it }
                        )
                        pagedThemeApps.forEach { app ->
                            val isChecked = selectedAppIds.contains(app.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAppIds = if (isChecked) selectedAppIds - app.id else selectedAppIds + app.id
                                    }
                                    .padding(vertical = 2.dp, horizontal = 8.dp)
                            ) {
                                Checkbox(checked = isChecked, onCheckedChange = { checked ->
                                    selectedAppIds = if (checked) selectedAppIds + app.id else selectedAppIds - app.id
                                })
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(app.name, fontSize = 12.5.sp, color = Color(0xFF334155))
                            }
                        }
                    }
                }
            }
        }

        // Typography Studio Configuration Card (Theme, Borders & Sets sub-tab)
        if (activeSubTab == 1) item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF2EEFC)),
                border = BorderStroke(1.2.dp, Color(0xFFD5C8F2)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF3E8FF),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.FontDownload,
                                        contentDescription = null,
                                        tint = Color(0xFF7C3AED),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "App Typography & Font Studio Defaults",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Configure global font defaults, presets, and language-specific mappings",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    // 1. Enable / Disable User Font Customization
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow Student / User Font Customization",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF1E293B)
                            )
                            Text(
                                text = "When enabled, students can personalize fonts via Typography Studio in profile/navigation",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                        Switch(
                            checked = typographyConfig.isCustomizationEnabled,
                            onCheckedChange = { checked ->
                                typographyConfig = typographyConfig.copy(isCustomizationEnabled = checked)
                            }
                        )
                    }

                    // 2. Default Typography Preset Mode
                    Text(
                        text = "Default Typography Preset Mode:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF334155)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "STANDARD" to "Standard Mode",
                            "PREMIUM_TYPOGRAPHY" to "Premium Mode",
                            "READING_COMFORT" to "Reading Comfort"
                        ).forEach { (mode, label) ->
                            val isSelected = typographyConfig.presetMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFFEDE9FE) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF7C3AED) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        typographyConfig = when (mode) {
                                            "STANDARD" -> typographyConfig.copy(
                                                presetMode = mode,
                                                fontFamily = "Inter",
                                                headingFontFamily = "Roboto"
                                            )
                                            "PREMIUM_TYPOGRAPHY" -> typographyConfig.copy(
                                                presetMode = mode,
                                                fontFamily = "Poppins",
                                                headingFontFamily = "Playfair Display"
                                            )
                                            else -> typographyConfig.copy(
                                                presetMode = mode,
                                                fontFamily = "Nunito",
                                                headingFontFamily = "Lato"
                                            )
                                        }
                                    }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 10.5.sp,
                                        color = if (isSelected) Color(0xFF581C87) else Color(0xFF475569),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 3. Default Font Family Selector
                    Text(
                        text = "Default Global Font Family: ${typographyConfig.fontFamily}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF334155)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(com.example.util.TypographyStudioManager.availableFonts) { fontItem ->
                            val isChosen = typographyConfig.fontFamily.equals(fontItem.displayName, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isChosen) Color(0xFF7C3AED) else Color(0xFFF1F5F9),
                                modifier = Modifier.clickable {
                                    typographyConfig = typographyConfig.copy(fontFamily = fontItem.displayName)
                                }
                            ) {
                                Text(
                                    text = fontItem.displayName,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isChosen) Color.White else Color(0xFF1E293B),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // 4. Language-Specific Font Mapping (Telugu, Hindi, etc.)
                    Text(
                        text = "Language-Specific Default Fonts:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF334155)
                    )
                    listOf(
                        "English" to listOf("Inter", "Poppins", "Roboto", "Lato"),
                        "Telugu" to listOf("Noto Sans Telugu", "Noto Serif Telugu"),
                        "Hindi" to listOf("Noto Sans Devanagari", "Roboto")
                    ).forEach { (lang, options) ->
                        val currentFont = typographyConfig.languageFonts[lang] ?: options.first()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(lang, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF475569))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(options) { opt ->
                                    val isSelected = currentFont == opt
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isSelected) Color(0xFF7C3AED) else Color(0xFFF1F5F9),
                                        modifier = Modifier.clickable {
                                            val map = typographyConfig.languageFonts.toMutableMap()
                                            map[lang] = opt
                                            typographyConfig = typographyConfig.copy(languageFonts = map)
                                        }
                                    ) {
                                        Text(
                                            text = opt,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else Color(0xFF334155),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Live Preview
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFF9F0),
                        border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            val fontFam = com.example.util.TypographyStudioManager.resolveFontFamily(typographyConfig.fontFamily)
                            Text(
                                text = "Admin Live Preview (${typographyConfig.fontFamily})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF45216B)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "భారత రాజ్యాంగం మరియు రాజకీయ వ్యవస్థ • Indian Polity & Constitution",
                                fontFamily = fontFam,
                                fontSize = 14.sp,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "Which Article guarantees equality before law? అధికరణం 14 చట్టం ముందు సమానత్వాన్ని కల్పిస్తుంది.",
                                fontFamily = fontFam,
                                fontSize = 12.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }
            }
        }

        // Action Buttons (Shared across both sub-tabs)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { resetConfig() },
                    modifier = Modifier.weight(0.9f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    border = BorderStroke(1.2.dp, Color(0xFF9F1239)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFFCECEF),
                        contentColor = Color(0xFF9F1239)
                    )
                ) {
                    Text("Reset Defaults", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { saveConfig() },
                    modifier = Modifier.weight(1.35f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0F766E),
                        contentColor = Color(0xFFFFFDF7)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save & Sync", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
