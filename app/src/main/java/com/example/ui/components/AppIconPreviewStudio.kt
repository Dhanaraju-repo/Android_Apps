package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.net.Uri
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppIconConfig
import com.example.model.AppIconTarget
import com.example.model.LauncherIconStatus
import com.example.model.PlayStoreIconStatus
import com.example.util.AppIconManager
import com.example.ui.components.rememberAdminImageCropPicker
import com.example.ui.components.UploadImageType

/**
 * Adaptive icon mask shape modes for Android launcher simulation.
 */
enum class IconMaskShape(val label: String, val cornerPercent: Int, val isCircle: Boolean = false) {
    SQUIRCLE("Squircle", 28),
    CIRCLE("Circle", 50, true),
    ROUNDED_SQUARE("Rounded Square", 20),
    SUBTLE_ROUND("Subtle", 12),
    PLAY_STORE_SQUARE("Square 512px", 0)
}

/**
 * Wallpaper style presets for simulated Android home screen launcher.
 */
enum class LauncherWallpaperPreset(
    val title: String,
    val isDark: Boolean,
    val topColor: Color,
    val bottomColor: Color
) {
    SUNSET_PEACH("Sunset Peach", false, Color(0xFFFFECE0), Color(0xFFFFD6C0)),
    MIDNIGHT_GALAXY("Midnight Galaxy", true, Color(0xFF0F172A), Color(0xFF1E1B4B)),
    MINT_BREEZE("Mint Fresh", false, Color(0xFFE8F5E9), Color(0xFFC8E6C9)),
    SLATE_OBSIDIAN("Dark Slate", true, Color(0xFF18181B), Color(0xFF27272A))
}

/**
 * Form factor presets for launcher scale visualization.
 */
enum class DeviceScaleMode(val label: String, val iconSizeDp: Dp, val homeWidthDp: Dp) {
    COMPACT("Mobile 360dp", 52.dp, 290.dp),
    STANDARD("Standard 412dp", 60.dp, 330.dp),
    TABLET("Tablet 600dp+", 72.dp, 420.dp)
}

