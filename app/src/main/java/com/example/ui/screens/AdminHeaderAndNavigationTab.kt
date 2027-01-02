package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.LoginHeaderConfigModel
import com.example.model.TargetScopeType
import com.example.model.TopBarConfig
import com.example.ui.components.AppTargetSelector
import com.example.ui.components.UploadImageType
import com.example.ui.components.rememberAdminImageCropPicker
import com.example.util.AdminUnsavedChangesRegistry
import com.example.util.FirebaseSyncManager
import com.example.util.ImageStorageManager
import com.example.util.TenantAuthManager
import kotlinx.coroutines.launch

/**
 * Header & Navigation — Advanced Customization Studio
 * Unifies Home Screen Header customization and Login Screen customization
 * with independent per-app / multi-app / all-apps targeting, live previews,
 * and Preview -> Apply -> Reset workflows synced to Firestore.
 */
@Composable
fun AdminHeaderAndNavigationTab(
    initialStudioTab: Int = 0
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allApps = SampleData.appsListState
    val activeApp = SampleData.getActiveApp()

    // Studio Mode: 0 = Home Screen Header, 1 = Login Screen
    var selectedStudioTab by remember(initialStudioTab) { mutableIntStateOf(initialStudioTab.coerceIn(0, 1)) }

    // Per-App / Multi-App / All-Apps Target Scope
    var targetScope by remember { mutableStateOf(TargetScopeType.SINGLE_APP) }
    var selectedAppIds by remember(activeApp.id) { mutableStateOf(listOf(activeApp.id)) }

    // Resolve the app currently being previewed / edited as baseline
    val previewApp = remember(allApps, selectedAppIds, targetScope, activeApp) {
        val candidateId = when (targetScope) {
            TargetScopeType.SINGLE_APP -> selectedAppIds.firstOrNull() ?: activeApp.id
            TargetScopeType.SELECT_APPS -> selectedAppIds.firstOrNull() ?: activeApp.id
            TargetScopeType.ALL_APPS -> activeApp.id
        }
        val cleanCandidate = TenantAuthManager.normalizeInternalAppId(candidateId)
        allApps.find {
            it.id == candidateId || TenantAuthManager.normalizeInternalAppId(it.id) == cleanCandidate
        } ?: activeApp
    }

    val baselineTopBar = remember(previewApp.id, SampleData.topBarConfigState.value, SampleData.appTopBarConfigsState[previewApp.id]) {
        SampleData.getTopBarConfigForApp(previewApp.id)
    }
    val baselineLoginConfig = remember(previewApp.id, SampleData.loginHeaderConfigState.value, SampleData.appLoginHeaderConfigsState[previewApp.id]) {
        SampleData.getLoginHeaderConfigForApp(previewApp.id)
    }

    val topBarDrafts = remember { mutableStateMapOf<String, TopBarConfig>() }
    val loginDrafts = remember { mutableStateMapOf<String, LoginHeaderConfigModel>() }

    var topBarConfig by remember(previewApp.id) {
        mutableStateOf(topBarDrafts[previewApp.id] ?: baselineTopBar)
    }
    var loginConfig by remember(previewApp.id) {
        mutableStateOf(loginDrafts[previewApp.id] ?: baselineLoginConfig)
    }

    var isSaving by remember { mutableStateOf(false) }
    var isUploadingImage by remember { mutableStateOf(false) }

    val hasUnsavedChanges = (topBarConfig != baselineTopBar) || (loginConfig != baselineLoginConfig)
    LaunchedEffect(hasUnsavedChanges) {
        AdminUnsavedChangesRegistry.setDirty(10, hasUnsavedChanges)
    }
    DisposableEffect(Unit) {
        onDispose { AdminUnsavedChangesRegistry.clearDirty(10) }
    }

    // Play-policy-compliant Photo Picker + Crop Editor launchers
    val pickHeaderBgImage = rememberAdminImageCropPicker(spec = UploadImageType.HEADER_BANNER) { croppedUri ->
        coroutineScope.launch {
            isUploadingImage = true
            try {
                val uploadedUrl = ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "top_bar_bg",
                    awaitCloudSync = true,
                    appId = previewApp.id
                )
                if (uploadedUrl.isNotBlank()) {
                    val updated = topBarConfig.copy(
                        backgroundType = "IMAGE",
                        backgroundImageUrl = uploadedUrl,
                        useCustomStyling = true
                    )
                    topBarConfig = updated
                    topBarDrafts[previewApp.id] = updated
                    Toast.makeText(context, "Header banner uploaded. Tap Apply to publish.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isUploadingImage = false
            }
        }
    }

    val pickLoginBgImage = rememberAdminImageCropPicker(spec = UploadImageType.APP_WALLPAPER) { croppedUri ->
        coroutineScope.launch {
            isUploadingImage = true
            try {
                val uploadedUrl = ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "login_screen_bg",
                    awaitCloudSync = true,
                    appId = previewApp.id
                )
                if (uploadedUrl.isNotBlank()) {
                    val updated = loginConfig.copy(
                        screenBgType = "IMAGE",
                        screenBgImageUrl = uploadedUrl,
                        useCustomStyling = true
                    )
                    loginConfig = updated
                    loginDrafts[previewApp.id] = updated
                    Toast.makeText(context, "Login background uploaded. Tap Apply to publish.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isUploadingImage = false
            }
        }
    }

    val pickLoginLogoImage = rememberAdminImageCropPicker(spec = UploadImageType.MENU_FEATURE_IMAGE) { croppedUri ->
        coroutineScope.launch {
            isUploadingImage = true
            try {
                val uploadedUrl = ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "login_logo",
                    awaitCloudSync = true,
                    appId = previewApp.id
                )
                if (uploadedUrl.isNotBlank()) {
                    val updated = loginConfig.copy(
                        logoImageUrl = uploadedUrl,
                        isLogoEnabled = true,
                        useCustomStyling = true
                    )
                    loginConfig = updated
                    loginDrafts[previewApp.id] = updated
                    Toast.makeText(context, "Login logo uploaded. Tap Apply to publish.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isUploadingImage = false
            }
        }
    }

    fun resolveTargetAppIds(): List<String> = when (targetScope) {
        TargetScopeType.ALL_APPS -> allApps.map { it.id }
        TargetScopeType.SINGLE_APP -> listOf(selectedAppIds.firstOrNull() ?: previewApp.id)
        TargetScopeType.SELECT_APPS -> selectedAppIds.filter { it != "ALL" }.distinct()
    }

    val resolvedTargets = resolveTargetAppIds()
    val applyButtonLabel = when (targetScope) {
        TargetScopeType.ALL_APPS -> "Apply to All Apps (${allApps.size})"
        TargetScopeType.SINGLE_APP -> "Apply to ${previewApp.code.ifBlank { previewApp.name }}"
        TargetScopeType.SELECT_APPS -> "Apply to ${resolvedTargets.size} App${if (resolvedTargets.size == 1) "" else "s"}"
    }

    fun applyCurrentStudioConfig() {
        val targets = resolveTargetAppIds()
        if (targets.isEmpty()) {
            Toast.makeText(context, "Select at least one target app before applying.", Toast.LENGTH_SHORT).show()
            return
        }
        isSaving = true
        if (selectedStudioTab == 0) {
            SampleData.updateTopBarConfig(
                config = topBarConfig,
                scope = targetScope,
                selectedAppIds = targets
            )
            FirebaseSyncManager.syncTopBarConfigsForTargetApps(
                targetAppIds = targets,
                config = topBarConfig,
                onSuccess = {
                    isSaving = false
                    topBarDrafts.remove(previewApp.id)
                    AdminUnsavedChangesRegistry.clearDirty(10)
                    Toast.makeText(context, "Home Header applied & synced to ${targets.size} app(s).", Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    isSaving = false
                    Toast.makeText(context, "Saved locally; cloud sync notice: ${err.message}", Toast.LENGTH_LONG).show()
                }
            )
        } else {
            SampleData.updateLoginHeaderConfig(
                config = loginConfig,
                scope = targetScope,
                selectedAppIds = targets
            )
            FirebaseSyncManager.syncLoginHeaderConfigsForTargetApps(
                targetAppIds = targets,
                config = loginConfig,
                onSuccess = {
                    isSaving = false
                    loginDrafts.remove(previewApp.id)
                    AdminUnsavedChangesRegistry.clearDirty(10)
                    Toast.makeText(context, "Login Screen applied & synced to ${targets.size} app(s).", Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    isSaving = false
                    Toast.makeText(context, "Saved locally; cloud sync notice: ${err.message}", Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    fun resetCurrentStudioConfig() {
        val targets = resolveTargetAppIds()
        if (targets.isEmpty()) {
            Toast.makeText(context, "Select at least one target app to reset.", Toast.LENGTH_SHORT).show()
            return
        }
        isSaving = true
        if (selectedStudioTab == 0) {
            val defaultTopBar = TopBarConfig()
            topBarConfig = defaultTopBar
            topBarDrafts.remove(previewApp.id)
            SampleData.resetTopBarConfig(
                scope = targetScope,
                targetAppId = targets.first(),
                selectedAppIds = targets
            )
            FirebaseSyncManager.syncTopBarConfigsForTargetApps(
                targetAppIds = targets,
                config = defaultTopBar,
                onSuccess = {
                    isSaving = false
                    AdminUnsavedChangesRegistry.clearDirty(10)
                    Toast.makeText(context, "Home Header reset to default for ${targets.size} app(s).", Toast.LENGTH_SHORT).show()
                },
                onFailure = {
                    isSaving = false
                    Toast.makeText(context, "Home Header reset locally.", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            val defaultLogin = LoginHeaderConfigModel()
            loginConfig = defaultLogin
            loginDrafts.remove(previewApp.id)
            SampleData.resetLoginHeaderConfig(
                scope = targetScope,
                targetAppId = targets.first(),
                selectedAppIds = targets
            )
            FirebaseSyncManager.syncLoginHeaderConfigsForTargetApps(
                targetAppIds = targets,
                config = defaultLogin,
                onSuccess = {
                    isSaving = false
                    AdminUnsavedChangesRegistry.clearDirty(10)
                    Toast.makeText(context, "Login Screen reset to default for ${targets.size} app(s).", Toast.LENGTH_SHORT).show()
                },
                onFailure = {
                    isSaving = false
                    Toast.makeText(context, "Login Screen reset locally.", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF6EE)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // COMPACT PASTEL STUDIO BANNER
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEFE2)),
                border = BorderStroke(1.dp, Color(0xFFF3C69F)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFDD9BD)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF9A4612),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Header & Navigation Studio",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF3E1F0D),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Per-app Home Header & Login Screen customization",
                            fontSize = 11.sp,
                            color = Color(0xFF6B442A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasUnsavedChanges) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFDECF0),
                            border = BorderStroke(1.dp, Color(0xFFF2BFD0))
                        ) {
                            Text(
                                text = "Unsaved",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFBE185D),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // PER-APP / MULTI-APP / ALL-APPS SELECTOR
        item {
            AppTargetSelector(
                scope = targetScope,
                selectedAppIds = selectedAppIds,
                onScopeChange = { newScope ->
                    targetScope = newScope
                    when (newScope) {
                        TargetScopeType.ALL_APPS -> selectedAppIds = allApps.map { it.id }
                        TargetScopeType.SINGLE_APP -> {
                            val first = selectedAppIds.firstOrNull { it != "ALL" } ?: activeApp.id
                            selectedAppIds = listOf(first)
                        }
                        TargetScopeType.SELECT_APPS -> {
                            selectedAppIds = selectedAppIds.filter { it != "ALL" }
                        }
                    }
                },
                onAppToggled = { appId, checked ->
                    selectedAppIds = if (checked) {
                        (selectedAppIds + appId).distinct()
                    } else {
                        selectedAppIds.filterNot { it == appId }
                    }
                },
                onSelectAll = { selectedAppIds = allApps.map { it.id } },
                onDeselectAll = { selectedAppIds = emptyList() },
                onSingleAppSelected = { appId ->
                    selectedAppIds = listOf(appId)
                },
                title = "Target Application Scope",
                subtitle = "Apply Header & Login styling to one, multiple, or all apps"
            )
        }

        // STUDIO MODE SWITCHER (Home Screen Header | Login Screen)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val modes = listOf(
                    Triple(0, "Home Screen Header", Icons.Default.ViewAgenda),
                    Triple(1, "Login Screen", Icons.Default.Login)
                )
                modes.forEach { (idx, label, icon) ->
                    val selected = selectedStudioTab == idx
                    val activeBg = if (idx == 0) Color(0xFFD9F2E6) else Color(0xFFEDE7FA)
                    val activeBorder = if (idx == 0) Color(0xFF0F766E) else Color(0xFF6D28D9)
                    val activeContent = if (idx == 0) Color(0xFF0A4F47) else Color(0xFF4C1D95)
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (selected) activeBg else Color(0xFFFAF3E6),
                        border = BorderStroke(
                            if (selected) 1.4.dp else 1.dp,
                            if (selected) activeBorder else Color(0xFFDFD2BC)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag("header_studio_mode_$idx")
                            .clickable { selectedStudioTab = idx }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) activeContent else Color(0xFF57534E),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) activeContent else Color(0xFF44403C),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // ACTIVE STUDIO PANEL
        item {
            if (selectedStudioTab == 0) {
                AdminHomeHeaderStudioPanel(
                    config = topBarConfig,
                    previewApp = previewApp,
                    onConfigChange = { updated ->
                        topBarConfig = updated
                        topBarDrafts[previewApp.id] = updated
                    },
                    onUploadHeaderImage = { pickHeaderBgImage() },
                    isUploadingImage = isUploadingImage
                )
            } else {
                AdminLoginScreenStudioPanel(
                    config = loginConfig,
                    previewApp = previewApp,
                    onConfigChange = { updated ->
                        loginConfig = updated
                        loginDrafts[previewApp.id] = updated
                    },
                    onUploadScreenBgImage = { pickLoginBgImage() },
                    onUploadLogoImage = { pickLoginLogoImage() },
                    isUploadingImage = isUploadingImage
                )
            }
        }

        // APPLY & RESET ACTION BAR
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE4F4F0)),
                border = BorderStroke(1.dp, Color(0xFFADD9CE)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { resetCurrentStudioConfig() },
                        enabled = !isSaving && resolvedTargets.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFBE185D)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFFDECF0),
                            contentColor = Color(0xFFBE185D)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 44.dp).testTag("header_studio_reset_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Reset",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = { applyCurrentStudioConfig() },
                        enabled = !isSaving && resolvedTargets.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0F766E),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("header_studio_apply_button")
                    ) {
                        if (isSaving) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Applying header studio"
                            )
                        } else {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSaving) "Syncing..." else applyButtonLabel,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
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
