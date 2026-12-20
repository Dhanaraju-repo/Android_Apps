package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

@Composable
fun rememberAdminImageCropPicker(
    spec: UploadImageType,
    onCroppedImage: (Uri) -> Unit
): () -> Unit {
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    val latestOnCroppedImage by rememberUpdatedState(onCroppedImage)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        pendingUri = uri
    }

    pendingUri?.let { uri ->
        AdminImageCropEditor(
            sourceUri = uri,
            spec = spec,
            onDismiss = { pendingUri = null },
            onCropped = { croppedUri ->
                pendingUri = null
                latestOnCroppedImage(croppedUri)
            }
        )
    }

    return remember(launcher) {
        {
            launcher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }
}

@Composable
fun AdminImageCropEditor(
    sourceUri: Uri,
    spec: UploadImageType,
    onCropped: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var selectedRatioLabel by remember(sourceUri, spec) { mutableStateOf(spec.ratioLabel) }
    var selectedRatio by remember(sourceUri, spec) { mutableFloatStateOf(spec.targetRatio) }
    var zoom by remember(sourceUri) { mutableFloatStateOf(1f) }
    var pan by remember(sourceUri) { mutableStateOf(Offset.Zero) }
    var rotation by remember(sourceUri) { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var finalPreview by remember { mutableStateOf<Bitmap?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val currentZoom by rememberUpdatedState(zoom)
    val currentPan by rememberUpdatedState(pan)

    LaunchedEffect(sourceUri, rotation) {
        loadError = null
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = runCatching {
                    if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                        sourceUri.path?.let { File(it) }?.takeIf { it.exists() }?.readBytes()
                            ?: context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    } else {
                        context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    }
                }.getOrNull()?.takeIf { it.isNotEmpty() } ?: error("Unable to read the selected image.")

                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOptions)
                if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                    error("Selected file is not a valid or readable image.")
                }

                var sampleSize = 1
                while (max(boundsOptions.outWidth / sampleSize, boundsOptions.outHeight / sampleSize) > 2048) {
                    sampleSize *= 2
                }

                val exifRotation = runCatching {
                    java.io.ByteArrayInputStream(rawBytes).use { stream ->
                        when (
                            android.media.ExifInterface(stream).getAttributeInt(
                                android.media.ExifInterface.TAG_ORIENTATION,
                                android.media.ExifInterface.ORIENTATION_NORMAL
                            )
                        ) {
                            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    }
                }.getOrDefault(0)

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOptions)
                    ?: error("Unable to decode the selected image.")

                val totalRotation = (exifRotation + rotation) % 360
                if (totalRotation == 0) decoded else {
                    val transform = Matrix().apply { postRotate(totalRotation.toFloat()) }
                    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, transform, true)
                    if (rotated !== decoded) decoded.recycle()
                    rotated
                }
            }.getOrElse {
                loadError = it.message ?: "Unable to open the selected image."
                null
            }
        }
        zoom = 1f
        pan = Offset.Zero
        finalPreview = null
    }

    val sourceBitmap = bitmap
    var cropCanvasSize by remember(sourceUri) { mutableStateOf(IntSize.Zero) }
    fun updateZoom(multiplier: Float) {
        val image = sourceBitmap ?: return
        val nextZoom = (zoom * multiplier).coerceIn(1f, 6f)
        zoom = nextZoom
        val viewport = cropCanvasSize
        if (viewport.width > 0 && viewport.height > 0) {
            val limits = CropFrame.forViewport(
                bitmap = image,
                zoom = nextZoom,
                pan = Offset.Zero,
                viewportWidth = viewport.width.toFloat(),
                viewportHeight = viewport.height.toFloat()
            ).panLimits
            pan = Offset(
                x = pan.x.coerceIn(-limits.x, limits.x),
                y = pan.y.coerceIn(-limits.y, limits.y)
            )
        }
    }

    if (sourceBitmap == null && loadError == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Preparing image") },
            text = { Text("Loading image for crop…") },
            confirmButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
        )
        return
    }

    if (sourceBitmap == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Image could not be opened") },
            text = { Text(loadError.orEmpty()) },
            confirmButton = { Button(onClick = onDismiss) { Text("Close") } }
        )
        return
    }

    val displayedPreview = finalPreview

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 480.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (displayedPreview == null) "Crop ${spec.title}" else "Preview cropped image",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = "Recommended ${spec.recommendedWidth} × ${spec.recommendedHeight} px • ${spec.ratioLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1)
                )

                if (displayedPreview == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            spec.ratioLabel to spec.targetRatio,
                            "1:1" to 1f,
                            "4:3" to (4f / 3f),
                            "16:9" to (16f / 9f),
                            "4:5" to (4f / 5f),
                            "Free" to (sourceBitmap.width.toFloat() / sourceBitmap.height)
                        ).distinctBy { it.first }.forEach { (label, ratio) ->
                            val selected = selectedRatioLabel == label
                            Surface(
                                onClick = {
                                    selectedRatioLabel = label
                                    selectedRatio = ratio
                                    zoom = 1f
                                    pan = Offset.Zero
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) Color(0xFF2563EB) else Color(0xFF1E293B)
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val density = LocalDensity.current
                    val ratio = if (displayedPreview == null) selectedRatio else {
                        displayedPreview.width.toFloat() / displayedPreview.height
                    }
                    val frameWidth = maxWidth.coerceAtMost(maxHeight * ratio)
                    val frameHeight = frameWidth / ratio
                    if (displayedPreview == null) {
                        val viewportWidthPx = with(density) { frameWidth.toPx() }
                        val viewportHeightPx = with(density) { frameHeight.toPx() }
                        val cropFrame = remember(
                            sourceBitmap,
                            zoom,
                            pan,
                            selectedRatio,
                            viewportWidthPx,
                            viewportHeightPx
                        ) {
                            CropFrame.forViewport(
                                sourceBitmap,
                                zoom,
                                pan,
                                viewportWidthPx,
                                viewportHeightPx
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .size(frameWidth, frameHeight)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                                .onSizeChanged { cropCanvasSize = it }
                                .pointerInput(sourceBitmap, selectedRatio) {
                                    detectTransformGestures { _, gesturePan, gestureZoom, _ ->
                                        val updatedZoom = (currentZoom * gestureZoom).coerceIn(1f, 6f)
                                        val updatedFrame = CropFrame.forViewport(
                                            sourceBitmap,
                                            updatedZoom,
                                            Offset.Zero,
                                            size.width.toFloat(),
                                            size.height.toFloat()
                                        )
                                        zoom = updatedZoom
                                        val limits = updatedFrame.panLimits
                                        pan = Offset(
                                            x = (currentPan.x + gesturePan.x).coerceIn(-limits.x, limits.x),
                                            y = (currentPan.y + gesturePan.y).coerceIn(-limits.y, limits.y)
                                        )
                                    }
                                }
                        ) {
                            drawImageInCropFrame(sourceBitmap, cropFrame)
                        }
                    } else {
                        Image(
                            bitmap = displayedPreview.asImageBitmap(),
                            contentDescription = "Final cropped image preview",
                            modifier = Modifier
                                .size(frameWidth, frameHeight)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }

                if (displayedPreview == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { updateZoom(0.8f) }) {
                            Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out", tint = Color.White)
                        }
                        Text("Drag to position • Pinch to zoom", color = Color(0xFFCBD5E1), style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = { updateZoom(1.25f) }) {
                            Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in", tint = Color.White)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OutlinedButton(
                            onClick = {
                                rotation = (rotation + 90) % 360
                                zoom = 1f
                                pan = Offset.Zero
                            }
                        ) {
                            Icon(Icons.Default.RotateRight, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Rotate")
                        }
                        OutlinedButton(
                            onClick = {
                                selectedRatioLabel = spec.ratioLabel
                                selectedRatio = spec.targetRatio
                                zoom = 1f
                                pan = Offset.Zero
                            }
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Reset")
                        }
                    }
                } else {
                    saveError?.let {
                        Text(it, color = Color(0xFFFCA5A5), style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (displayedPreview != null) finalPreview = null else onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (displayedPreview == null) "Cancel" else "Adjust crop")
                    }
                    Button(
                        onClick = {
                            if (displayedPreview != null) {
                                isSaving = true
                                scope.launch {
                                    try {
                                        val fileUri = withContext(Dispatchers.IO) {
                                            val file = File.createTempFile("admin_crop_", ".jpg", context.cacheDir)
                                            FileOutputStream(file).use {
                                                if (!displayedPreview.compress(Bitmap.CompressFormat.JPEG, 95, it)) {
                                                    error("Failed to encode the cropped image.")
                                                }
                                            }
                                            Uri.fromFile(file)
                                        }
                                        onCropped(fileUri)
                                    } catch (e: Exception) {
                                        saveError = e.message ?: "Unable to save the cropped image."
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            } else {
                                val viewport = cropCanvasSize
                                if (viewport.width > 0 && viewport.height > 0) {
                                    val cropFrame = CropFrame.forViewport(
                                        sourceBitmap,
                                        zoom,
                                        pan,
                                        viewport.width.toFloat(),
                                        viewport.height.toFloat()
                                    )
                                    finalPreview = cropBitmap(sourceBitmap, cropFrame)
                                    saveError = null
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isSaving && (displayedPreview != null || cropCanvasSize != IntSize.Zero)
                    ) {
                        Text(
                            when {
                                isSaving -> "Saving…"
                                displayedPreview == null -> "Preview crop"
                                else -> "Use cropped image"
                            }
                        )
                    }
                }
            }
        }
    }
}

internal data class CropFrame(
    val scale: Float,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val panLimits: Offset
) {
    companion object {
        fun forViewport(
            bitmap: Bitmap,
            zoom: Float,
            pan: Offset,
            viewportWidth: Float,
            viewportHeight: Float
        ): CropFrame {
            val baseScale = max(viewportWidth / bitmap.width, viewportHeight / bitmap.height)
            val scale = baseScale * zoom
            val imageWidth = bitmap.width * scale
            val imageHeight = bitmap.height * scale
            return CropFrame(
                scale = scale,
                left = (viewportWidth - imageWidth) / 2f + pan.x,
                top = (viewportHeight - imageHeight) / 2f + pan.y,
                width = viewportWidth,
                height = viewportHeight,
                panLimits = Offset(
                    x = max(0f, (imageWidth - viewportWidth) / 2f),
                    y = max(0f, (imageHeight - viewportHeight) / 2f)
                )
            )
        }
    }
}

private fun DrawScope.drawImageInCropFrame(bitmap: Bitmap, frame: CropFrame) {
    val imageWidth = bitmap.width * frame.scale
    val imageHeight = bitmap.height * frame.scale
    drawImage(
        image = bitmap.asImageBitmap(),
        dstOffset = IntOffset(frame.left.toInt(), frame.top.toInt()),
        dstSize = IntSize(imageWidth.toInt(), imageHeight.toInt())
    )
}

internal fun cropBitmap(bitmap: Bitmap, frame: CropFrame): Bitmap {
    val cropLeft = floor((0f - frame.left) / frame.scale).toInt().coerceIn(0, bitmap.width - 1)
    val cropTop = floor((0f - frame.top) / frame.scale).toInt().coerceIn(0, bitmap.height - 1)
    val cropRight = ceil((frame.width - frame.left) / frame.scale).toInt().coerceIn(cropLeft + 1, bitmap.width)
    val cropBottom = ceil((frame.height - frame.top) / frame.scale).toInt().coerceIn(cropTop + 1, bitmap.height)
    return Bitmap.createBitmap(bitmap, cropLeft, cropTop, cropRight - cropLeft, cropBottom - cropTop)
}
