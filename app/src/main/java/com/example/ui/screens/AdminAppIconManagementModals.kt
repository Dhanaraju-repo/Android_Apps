package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.OpenableColumns
import android.view.DragEvent
import android.view.View
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppIconConfig
import com.example.model.AppIconTarget
import com.example.model.BulkIconUploadItem
import com.example.util.AppIconManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
internal fun StudioModalDropdownChip(
    label: String,
    values: List<String>,
    onValueChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
        }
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
internal fun ImageDropTarget(
    label: String,
    enabled: Boolean = true,
    onImagesDropped: (List<Uri>) -> Unit
) {
    var isDragActive by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnImagesDropped by rememberUpdatedState(onImagesDropped)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isDragActive) Color(0xFFE0E7FF) else Color(0xFFF1F5F9))
            .border(
                width = 1.dp,
                color = if (isDragActive) Color(0xFF4F46E5) else Color(0xFFCBD5E1),
                shape = RoundedCornerShape(12.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.5.sp, color = Color(0xFF475569), fontWeight = FontWeight.Medium)
        AndroidView(
            factory = { viewContext ->
                View(viewContext).apply {
                    setOnDragListener { _, event ->
                        when (event.action) {
                            DragEvent.ACTION_DRAG_STARTED -> currentEnabled &&
                                event.clipDescription?.let { description ->
                                    description.hasMimeType("image/png") ||
                                        description.hasMimeType("image/jpeg") ||
                                        description.hasMimeType("image/webp")
                                } == true
                            DragEvent.ACTION_DRAG_ENTERED -> {
                                isDragActive = true
                                true
                            }
                            DragEvent.ACTION_DRAG_EXITED -> {
                                isDragActive = false
                                true
                            }
                            DragEvent.ACTION_DROP -> {
                                isDragActive = false
                                val clip = event.clipData
                                val uris = if (clip == null) emptyList() else {
                                    (0 until clip.itemCount).mapNotNull { index -> clip.getItemAt(index).uri }
                                }
                                if (currentEnabled && uris.isNotEmpty()) {
                                    val permissions = context.findActivity()?.requestDragAndDropPermissions(event)
                                    scope.launch {
                                        try {
                                            val cachedUris = withContext(Dispatchers.IO) {
                                                uris.map { cacheDroppedIcon(context, it) }
                                            }
                                            currentOnImagesDropped(cachedUris)
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: Exception) {
                                            Toast.makeText(
                                                context,
                                                "Could not read dropped image: ${error.localizedMessage ?: "Unsupported image."}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } finally {
                                            permissions?.release()
                                        }
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                            DragEvent.ACTION_DRAG_ENDED -> {
                                isDragActive = false
                                true
                            }
                            else -> false
                        }
                    }
                }
            },
            modifier = Modifier.matchParentSize()
        )
    }
}

private fun Context.findActivity(): Activity? {
    var currentContext: Context = this
    while (currentContext is ContextWrapper) {
        if (currentContext is Activity) return currentContext
        currentContext = currentContext.baseContext
    }
    return currentContext as? Activity
}

internal fun cacheDroppedIcon(context: Context, sourceUri: Uri): Uri {
    val mimeType = context.contentResolver.getType(sourceUri)?.lowercase(Locale.ROOT)
    val extension = when (mimeType) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        else -> {
            val suffix = sourceUri.lastPathSegment?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
            require(suffix in setOf("png", "jpg", "jpeg", "webp")) {
                "Only PNG, JPEG, and WebP files are supported."
            }
            if (suffix == "jpeg") "jpg" else suffix
        }
    }
    val file = File(context.cacheDir, "admin-app-icon-drop-${UUID.randomUUID()}.$extension")
    try {
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalArgumentException("The dropped image could not be opened.")
        input.use { stream ->
            file.outputStream().use { output ->
                val buffer = ByteArray(8 * 1024)
                var totalBytes = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    totalBytes += read
                    require(totalBytes <= 10L * 1024L * 1024L) { "Image exceeds the 10 MB limit." }
                    output.write(buffer, 0, read)
                }
            }
        }
        return Uri.fromFile(file)
    } catch (error: Exception) {
        file.delete()
        throw error
    }
}

internal fun deleteDroppedIconCache(context: Context, sourceUri: String) {
    if (sourceUri.isBlank()) return
    val uri = Uri.parse(sourceUri)
    if (!uri.scheme.equals("file", ignoreCase = true)) return
    val file = uri.path?.let(::File) ?: return
    if (
        file.name.startsWith("admin-app-icon-drop-") &&
        file.parentFile?.canonicalFile == context.cacheDir.canonicalFile
    ) {
        file.delete()
    }
}

internal fun displayNameForUri(context: Context, uri: Uri): String {
    if (uri.scheme.equals("file", ignoreCase = true)) {
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf(String::isNotBlank) ?: "app-icon.png"
    }
    val displayName = context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameColumn >= 0) cursor.getString(nameColumn) else null
        } else null
    }
    return displayName?.takeIf(String::isNotBlank)
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf(String::isNotBlank)
        ?: "app-icon.png"
}

