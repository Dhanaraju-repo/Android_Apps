package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.SampleData
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMagazineContent
import com.example.model.MonthlyMagazineSection
import com.example.model.MonthlyPosterItem
import com.example.ui.components.UploadImageType
import com.example.ui.components.rememberAdminImageCropPicker
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.FirebaseSyncManager
import com.example.util.PdfUploadMetricsCalculator
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Advanced Poster & Independent Magazine Manager.
 * Strictly isolated from Monthly PDF files and navigation.
 */
@Composable
fun AdminCaPosterMagazineSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId

    val editions = SampleData.monthlyCurrentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }.sortedByDescending { CurrentAffairsDepartmentEngine.monthSortKey(it.month, it.year) }

    var selectedEditionId by remember(editions.size) {
        mutableStateOf(editions.firstOrNull()?.id ?: "")
    }
    val edition = editions.find { it.id == selectedEditionId } ?: editions.firstOrNull()

    // Poster editor state
    var editingPosterId by remember { mutableStateOf<String?>(null) }
    var posterTitle by remember { mutableStateOf("") }
    var posterCaption by remember { mutableStateOf("") }
    var posterImageUrl by remember { mutableStateOf("") }
    var posterStoragePath by remember { mutableStateOf("") }
    var posterThemeHex by remember { mutableStateOf("#059669") }
    var posterStatus by remember { mutableStateOf("PUBLISHED") }
    var posterScheduledDate by remember { mutableStateOf("") }
    var posterUploadProgress by remember { mutableFloatStateOf(0f) }
    var isUploadingPosterImg by remember { mutableStateOf(false) }
    var lastFailedPosterUri by remember { mutableStateOf<Uri?>(null) }
    var posterError by remember { mutableStateOf<String?>(null) }
    var isSavingPoster by remember { mutableStateOf(false) }
    var pendingDeletePoster by remember { mutableStateOf<MonthlyPosterItem?>(null) }

    // Separate Magazine editor state
    var magTitle by remember(edition?.id) { mutableStateOf(edition?.magazine?.title ?: "") }
    var magSubtitle by remember(edition?.id) { mutableStateOf(edition?.magazine?.subtitle ?: "") }
    var magSummary by remember(edition?.id) { mutableStateOf(edition?.magazine?.editorialSummary ?: "") }
    var magPdfUrl by remember(edition?.id) { mutableStateOf(edition?.magazine?.magazinePdfUrl ?: "") }
    var magStoragePath by remember(edition?.id) { mutableStateOf(edition?.magazine?.magazineStoragePath ?: "") }
    var magSizeBytes by remember(edition?.id) { mutableLongStateOf(edition?.magazine?.magazineFileSizeBytes ?: 0L) }
    var magStatus by remember(edition?.id) { mutableStateOf(edition?.magazine?.status ?: "PUBLISHED") }
    var magScheduledDate by remember(edition?.id) { mutableStateOf(edition?.magazine?.scheduledDate ?: "") }
    var magSections by remember(edition?.id) { mutableStateOf(edition?.magazine?.sections ?: emptyList()) }
    var newSectionHeading by remember { mutableStateOf("") }
    var newSectionBody by remember { mutableStateOf("") }

    var magUploadProgress by remember { mutableFloatStateOf(0f) }
    var isUploadingMagPdf by remember { mutableStateOf(false) }
    var lastFailedMagPdfUri by remember { mutableStateOf<Uri?>(null) }
    var magError by remember { mutableStateOf<String?>(null) }
    var isSavingMag by remember { mutableStateOf(false) }
    var previewMagPdfUrl by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showPreviewMagazineScreen by remember { mutableStateOf(false) }
    var shareMagazineAll264 by remember { mutableStateOf(true) }

    fun uploadPosterImage(uri: Uri) {
        isUploadingPosterImg = true
        posterUploadProgress = 5f
        posterError = null
        lastFailedPosterUri = null
        scope.launch {
            val res = FirebaseSyncManager.uploadCurrentAffairsImageAndAwait(
                appId = activeAppId,
                imageUri = uri,
                folderSegment = "posters",
                fileName = "poster_${edition?.month ?: "ca"}.jpg",
                onProgress = { pct -> posterUploadProgress = pct }
            )
            isUploadingPosterImg = false
            if (res.isSuccess) {
                val uploaded = res.getOrThrow()
                posterImageUrl = uploaded.downloadUrl
                posterStoragePath = uploaded.storagePath
                Toast.makeText(context, "Poster image uploaded to cloud.", Toast.LENGTH_SHORT).show()
            } else {
                lastFailedPosterUri = uri
                posterError = res.exceptionOrNull()?.message ?: "Poster image upload failed."
            }
        }
    }

    val launchPosterCropPicker = rememberAdminImageCropPicker(
        spec = UploadImageType.CURRENT_AFFAIRS_CARD
    ) { croppedUri ->
        uploadPosterImage(croppedUri)
    }

    fun uploadMagazinePdf(uri: Uri) {
        val targetEdition = edition ?: return
        isUploadingMagPdf = true
        magUploadProgress = 5f
        magError = null
        lastFailedMagPdfUri = null
        val isAll264 = shareMagazineAll264 || targetEdition.mappedAppIds.contains("ALL")
        scope.launch {
            val res = FirebaseSyncManager.uploadCurrentAffairsModulePdfAndAwait(
                context = context,
                appId = activeAppId,
                month = targetEdition.month,
                year = targetEdition.year,
                pdfUri = uri,
                folderSegment = if (isAll264) "universal_monthly" else "magazines",
                targetScope = if (isAll264) "ALL_264" else "",
                onProgress = { pct -> magUploadProgress = pct }
            )
            isUploadingMagPdf = false
            if (res.isSuccess) {
                val uploaded = res.getOrThrow()
                magPdfUrl = uploaded.downloadUrl
                magStoragePath = uploaded.storagePath
                magSizeBytes = uploaded.verifiedSizeBytes
                Toast.makeText(
                    context,
                    if (isAll264) "Magazine PDF uploaded once for all 264 apps (ALL_264)." else "Magazine PDF uploaded (isolated from Monthly PDF).",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                lastFailedMagPdfUri = uri
                magError = res.exceptionOrNull()?.message ?: "Magazine PDF upload failed."
            }
        }
    }

    val magPdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) uploadMagazinePdf(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_poster_magazine_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (editions.isEmpty() || edition == null) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Text(
                    text = "Create a Monthly Edition in the Dashboard tab first to manage its Posters and Poster Magazine.",
                    fontSize = 13.sp,
                    color = Color(0xFF475569),
                    modifier = Modifier.padding(16.dp)
                )
            }
            return
        }

        // Month selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            editions.forEach { ed ->
                FilterChip(
                    selected = ed.id == edition.id,
                    onClick = { selectedEditionId = ed.id },
                    label = { Text("${ed.month} ${ed.year} (${ed.posters.size} posters)", fontSize = 12.sp) }
                )
            }
        }

        // PART A: MULTIPLE POSTERS MANAGEMENT
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Monthly Posters (${edition.posters.size})",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                    TextButton(onClick = { showPreviewMagazineScreen = true }) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("User Preview", fontSize = 12.sp)
                    }
                }

                // Poster Form
                OutlinedTextField(
                    value = posterTitle,
                    onValueChange = { posterTitle = it },
                    label = { Text("Poster Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = posterCaption,
                    onValueChange = { posterCaption = it },
                    label = { Text("Caption / Highlight Line") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { launchPosterCropPicker() },
                        enabled = !isUploadingPosterImg,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (posterImageUrl.isBlank()) "Pick & Crop Poster" else "Replace Image", fontSize = 12.sp)
                    }
                    OutlinedTextField(
                        value = posterThemeHex,
                        onValueChange = { posterThemeHex = it },
                        label = { Text("Accent Hex") },
                        singleLine = true,
                        modifier = Modifier.width(120.dp)
                    )
                }

                if (isUploadingPosterImg) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { (posterUploadProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Uploading poster image... ${posterUploadProgress.toInt()}%", fontSize = 11.5.sp, color = Color(0xFF059669))
                    }
                }

                if (posterImageUrl.isNotBlank()) {
                    com.example.ui.components.AppFhdImage(
                        imageUrl = posterImageUrl,
                        contentDescription = "Poster preview",
                        contentScale = ContentScale.Fit,
                        preserveAspectRatio = true,
                        cacheBustKey = "admin_ca_poster_${posterImageUrl.hashCode()}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                // Status chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED").forEach { st ->
                        FilterChip(
                            selected = posterStatus == st,
                            onClick = { posterStatus = st },
                            label = { Text(st, fontSize = 11.sp) }
                        )
                    }
                }
                if (posterStatus == "SCHEDULED") {
                    OutlinedTextField(
                        value = posterScheduledDate,
                        onValueChange = { posterScheduledDate = it },
                        label = { Text("Scheduled Publish Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (posterError != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFEF2F2))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(posterError!!, fontSize = 12.sp, color = Color(0xFFB91C1C), modifier = Modifier.weight(1f))
                        if (lastFailedPosterUri != null) {
                            TextButton(onClick = { lastFailedPosterUri?.let { uploadPosterImage(it) } }) {
                                Text("Retry", color = Color(0xFFB91C1C), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isSavingPoster && !isUploadingPosterImg,
                        onClick = {
                            val item = MonthlyPosterItem(
                                id = editingPosterId ?: "poster-${UUID.randomUUID().toString().take(8)}",
                                imageUrl = posterImageUrl.trim(),
                                storagePath = posterStoragePath,
                                title = posterTitle.trim(),
                                caption = posterCaption.trim(),
                                month = edition.month,
                                year = edition.year,
                                displayOrder = if (editingPosterId != null) {
                                    edition.posters.find { it.id == editingPosterId }?.displayOrder ?: edition.posters.size
                                } else {
                                    edition.posters.size
                                },
                                status = posterStatus,
                                scheduledDate = posterScheduledDate.trim(),
                                themeColorHex = posterThemeHex.trim().ifBlank { "#059669" },
                                updatedAt = System.currentTimeMillis()
                            )
                            val check = CurrentAffairsDepartmentEngine.validatePoster(item)
                            if (!check.isValid) {
                                posterError = check.errors.joinToString("\n")
                                return@Button
                            }
                            isSavingPoster = true
                            posterError = null
                            val updatedPosters = edition.posters.filterNot { it.id == item.id } + item
                            val updatedEdition = edition.copy(
                                posters = updatedPosters.sortedBy { it.displayOrder },
                                cardImageUrl = updatedPosters.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl ?: edition.cardImageUrl
                            )
                            scope.launch {
                                val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                    edition = updatedEdition,
                                    auditAction = if (editingPosterId != null) "UPDATE_POSTER" else "ADD_POSTER",
                                    targetType = "POSTER",
                                    details = "${item.title.ifBlank { "Poster" }} (${item.status})"
                                )
                                isSavingPoster = false
                                if (res.isSuccess) {
                                    editingPosterId = null
                                    posterTitle = ""
                                    posterCaption = ""
                                    posterImageUrl = ""
                                    posterStoragePath = ""
                                    Toast.makeText(context, "Poster saved & synced to cloud.", Toast.LENGTH_SHORT).show()
                                } else {
                                    posterError = res.exceptionOrNull()?.message ?: "Cloud save failed. Tap Save to retry."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (editingPosterId != null) "Update Poster" else "Add & Sync Poster", fontWeight = FontWeight.Bold)
                    }
                    if (editingPosterId != null) {
                        OutlinedButton(onClick = {
                            editingPosterId = null
                            posterTitle = ""
                            posterCaption = ""
                            posterImageUrl = ""
                        }) { Text("Cancel") }
                    }
                }

                // Existing Posters List with Reorder, Edit, Delete
                edition.posters.sortedBy { it.displayOrder }.forEachIndexed { idx, poster ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "#${idx + 1} ${poster.title.ifBlank { "Untitled Poster" }}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AdminCaStatusPill(poster.status, if (poster.status == "PUBLISHED") Color(0xFF059669) else Color(0xFFD97706))
                                }
                                if (poster.caption.isNotBlank()) {
                                    Text(poster.caption, fontSize = 11.5.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val list = edition.posters.sortedBy { it.displayOrder }.toMutableList()
                                    val prev = list[idx - 1]
                                    list[idx - 1] = list[idx].copy(displayOrder = idx - 1)
                                    list[idx] = prev.copy(displayOrder = idx)
                                    scope.launch {
                                        CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                            edition.copy(posters = list),
                                            auditAction = "REORDER_POSTERS",
                                            targetType = "POSTER"
                                        )
                                    }
                                }
                            ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp)) }
                            IconButton(
                                onClick = {
                                    editingPosterId = poster.id
                                    posterTitle = poster.title
                                    posterCaption = poster.caption
                                    posterImageUrl = poster.imageUrl
                                    posterStoragePath = poster.storagePath
                                    posterThemeHex = poster.themeColorHex
                                    posterStatus = poster.status
                                    posterScheduledDate = poster.scheduledDate
                                }
                            ) { Icon(Icons.Default.Edit, contentDescription = "Edit poster", modifier = Modifier.size(18.dp)) }
                            IconButton(onClick = { pendingDeletePoster = poster }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete poster", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // PART B: INDEPENDENT POSTER MAGAZINE CONTENT (STRICTLY SEPARATE FROM MONTHLY PDF)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.2.dp, Color(0xFFFDE68A))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.AutoStories, contentDescription = null, tint = Color(0xFFB45309))
                    Column {
                        Text(
                            text = "Independent Monthly Poster Magazine",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Opens when users tap a month's poster • Never shares files with Monthly PDF",
                            fontSize = 11.5.sp,
                            color = Color(0xFF92400E)
                        )
                    }
                }

                OutlinedTextField(
                    value = magTitle,
                    onValueChange = { magTitle = it },
                    label = { Text("Magazine Issue Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = magSubtitle,
                    onValueChange = { magSubtitle = it },
                    label = { Text("Magazine Subtitle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = magSummary,
                    onValueChange = { magSummary = it },
                    label = { Text("Editorial Summary (supports ## Heading, **Bold**, • Bullet)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                // Independent Magazine PDF Upload Row
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (magPdfUrl.isNotBlank()) {
                                "Magazine PDF Linked (${PdfUploadMetricsCalculator.formatByteSize(magSizeBytes)})"
                            } else {
                                "Optional Separate Magazine PDF"
                            },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Share 1× R2 Magazine PDF to All 264 Apps",
                                fontSize = 11.5.sp,
                                color = Color(0xFF92400E),
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = shareMagazineAll264,
                                onCheckedChange = { shareMagazineAll264 = it }
                            )
                        }
                        if (isUploadingMagPdf) {
                            LinearProgressIndicator(
                                progress = { (magUploadProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Uploading Magazine PDF... ${magUploadProgress.toInt()}%", fontSize = 11.5.sp, color = Color(0xFF059669))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isUploadingMagPdf,
                                onClick = { magPdfPicker.launch(arrayOf("application/pdf", "application/octet-stream")) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (magPdfUrl.isBlank()) "Upload Magazine PDF" else "Replace Magazine PDF", fontSize = 12.sp)
                            }
                            if (magPdfUrl.isNotBlank()) {
                                OutlinedButton(onClick = {
                                    previewMagPdfUrl = (magTitle.ifBlank { "${edition.month} Magazine" }) to magPdfUrl
                                }) {
                                    Text("Preview", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // Add Editorial Section
                Text("Editorial Sections (${magSections.size})", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = newSectionHeading,
                    onValueChange = { newSectionHeading = it },
                    label = { Text("Section Heading") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newSectionBody,
                    onValueChange = { newSectionBody = it },
                    label = { Text("Section Content") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        if (newSectionHeading.isNotBlank() || newSectionBody.isNotBlank()) {
                            magSections = magSections + MonthlyMagazineSection(
                                id = "sec-${UUID.randomUUID().toString().take(8)}",
                                heading = newSectionHeading.trim(),
                                body = newSectionBody.trim(),
                                displayOrder = magSections.size
                            )
                            newSectionHeading = ""
                            newSectionBody = ""
                        }
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Editorial Section", fontSize = 12.sp)
                }

                magSections.forEachIndexed { idx, sec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}. ${sec.heading.ifBlank { sec.body.take(40) }}",
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { magSections = magSections.filterNot { it.id == sec.id } }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove section", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED").forEach { st ->
                        FilterChip(
                            selected = magStatus == st,
                            onClick = { magStatus = st },
                            label = { Text(st, fontSize = 11.sp) }
                        )
                    }
                }
                if (magStatus == "SCHEDULED") {
                    OutlinedTextField(
                        value = magScheduledDate,
                        onValueChange = { magScheduledDate = it },
                        label = { Text("Scheduled Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (magError != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFEF2F2))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(magError!!, fontSize = 12.sp, color = Color(0xFFB91C1C), modifier = Modifier.weight(1f))
                        if (lastFailedMagPdfUri != null) {
                            TextButton(onClick = { lastFailedMagPdfUri?.let { uploadMagazinePdf(it) } }) {
                                Text("Retry", color = Color(0xFFB91C1C), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Button(
                    enabled = !isSavingMag && !isUploadingMagPdf,
                    onClick = {
                        val magModel = MonthlyMagazineContent(
                            id = edition.magazine?.id ?: "mag-${edition.id}",
                            title = magTitle.trim().ifBlank { "${edition.month} ${edition.year} Magazine" },
                            subtitle = magSubtitle.trim(),
                            coverImageUrl = edition.posters.firstOrNull()?.imageUrl ?: edition.cardImageUrl,
                            magazinePdfUrl = magPdfUrl.trim(),
                            magazineStoragePath = magStoragePath,
                            magazineFileSizeBytes = magSizeBytes,
                            editorialSummary = magSummary.trim(),
                            sections = magSections.mapIndexed { i, s -> s.copy(displayOrder = i) },
                            status = magStatus,
                            scheduledDate = magScheduledDate.trim(),
                            publishedDate = CurrentAffairsDepartmentEngine.currentDateStr(),
                            updatedAt = System.currentTimeMillis()
                        )
                        val check = CurrentAffairsDepartmentEngine.validateMagazine(magModel)
                        if (!check.isValid) {
                            magError = check.errors.joinToString("\n")
                            return@Button
                        }
                        isSavingMag = true
                        magError = null
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = edition.copy(magazine = magModel),
                                auditAction = "SAVE_MAGAZINE",
                                targetType = "MAGAZINE",
                                details = "${magModel.title} (${magModel.status})"
                            )
                            isSavingMag = false
                            if (res.isSuccess) {
                                Toast.makeText(context, "Poster Magazine saved & synced to cloud.", Toast.LENGTH_SHORT).show()
                            } else {
                                magError = res.exceptionOrNull()?.message ?: "Cloud save failed. Please retry."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSavingMag) {
                        com.example.ui.components.PremiumRainbowLoader(
                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                            customDiameter = 18.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Saving poster magazine"
                        )
                    } else {
                        Text("Save & Sync Poster Magazine", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (pendingDeletePoster != null && edition != null) {
        val target = pendingDeletePoster!!
        AlertDialog(
            onDismissRequest = { pendingDeletePoster = null },
            title = { Text("Delete Poster?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to permanently remove '${target.title.ifBlank { "this poster" }}' from ${edition.month} ${edition.year}?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        pendingDeletePoster = null
                        scope.launch {
                            val updated = edition.copy(posters = edition.posters.filterNot { it.id == target.id })
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = updated,
                                auditAction = "DELETE_POSTER",
                                targetType = "POSTER",
                                details = "Deleted poster ${target.title}"
                            )
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "Poster deleted from cloud." else "Delete failed: ${res.exceptionOrNull()?.message}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePoster = null }) { Text("Cancel") }
            }
        )
    }

    if (previewMagPdfUrl != null) {
        val (title, url) = previewMagPdfUrl!!
        Dialog(
            onDismissRequest = { previewMagPdfUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            PdfViewerScreen(
                pdfUrl = url,
                pdfTitle = title,
                onNavigateBack = { previewMagPdfUrl = null },
                onNavigateHome = { previewMagPdfUrl = null }
            )
        }
    }

    if (showPreviewMagazineScreen && edition != null) {
        Dialog(
            onDismissRequest = { showPreviewMagazineScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            MonthlyPosterMagazineScreen(
                edition = edition,
                onBack = { showPreviewMagazineScreen = false },
                onHome = { showPreviewMagazineScreen = false },
                onOpenMagazinePdf = { t, u -> previewMagPdfUrl = t to u }
            )
        }
    }
}