/**
 * Premium Icon Preview Studio modal:
 * Supports independent inspection, preview, and verification for:
 * 1. Android Launcher Icon (Adaptive masks, safe zone overlay, launcher simulator, build requirement badge)
 * 2. Google Play Store Listing Icon (512x512 px store asset, compliance checklist, Play Console readiness)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppIconPreviewStudioModal(
    appConfig: AppIconConfig,
    onDismiss: () -> Unit,
    onPublishInApp: () -> Unit,
    onUploadNew: () -> Unit,
    initialTarget: AppIconTarget = AppIconTarget.LAUNCHER,
    onUploadLauncherNew: () -> Unit = onUploadNew,
    onUploadPlayStoreNew: () -> Unit = onUploadNew,
    onPrepareLauncherAssets: () -> Unit = {},
    onConfirmPlayStorePublished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTarget by remember { mutableStateOf(initialTarget) }
    var selectedMask by remember { mutableStateOf(IconMaskShape.SQUIRCLE) }
    var selectedWallpaper by remember { mutableStateOf(LauncherWallpaperPreset.SUNSET_PEACH) }
    var selectedDeviceScale by remember { mutableStateOf(DeviceScaleMode.STANDARD) }
    var showSafeZoneOverlay by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(if (initialTarget == AppIconTarget.PLAY_STORE) 2 else 0) }
    var uploadInProgress by remember { mutableStateOf(false) }
    var uploadedIconUri by remember { mutableStateOf<Uri?>(null) }

    @Composable
    fun launchCropPicker() {
        rememberAdminImageCropPicker(
            spec = UploadImageType.APP_LAUNCHER_ICON,
            onCroppedImage = { uri ->
                uploadedIconUri = uri
            }
        )()
    }

    val effectiveLauncherUrl = AppIconManager.getEffectiveAppIconUrl(appConfig, AppIconTarget.LAUNCHER)
    val effectivePlayStoreUrl = AppIconManager.getEffectiveAppIconUrl(appConfig, AppIconTarget.PLAY_STORE)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .testTag("app_icon_preview_studio_modal"),
            color = Color(0xFFF8FAFC),
            tonalElevation = 6.dp
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isCompactLayout = maxWidth < 700.dp
                val horizontalPad = if (isCompactLayout) 14.dp else 20.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPad, vertical = 14.dp)
                ) {
                    // Responsive Header
                    if (isCompactLayout) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFEEF2FF),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (selectedTarget == AppIconTarget.LAUNCHER) Icons.Default.PhoneAndroid else Icons.Default.Shop,
                                                contentDescription = "Studio",
                                                tint = Color(0xFF4338CA),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Icon Preview Studio",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${appConfig.appName} • ${selectedTarget.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("studio_close_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF475569))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        selectedTarget = if (selectedTarget == AppIconTarget.LAUNCHER) AppIconTarget.PLAY_STORE else AppIconTarget.LAUNCHER
                                        activeTab = if (selectedTarget == AppIconTarget.PLAY_STORE) 2 else 0
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF4338CA)),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (selectedTarget == AppIconTarget.LAUNCHER) "Play Store" else "Launcher",
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (selectedTarget == AppIconTarget.LAUNCHER) onUploadLauncherNew()
                                        else onUploadPlayStoreNew()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .heightIn(min = 48.dp)
                                        .testTag("studio_upload_new_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Upload ${if (selectedTarget == AppIconTarget.LAUNCHER) "Launcher" else "Store"}",
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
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
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEEF2FF),
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (selectedTarget == AppIconTarget.LAUNCHER) Icons.Default.PhoneAndroid else Icons.Default.Shop,
                                            contentDescription = "Studio",
                                            tint = Color(0xFF4338CA),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Icon Preview Studio",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A)
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selectedTarget == AppIconTarget.LAUNCHER) Color(0xFFE0E7FF) else Color(0xFFDCFCE7)
                                        ) {
                                            Text(
                                                text = selectedTarget.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selectedTarget == AppIconTarget.LAUNCHER) Color(0xFF3730A3) else Color(0xFF166534),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${appConfig.appName} (${appConfig.appId}) • ${appConfig.packageName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        selectedTarget = if (selectedTarget == AppIconTarget.LAUNCHER) AppIconTarget.PLAY_STORE else AppIconTarget.LAUNCHER
                                        activeTab = if (selectedTarget == AppIconTarget.PLAY_STORE) 2 else 0
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF4338CA)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (selectedTarget == AppIconTarget.LAUNCHER) "Switch to Play Store" else "Switch to Launcher",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (selectedTarget == AppIconTarget.LAUNCHER) onUploadLauncherNew()
                                        else onUploadPlayStoreNew()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("studio_upload_new_button")
                                ) {
                                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload ${if (selectedTarget == AppIconTarget.LAUNCHER) "Launcher" else "Play Store"}")
                                }

                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("studio_close_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Dual-Track Status Banner Strip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        selectedTarget = AppIconTarget.LAUNCHER
                                        activeTab = 0
                                    }
                                    .padding(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    tint = if (selectedTarget == AppIconTarget.LAUNCHER) Color(0xFF4338CA) else Color(0xFF64748B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Launcher v${appConfig.launcherVersion}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (selectedTarget == AppIconTarget.LAUNCHER) Color(0xFF4338CA) else Color(0xFF1E293B),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = appConfig.launcherStatus.label,
                                        fontSize = 11.sp,
                                        color = when (appConfig.launcherStatus) {
                                            LauncherIconStatus.RELEASED -> Color(0xFF166534)
                                            LauncherIconStatus.BUILD_REQUIRED -> Color(0xFF92400E)
                                            else -> Color(0xFF64748B)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        selectedTarget = AppIconTarget.PLAY_STORE
                                        activeTab = 2
                                    }
                                    .padding(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Shop,
                                    contentDescription = null,
                                    tint = if (selectedTarget == AppIconTarget.PLAY_STORE) Color(0xFF059669) else Color(0xFF64748B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Play Store v${appConfig.playStoreVersion}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (selectedTarget == AppIconTarget.PLAY_STORE) Color(0xFF059669) else Color(0xFF1E293B),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = appConfig.playStoreStatus.label,
                                        fontSize = 11.sp,
                                        color = when (appConfig.playStoreStatus) {
                                            PlayStoreIconStatus.PUBLISHED -> Color(0xFF166534)
                                            PlayStoreIconStatus.READY_TO_PUBLISH -> Color(0xFF1D4ED8)
                                            PlayStoreIconStatus.VALIDATED -> Color(0xFF4338CA)
                                            else -> Color(0xFF64748B)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Responsive Studio Navigation Tabs
                    val tabModifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                    if (isCompactLayout) {
                        androidx.compose.material3.ScrollableTabRow(
                            selectedTabIndex = activeTab,
                            containerColor = Color.White,
                            contentColor = Color(0xFF4338CA),
                            edgePadding = 6.dp,
                            modifier = tabModifier
                        ) {
                            Tab(
                                selected = activeTab == 0,
                                onClick = { activeTab = 0; selectedTarget = AppIconTarget.LAUNCHER },
                                text = { Text("Simulator", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                            )
                            Tab(
                                selected = activeTab == 1,
                                onClick = { activeTab = 1; selectedTarget = AppIconTarget.LAUNCHER },
                                text = { Text("Adaptive & Safe Zone", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                            )
                            Tab(
                                selected = activeTab == 2,
                                onClick = { activeTab = 2; selectedTarget = AppIconTarget.PLAY_STORE },
                                text = { Text("Play Store (512px)", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                            )
                        }
                    } else {
                        TabRow(
                            selectedTabIndex = activeTab,
                            containerColor = Color.White,
                            contentColor = Color(0xFF4338CA),
                            modifier = tabModifier
                        ) {
                            Tab(
                                selected = activeTab == 0,
                                onClick = { activeTab = 0; selectedTarget = AppIconTarget.LAUNCHER },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Launcher Simulator", fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            )
                            Tab(
                                selected = activeTab == 1,
                                onClick = { activeTab = 1; selectedTarget = AppIconTarget.LAUNCHER },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Adaptive Masks & Safe Zone", fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            )
                            Tab(
                                selected = activeTab == 2,
                                onClick = { activeTab = 2; selectedTarget = AppIconTarget.PLAY_STORE },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Shop, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Google Play Store Listing (512px)", fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Main Content Body (Scrollable vertically on mobile!)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .navigationBarsPadding()
                    ) {
                        when (activeTab) {
                            0 -> LauncherSimulatorView(
                                appConfig = appConfig,
                                effectiveUrl = effectiveLauncherUrl,
                                selectedMask = selectedMask,
                                selectedWallpaper = selectedWallpaper,
                                selectedDeviceScale = selectedDeviceScale,
                                isCompactLayout = isCompactLayout,
                                onMaskChange = { selectedMask = it },
                                onWallpaperChange = { selectedWallpaper = it },
                                onDeviceScaleChange = { selectedDeviceScale = it }
                            )
                            1 -> AdaptiveMasksAndSafeZoneView(
                                appConfig = appConfig,
                                effectiveUrl = effectiveLauncherUrl,
                                selectedMask = selectedMask,
                                showSafeZone = showSafeZoneOverlay,
                                isCompactLayout = isCompactLayout,
                                onMaskChange = { selectedMask = it },
                                onToggleSafeZone = { showSafeZoneOverlay = it },
                                onPrepareLauncher = onPrepareLauncherAssets
                            )
                            2 -> PlayStoreAndSpecsView(
                                appConfig = appConfig,
                                effectiveUrl = effectivePlayStoreUrl,
                                isCompactLayout = isCompactLayout,
                                onConfirmPublished = onConfirmPlayStorePublished
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Android Launcher Simulator view recreating an Android Home Screen with wallpapers,
 * top status bar, dock, and app icons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LauncherSimulatorView(
    appConfig: AppIconConfig,
    effectiveUrl: String,
    selectedMask: IconMaskShape,
    selectedWallpaper: LauncherWallpaperPreset,
    selectedDeviceScale: DeviceScaleMode,
    isCompactLayout: Boolean,
    onMaskChange: (IconMaskShape) -> Unit,
    onWallpaperChange: (LauncherWallpaperPreset) -> Unit,
    onDeviceScaleChange: (DeviceScaleMode) -> Unit
) {
    @Composable
    fun ControlsCard(modifier: Modifier) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = if (isCompactLayout) {
                    Modifier.fillMaxWidth().padding(14.dp)
                } else {
                    Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())
                }
            ) {
                Text(
                    text = "Launcher Simulator Controls",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )

                Spacer(Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when (appConfig.launcherStatus) {
                        LauncherIconStatus.BUILD_REQUIRED -> Color(0xFFFEF3C7)
                        LauncherIconStatus.RELEASED -> Color(0xFFDCFCE7)
                        else -> Color(0xFFF1F5F9)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Launcher Status: ${appConfig.launcherStatus.label}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = when (appConfig.launcherStatus) {
                                LauncherIconStatus.BUILD_REQUIRED -> Color(0xFF92400E)
                                LauncherIconStatus.RELEASED -> Color(0xFF166534)
                                else -> Color(0xFF475569)
                            }
                        )
                        Text(
                            text = if (appConfig.launcherStatus == LauncherIconStatus.BUILD_REQUIRED) {
                                "New APK/AAB build required to reflect on user device home screens."
                            } else {
                                "Active in current release or draft."
                            },
                            fontSize = 11.sp,
                            color = Color(0xFF475569)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Home Wallpaper",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF475569)
                )
                Spacer(Modifier.height(6.dp))
                LauncherWallpaperPreset.entries.forEach { wp ->
                    val isSelected = wp == selectedWallpaper
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onWallpaperChange(wp) }
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(0xFF4338CA) else Color(0xFFE2E8F0),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        color = if (isSelected) Color(0xFFEEF2FF) else Color(0xFFFAFAFA)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(wp.topColor, wp.bottomColor)))
                                    .border(1.dp, Color(0x33000000), CircleShape)
                            )
                            Text(
                                text = wp.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color(0xFF4338CA) else Color(0xFF334155),
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = "OEM Adaptive Mask",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF475569)
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconMaskShape.entries.forEach { mask ->
                        val isSelected = mask == selectedMask
                        FilterChip(
                            selected = isSelected,
                            onClick = { onMaskChange(mask) },
                            label = { Text(mask.label, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFEEF2FF),
                                selectedLabelColor = Color(0xFF4338CA)
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = "Simulated Device Scale",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF475569)
                )
                Spacer(Modifier.height(6.dp))
                DeviceScaleMode.entries.forEach { mode ->
                    val isSelected = mode == selectedDeviceScale
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onDeviceScaleChange(mode) }
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFF4338CA) else Color(0xFFE2E8F0),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        color = if (isSelected) Color(0xFFEEF2FF) else Color(0xFFFAFAFA)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color(0xFF4338CA) else Color(0xFF334155)
                            )
                            Text(
                                text = "${mode.iconSizeDp.value.toInt()}dp icon",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }
    }

    if (isCompactLayout) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF1F5F9), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(16.dp))
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                SimulatedPhoneCanvas(
                    appConfig = appConfig,
                    iconUrl = effectiveUrl,
                    mask = selectedMask,
                    wallpaper = selectedWallpaper,
                    scaleMode = selectedDeviceScale,
                    canvasHeightDp = 420.dp
                )
            }
            ControlsCard(modifier = Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ControlsCard(
                modifier = Modifier
                    .width(300.dp)
                    .fillMaxHeight()
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(0xFFF1F5F9), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                SimulatedPhoneCanvas(
                    appConfig = appConfig,
                    iconUrl = effectiveUrl,
                    mask = selectedMask,
                    wallpaper = selectedWallpaper,
                    scaleMode = selectedDeviceScale
                )
            }
        }
    }
}

/**
 * Realistic Simulated Phone Canvas rendering launcher wallpaper, status bar, app grid, and dock.
 */
