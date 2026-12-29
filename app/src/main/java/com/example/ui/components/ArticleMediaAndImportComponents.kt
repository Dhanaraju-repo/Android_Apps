package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ArticleImageItem
import com.example.model.CurrentAffair
import com.example.model.SupportedLanguage
import com.example.model.TranslationWorkflowStatus
import com.example.util.ArticleImageUploadHelper
import com.example.util.ExternalArticleUtils
import com.example.util.ExtractedUrlArticleSnapshot
import com.example.util.FirebaseSyncManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch

/**
 * URL-Based Article Import Card for the Admin Panel.
 * Fetches external URLs securely through the SSRF-protected backend / engine, checks for duplicate URLs,
 * previews extracted metadata & images, and lets admins apply the editable content into the editor
 * (or fall back cleanly to manual editing if fetch fails / website is paywalled).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArticleUrlImportCard(
    activeAppId: String,
    existingArticles: List<CurrentAffair>,
    editingArticleId: String?,
    initialUrl: String = "",
    onApplyExtracted: (
        sourceUrl: String,
        title: String,
        subtitle: String,
        summary: String,
        markdownContent: String,
        coverImageUrl: String?,
        inlineImages: List<ArticleImageItem>,
        authorName: String,
        publishedDate: String,
        sourceWebsiteName: String
    ) -> Unit,
    onApplyImportMetadata: ((fetchedAt: Long, sourceContentHash: String) -> Unit)? = null,
    onApplySubLinks: ((List<com.example.model.DiscoveredSubLink>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var isFetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var duplicateWarning by remember { mutableStateOf<String?>(null) }
    var extractedSnapshot by remember { mutableStateOf<ExtractedUrlArticleSnapshot?>(null) }
    var selectedCoverUrl by remember { mutableStateOf<String?>(null) }
    var selectedInlineUrls by remember { mutableStateOf<Set<String>>(emptySet()) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF5F3FF),
        border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
        modifier = modifier.fillMaxWidth().testTag("admin_article_url_import_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEDE9FE)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = Color(0xFF5B21B6),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "URL-Based Article Import",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF3B0764)
                    )
                    Text(
                        text = "Paste an external public article link to extract title, content, images, author & date securely.",
                        fontSize = 11.sp,
                        color = Color(0xFF5B21B6)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        fetchError = null
                        duplicateWarning = null
                    },
                    label = { Text("External Article URL", fontSize = 12.sp) },
                    placeholder = { Text("https://example.org/news/article-slug", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_article_import_url_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = {
                        val candidate = urlInput.trim()
                        val (safe, reason) = UrlArticleContentEngine.isSafePublicArticleUrl(candidate)
                        if (!safe) {
                            fetchError = reason
                            return@Button
                        }
                        isFetching = true
                        fetchError = null
                        duplicateWarning = null
                        extractedSnapshot = null
                        scope.launch {
                            // Local + Firestore duplicate detection
                            val localDup = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
                                candidateUrl = candidate,
                                appId = activeAppId,
                                existingArticles = existingArticles,
                                excludeArticleId = editingArticleId
                            )
                            if (localDup.hasDuplicates) {
                                duplicateWarning = localDup.message
                            } else {
                                val normalizedCandidate = ExternalArticleUtils.normalizeExternalArticleUrl(candidate)
                                val remoteDupExists = runCatching {
                                    FirebaseSyncManager.hasDuplicateExternalArticleUrlInFirestore(
                                        activeAppId,
                                        normalizedCandidate,
                                        editingArticleId
                                    )
                                }.getOrDefault(false)
                                if (remoteDupExists) {
                                    duplicateWarning = "Duplicate URL detected: An article with this URL already exists in Firestore for this app."
                                }
                            }

                            val fetchRes = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(
                                context = context,
                                rawUrl = candidate,
                                forceRefresh = true
                            )
                            isFetching = false
                            fetchRes.onSuccess { snap ->
                                extractedSnapshot = snap
                                selectedCoverUrl = snap.imageUrls.firstOrNull()
                                selectedInlineUrls = snap.imageUrls.drop(1).take(6).toSet()
                            }.onFailure { err ->
                                fetchError = (err.message ?: "Unable to fetch article.") +
                                    " You can continue creating or editing the article manually below."
                            }
                        }
                    },
                    enabled = !isFetching && urlInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5B21B6)),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("admin_article_fetch_btn")
                ) {
                    if (isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Fetch", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            duplicateWarning?.let { warn ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_article_duplicate_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                        Text(warn, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                    }
                }
            }

            fetchError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_article_fetch_error")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFB91C1C), modifier = Modifier.size(18.dp))
                        Text(err, fontSize = 11.5.sp, color = Color(0xFF991B1B))
                    }
                }
            }

            extractedSnapshot?.let { snap ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_article_extracted_preview")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "EXTRACTED PREVIEW",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF5B21B6),
                            letterSpacing = 0.7.sp
                        )
                        Text(
                            text = snap.title.ifBlank { "(No title extracted)" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        val metaParts = listOfNotNull(
                            snap.sourceWebsiteName.takeIf { it.isNotBlank() },
                            snap.authorName.takeIf { it.isNotBlank() }?.let { "By $it" },
                            snap.publishedDate.takeIf { it.isNotBlank() }
                        )
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString(" • "),
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                        }
                        if (snap.summary.isNotBlank()) {
                            Text(
                                text = snap.summary,
                                fontSize = 12.sp,
                                color = Color(0xFF334155),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (snap.internalSubLinks.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFE0F2FE),
                                border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "🔗 Discovered ${snap.internalSubLinks.size} internal sub-link(s) on this page — click Apply to Editor to review, extract & publish them independently or together.",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0C4A6E),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        if (snap.imageUrls.isNotEmpty()) {
                            Text(
                                text = "Extracted Images (${snap.imageUrls.size}) — Tap to toggle cover / inline",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF334155)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                snap.imageUrls.take(8).forEachIndexed { idx, imgUrl ->
                                    val isCover = selectedCoverUrl == imgUrl
                                    val isInline = imgUrl in selectedInlineUrls
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            width = if (isCover) 2.dp else 1.dp,
                                            color = when {
                                                isCover -> Color(0xFF059669)
                                                isInline -> Color(0xFF5B21B6)
                                                else -> Color(0xFFCBD5E1)
                                            }
                                        ),
                                        modifier = Modifier
                                            .width(104.dp)
                                            .clickable {
                                                if (isCover) {
                                                    selectedCoverUrl = null
                                                } else if (isInline) {
                                                    selectedInlineUrls = selectedInlineUrls - imgUrl
                                                    selectedCoverUrl = imgUrl
                                                } else {
                                                    selectedInlineUrls = selectedInlineUrls + imgUrl
                                                }
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(4.dp)) {
                                            AppFhdImage(
                                                imageUrl = imgUrl,
                                                contentDescription = "Extracted image ${idx + 1}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(64.dp)
                                                    .clip(RoundedCornerShape(7.dp))
                                            )
                                            Text(
                                                text = when {
                                                    isCover -> "Cover"
                                                    isInline -> "Inline"
                                                    else -> "Skipped"
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    isCover -> Color(0xFF059669)
                                                    isInline -> Color(0xFF5B21B6)
                                                    else -> Color(0xFF64748B)
                                                },
                                                modifier = Modifier.padding(top = 3.dp, start = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val inlineItems = selectedInlineUrls.mapIndexed { i, imgUrl ->
                                        ArticleImageItem(
                                            id = "ext_img_${imgUrl.hashCode()}_$i",
                                            url = imgUrl,
                                            caption = "",
                                            altText = snap.title,
                                            displayOrder = i
                                        )
                                    }
                                    onApplyImportMetadata?.invoke(
                                        snap.fetchedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                        snap.contentHash
                                    )
                                    onApplySubLinks?.invoke(snap.internalSubLinks)
                                    onApplyExtracted(
                                        snap.sourceUrl.ifBlank { urlInput.trim() },
                                        snap.title,
                                        "",
                                        snap.summary,
                                        snap.markdownContent,
                                        selectedCoverUrl,
                                        inlineItems,
                                        snap.authorName,
                                        snap.publishedDate,
                                        snap.sourceWebsiteName
                                    )
                                    Toast.makeText(
                                        context,
                                        "Extracted article loaded into editor. Review and edit before publishing.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag("admin_article_apply_extracted_btn")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Apply to Editor", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { extractedSnapshot = null },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text("Dismiss", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Local Image Picker & Inline Media Manager for the Admin Panel.
 * Supports:
 * - Zero-permission Device Gallery picker (PickVisualMedia / PickMultipleVisualMedia)
 * - Device Files picker (OpenDocument / OpenMultipleDocuments for JPEG, PNG, WebP)
 * - Crop & reposition via existing rememberAdminImageCropPicker
 * - Replace / Remove with Cloudflare R2 ASSETS_BUCKET cleanup & Coil eviction
 * - Editable Captions & Alt Text
 * - Drag-and-drop vertical reordering + Up/Down arrow controls
 * - Live upload progress indicator & image metadata (format, dimensions, size)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArticleLocalImageManagerCard(
    activeAppId: String,
    coverImageUrl: String,
    onCoverImageChanged: (String) -> Unit,
    inlineImages: List<ArticleImageItem>,
    onInlineImagesChanged: (List<ArticleImageItem>) -> Unit,
    onInsertImageMarkdown: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var uploadStatusText by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf<String?>(null) }
    var replaceTargetIndex by remember { mutableStateOf<Int?>(null) }

    fun handleCoverUri(uri: Uri) {
        isUploading = true
        uploadProgress = 0.08f
        uploadStatusText = "Compressing & uploading featured cover image..."
        uploadError = null
        scope.launch {
            val res = ArticleImageUploadHelper.uploadLocalArticleImage(
                context = context,
                appId = activeAppId,
                uri = uri,
                displayOrder = 0,
                onProgress = { uploadProgress = it }
            )
            isUploading = false
            uploadStatusText = ""
            res.onSuccess { uploaded ->
                onCoverImageChanged(uploaded.url)
                Toast.makeText(
                    context,
                    "Cover uploaded (${uploaded.format} ${uploaded.dimensions} • ${ArticleImageUploadHelper.formatFileSize(uploaded.sizeBytes)})",
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                uploadError = err.message ?: "Cover upload failed."
            }
        }
    }

    fun handleInlineUris(uris: List<Uri>, replaceIdx: Int? = null) {
        if (uris.isEmpty()) return
        isUploading = true
        uploadProgress = 0.05f
        uploadError = null
        scope.launch {
            val currentList = inlineImages.toMutableList()
            var uploadedCount = 0
            uris.forEachIndexed { idx, uri ->
                uploadStatusText = "Uploading image ${idx + 1} of ${uris.size}..."
                val res = ArticleImageUploadHelper.uploadLocalArticleImage(
                    context = context,
                    appId = activeAppId,
                    uri = uri,
                    displayOrder = replaceIdx ?: currentList.size,
                    onProgress = { p ->
                        uploadProgress = ((idx + p) / uris.size.toFloat()).coerceIn(0.05f, 1f)
                    }
                )
                res.onSuccess { uploaded ->
                    uploadedCount++
                    if (replaceIdx != null && replaceIdx in currentList.indices && idx == 0) {
                        val old = currentList[replaceIdx]
                        ArticleImageUploadHelper.deleteArticleImageFromStorage(context, old)
                        currentList[replaceIdx] = uploaded.copy(
                            caption = old.caption,
                            altText = old.altText,
                            localizedCaptions = old.localizedCaptions,
                            displayOrder = replaceIdx
                        )
                    } else {
                        currentList.add(uploaded.copy(displayOrder = currentList.size))
                    }
                }.onFailure { err ->
                    uploadError = err.message ?: "Image upload failed."
                }
            }
            val normalized = currentList.mapIndexed { i, item -> item.copy(displayOrder = i) }
            onInlineImagesChanged(normalized)
            isUploading = false
            uploadStatusText = ""
            if (uploadedCount > 0) {
                Toast.makeText(context, "$uploadedCount image(s) uploaded to R2.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Cover Crop Picker (Gallery + Crop 16:9)
    val coverCropPicker = rememberAdminImageCropPicker(
        spec = UploadImageType.LOGIN_CAROUSEL,
        onCroppedImage = { croppedUri -> handleCoverUri(croppedUri) }
    )
    // Cover Device File Picker (JPEG/PNG/WebP)
    val coverFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handleCoverUri(uri)
    }

    // Inline Multi-Gallery Picker (Zero-permission Photo Picker)
    val inlineGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        handleInlineUris(uris)
    }
    // Inline Multi-Device File Picker (JPEG/PNG/WebP)
    val inlineFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        handleInlineUris(uris)
    }
    // Replace Single Inline Image with Crop (4:3)
    val replaceInlineCropPicker = rememberAdminImageCropPicker(
        spec = UploadImageType.SUBJECT_IMAGE,
        onCroppedImage = { croppedUri ->
            val idx = replaceTargetIndex
            replaceTargetIndex = null
            handleInlineUris(listOf(croppedUri), replaceIdx = idx)
        }
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF0FDF4),
        border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
        modifier = modifier.fillMaxWidth().testTag("admin_article_image_manager_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Local Image Picker & Inline Gallery",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF14532D)
                    )
                    Text(
                        text = "Pick JPEG, PNG or WebP from Gallery or Device Files. Uploads to Cloudflare R2 with auto-compression.",
                        fontSize = 11.sp,
                        color = Color(0xFF166534)
                    )
                }
            }

            if (isUploading) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = uploadStatusText.ifBlank { "Uploading image..." },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF166534)
                    )
                    LinearProgressIndicator(
                        progress = { uploadProgress.coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF15803D)
                    )
                }
            }

            uploadError?.let { err ->
                Text(err, fontSize = 11.5.sp, color = Color(0xFFB91C1C), fontWeight = FontWeight.Medium)
            }

            // Featured Cover Image Section
            Text(
                text = "FEATURED THUMBNAIL / COVER IMAGE",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF166534),
                letterSpacing = 0.6.sp
            )
            if (coverImageUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                ) {
                    AppFhdImage(
                        imageUrl = coverImageUrl,
                        contentDescription = "Featured cover preview",
                        contentScale = ContentScale.Fit,
                        preserveAspectRatio = true,
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = { onCoverImageChanged("") },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC991B1B))
                            .testTag("admin_article_remove_cover_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Remove cover", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { coverCropPicker() },
                    enabled = !isUploading,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("admin_article_pick_cover_gallery_btn")
                ) {
                    Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (coverImageUrl.isBlank()) "Gallery + Crop Cover" else "Replace & Crop Cover", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { coverFilePicker.launch(ArticleImageUploadHelper.SUPPORTED_IMAGE_MIME_TYPES) },
                    enabled = !isUploading,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("admin_article_pick_cover_file_btn")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cover from Files", fontSize = 12.sp)
                }
            }

            HorizontalDivider(color = Color(0xFFBBF7D0))

            // Inline Images Section
            Text(
                text = "INLINE ARTICLE IMAGES (${inlineImages.size})",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF166534),
                letterSpacing = 0.6.sp
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        inlineGalleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isUploading,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("admin_article_add_inline_gallery_btn")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add from Gallery", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { inlineFilePicker.launch(ArticleImageUploadHelper.SUPPORTED_IMAGE_MIME_TYPES) },
                    enabled = !isUploading,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("admin_article_add_inline_files_btn")
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add from Files", fontSize = 12.sp)
                }
            }

            inlineImages.forEachIndexed { index, item ->
                var accumulatedDragY by remember(item.id, index) { mutableFloatStateOf(0f) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFD1FAE5)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(item.id, index, inlineImages.size) {
                            detectVerticalDragGestures(
                                onDragEnd = { accumulatedDragY = 0f },
                                onDragCancel = { accumulatedDragY = 0f }
                            ) { _, dragAmount ->
                                accumulatedDragY += dragAmount
                                if (accumulatedDragY > 72f && index < inlineImages.lastIndex) {
                                    accumulatedDragY = 0f
                                    val mutable = inlineImages.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index + 1, moved)
                                    onInlineImagesChanged(mutable.mapIndexed { i, it -> it.copy(displayOrder = i) })
                                } else if (accumulatedDragY < -72f && index > 0) {
                                    accumulatedDragY = 0f
                                    val mutable = inlineImages.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index - 1, moved)
                                    onInlineImagesChanged(mutable.mapIndexed { i, it -> it.copy(displayOrder = i) })
                                }
                            }
                        }
                        .testTag("admin_article_inline_img_item_$index")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = "Drag to reorder image",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(20.dp)
                            )
                            AppFhdImage(
                                imageUrl = item.url,
                                contentDescription = item.altText.ifBlank { "Inline image ${index + 1}" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF1F5F9))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Image #${index + 1}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                val metaLabel = listOfNotNull(
                                    item.format.takeIf { it.isNotBlank() },
                                    item.dimensions.takeIf { it.isNotBlank() },
                                    ArticleImageUploadHelper.formatFileSize(item.sizeBytes).takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (metaLabel.isNotBlank()) {
                                    Text(metaLabel, fontSize = 10.5.sp, color = Color(0xFF64748B))
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val mutable = inlineImages.toMutableList()
                                        val moved = mutable.removeAt(index)
                                        mutable.add(index - 1, moved)
                                        onInlineImagesChanged(mutable.mapIndexed { i, it -> it.copy(displayOrder = i) })
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move image up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (index < inlineImages.lastIndex) {
                                        val mutable = inlineImages.toMutableList()
                                        val moved = mutable.removeAt(index)
                                        mutable.add(index + 1, moved)
                                        onInlineImagesChanged(mutable.mapIndexed { i, it -> it.copy(displayOrder = i) })
                                    }
                                },
                                enabled = index < inlineImages.lastIndex,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move image down", modifier = Modifier.size(18.dp))
                            }
                        }

                        OutlinedTextField(
                            value = item.caption,
                            onValueChange = { newCap ->
                                val mutable = inlineImages.toMutableList()
                                val updatedCaps = item.localizedCaptions.toMutableMap().apply {
                                    if (newCap.isNotBlank()) put("en", newCap) else remove("en")
                                }
                                mutable[index] = item.copy(caption = newCap, localizedCaptions = updatedCaps)
                                onInlineImagesChanged(mutable)
                            },
                            label = { Text("Caption (translatable)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )
                        OutlinedTextField(
                            value = item.altText,
                            onValueChange = { newAlt ->
                                val mutable = inlineImages.toMutableList()
                                mutable[index] = item.copy(altText = newAlt)
                                onInlineImagesChanged(mutable)
                            },
                            label = { Text("Alt Text (Accessibility)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    replaceTargetIndex = index
                                    replaceInlineCropPicker()
                                },
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) {
                                Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Crop / Replace", fontSize = 11.5.sp)
                            }
                            if (onInsertImageMarkdown != null) {
                                TextButton(
                                    onClick = {
                                        val label = item.caption.ifBlank { item.altText.ifBlank { "Image ${index + 1}" } }
                                        onInsertImageMarkdown("\n![$label](${item.url})\n")
                                    },
                                    modifier = Modifier.heightIn(min = 38.dp)
                                ) {
                                    Icon(Icons.Default.AddComment, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Insert in Body", fontSize = 11.5.sp)
                                }
                            }
                            TextButton(
                                onClick = {
                                    val target = inlineImages[index]
                                    val remaining = inlineImages.filterIndexed { i, _ -> i != index }
                                        .mapIndexed { i, it -> it.copy(displayOrder = i) }
                                    onInlineImagesChanged(remaining)
                                    scope.launch {
                                        ArticleImageUploadHelper.deleteArticleImageFromStorage(context, target)
                                    }
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFB91C1C)),
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact, responsive Grid Card for Admin Panel Article Management.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminArticleGridCard(
    article: CurrentAffair,
    secondaryLanguage: SupportedLanguage?,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onEdit: () -> Unit,
    onPreview: () -> Unit,
    onOpenTranslations: () -> Unit,
    onTogglePublish: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPublished = article.status.equals("PUBLISHED", ignoreCase = true)
    val isScheduled = article.status.equals("SCHEDULED", ignoreCase = true)
    val secStatus = secondaryLanguage?.let { article.resolvedTranslationStatus(it.code) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) Color(0xFF059669) else Color(0xFFE2E8F0)
        ),
        shadowElevation = 1.5.dp,
        modifier = modifier.fillMaxWidth().testTag("admin_article_grid_card_${article.id}")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC))
                    )
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Thumbnail + Status/Featured Overlay + Selection Checkbox
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF1F5F9))
            ) {
                val thumbUrl = article.imageUrl?.takeIf { it.isNotBlank() }
                    ?: article.resolveImageItems().firstOrNull()?.url
                if (!thumbUrl.isNullOrBlank()) {
                    AppFhdImage(
                        imageUrl = thumbUrl,
                        contentDescription = article.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Article,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xDDFFFFFF))
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        isPublished -> Color(0xE6059669)
                        isScheduled -> Color(0xE67C3AED)
                        else -> Color(0xE6D97706)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = article.status.ifBlank { "DRAFT" }.uppercase(),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                if (article.isFeatured) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xE6FEF3C7),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "★ Featured",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Category & Metadata
            Text(
                text = listOfNotNull(
                    article.category.takeIf { it.isNotBlank() },
                    article.publishedDate.takeIf { it.isNotBlank() },
                    "${article.readTimeMinutes.coerceAtLeast(1)}m"
                ).joinToString(" • "),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF047857),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = article.title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )

            val subLine = article.subtitle.ifBlank { article.summary }
            if (subLine.isNotBlank()) {
                Text(
                    text = subLine,
                    fontSize = 11.5.sp,
                    color = Color(0xFF475569),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 15.sp
                )
            }

            // Translation Status Pill
            if (secondaryLanguage != null && secStatus != null) {
                val (bg, fg, label) = when (secStatus) {
                    TranslationWorkflowStatus.APPROVED -> Triple(
                        Color(0xFFDCFCE7), Color(0xFF166534), "${secondaryLanguage.nativeLabel}: Approved"
                    )
                    TranslationWorkflowStatus.PENDING, TranslationWorkflowStatus.PENDING_VERIFICATION -> Triple(
                        Color(0xFFFEF3C7), Color(0xFF92400E), "${secondaryLanguage.nativeLabel}: Pending Review"
                    )
                    TranslationWorkflowStatus.REJECTED, TranslationWorkflowStatus.FAILED -> Triple(
                        Color(0xFFFEE2E2), Color(0xFF991B1B), "${secondaryLanguage.nativeLabel}: Needs Fix"
                    )
                    else -> Triple(
                        Color(0xFFF1F5F9), Color(0xFF475569), "${secondaryLanguage.nativeLabel}: Not Translated"
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Compact Action Bar
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 38.dp).testTag("admin_art_grid_edit_${article.id}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Edit", fontSize = 11.5.sp)
                }
                TextButton(
                    onClick = onOpenTranslations,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 38.dp).testTag("admin_art_grid_translate_${article.id}")
                ) {
                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Translate", fontSize = 11.5.sp)
                }
                TextButton(
                    onClick = onPreview,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 38.dp).testTag("admin_art_grid_preview_${article.id}")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Preview", fontSize = 11.5.sp)
                }
                TextButton(
                    onClick = onTogglePublish,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 38.dp).testTag("admin_art_grid_publish_${article.id}")
                ) {
                    Text(
                        text = if (isPublished) "Unpublish" else "Publish",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isPublished) Color(0xFFD97706) else Color(0xFF059669)
                    )
                }
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFB91C1C)),
                    modifier = Modifier.heightIn(min = 38.dp).testTag("admin_art_grid_delete_${article.id}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Delete", fontSize = 11.5.sp)
                }
            }
        }
    }
}