@Composable
internal fun SingleAppIconUploadDialog(
    appConfig: AppIconConfig,
    initialTarget: AppIconTarget,
    initialSyncBoth: Boolean,
    isUploading: Boolean,
    uploadProgress: Float,
    onDismiss: () -> Unit,
    onSaveLauncher: (String, String) -> Unit,
    onSavePlayStore: (String, String) -> Unit,
    onSyncBoth: (String, String) -> Unit
) {
    var selectedTarget by remember(appConfig.appId, initialTarget) { mutableStateOf(initialTarget) }
    var syncToBothChecked by remember(appConfig.appId, initialSyncBoth) { mutableStateOf(initialSyncBoth) }
    var iconUrlInput by remember(appConfig.appId, initialTarget, appConfig.lastUpdatedAtMs) {
        mutableStateOf(AppIconManager.getEffectiveAppIconUrl(appConfig, initialTarget))
    }
    var noteInput by remember { mutableStateOf("") }
    val context = LocalContext.current

    fun dismissDialog() {
        deleteDroppedIconCache(context, iconUrlInput)
        onDismiss()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            deleteDroppedIconCache(context, iconUrlInput)
            iconUrlInput = it.toString()
        }
    }

    Dialog(
        onDismissRequest = { if (!isUploading) dismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .heightIn(max = 760.dp)
                .clip(RoundedCornerShape(24.dp))
                .testTag("single_icon_upload_dialog"),
            color = Color.White,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Dialog Top Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update App Icon",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "${appConfig.appName} • ${appConfig.appId}",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { if (!isUploading) dismissDialog() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close upload dialog", tint = Color(0xFF475569))
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Track Switcher
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Target Distribution Track",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TrackChoiceChip(
                                title = "Android Launcher",
                                subtitle = "Adaptive Mask",
                                icon = Icons.Default.PhoneAndroid,
                                selected = selectedTarget == AppIconTarget.LAUNCHER,
                                activeColor = Color(0xFF4338CA),
                                enabled = !isUploading,
                                modifier = Modifier.weight(1f),
                                onClick = { selectedTarget = AppIconTarget.LAUNCHER }
                            )
                            TrackChoiceChip(
                                title = "Play Store",
                                subtitle = "512×512 PNG",
                                icon = Icons.Default.Shop,
                                selected = selectedTarget == AppIconTarget.PLAY_STORE,
                                activeColor = Color(0xFF059669),
                                enabled = !isUploading,
                                modifier = Modifier.weight(1f),
                                onClick = { selectedTarget = AppIconTarget.PLAY_STORE }
                            )
                        }
                    }

                    // Sync Both Card
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !isUploading) { syncToBothChecked = !syncToBothChecked },
                        shape = RoundedCornerShape(14.dp),
                        color = if (syncToBothChecked) Color(0xFFEEF2FF) else Color(0xFFF8FAFC),
                        border = BorderStroke(
                            1.dp,
                            if (syncToBothChecked) Color(0xFF6366F1) else Color(0xFFE2E8F0)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = syncToBothChecked,
                                onCheckedChange = { syncToBothChecked = it },
                                enabled = !isUploading
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Sync,
                                        contentDescription = null,
                                        tint = Color(0xFF4338CA),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        "Sync artwork to BOTH tracks",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                }
                                Text(
                                    "Applies independently to Launcher & Play Store with separate version history",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }

                    // Live Adaptive & Store Preview Strip
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            val previewShape = if (selectedTarget == AppIconTarget.LAUNCHER && !syncToBothChecked) {
                                RoundedCornerShape(22.dp)
                            } else {
                                RoundedCornerShape(14.dp)
                            }
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(previewShape)
                                    .background(Color.White)
                                    .border(1.dp, Color(0xFFCBD5E1), previewShape),
                                contentAlignment = Alignment.Center
                            ) {
                                var previewLoadFailed by remember(iconUrlInput) { mutableStateOf(false) }
                                if (iconUrlInput.isNotBlank() && !previewLoadFailed) {
                                    val previewRequest = remember(iconUrlInput) {
                                        val key = "upload_preview_${appConfig.appId}_${iconUrlInput.hashCode()}"
                                        ImageRequest.Builder(context)
                                            .data(iconUrlInput)
                                            .memoryCacheKey(key)
                                            .diskCacheKey(key)
                                            .crossfade(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = previewRequest,
                                        contentDescription = "Selected icon preview",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                        onError = { previewLoadFailed = true },
                                        onSuccess = { previewLoadFailed = false }
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Upload,
                                        contentDescription = null,
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    enabled = !isUploading,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A))
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Choose PNG / WebP / JPG", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    text = if (selectedTarget == AppIconTarget.PLAY_STORE) {
                                        "Recommended: 512×512 px square asset"
                                    } else {
                                        "Recommended: ≥ 512×512 px centered safe zone"
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }

                    ImageDropTarget("Or drag & drop an image file here", enabled = !isUploading) { uris ->
                        deleteDroppedIconCache(context, iconUrlInput)
                        iconUrlInput = uris.first().toString()
                    }

                    OutlinedTextField(
                        value = iconUrlInput,
                        onValueChange = { iconUrlInput = it },
                        label = { Text("Image URL or Content URI") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !isUploading,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Version Release Note (Optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !isUploading,
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (isUploading) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().clip(CircleShape)
                            )
                            Text(
                                "Uploading artwork ${(uploadProgress).toInt()}%…",
                                fontSize = 12.sp,
                                color = Color(0xFF4338CA),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = ::dismissDialog,
                            enabled = !isUploading,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            enabled = !isUploading,
                            onClick = {
                                if (iconUrlInput.isBlank()) {
                                    Toast.makeText(context, "Please select an image or provide a URL", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                if (syncToBothChecked) {
                                    onSyncBoth(iconUrlInput, noteInput)
                                } else if (selectedTarget == AppIconTarget.LAUNCHER) {
                                    onSaveLauncher(iconUrlInput, noteInput)
                                } else {
                                    onSavePlayStore(iconUrlInput, noteInput)
                                }
                            },
                            modifier = Modifier.weight(1.4f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA))
                        ) {
                            Text(
                                when {
                                    isUploading -> "Uploading..."
                                    syncToBothChecked -> "Save to Both Tracks"
                                    selectedTarget == AppIconTarget.LAUNCHER -> "Save Launcher Icon"
                                    else -> "Save Play Store Icon"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackChoiceChip(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeColor: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeColor.copy(alpha = 0.1f) else Color(0xFFF8FAFC),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) activeColor else Color(0xFFE2E8F0)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) activeColor else Color(0xFF64748B),
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) activeColor else Color(0xFF1E293B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    fontSize = 10.sp,
                    color = Color(0xFF64748B),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun AppIconVersionHistoryModal(
    appConfig: AppIconConfig,
    onDismiss: () -> Unit,
    onRollbackLauncher: (Int) -> Unit,
    onRollbackPlayStore: (Int) -> Unit,
    onDeleteLauncherVersion: (Int) -> Unit,
    onDeletePlayStoreVersion: (Int) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Launcher, 1: Play Store
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 640.dp)
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(24.dp))
                .testTag("icon_version_history_modal"),
            color = Color.White,
            tonalElevation = 6.dp
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = Color(0xFF4338CA))
                        Column {
                            Text(
                                "Version History • ${appConfig.appName}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${appConfig.appId} • ${appConfig.packageName}",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close version history", tint = Color(0xFF475569))
                    }
                }

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Launcher (${appConfig.launcherVersions.size})", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Play Store (${appConfig.playStoreVersions.size})", maxLines = 1) }
                    )
                }

                val versionsList = if (selectedTab == 0) appConfig.launcherVersions else appConfig.playStoreVersions

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (versionsList.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No version history recorded for this track yet.", color = Color(0xFF64748B), fontSize = 13.sp)
                            }
                        }
                    }
                    items(versionsList.sortedByDescending { it.versionNumber }) { ver ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (ver.isActive) Color(0xFFEEF2FF) else Color(0xFFF8FAFC)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (ver.isActive) Color(0xFF4F46E5) else Color(0xFFE2E8F0)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val verContext = LocalContext.current
                                    val verCacheKey = "app_icon_${appConfig.appId}_${ver.iconTarget.code}_v${ver.versionNumber}_${ver.uploadedAtMs}"
                                    var verLoadFailed by remember(ver.iconUrl, verCacheKey) { mutableStateOf(false) }
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White)
                                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (ver.iconUrl.isNotBlank() && !verLoadFailed) {
                                            val request = remember(verContext, ver.iconUrl, verCacheKey) {
                                                ImageRequest.Builder(verContext)
                                                    .data(ver.iconUrl)
                                                    .memoryCacheKey(verCacheKey)
                                                    .diskCacheKey(verCacheKey)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = request,
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop,
                                                onError = { verLoadFailed = true },
                                                onSuccess = { verLoadFailed = false }
                                            )
                                        } else {
                                            Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(22.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("v${ver.versionNumber}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                            if (ver.isActive) {
                                                Surface(color = Color(0xFF4338CA), shape = RoundedCornerShape(6.dp)) {
                                                    Text("ACTIVE", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                        }
                                        Text(
                                            "${sdf.format(Date(ver.uploadedAtMs))} • ${ver.dimensions} • ${ver.fileSizeBytes / 1024} KB",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF64748B)
                                        )
                                        if (ver.note.isNotBlank()) {
                                            Text(ver.note, fontSize = 12.sp, color = Color(0xFF334155))
                                        }
                                    }
                                }

                                if (!ver.isActive) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (selectedTab == 0) onRollbackLauncher(ver.versionNumber)
                                                else onRollbackPlayStore(ver.versionNumber)
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Restore v${ver.versionNumber}", fontSize = 12.sp)
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        IconButton(
                                            onClick = {
                                                if (selectedTab == 0) onDeleteLauncherVersion(ver.versionNumber)
                                                else onDeletePlayStoreVersion(ver.versionNumber)
                                            }
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete version ${ver.versionNumber}", tint = Color(0xFFDC2626))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
internal fun BulkIconUploadModal(
    apps: List<AppIconConfig>,
    onDismiss: () -> Unit,
    onComplete: (Int, Int) -> Unit
) {
    var selectedTarget by remember { mutableStateOf(AppIconTarget.LAUNCHER) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isProcessing by remember { mutableStateOf(false) }
    var processingItemId by remember { mutableStateOf<String?>(null) }
    var uploadItems by remember { mutableStateOf(emptyList<BulkIconUploadItem>()) }

    fun closeBulkModal() {
        uploadItems.filterNot { it.isUploaded }.forEach { deleteDroppedIconCache(context, it.sourceUri) }
        onDismiss()
    }

    fun appendFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val files = uris.map { uri -> displayNameForUri(context, uri) to uri.toString() }
        uploadItems = uploadItems + AppIconManager.bulkMatchUploadedIcons(files, apps, selectedTarget)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        appendFiles(uris)
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) closeBulkModal() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .heightIn(max = 780.dp)
                .clip(RoundedCornerShape(24.dp))
                .testTag("bulk_icon_upload_modal"),
            color = Color.White,
            tonalElevation = 6.dp
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bulk Icon Upload", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        Text(
                            "Auto-match filenames to App ID, package, or name",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(onClick = { if (!isProcessing) closeBulkModal() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close bulk upload", tint = Color(0xFF475569))
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Target Track", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TrackChoiceChip(
                            title = "Launcher",
                            subtitle = "Adaptive",
                            icon = Icons.Default.PhoneAndroid,
                            selected = selectedTarget == AppIconTarget.LAUNCHER,
                            activeColor = Color(0xFF4338CA),
                            enabled = !isProcessing,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedTarget = AppIconTarget.LAUNCHER
                                uploadItems = uploadItems.map { it.copy(targetType = AppIconTarget.LAUNCHER) }
                            }
                        )
                        TrackChoiceChip(
                            title = "Play Store",
                            subtitle = "512×512 PNG",
                            icon = Icons.Default.Shop,
                            selected = selectedTarget == AppIconTarget.PLAY_STORE,
                            activeColor = Color(0xFF059669),
                            enabled = !isProcessing,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedTarget = AppIconTarget.PLAY_STORE
                                uploadItems = uploadItems.map { it.copy(targetType = AppIconTarget.PLAY_STORE) }
                            }
                        )
                    }

                    Button(
                        onClick = { filePicker.launch(arrayOf("image/png", "image/jpeg", "image/webp")) },
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A))
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (uploadItems.isEmpty()) "Select PNG, JPEG or WebP files" else "Add More Files")
                    }

                    ImageDropTarget("Or drop one or more images here", enabled = !isProcessing) { uris ->
                        appendFiles(uris)
                    }

                    if (uploadItems.isNotEmpty()) {
                        val matchedCount = uploadItems.count { it.matchedAppId != null }
                        Text(
                            "${uploadItems.size} files · $matchedCount matched · ${uploadItems.size - matchedCount} unmatched",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF475569)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            uploadItems.forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = item.isSelectedForUpload,
                                            enabled = !isProcessing && item.matchedAppId != null && !item.isUploaded,
                                            onCheckedChange = { checked ->
                                                uploadItems = uploadItems.map { current ->
                                                    if (current.id == item.id) current.copy(isSelectedForUpload = checked) else current
                                                }
                                            }
                                        )
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(item.sourceUri)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = "Preview for ${item.fileName}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFE2E8F0))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(item.fileName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                item.matchedAppName?.let { "$it · ${item.matchedAppId}" } ?: "No matching app found",
                                                fontSize = 11.sp,
                                                color = if (item.matchedAppId == null) Color(0xFFDC2626) else Color(0xFF475569),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            item.matchedPackageName?.let { packageName ->
                                                Text(packageName, fontSize = 10.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            if (processingItemId == item.id) {
                                                LinearProgressIndicator(
                                                    progress = { item.uploadProgressPercent / 100f },
                                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                                )
                                            }
                                            item.uploadError?.let { error ->
                                                Text(error, fontSize = 10.sp, color = Color(0xFFDC2626), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                            if (item.isUploaded) {
                                                Text("Uploaded", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = ::closeBulkModal,
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                    Button(
                        enabled = !isProcessing && uploadItems.any { it.isSelectedForUpload && it.matchedAppId != null && !it.isUploaded },
                        modifier = Modifier.weight(1.4f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                        onClick = {
                            scope.launch {
                                isProcessing = true
                                var uploadedCount = 0
                                var failedCount = 0
                                val pendingUploads = uploadItems.filter {
                                    it.isSelectedForUpload && it.matchedAppId != null && !it.isUploaded
                                }
                                pendingUploads.forEach { item ->
                                    processingItemId = item.id
                                    uploadItems = uploadItems.map { current ->
                                        if (current.id == item.id) current.copy(uploadProgressPercent = 0f, uploadError = null) else current
                                    }
                                    try {
                                        val appId = checkNotNull(item.matchedAppId)
                                        when (selectedTarget) {
                                            AppIconTarget.LAUNCHER -> checkNotNull(
                                                AppIconManager.uploadLauncherIcon(
                                                    appId,
                                                    item.sourceUri,
                                                    note = "Bulk upload: ${item.fileName}",
                                                    context = context,
                                                    onProgress = { progress ->
                                                        uploadItems = uploadItems.map { current ->
                                                            if (current.id == item.id) current.copy(uploadProgressPercent = progress) else current
                                                        }
                                                    }
                                                )
                                            )
                                            AppIconTarget.PLAY_STORE -> checkNotNull(
                                                AppIconManager.uploadPlayStoreIcon(
                                                    appId,
                                                    item.sourceUri,
                                                    note = "Bulk upload: ${item.fileName}",
                                                    context = context,
                                                    onProgress = { progress ->
                                                        uploadItems = uploadItems.map { current ->
                                                            if (current.id == item.id) current.copy(uploadProgressPercent = progress) else current
                                                        }
                                                    }
                                                )
                                            )
                                        }
                                        deleteDroppedIconCache(context, item.sourceUri)
                                        uploadItems = uploadItems.map { current ->
                                            if (current.id == item.id) current.copy(isUploaded = true, uploadProgressPercent = 100f) else current
                                        }
                                        uploadedCount++
                                    } catch (cancelled: CancellationException) {
                                        processingItemId = null
                                        isProcessing = false
                                        throw cancelled
                                    } catch (error: Exception) {
                                        uploadItems = uploadItems.map { current ->
                                            if (current.id == item.id) {
                                                current.copy(uploadError = error.localizedMessage ?: "Upload failed")
                                            } else current
                                        }
                                        failedCount++
                                    }
                                    processingItemId = null
                                }
                                isProcessing = false
                                if (failedCount == 0) {
                                    uploadItems.forEach { deleteDroppedIconCache(context, it.sourceUri) }
                                }
                                onComplete(uploadedCount, failedCount)
                            }
                        }
                    ) {
                        Text(if (isProcessing) "Uploading..." else "Upload Matched", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BulkApplySingleIconModal(
    apps: List<AppIconConfig>,
    selectedAppIds: Set<String>,
    isApplying: Boolean,
    progress: Float,
    onDismiss: () -> Unit,
    onApply: (List<String>, String, AppIconTarget) -> Unit
) {
    var selectedTarget by remember { mutableStateOf(AppIconTarget.LAUNCHER) }
    var selectedScope by remember { mutableStateOf(if (selectedAppIds.isNotEmpty()) "SELECTED" else "ALL") }
    var selectedProject by remember { mutableStateOf("android-apps-001") }
    var iconUrl by remember { mutableStateOf("") }
    val context = LocalContext.current

    fun dismissApplyDialog() {
        deleteDroppedIconCache(context, iconUrl)
        onDismiss()
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            deleteDroppedIconCache(context, iconUrl)
            iconUrl = it.toString()
        }
    }

    Dialog(
        onDismissRequest = { if (!isApplying) dismissApplyDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .heightIn(max = 760.dp)
                .clip(RoundedCornerShape(24.dp))
                .testTag("bulk_apply_icon_modal"),
            color = Color.White,
            tonalElevation = 6.dp
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bulk Apply Single Icon", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        Text(
                            "Apply one icon across selected apps, a project, or all 268 apps",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(onClick = { if (!isApplying) dismissApplyDialog() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close bulk apply", tint = Color(0xFF475569))
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Target Track", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TrackChoiceChip(
                            title = "Launcher Icon",
                            subtitle = "Adaptive",
                            icon = Icons.Default.PhoneAndroid,
                            selected = selectedTarget == AppIconTarget.LAUNCHER,
                            activeColor = Color(0xFF4338CA),
                            enabled = !isApplying,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTarget = AppIconTarget.LAUNCHER }
                        )
                        TrackChoiceChip(
                            title = "Play Store Icon",
                            subtitle = "512×512",
                            icon = Icons.Default.Shop,
                            selected = selectedTarget == AppIconTarget.PLAY_STORE,
                            activeColor = Color(0xFF059669),
                            enabled = !isApplying,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTarget = AppIconTarget.PLAY_STORE }
                        )
                    }

                    OutlinedTextField(
                        value = iconUrl,
                        onValueChange = { iconUrl = it },
                        label = { Text("Icon Source URL or Content URI") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !isApplying,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isApplying,
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Choose Image", fontSize = 12.sp)
                        }
                        if (iconUrl.isNotBlank()) {
                            AsyncImage(
                                model = iconUrl,
                                contentDescription = "Bulk apply icon preview",
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }

                    if (isApplying) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { (progress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().clip(CircleShape)
                            )
                            Text("Applying ${(progress).toInt()}%…", fontSize = 11.sp, color = Color(0xFF4338CA))
                        }
                    }

                    Text("Apply Scope", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (selectedAppIds.isNotEmpty()) {
                            FilterChip(
                                selected = selectedScope == "SELECTED",
                                onClick = { selectedScope = "SELECTED" },
                                label = { Text("Selected (${selectedAppIds.size})") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                        FilterChip(
                            selected = selectedScope == "ALL",
                            onClick = { selectedScope = "ALL" },
                            label = { Text("All Apps (${apps.size})") },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        FilterChip(
                            selected = selectedScope == "PROJECT",
                            onClick = { selectedScope = "PROJECT" },
                            label = { Text("Single Project") },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }

                    if (selectedScope == "PROJECT") {
                        StudioModalDropdownChip(
                            label = "Project P#${selectedProject.substringAfterLast("-").toIntOrNull() ?: 1}",
                            values = (1..9).map { "P#$it" },
                            onValueChange = { selectedProject = "android-apps-%03d".format(it.removePrefix("P#").toInt()) }
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = ::dismissApplyDialog,
                        enabled = !isApplying,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val targetIds = when (selectedScope) {
                                "SELECTED" -> selectedAppIds.toList()
                                "ALL" -> apps.map { it.appId }
                                else -> apps.filter { it.firebaseProjectId == selectedProject }.map { it.appId }
                            }
                            onApply(targetIds, iconUrl, selectedTarget)
                        },
                        enabled = !isApplying && iconUrl.isNotBlank() &&
                            (selectedScope == "ALL" || (selectedScope == "SELECTED" && selectedAppIds.isNotEmpty()) ||
                                apps.any { it.firebaseProjectId == selectedProject }),
                        modifier = Modifier.weight(1.4f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA))
                    ) {
                        Text(if (isApplying) "Applying..." else "Apply to Apps", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppIconExportInventoryModal(
    apps: List<AppIconConfig>,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var selectedFormat by remember { mutableIntStateOf(0) } // 0: CSV, 1: JSON

    val exportText = remember(apps, selectedFormat) {
        if (selectedFormat == 0) {
            AppIconManager.exportInventoryReportCsv(apps)
        } else {
            AppIconManager.exportInventoryReportJson(apps)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 680.dp)
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(24.dp))
                .testTag("export_inventory_modal"),
            color = Color.White,
            tonalElevation = 6.dp
        ) {
            Column(Modifier.fillMaxSize()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.widthIn(min = 180.dp, max = 380.dp)) {
                        Text("Export Icon Inventory", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        Text("Launcher & Play Store columns (${apps.size} apps)", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(exportText))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA))
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy", fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close export modal", tint = Color(0xFF475569))
                        }
                    }
                }

                TabRow(selectedTabIndex = selectedFormat) {
                    Tab(selected = selectedFormat == 0, onClick = { selectedFormat = 0 }, text = { Text("CSV Format") })
                    Tab(selected = selectedFormat == 1, onClick = { selectedFormat = 1 }, text = { Text("JSON Format") })
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                    ) {
                        Text(
                            text = exportText.take(10_000) + if (exportText.length > 10_000) "\n... [truncated for display]" else "",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF1E293B),
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