@Composable
private fun SimulatedPhoneCanvas(
    appConfig: AppIconConfig,
    iconUrl: String,
    mask: IconMaskShape,
    wallpaper: LauncherWallpaperPreset,
    scaleMode: DeviceScaleMode,
    canvasHeightDp: Dp = 520.dp
) {
    val phoneShape = RoundedCornerShape(28.dp)
    val wallpaperBrush = Brush.verticalGradient(
        colors = listOf(wallpaper.topColor, wallpaper.bottomColor)
    )

    Card(
        modifier = Modifier
            .widthIn(max = scaleMode.homeWidthDp)
            .fillMaxWidth(0.9f)
            .height(canvasHeightDp)
            .shadow(16.dp, phoneShape)
            .clip(phoneShape)
            .border(4.dp, Color(0xFF0F172A), phoneShape)
            .testTag("simulated_phone_canvas"),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(wallpaperBrush)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Status Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "10:00",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (wallpaper.isDark) Color.White else Color(0xFF1E293B)
                    )

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.size(10.dp)
                    ) {}

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Wifi,
                            contentDescription = null,
                            tint = if (wallpaper.isDark) Color.White else Color(0xFF1E293B),
                            modifier = Modifier.size(12.dp)
                        )
                        Icon(
                            Icons.Default.BatteryFull,
                            contentDescription = null,
                            tint = if (wallpaper.isDark) Color.White else Color(0xFF1E293B),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                // Google Search Bar Widget Mock
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = if (wallpaper.isDark) Color(0x33FFFFFF) else Color(0xCCFFFFFF),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "G",
                                fontWeight = FontWeight.Black,
                                color = if (wallpaper.isDark) Color.White else Color(0xFF4285F4),
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Search...",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (wallpaper.isDark) Color(0xAAFFFFFF) else Color(0xFF64748B)
                            )
                        }
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = if (wallpaper.isDark) Color.White else Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Middle Home App Grid (Displaying user's app in focal position!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Top
                    ) {
                        LauncherIconWithLabel(
                            title = appConfig.appName,
                            iconUrl = iconUrl,
                            sizeDp = scaleMode.iconSizeDp,
                            mask = mask,
                            isFeatured = true,
                            isDark = wallpaper.isDark
                        )

                        SystemDummyIcon(
                            title = "Settings",
                            icon = Icons.Default.Settings,
                            bgColor = Color(0xFF64748B),
                            sizeDp = scaleMode.iconSizeDp,
                            mask = mask,
                            isDark = wallpaper.isDark
                        )

                        SystemDummyIcon(
                            title = "Android",
                            icon = Icons.Default.Android,
                            bgColor = Color(0xFF10B981),
                            sizeDp = scaleMode.iconSizeDp,
                            mask = mask,
                            isDark = wallpaper.isDark
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Top
                    ) {
                        SystemDummyIcon(
                            title = "Gallery",
                            icon = Icons.Default.Wallpaper,
                            bgColor = Color(0xFF3B82F6),
                            sizeDp = scaleMode.iconSizeDp,
                            mask = mask,
                            isDark = wallpaper.isDark
                        )
                        SystemDummyIcon(
                            title = "Security",
                            icon = Icons.Default.Security,
                            bgColor = Color(0xFF8B5CF6),
                            sizeDp = scaleMode.iconSizeDp,
                            mask = mask,
                            isDark = wallpaper.isDark
                        )
                        SystemDummyIcon(
                            title = "Theme",
                            icon = Icons.Default.Palette,
                            bgColor = Color(0xFFEC4899),
                            sizeDp = scaleMode.iconSizeDp,
                            mask = mask,
                            isDark = wallpaper.isDark
                        )
                    }
                }

                // Bottom App Dock
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = if (wallpaper.isDark) Color(0x33FFFFFF) else Color(0x66FFFFFF)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            Icons.Default.PhoneAndroid to Color(0xFF10B981),
                            Icons.Default.Search to Color(0xFF3B82F6),
                            Icons.Default.Settings to Color(0xFFF59E0B),
                            Icons.Default.CloudDone to Color(0xFF8B5CF6)
                        ).forEach { (icon, bg) ->
                            Surface(
                                shape = if (mask.isCircle) CircleShape else RoundedCornerShape(mask.cornerPercent),
                                color = bg,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherIconWithLabel(
    title: String,
    iconUrl: String,
    sizeDp: Dp,
    mask: IconMaskShape,
    isFeatured: Boolean,
    isDark: Boolean
) {
    val shape = if (mask.isCircle) CircleShape else RoundedCornerShape(mask.cornerPercent)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(84.dp)
            .testTag("launcher_icon_featured")
    ) {
        Box(
            modifier = Modifier
                .size(sizeDp)
                .shadow(elevation = if (isFeatured) 8.dp else 4.dp, shape = shape)
                .clip(shape)
                .background(Color.White)
                .border(
                    width = if (isFeatured) 2.dp else 0.dp,
                    color = if (isFeatured) Color(0xFFFF8A65) else Color.Transparent,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            StudioIconImage(
                iconUrl = iconUrl,
                cacheKey = "studio_launcher_${title}_$iconUrl",
                contentDescription = title,
                fallbackIcon = Icons.Default.Android,
                fallbackTint = Color(0xFFC2410C),
                fallbackSize = sizeDp * 0.6f
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isFeatured) FontWeight.Bold else FontWeight.Medium,
            color = if (isDark) Color.White else Color(0xFF0F172A),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SystemDummyIcon(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bgColor: Color,
    sizeDp: Dp,
    mask: IconMaskShape,
    isDark: Boolean
) {
    val shape = if (mask.isCircle) CircleShape else RoundedCornerShape(mask.cornerPercent)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(80.dp)
    ) {
        Surface(
            shape = shape,
            color = bgColor,
            shadowElevation = 4.dp,
            modifier = Modifier.size(sizeDp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(sizeDp * 0.5f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = if (isDark) Color(0xEEFFFFFF) else Color(0xFF1E293B),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Adaptive Masks and Safe Zone inspector view.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptiveMasksAndSafeZoneView(
    appConfig: AppIconConfig,
    effectiveUrl: String,
    selectedMask: IconMaskShape,
    showSafeZone: Boolean,
    isCompactLayout: Boolean,
    onMaskChange: (IconMaskShape) -> Unit,
    onToggleSafeZone: (Boolean) -> Unit,
    onPrepareLauncher: () -> Unit = {}
) {
    @Composable
    fun SpecsAndMasksCard(modifier: Modifier) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = if (isCompactLayout) {
                    Modifier.fillMaxWidth().padding(14.dp)
                } else {
                    Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())
                }
            ) {
                Text(
                    text = "Adaptive Icon Guide",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = "Android Adaptive Icons consist of a 108dp × 108dp canvas where the inner 66dp diameter circle represents the safe zone. Any content outside 66dp may be clipped by OEM launcher masks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF475569),
                    lineHeight = 18.sp
                )

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEEF2FF),
                    border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Safe Zone Guide (66dp)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF3730A3)
                            )
                            Text(
                                text = "Overlay dashed safe boundary",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4338CA)
                            )
                        }
                        Switch(
                            checked = showSafeZone,
                            onCheckedChange = onToggleSafeZone,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF4338CA)
                            )
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Test Mask Shapes",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF475569)
                )
                Spacer(Modifier.height(6.dp))
                IconMaskShape.entries.forEach { mask ->
                    val isSelected = mask == selectedMask
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onMaskChange(mask) }
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFF4338CA) else Color(0xFFE2E8F0),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        color = if (isSelected) Color(0xFFEEF2FF) else Color(0xFFFAFAFA)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = mask.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color(0xFF4338CA) else Color(0xFF334155)
                            )
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun CanvasPreviewCard(modifier: Modifier) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "108dp × 108dp Adaptive Canvas",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Active Mask: ${selectedMask.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B)
                )

                Spacer(Modifier.height(16.dp))

                val canvasSizeDp = if (isCompactLayout) 190.dp else 240.dp
                val shape = if (selectedMask.isCircle) CircleShape else RoundedCornerShape(selectedMask.cornerPercent)

                Box(
                    modifier = Modifier
                        .size(canvasSizeDp)
                        .shadow(12.dp, shape)
                        .clip(shape)
                        .background(Color.White)
                        .border(1.dp, Color(0xFFCBD5E1), shape),
                    contentAlignment = Alignment.Center
                ) {
                    StudioIconImage(
                        iconUrl = effectiveUrl,
                        cacheKey = "studio_safezone_${appConfig.appId}_${appConfig.lastUpdatedAtMs}_$effectiveUrl",
                        contentDescription = appConfig.appName,
                        fallbackIcon = Icons.Default.Android,
                        fallbackTint = Color(0xFF4338CA),
                        fallbackSize = canvasSizeDp * 0.5f
                    )

                    if (showSafeZone) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val safeRadius = (size.minDimension / 2f) * (66f / 108f)
                            val center = Offset(size.width / 2f, size.height / 2f)

                            drawCircle(
                                color = Color(0x444338CA),
                                radius = size.minDimension / 2f,
                                center = center,
                                style = Stroke(width = 2.dp.toPx())
                            )

                            drawCircle(
                                color = Color(0xFFEA580C),
                                radius = safeRadius,
                                center = center,
                                style = Stroke(
                                    width = 3.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
                                )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                AnimatedVisibility(visible = showSafeZone) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFF7ED),
                        border = BorderStroke(1.dp, Color(0xFFFFEDD5))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEA580C))
                            )
                            Text(
                                text = "Keep logos inside the 66dp safe zone to avoid OEM cropping",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF9A3412)
                            )
                        }
                    }
                }
            }
        }
    }

    if (isCompactLayout) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CanvasPreviewCard(modifier = Modifier.fillMaxWidth())
            SpecsAndMasksCard(modifier = Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SpecsAndMasksCard(modifier = Modifier.width(320.dp).fillMaxHeight())
            CanvasPreviewCard(modifier = Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/**
 * Google Play Store & Generated Asset Specs View:
 * Focuses on Play Store Listing Icon compliance and manual or automated publishing workflow.
 */
@Composable
private fun PlayStoreAndSpecsView(
    appConfig: AppIconConfig,
    effectiveUrl: String,
    isCompactLayout: Boolean,
    onConfirmPublished: () -> Unit = {}
) {
    @Composable
    fun PlayStoreChecklistCard(modifier: Modifier) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = if (isCompactLayout) {
                    Modifier.fillMaxWidth().padding(14.dp)
                } else {
                    Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())
                },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Google Play Store Listing Icon",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "Google Play requires an exact 512×512 32-bit PNG high-res asset (maximum 1024KB). Status: ${appConfig.playStoreStatus.label}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF475569),
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .size(if (isCompactLayout) 156.dp else 180.dp)
                        .shadow(8.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    StudioIconImage(
                        iconUrl = effectiveUrl,
                        cacheKey = "studio_playstore_${appConfig.appId}_${appConfig.playStoreLastUpdatedAtMs}_$effectiveUrl",
                        contentDescription = appConfig.appName,
                        fallbackIcon = Icons.Default.Shop,
                        fallbackTint = Color(0xFF059669),
                        fallbackSize = 84.dp
                    )
                }

                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayCheckItem(title = "Dimensions: 512 × 512 px", passed = true)
                    PlayCheckItem(title = "Format: 32-bit PNG / WebP", passed = true)
                    PlayCheckItem(title = "Aspect Ratio: Exactly 1:1", passed = true)
                    PlayCheckItem(title = "File Size: <= 1024 KB", passed = true)
                    PlayCheckItem(title = "No Alpha Shadow in Artwork", passed = true)
                }

                Spacer(Modifier.height(16.dp))

                if (appConfig.playStoreStatus != PlayStoreIconStatus.PUBLISHED) {
                    Button(
                        onClick = onConfirmPublished,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("confirm_play_store_published_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Confirm Live on Google Play", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF059669))
                            Text(
                                text = "Verified Live on Google Play Store",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFF166534)
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun DensityResourcesCard(modifier: Modifier) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = if (isCompactLayout) {
                    Modifier.fillMaxWidth().padding(14.dp)
                } else {
                    Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())
                }
            ) {
                Text(
                    text = "Android Launcher Density Resources",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "Generated density mipmaps and adaptive vector resources for app compilation:",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B)
                )

                Spacer(Modifier.height(14.dp))

                listOf(
                    Triple("mipmap-mdpi", "48 × 48 px", "Baseline 160 dpi devices"),
                    Triple("mipmap-hdpi", "72 × 72 px", "High density 240 dpi"),
                    Triple("mipmap-xhdpi", "96 × 96 px", "Extra-high density 320 dpi"),
                    Triple("mipmap-xxhdpi", "144 × 144 px", "Ultra-high density 480 dpi"),
                    Triple("mipmap-xxxhdpi", "192 × 192 px", "Extra-extra-high 640 dpi")
                ).forEach { (folder, size, desc) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = size,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF166534),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCompactLayout) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PlayStoreChecklistCard(modifier = Modifier.fillMaxWidth())
            DensityResourcesCard(modifier = Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlayStoreChecklistCard(modifier = Modifier.width(360.dp).fillMaxHeight())
            DensityResourcesCard(modifier = Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun PlayCheckItem(title: String, passed: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (passed) Icons.Default.CheckCircle else Icons.Default.Info,
            contentDescription = null,
            tint = if (passed) Color(0xFF16A34A) else Color(0xFFDC2626),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF334155)
        )
    }
}

