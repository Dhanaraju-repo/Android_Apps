package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.util.LruCache
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import com.example.util.PdfUploadMetricsCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Online PDF Document Viewer Component.
 * Features:
 * - Back and Home navigation.
 * - Zoom In (+), Zoom Out (-), Reset Zoom, and pinch-to-zoom gestures.
 * - Online viewing only (temporary rendering in cacheDir, never downloaded to permanent storage or offline sync).
 * - End of Document sequence navigation (Previous Topic, Next Topic, or Completed badge).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    pdfUrl: String,
    pdfTitle: String,
    subjectId: String = "",
    unitId: String = "",
    topicId: String = "",
    fallbackSubject: Subject? = null,
    fallbackUnit: UnitModel? = null,
    fallbackTopic: TopicModel? = null,
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateToSubscription: () -> Unit = {},
    onNavigateToTopicPdf: (subjectId: String, unitId: String, topicId: String, pdfTitle: String, pdfUrl: String, topicModel: TopicModel) -> Unit = { _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(true) }
    var loadingStatusText by remember { mutableStateOf("Loading PDF Document online...") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pdfSession by remember { mutableStateOf<LazyPdfDocumentSession?>(null) }
    var totalPages by remember { mutableIntStateOf(0) }

    // Zoom & Pan state (Pinch-to-zoom + controls)
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val currentAppId by SampleData.currentActiveAppId
    val resolvedSubject = remember(subjectId, fallbackSubject) {
        SampleData.subjectsState.find { it.id == subjectId } ?: fallbackSubject
    }
    val resolvedUnit = remember(resolvedSubject, unitId, fallbackUnit) {
        resolvedSubject?.units?.find { it.id == unitId } ?: fallbackUnit
    }
    val resolvedTopic = remember(resolvedUnit, topicId, fallbackTopic) {
        resolvedUnit?.topics?.find { it.id == topicId } ?: fallbackTopic
    }
    val isAdminViewingPdf = remember(context) {
        com.example.util.AdminSessionManager.isAdminLoggedIn(context)
    }
    val matchedPdfRecord = remember(pdfUrl, subjectId, unitId, topicId, SampleData.pdfDocumentsState.size) {
        SampleData.pdfDocumentsState.firstOrNull { doc ->
            doc.pdfUrl.trim().equals(pdfUrl.trim(), ignoreCase = true) &&
                (subjectId.isBlank() || doc.subjectId.equals(subjectId, ignoreCase = true)) &&
                (unitId.isBlank() || doc.unitId.equals(unitId, ignoreCase = true)) &&
                (topicId.isBlank() || doc.topicId.equals(topicId, ignoreCase = true))
        }
    }
    val isSyllabusScopedPdf = remember(subjectId) {
        subjectId.isNotBlank() && !subjectId.equals("subj-current-affairs", ignoreCase = true)
    }
    val isProtectedR2Url = remember(pdfUrl) {
        com.example.util.CloudflareR2Client.isCloudflareDocumentUrl(pdfUrl.trim())
    }
    val isFirebaseStoragePdfUrl = remember(pdfUrl) {
        com.example.util.CloudflareR2Client.isPrivateFirebaseStorageDownloadUrl(pdfUrl.trim())
    }
    val resolvedPdfAppId = remember(resolvedSubject, matchedPdfRecord, currentAppId) {
        resolvedSubject?.appId?.takeIf { it.isNotBlank() }
            ?: matchedPdfRecord?.appId?.takeIf { it.isNotBlank() }
            ?: currentAppId
    }
    val hasPremiumForPdf = isAdminViewingPdf ||
        (isSyllabusScopedPdf && SampleData.canAccessSubjectContent(subjectId, resolvedPdfAppId)) ||
        SampleData.hasPremiumEntitlementForApp(resolvedPdfAppId)
    val requiresPremiumForPdf = isSyllabusScopedPdf || isProtectedR2Url || isFirebaseStoragePdfUrl
    if (requiresPremiumForPdf && !hasPremiumForPdf) {
        androidx.activity.compose.BackHandler { onNavigateBack() }
        Scaffold(
            topBar = {
                com.example.ui.components.PremiumSectionHeader(
                    title = "Premium Document",
                    level = com.example.ui.components.HeaderLevel.TOPIC,
                    onBack = onNavigateBack,
                    onNavigateToHome = onNavigateHome
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, Color(0xFFFFD700)),
                    modifier = Modifier.fillMaxWidth().testTag("pdf_premium_blocked_card")
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        com.example.ui.components.PremiumCornerLockIcon(
                            contentDescription = "Premium PDF locked",
                            sizeDp = 52,
                            iconSizeDp = 26
                        )
                        Text(
                            text = "Premium Subscription Required",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "This PDF document is protected. Upgrade to an active Premium plan for this app to read study documents.",
                            fontSize = 13.sp,
                            color = Color(0xFF475569)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Go Back")
                            }
                            Button(
                                onClick = onNavigateToSubscription,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("pdf_upgrade_cta_btn")
                            ) {
                                Text("Upgrade Now")
                            }
                        }
                    }
                }
            }
        }
        return
    }
    val isPdfAccessAllowed = remember(isAdminViewingPdf, resolvedSubject, resolvedUnit, resolvedTopic, matchedPdfRecord, pdfUrl) {
        val isSyllabusScoped = subjectId.isNotBlank() && !subjectId.equals("subj-current-affairs", ignoreCase = true)
        if (!isSyllabusScoped) {
            isAdminViewingPdf || (matchedPdfRecord?.isPublished ?: true)
        } else {
            com.example.util.ContentVisibilityResolver.canAccessFormat(
                isAdmin = isAdminViewingPdf,
                subject = resolvedSubject,
                unit = resolvedUnit,
                topic = resolvedTopic,
                format = com.example.util.LearningContentFormat.PDF,
                itemPublished = matchedPdfRecord?.isPublished ?: true
            )
        }
    }
    if (!isPdfAccessAllowed) {
        androidx.activity.compose.BackHandler { onNavigateBack() }
        Scaffold(
            topBar = {
                com.example.ui.components.PremiumSectionHeader(
                    title = "Document Unavailable",
                    level = com.example.ui.components.HeaderLevel.TOPIC,
                    onBack = onNavigateBack,
                    onNavigateToHome = onNavigateHome
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth().testTag("pdf_access_blocked_card")
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "Document unavailable",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "PDF Document Unavailable",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "This PDF document is currently hidden or unpublished by the administrator.",
                            fontSize = 13.sp,
                            color = Color(0xFF475569)
                        )
                        Button(onClick = onNavigateBack, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Go Back")
                        }
                    }
                }
            }
        }
        return
    }

    // Sequence topics calculation for end-of-document navigation
    val allTopicsInUnit = remember(resolvedUnit) {
        resolvedUnit?.topics ?: emptyList()
    }
    val currentTopicIndex = remember(allTopicsInUnit, topicId) {
        allTopicsInUnit.indexOfFirst { it.id == topicId }
    }
    val prevTopic = remember(allTopicsInUnit, currentTopicIndex) {
        if (currentTopicIndex > 0) allTopicsInUnit[currentTopicIndex - 1] else null
    }
    val nextTopic = remember(allTopicsInUnit, currentTopicIndex) {
        if (currentTopicIndex >= 0 && currentTopicIndex < allTopicsInUnit.size - 1) {
            allTopicsInUnit[currentTopicIndex + 1]
        } else null
    }
    val isFinalTopic = remember(currentTopicIndex, allTopicsInUnit.size) {
        topicId.isNotBlank() && (currentTopicIndex == allTopicsInUnit.size - 1 || allTopicsInUnit.isEmpty())
    }

    DisposableEffect(pdfUrl) {
        onDispose {
            pdfSession?.close()
            pdfSession = null
        }
    }

    fun loadPdfFromUrl() {
        isLoading = true
        loadingStatusText = "Loading PDF Document..."
        errorMessage = null
        pdfSession?.close()
        pdfSession = null

        coroutineScope.launch(Dispatchers.IO) {
            var tempFileToManage: File? = null
            var deleteTempOnClose = false
            try {
                val sourcePdfUrl = pdfUrl.trim()
                val legacyWorkerUrl =
                    com.example.util.CloudflareR2Client.privateDocumentWorkerUrlFromFirebaseDownloadUrl(
                        sourcePdfUrl,
                        resolvedPdfAppId
                    )
                if (
                    com.example.util.CloudflareR2Client.isPrivateFirebaseStorageDownloadUrl(sourcePdfUrl) &&
                    legacyWorkerUrl == null
                ) {
                    throw SecurityException(
                        "Firebase Storage PDF links are not opened directly. The private PDF must be available through the authenticated Worker."
                    )
                }
                if (
                    isSyllabusScopedPdf &&
                    legacyWorkerUrl == null &&
                    !com.example.util.CloudflareR2Client.isCloudflareDocumentUrl(sourcePdfUrl)
                ) {
                    throw SecurityException(
                        "Syllabus PDFs must use the authenticated Cloudflare Worker document route."
                    )
                }
                val resolvedPdfUrl = legacyWorkerUrl
                    ?: com.example.util.CdnConfigManager.resolveImageUrl(sourcePdfUrl)
                    ?: sourcePdfUrl
                val targetFile: File

                if (resolvedPdfUrl.startsWith("file:///android_asset/", ignoreCase = true)) {
                    val tempFile = File.createTempFile("view_asset_doc_", ".pdf", context.cacheDir)
                    tempFile.deleteOnExit()
                    tempFileToManage = tempFile
                    deleteTempOnClose = true
                    val assetName = resolvedPdfUrl.removePrefix("file:///android_asset/")
                    context.assets.open(assetName).use { input ->
                        streamCopyWithProgress(input, tempFile, -1L) {}
                    }
                    targetFile = tempFile
                } else if (resolvedPdfUrl.startsWith("http://", ignoreCase = true) ||
                    resolvedPdfUrl.startsWith("https://", ignoreCase = true)
                ) {
                    val offlineCacheFile = com.example.data.CatalogPersistenceStore.getOfflinePdfCacheFile(
                        context = context,
                        pdfUrl = resolvedPdfUrl
                    )
                    val isProtectedR2Doc = com.example.util.CloudflareR2Client.isCloudflareDocumentUrl(resolvedPdfUrl)
                    val requiresEntitlementForDownload = isProtectedR2Doc || isSyllabusScopedPdf
                    if (requiresEntitlementForDownload && !isProtectedR2Doc) {
                        throw SecurityException(
                            "Private PDFs must use the authenticated Cloudflare Worker document route."
                        )
                    }
                    if (!requiresEntitlementForDownload &&
                        com.example.data.CatalogPersistenceStore.isValidPdfFile(offlineCacheFile)
                    ) {
                        loadingStatusText = "Opening cached PDF..."
                        targetFile = offlineCacheFile
                    } else {
                        val stagingFile = File(offlineCacheFile.parentFile, "${offlineCacheFile.name}.tmp")
                        tempFileToManage = stagingFile
                        deleteTempOnClose = true

                        val client = OkHttpClient.Builder()
                            .followRedirects(true)
                            .followSslRedirects(true)
                            .connectTimeout(30, TimeUnit.SECONDS)
                            .readTimeout(120, TimeUnit.SECONDS)
                            .addInterceptor(com.example.util.CloudflareR2Client.workerFallbackInterceptor())
                            .build()
                        if (requiresEntitlementForDownload) {
                            loadingStatusText = "Verifying active subscription & opening secure PDF..."
                        }

                        suspend fun executePdfFetch(forceRefreshToken: Boolean): okhttp3.Response {
                            val request = if (isProtectedR2Doc) {
                                com.example.util.CloudflareR2Client.buildAuthenticatedDocumentRequest(
                                    pdfUrl = resolvedPdfUrl,
                                    appId = resolvedPdfAppId,
                                    forceRefreshToken = forceRefreshToken
                                )
                            } else {
                                Request.Builder()
                                    .url(resolvedPdfUrl)
                                    .header("Accept", "application/pdf,*/*")
                                    .build()
                            }
                            return client.newCall(request).execute()
                        }

                        var response = executePdfFetch(forceRefreshToken = false)
                        if (isProtectedR2Doc && response.code == 401) {
                            response.close()
                            response = executePdfFetch(forceRefreshToken = true)
                        }

                        response.use { res ->
                            if (!res.isSuccessful) {
                                if (isProtectedR2Doc) {
                                    val errBody = res.body?.string()
                                    throw com.example.util.CloudflareR2Client.parseWorkerErrorMessage(res.code, errBody)
                                }
                                throw Exception("HTTP ${res.code}: Failed to load PDF document")
                            }
                            val body = res.body ?: throw Exception("PDF document body is empty")
                            val contentLength = body.contentLength()
                            if (contentLength > 0L) {
                                val freeBytes = StatFs(context.filesDir.absolutePath).availableBytes
                                if (contentLength + 20L * 1024L * 1024L > freeBytes) {
                                    throw Exception(
                                        "Insufficient device storage (${PdfUploadMetricsCalculator.formatByteSize(freeBytes)} free) to open ${PdfUploadMetricsCalculator.formatByteSize(contentLength)} PDF."
                                    )
                                }
                            }
                            streamCopyWithProgress(
                                input = body.byteStream(),
                                destFile = stagingFile,
                                totalExpectedBytes = contentLength
                            ) { transferred ->
                                loadingStatusText = if (contentLength > 0L) {
                                    val pct = ((transferred * 100.0) / contentLength).toInt().coerceIn(0, 100)
                                    "Loading PDF (${PdfUploadMetricsCalculator.formatByteSize(transferred)} / ${PdfUploadMetricsCalculator.formatByteSize(contentLength)} • $pct%)..."
                                } else {
                                    "Loading PDF (${PdfUploadMetricsCalculator.formatByteSize(transferred)})..."
                                }
                            }
                        }

                        if (!com.example.data.CatalogPersistenceStore.isValidPdfFile(stagingFile)) {
                            stagingFile.delete()
                            throw Exception("The remote file is not a valid PDF document.")
                        }

                        if (isProtectedR2Doc) {
                            // Protected R2 PDFs are online-view-only; keep in temp staging and delete on close.
                            deleteTempOnClose = true
                            targetFile = stagingFile
                        } else {
                            if (offlineCacheFile.exists()) offlineCacheFile.delete()
                            val cachedSuccessfully = stagingFile.renameTo(offlineCacheFile)
                            if (cachedSuccessfully) {
                                tempFileToManage = null
                                deleteTempOnClose = false
                                targetFile = offlineCacheFile
                            } else {
                                targetFile = stagingFile
                            }
                        }
                    }
                } else if (resolvedPdfUrl.startsWith("content://", ignoreCase = true)) {
                    val tempFile = File.createTempFile("view_content_doc_", ".pdf", context.cacheDir)
                    tempFile.deleteOnExit()
                    tempFileToManage = tempFile
                    deleteTempOnClose = true
                    val uri = Uri.parse(resolvedPdfUrl)
                    val inputStream = context.contentResolver.openInputStream(uri)
                        ?: throw Exception("Could not open content stream from URI: $resolvedPdfUrl")
                    inputStream.use { input ->
                        streamCopyWithProgress(input, tempFile, -1L) { transferred ->
                            loadingStatusText = "Opening PDF (${PdfUploadMetricsCalculator.formatByteSize(transferred)})..."
                        }
                    }
                    targetFile = tempFile
                } else {
                    val decodedLocalPath = if (resolvedPdfUrl.startsWith("file://", ignoreCase = true)) {
                        runCatching { Uri.parse(resolvedPdfUrl).path }.getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: runCatching {
                                java.net.URLDecoder.decode(resolvedPdfUrl.removePrefix("file://"), "UTF-8")
                            }.getOrElse { resolvedPdfUrl.removePrefix("file://") }
                    } else {
                        resolvedPdfUrl
                    }
                    val srcFile = File(decodedLocalPath)
                    if (!srcFile.exists() || !srcFile.isFile) {
                        throw Exception("Local PDF file not found at: $decodedLocalPath")
                    }
                    targetFile = srcFile
                }

                if (!com.example.data.CatalogPersistenceStore.isValidPdfFile(targetFile)) {
                    throw Exception("Unable to open PDF: the file appears corrupted or is not a valid PDF.")
                }

                val pfd = ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val count = renderer.pageCount
                if (count <= 0) {
                    renderer.close()
                    pfd.close()
                    throw Exception("This PDF document contains no renderable pages.")
                }
                val densityDpi = context.resources.displayMetrics.densityDpi
                val scaleFactor = (densityDpi / 160f).coerceIn(1.25f, 2.0f)

                val session = LazyPdfDocumentSession(
                    fileToDelete = if (deleteTempOnClose) tempFileToManage else null,
                    pfd = pfd,
                    renderer = renderer,
                    pageCount = count,
                    scaleFactor = scaleFactor
                )

                withContext(Dispatchers.Main) {
                    pdfSession = session
                    totalPages = count
                    isLoading = false
                }
            } catch (e: Exception) {
                if (deleteTempOnClose) {
                    tempFileToManage?.delete()
                }
                withContext(Dispatchers.Main) {
                    errorMessage = e.localizedMessage ?: "Failed to load PDF document"
                    isLoading = false
                }
            }
        }
    }

    LaunchedEffect(pdfUrl) {
        loadPdfFromUrl()
    }

    val listState = rememberLazyListState()
    val currentPageIndex by remember(totalPages) {
        derivedStateOf {
            if (totalPages <= 0) 0
            else listState.firstVisibleItemIndex.coerceIn(0, totalPages - 1)
        }
    }
    var showJumpToPageDialog by remember { mutableStateOf(false) }
    var jumpPageInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            val pdfTheme = com.example.ui.components.PremiumHeaderThemes.PdfViewer
            com.example.ui.components.PremiumPastelHeaderSurface(
                theme = pdfTheme,
                modifier = Modifier.testTag("pdf_viewer_top_bar")
            ) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Column {
                            Text(
                                text = pdfTitle.ifBlank { "PDF Document" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = pdfTheme.inkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (totalPages > 0) {
                                Text(
                                    text = "Online Document • $totalPages Pages",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pdfTheme.subtitleColor
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pdf_viewer_back_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = pdfTheme.buttonBgColor,
                                    border = BorderStroke(1.dp, pdfTheme.buttonBorderColor),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = pdfTheme.inkColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onNavigateHome,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pdf_viewer_home_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = pdfTheme.buttonBgColor,
                                    border = BorderStroke(1.dp, pdfTheme.buttonBorderColor),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Home,
                                            contentDescription = "Home",
                                            tint = pdfTheme.accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        // Zoom Out (-)
                        IconButton(
                            onClick = { scale = (scale - 0.25f).coerceAtLeast(0.8f) },
                            modifier = Modifier.testTag("pdf_viewer_zoom_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomOut,
                                contentDescription = "Zoom Out",
                                tint = pdfTheme.inkColor
                            )
                        }
                        // Zoom In (+)
                        IconButton(
                            onClick = { scale = (scale + 0.25f).coerceAtMost(3.5f) },
                            modifier = Modifier.testTag("pdf_viewer_zoom_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "Zoom In",
                                tint = pdfTheme.accentColor
                            )
                        }
                        // Reset Zoom
                        if (scale != 1f) {
                            IconButton(
                                onClick = { scale = 1f; offsetX = 0f; offsetY = 0f },
                                modifier = Modifier.testTag("pdf_viewer_reset_zoom_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = "Reset Zoom",
                                    tint = pdfTheme.accentColor
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        },
        bottomBar = {
            if (!isLoading && errorMessage == null && totalPages > 0) {
                Surface(
                    color = Color(0xFF0F172A),
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .testTag("pdf_viewer_page_nav_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (currentPageIndex > 0) {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(currentPageIndex - 1)
                                    }
                                }
                            },
                            enabled = currentPageIndex > 0,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFF1E293B),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF0F172A),
                                disabledContentColor = Color(0xFF475569)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("pdf_viewer_prev_page_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Previous Page",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Prev", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Surface(
                            onClick = {
                                jumpPageInput = (currentPageIndex + 1).toString()
                                showJumpToPageDialog = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF1E293B),
                            border = BorderStroke(1.dp, Color(0xFF334155)),
                            modifier = Modifier.testTag("pdf_viewer_page_indicator_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Page ${currentPageIndex + 1} / $totalPages",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFDE68A)
                                )
                                Text(
                                    text = "• ${(scale * 100).toInt()}%",
                                    fontSize = 11.sp,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                if (currentPageIndex < totalPages - 1) {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(currentPageIndex + 1)
                                    }
                                }
                            },
                            enabled = currentPageIndex < totalPages - 1,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFF2563EB),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF0F172A),
                                disabledContentColor = Color(0xFF475569)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("pdf_viewer_next_page_button")
                        ) {
                            Text("Next", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next Page",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        },
        containerColor = Color(0xFF020617)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PremiumRainbowLoader(
                        size = RainbowLoaderSize.LARGE,
                        contentDesc = loadingStatusText,
                        testTag = "pdf_main_loading_spinner"
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = loadingStatusText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE2E8F0)
                    )
                }
            } else if (errorMessage != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Unable to View PDF Document",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage ?: "",
                        fontSize = 12.5.sp,
                        color = Color(0xFF94A3B8),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = { loadPdfFromUrl() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Loading PDF")
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(0.8f, 3.5f)
                                if (scale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        },
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(count = totalPages, key = { pageIndex -> "pdf_page_$pageIndex" }) { index ->
                        val activeSession = pdfSession
                        var pageBitmap by remember(activeSession, index) {
                            mutableStateOf(activeSession?.getCachedPage(index))
                        }

                        LaunchedEffect(activeSession, index) {
                            if (pageBitmap == null && activeSession != null) {
                                pageBitmap = withContext(Dispatchers.IO) {
                                    activeSession.renderPage(index)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            shape = RoundedCornerShape(6.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column {
                                val bmp = pageBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Page ${index + 1}",
                                        modifier = Modifier.fillMaxWidth(),
                                        contentScale = ContentScale.FillWidth
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(420.dp)
                                            .background(Color(0xFFF8FAFC)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PremiumRainbowLoader(
                                            size = RainbowLoaderSize.MEDIUM,
                                            contentDesc = "Loading page ${index + 1}",
                                            testTag = "pdf_page_loading_spinner"
                                        )
                                    }
                                }
                                Text(
                                    text = "Page ${index + 1} of $totalPages",
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(4.dp)
                                )
                            }
                        }
                    }

                    // Bottom Document Navigation: Previous Topic, Next Topic, or Completed Badge
                    item(key = "pdf_end_navigation") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 16.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                            border = BorderStroke(1.dp, Color(0xFF334155))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "End of Document",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF94A3B8)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (prevTopic != null) {
                                        OutlinedButton(
                                            onClick = {
                                                val topicPdfs = SampleData.getPdfsForTopic(
                                                    currentAppId,
                                                    subjectId,
                                                    unitId,
                                                    prevTopic.id
                                                )
                                                val firstPdf = topicPdfs.firstOrNull()
                                                if (firstPdf != null) {
                                                    onNavigateToTopicPdf(
                                                        subjectId,
                                                        unitId,
                                                        prevTopic.id,
                                                        firstPdf.title,
                                                        firstPdf.pdfUrl,
                                                        prevTopic
                                                    )
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        "Previous Topic: ${prevTopic.name}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            border = BorderStroke(1.dp, Color(0xFF475569))
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Prev Topic",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.width(1.dp))
                                    }

                                    if (nextTopic != null) {
                                        Button(
                                            onClick = {
                                                val topicPdfs = SampleData.getPdfsForTopic(
                                                    currentAppId,
                                                    subjectId,
                                                    unitId,
                                                    nextTopic.id
                                                )
                                                val firstPdf = topicPdfs.firstOrNull()
                                                if (firstPdf != null) {
                                                    onNavigateToTopicPdf(
                                                        subjectId,
                                                        unitId,
                                                        nextTopic.id,
                                                        firstPdf.title,
                                                        firstPdf.pdfUrl,
                                                        nextTopic
                                                    )
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        "Next Topic: ${nextTopic.name}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                                        ) {
                                            Text(
                                                text = "Next Topic",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    } else if (isFinalTopic) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = Color(0xFF065F46),
                                            border = BorderStroke(1.dp, Color(0xFF34D399))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = Color(0xFF34D399),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Completed",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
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
        }
    }

    if (showJumpToPageDialog && totalPages > 0) {
        AlertDialog(
            onDismissRequest = { showJumpToPageDialog = false },
            title = { Text("Jump to Page", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a page number between 1 and $totalPages",
                        fontSize = 13.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = jumpPageInput,
                        onValueChange = { input -> jumpPageInput = input.filter { it.isDigit() } },
                        singleLine = true,
                        label = { Text("Page Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pdf_viewer_jump_page_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = jumpPageInput.toIntOrNull()
                        if (target != null && target in 1..totalPages) {
                            showJumpToPageDialog = false
                            coroutineScope.launch {
                                listState.animateScrollToItem(target - 1)
                            }
                        } else {
                            Toast.makeText(context, "Enter a page from 1 to $totalPages", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Go")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpToPageDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private suspend fun streamCopyWithProgress(
    input: InputStream,
    destFile: File,
    totalExpectedBytes: Long,
    onProgress: (Long) -> Unit
) {
    var copied = 0L
    var lastReportAt = 0L
    destFile.outputStream().use { output ->
        val buffer = ByteArray(PdfUploadMetricsCalculator.STREAM_BUFFER_BYTES)
        while (true) {
            coroutineContext.ensureActive()
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            copied += read
            val now = System.currentTimeMillis()
            if (now - lastReportAt >= 250L || (totalExpectedBytes > 0L && copied >= totalExpectedBytes)) {
                lastReportAt = now
                onProgress(copied)
            }
        }
        output.flush()
    }
}

/**
 * Bounded-memory lazy PDF page renderer backed by a synchronized PdfRenderer and LruCache
 * so even multi-hundred-MB or GB-scale PDFs render smoothly without allocating all pages in RAM.
 */
private class LazyPdfDocumentSession(
    private val fileToDelete: File?,
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    val pageCount: Int,
    private val scaleFactor: Float
) : Closeable {

    private val lock = Any()
    @Volatile
    private var closed = false

    private val cacheBytesLimit = minOf(
        (Runtime.getRuntime().maxMemory() / 8L).toInt().coerceAtLeast(8 * 1024 * 1024),
        32 * 1024 * 1024
    )

    private val pageCache = object : LruCache<Int, Bitmap>(cacheBytesLimit) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
    }

    fun getCachedPage(pageIndex: Int): Bitmap? = pageCache.get(pageIndex)

    fun renderPage(pageIndex: Int): Bitmap? {
        if (closed || pageIndex !in 0 until pageCount) return null
        pageCache.get(pageIndex)?.let { return it }

        synchronized(lock) {
            if (closed || pageIndex !in 0 until pageCount) return null
            pageCache.get(pageIndex)?.let { return it }

            return try {
                val page = renderer.openPage(pageIndex)
                val targetWidth = (page.width * scaleFactor).toInt().coerceIn(320, 2200)
                val aspectRatio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                val targetHeight = (targetWidth * aspectRatio).toInt().coerceIn(320, 3200)

                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bitmap)
                canvas.drawColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                pageCache.put(pageIndex, bitmap)
                bitmap
            } catch (_: Exception) {
                null
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            try {
                pageCache.evictAll()
            } catch (_: Exception) {}
            try {
                renderer.close()
            } catch (_: Exception) {}
            try {
                pfd.close()
            } catch (_: Exception) {}
            try {
                fileToDelete?.delete()
            } catch (_: Exception) {}
        }
    }
}