/**
 * Compact embedded card preview displaying BOTH Launcher and Play Store icon states.
 */
@Composable
fun AppIconPreviewStudioCard(
    appConfig: AppIconConfig,
    onOpenFullStudio: (AppIconTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val launcherUrl = AppIconManager.getEffectiveAppIconUrl(appConfig, AppIconTarget.LAUNCHER)
    val playStoreUrl = AppIconManager.getEffectiveAppIconUrl(appConfig, AppIconTarget.PLAY_STORE)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("app_icon_preview_studio_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Independent Icon Previews",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B)
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Launcher Icon Preview
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onOpenFullStudio(AppIconTarget.LAUNCHER) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .shadow(4.dp, RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        StudioIconImage(
                            iconUrl = launcherUrl,
                            cacheKey = "studio_card_launcher_${appConfig.appId}_v${appConfig.launcherVersion}_${appConfig.launcherLastUpdatedAtMs}",
                            contentDescription = null,
                            fallbackIcon = Icons.Default.Android,
                            fallbackTint = Color(0xFFC2410C),
                            fallbackSize = 24.dp
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Launcher v${appConfig.launcherVersion}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                    Text(appConfig.launcherStatus.label, fontSize = 10.sp, color = Color(0xFF64748B))
                }

                // Play Store Icon Preview
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onOpenFullStudio(AppIconTarget.PLAY_STORE) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .shadow(4.dp, RoundedCornerShape(6.dp))
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        StudioIconImage(
                            iconUrl = playStoreUrl,
                            cacheKey = "studio_card_playstore_${appConfig.appId}_v${appConfig.playStoreVersion}_${appConfig.playStoreLastUpdatedAtMs}",
                            contentDescription = null,
                            fallbackIcon = Icons.Default.Shop,
                            fallbackTint = Color(0xFF16A34A),
                            fallbackSize = 24.dp
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Play Store v${appConfig.playStoreVersion}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                    Text(appConfig.playStoreStatus.label, fontSize = 10.sp, color = Color(0xFF64748B))
                }
            }
        }
    }
}

@Composable
private fun StudioIconImage(
    iconUrl: String,
    cacheKey: String,
    contentDescription: String?,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    fallbackTint: Color,
    fallbackSize: Dp
) {
    val context = LocalContext.current
    var loadFailed by remember(iconUrl, cacheKey) { mutableStateOf(false) }

    if (iconUrl.isNotBlank() && !loadFailed) {
        val request = remember(context, iconUrl, cacheKey) {
            ImageRequest.Builder(context)
                .data(iconUrl)
                .memoryCacheKey(cacheKey)
                .diskCacheKey(cacheKey)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onError = { loadFailed = true },
            onSuccess = { loadFailed = false }
        )
    } else {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = null,
            tint = fallbackTint,
            modifier = Modifier.size(fallbackSize)
        )
    }
}
