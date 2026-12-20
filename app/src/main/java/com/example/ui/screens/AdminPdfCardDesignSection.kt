package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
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
import androidx.compose.ui.window.Dialog
import com.example.data.SampleData
import com.example.model.PdfCardAppearanceConfig
import com.example.model.PdfCardDesignAuthGuard
import com.example.model.PdfDocumentModel
import com.example.model.normalizePdfCardHexColor
import com.example.model.parsePdfCardColor
import com.example.ui.components.SubjectCardDesignTokens
import com.example.ui.components.SubjectStyledPdfCard
import com.example.ui.components.resolvePdfCardIcon
import com.example.util.AdminSessionManager
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import java.util.Locale

/**
 * Admin-only per-app PDF Card Appearance & Artwork Studio.
 *
 * Enforces:
 * 1. Super Admin authorization (regular users & Reviewer sessions see a read-only lock notice).
 * 2. Strict single-app / single-tenant isolation (`appId` + `tenantId`): never updates multiple
 *    apps or uses a global override.
 * 3. Live preview & explicit Preview modal using [SubjectStyledPdfCard] with exact Subject Card
 *    dimensions (`150.dp` image + `56.dp` footer = `206.dp` total, `18.dp` default corner radius).
 * 4. Artwork uploads stream directly to Firebase Cloud Storage via `putFile(Uri)` using Android
 *    Storage Access Framework (`ActivityResultContracts.OpenDocument`).
 */
@Composable
fun AdminPdfCardDesignStudio(
    selectedAppId: String,
    selectedAppName: String
) {
    val context = LocalContext.current
    val normalizedAppId = remember(selectedAppId) {
        TenantAuthManager.normalizeInternalAppId(selectedAppId)
    }
    val resolvedBinding = remember(normalizedAppId) {
        TenantAuthManager.resolveBindingForAppId(normalizedAppId)
    }
    val resolvedTenantId = resolvedBinding.firebaseAuthTenantId
    val isAuthorizedAdmin = PdfCardDesignAuthGuard.isAuthorizedAdmin(context)

    val savedConfig = SampleData.getPdfCardAppearanceConfigForApp(normalizedAppId)
    var draftConfig by remember(normalizedAppId, savedConfig) {
        mutableStateOf(
            savedConfig.copy(
                appId = normalizedAppId,
                tenantId = resolvedTenantId
            )
        )
    }

    var isUploadingArtwork by remember { mutableStateOf(false) }
    var artworkUploadProgress by remember { mutableFloatStateOf(0f) }
    var designStatusMessage by remember { mutableStateOf<String?>(null) }
    var designErrorMessage by remember { mutableStateOf<String?>(null) }
    var isSavingDesign by remember { mutableStateOf(false) }
    var showPreviewModal by remember { mutableStateOf(false) }

    val launchArtworkCropPicker = com.example.ui.components.rememberAdminImageCropPicker(
        spec = com.example.ui.components.UploadImageType.SUBJECT_IMAGE
    ) { croppedUri ->
        val uri = croppedUri
        if (!PdfCardDesignAuthGuard.isAuthorizedAdmin(context)) {
            designErrorMessage = "Permission denied: Only the authorized Administrator can upload PDF card artwork."
            return@rememberAdminImageCropPicker
        }

        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Provider may not offer persistable grants; session read grant remains active
        }

        val resolvedName = try {
            var displayName: String? = null
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1 && cursor.moveToFirst()) {
                    displayName = cursor.getString(idx)
                }
            }
            displayName ?: "pdf_card_artwork_${System.currentTimeMillis()}.jpg"
        } catch (_: Exception) {
            "pdf_card_artwork_${System.currentTimeMillis()}.jpg"
        }

        isUploadingArtwork = true
        artworkUploadProgress = 0f
        designErrorMessage = null
        designStatusMessage = "Uploading cropped artwork to Firebase Storage for $selectedAppName..."

        FirebaseSyncManager.uploadPdfCardArtworkToStorage(
            context = context,
            appId = normalizedAppId,
            tenantId = resolvedTenantId,
            imageUri = uri,
            fileName = resolvedName,
            onProgress = { pct -> artworkUploadProgress = pct },
            onSuccess = { downloadUrl, storagePath, verifiedBytes ->
                val updated = draftConfig.copy(
                    appId = normalizedAppId,
                    tenantId = resolvedTenantId,
                    artworkUrl = downloadUrl,
                    artworkStoragePath = storagePath,
                    artworkUpdatedAt = System.currentTimeMillis()
                )
                draftConfig = updated
                SampleData.updatePdfCardAppearanceConfigForApp(
                    appId = normalizedAppId,
                    config = updated,
                    context = context,
                    onSuccess = {
                        isUploadingArtwork = false
                        designErrorMessage = null
                        designStatusMessage = "Artwork uploaded (${verifiedBytes / 1024} KB) and synced to Firestore for $selectedAppName."
                        Toast.makeText(context, "PDF card artwork applied for $selectedAppName", Toast.LENGTH_SHORT).show()
                    },
                    onFailure = { err ->
                        isUploadingArtwork = false
                        designErrorMessage = "Artwork uploaded to Storage, but Firestore config save failed: ${err.message}"
                    }
                )
            },
            onFailure = { err ->
                isUploadingArtwork = false
                designErrorMessage = err.userFriendlyMessage
                designStatusMessage = null
            }
        )
    }

    val previewSampleDoc = remember(normalizedAppId, selectedAppName, resolvedTenantId) {
        PdfDocumentModel(
            id = "preview_${normalizedAppId}",
            appId = normalizedAppId,
            subjectId = "preview_subj",
            unitId = "preview_unit",
            topicId = "",
            title = "$selectedAppName Complete Study Notes",
            fileName = "study_compendium.pdf",
            pdfUrl = "https://example.invalid/preview.pdf",
            fileSizeBytes = 14_680_064L,
            isPublished = true,
            tenantId = resolvedTenantId
        )
    }

    val hasUnsavedDraftChanges = remember(draftConfig, savedConfig, normalizedAppId, resolvedTenantId) {
        draftConfig != savedConfig.copy(appId = normalizedAppId, tenantId = resolvedTenantId)
    }

    if (showPreviewModal) {
        Dialog(onDismissRequest = { showPreviewModal = false }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "User-Facing PDF Card Preview",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "$selectedAppName • ${SubjectCardDesignTokens.IMAGE_HEIGHT_DP}dp Artwork + ${SubjectCardDesignTokens.FOOTER_HEIGHT_DP}dp Footer = ${SubjectCardDesignTokens.TOTAL_HEIGHT_DP}dp",
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                        }
                        IconButton(onClick = { showPreviewModal = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color(0xFF475569))
                        }
                    }

                    SubjectStyledPdfCard(
                        pdfDoc = previewSampleDoc,
                        appearance = draftConfig,
                        levelBadgeLabel = "UNIT PDF",
                        onClick = {}
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPreviewModal = false },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Edit More", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                showPreviewModal = false
                                isSavingDesign = true
                                designErrorMessage = null
                                SampleData.updatePdfCardAppearanceConfigForApp(
                                    appId = normalizedAppId,
                                    config = draftConfig.copy(appId = normalizedAppId, tenantId = resolvedTenantId),
                                    context = context,
                                    onSuccess = {
                                        isSavingDesign = false
                                        designStatusMessage = "Design applied exclusively to $selectedAppName (tenant: $resolvedTenantId)."
                                        Toast.makeText(context, "PDF card design applied for $selectedAppName", Toast.LENGTH_SHORT).show()
                                    },
                                    onFailure = { err ->
                                        isSavingDesign = false
                                        designErrorMessage = err.message ?: "Failed to save design."
                                    }
                                )
                            },
                            enabled = isAuthorizedAdmin && !isSavingDesign,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Apply Design", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Tenant & App Isolation Banner (Soft Pastel Sky)
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFE0F2FE)),
            border = BorderStroke(1.2.dp, Color(0xFF93C5FD)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = Color(0xFF0369A1),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Isolated PDF Card Design Studio",
                        color = Color(0xFF0F172A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp
                    )
                }
                Text(
                    text = "Target App: $selectedAppName ($normalizedAppId)",
                    color = Color(0xFF0369A1),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tenant ID: $resolvedTenantId • Subject Card Parity (${SubjectCardDesignTokens.IMAGE_HEIGHT_DP}dp artwork + ${SubjectCardDesignTokens.FOOTER_HEIGHT_DP}dp footer)",
                    color = Color(0xFF334155),
                    fontSize = 10.5.sp
                )
            }
        }

        // Admin Authorization Gate Banner
        if (!isAuthorizedAdmin) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                modifier = Modifier.fillMaxWidth().testTag("pdf_design_locked_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (AdminSessionManager.isReviewerSession(context)) {
                                "Reviewer Mode (Read-Only)"
                            } else {
                                "Administrator Authorization Required"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFF991B1B)
                        )
                        Text(
                            text = "Only the authorized Administrator can upload PDF card artwork or modify app design settings.",
                            fontSize = 11.sp,
                            color = Color(0xFF7F1D1D)
                        )
                    }
                }
            }
        }

        // 2. Live Exact-Dimension Card Preview
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
            border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live PDF Card Preview (Subject Parity)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { showPreviewModal = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp).testTag("preview_pdf_design_button")
                    ) {
                        Icon(Icons.Default.Preview, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Preview", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                SubjectStyledPdfCard(
                    pdfDoc = previewSampleDoc,
                    appearance = draftConfig,
                    levelBadgeLabel = "UNIT PDF",
                    onClick = { showPreviewModal = true }
                )
            }
        }

        // 3. Local Artwork Upload (Firebase Storage via SAF OpenDocument)
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F9F1)),
            border = BorderStroke(1.dp, Color(0xFFA7E3CA)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. PDF Card Artwork Image (SAF -> Firebase Storage)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = if (draftConfig.artworkUrl.isNotBlank()) {
                        "Active Storage Path: ${draftConfig.artworkStoragePath.ifBlank { "Custom URL" }}"
                    } else {
                        "No custom artwork uploaded for this app. Using styled gradient banner."
                    },
                    fontSize = 11.sp,
                    color = Color(0xFF475569),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (isUploadingArtwork) {
                    LinearProgressIndicator(
                        progress = { (artworkUploadProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF2563EB)
                    )
                    Text(
                        text = String.format(Locale.US, "Streaming artwork to Firebase Storage (%.0f%%)...", artworkUploadProgress),
                        fontSize = 11.sp,
                        color = Color(0xFF1D4ED8)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { launchArtworkCropPicker() },
                        enabled = isAuthorizedAdmin && !isUploadingArtwork,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.weight(1f).testTag("upload_pdf_artwork_button")
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Select Local Image (SAF)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (draftConfig.artworkUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                draftConfig = draftConfig.copy(
                                    artworkUrl = "",
                                    artworkStoragePath = "",
                                    artworkUpdatedAt = System.currentTimeMillis()
                                )
                            },
                            enabled = isAuthorizedAdmin && !isUploadingArtwork,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFFDC2626)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Clear artwork", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remove", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Image Scale & Image Alignment
                Text("Image Scale Mode & Framing Alignment", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF334155))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfCardAppearanceConfig.IMAGE_SCALE_MODES.forEach { mode ->
                        FilterChip(
                            selected = draftConfig.imageScaleMode.equals(mode, ignoreCase = true),
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(imageScaleMode = mode) },
                            enabled = isAuthorizedAdmin,
                            label = { Text(if (mode == PdfCardAppearanceConfig.SCALE_CROP) "Center Crop" else "Fit Inside", fontSize = 11.sp) }
                        )
                    }
                    PdfCardAppearanceConfig.IMAGE_ALIGNMENTS.forEach { align ->
                        FilterChip(
                            selected = draftConfig.imageAlignment.equals(align, ignoreCase = true),
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(imageAlignment = align) },
                            enabled = isAuthorizedAdmin,
                            label = { Text(align, fontSize = 10.5.sp) }
                        )
                    }
                }
            }
        }

        // 4. Colors, Typography, Borders, Badges & Edge Styling Controls
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0E5)),
            border = BorderStroke(1.dp, Color(0xFFFECBA1)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "2. Colors, Typography & Borders",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = Color(0xFF0F172A)
                )

                // Color Palettes + Custom Hex inputs
                ColorPaletteRow(
                    label = "Card & Footer Background",
                    selectedHex = draftConfig.backgroundColorHex,
                    enabled = isAuthorizedAdmin,
                    swatches = listOf("#0F172A", "#1E1B4B", "#064E3B", "#450A0A", "#312E81", "#172554", "#3B0764"),
                    onSelectHex = { hex ->
                        draftConfig = draftConfig.copy(
                            backgroundColorHex = hex,
                            imageContainerBgHex = hex,
                            footerBgColorHex = hex
                        )
                    }
                )

                ColorPaletteRow(
                    label = "Primary Border & Accent Color",
                    selectedHex = draftConfig.borderColorHex,
                    enabled = isAuthorizedAdmin,
                    swatches = listOf("#FFD700", "#38BDF8", "#10B981", "#F59E0B", "#EC4899", "#A855F7", "#FFFFFF"),
                    onSelectHex = { hex ->
                        draftConfig = draftConfig.copy(borderColorHex = hex)
                    }
                )

                ColorPaletteRow(
                    label = "Secondary Border / Glow Accent",
                    selectedHex = draftConfig.borderSecondaryColorHex,
                    enabled = isAuthorizedAdmin,
                    swatches = listOf("#F59E0B", "#0284C7", "#059669", "#F43F5E", "#8B5CF6", "#FDE68A"),
                    onSelectHex = { hex ->
                        draftConfig = draftConfig.copy(borderSecondaryColorHex = hex)
                    }
                )

                ColorPaletteRow(
                    label = "Action Badge Color",
                    selectedHex = draftConfig.badgeBgColorHex,
                    enabled = isAuthorizedAdmin,
                    swatches = listOf("#2563EB", "#D97706", "#059669", "#DC2626", "#7C3AED", "#0284C7", "#E11D48"),
                    onSelectHex = { hex ->
                        draftConfig = draftConfig.copy(badgeBgColorHex = hex)
                    }
                )

                ColorPaletteRow(
                    label = "Title Text Color",
                    selectedHex = draftConfig.titleColorHex,
                    enabled = isAuthorizedAdmin,
                    swatches = listOf("#FFFFFF", "#FEF3C7", "#E0F2FE", "#DCFCE7", "#F8FAFC", "#0F172A"),
                    onSelectHex = { hex ->
                        draftConfig = draftConfig.copy(titleColorHex = hex)
                    }
                )

                ColorPaletteRow(
                    label = "Subtitle & File Size Color",
                    selectedHex = draftConfig.subtitleColorHex,
                    enabled = isAuthorizedAdmin,
                    swatches = listOf("#FDE68A", "#93C5FD", "#A7F3D0", "#FBCFE8", "#E2E8F0", "#FCA5A5"),
                    onSelectHex = { hex ->
                        draftConfig = draftConfig.copy(subtitleColorHex = hex)
                    }
                )

                // Contrast Gradient Overlay & Direction
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Gradient Contrast Scrim", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF0F172A))
                        Text("Improves title legibility over artwork", fontSize = 10.5.sp, color = Color(0xFF64748B))
                    }
                    Switch(
                        checked = draftConfig.useGradientOverlay,
                        onCheckedChange = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(useGradientOverlay = it) },
                        enabled = isAuthorizedAdmin
                    )
                }

                if (draftConfig.useGradientOverlay) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PdfCardAppearanceConfig.GRADIENT_DIRECTIONS.forEach { dir ->
                            FilterChip(
                                selected = draftConfig.gradientDirection.equals(dir, ignoreCase = true),
                                onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(gradientDirection = dir) },
                                enabled = isAuthorizedAdmin,
                                label = { Text(dir, fontSize = 10.5.sp) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFF1F5F9))

                // Font Family & Font Weight
                Text("Title Font Family", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF334155))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PdfCardAppearanceConfig.FONT_FAMILIES.forEach { fontName ->
                        val selected = draftConfig.fontFamily.equals(fontName, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(fontFamily = fontName) },
                            enabled = isAuthorizedAdmin,
                            label = { Text(fontName, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Title Font Weight & Alignment", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF334155))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PdfCardAppearanceConfig.FONT_WEIGHTS.forEach { weight ->
                        FilterChip(
                            selected = draftConfig.titleFontWeight.equals(weight, ignoreCase = true),
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(titleFontWeight = weight) },
                            enabled = isAuthorizedAdmin,
                            label = { Text(weight, fontSize = 10.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfCardAppearanceConfig.CONTENT_ALIGNMENTS.forEach { align ->
                        FilterChip(
                            selected = draftConfig.contentAlignment.equals(align, ignoreCase = true),
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(contentAlignment = align) },
                            enabled = isAuthorizedAdmin,
                            label = { Text("Title Align: $align", fontSize = 10.5.sp) }
                        )
                    }
                }

                // Title Font Size Slider
                Text(
                    text = String.format(Locale.US, "Title Font Size: %.1f sp", draftConfig.titleFontSizeSp),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color(0xFF334155)
                )
                Slider(
                    value = draftConfig.titleFontSizeSp,
                    onValueChange = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(titleFontSizeSp = it) },
                    enabled = isAuthorizedAdmin,
                    valueRange = 12f..18f
                )

                // Edge Style Selector (including Solid, Gradient, Gold Shimmer, Double Line, Dashed)
                Text("Edge & Border Style", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF334155))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PdfCardAppearanceConfig.EDGE_STYLES.forEach { style ->
                        val selected = draftConfig.edgeStyle == style
                        FilterChip(
                            selected = selected,
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(edgeStyle = style) },
                            enabled = isAuthorizedAdmin,
                            label = { Text(style.replace('_', ' '), fontSize = 10.5.sp) }
                        )
                    }
                }

                // Border Thickness, Corner Radius, Shadow & Card Elevation Sliders
                Text(
                    text = String.format(Locale.US, "Border Thickness: %.1f dp", draftConfig.borderThicknessDp),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color(0xFF334155)
                )
                Slider(
                    value = draftConfig.borderThicknessDp,
                    onValueChange = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(borderThicknessDp = it) },
                    enabled = isAuthorizedAdmin,
                    valueRange = 0f..5f
                )

                Text(
                    text = "Corner Radius: ${draftConfig.cornerRadiusDp} dp (Subject Card default: ${SubjectCardDesignTokens.CORNER_RADIUS_DP} dp)",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color(0xFF334155)
                )
                Slider(
                    value = draftConfig.cornerRadiusDp.toFloat(),
                    onValueChange = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(cornerRadiusDp = it.toInt()) },
                    enabled = isAuthorizedAdmin,
                    valueRange = 8f..28f
                )

                Text(
                    text = "Shadow Elevation: ${draftConfig.shadowElevationDp} dp • Card Depth: ${draftConfig.cardElevationDp} dp",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color(0xFF334155)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Slider(
                        value = draftConfig.shadowElevationDp.toFloat(),
                        onValueChange = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(shadowElevationDp = it.toInt()) },
                        enabled = isAuthorizedAdmin,
                        valueRange = 0f..12f,
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = draftConfig.cardElevationDp.toFloat(),
                        onValueChange = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(cardElevationDp = it.toInt()) },
                        enabled = isAuthorizedAdmin,
                        valueRange = 0f..10f,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Badge Tag Selector
                Text("Top-Right Card Badge Tag", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF334155))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PdfCardAppearanceConfig.BADGE_TAGS.forEach { tag ->
                        FilterChip(
                            selected = draftConfig.badgeTag.equals(tag, ignoreCase = true),
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(badgeTag = tag) },
                            enabled = isAuthorizedAdmin,
                            label = { Text(tag, fontSize = 10.5.sp) }
                        )
                    }
                }

                // Leading Icon Picker
                Text("Card Badge & Footer Icon", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF334155))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfCardAppearanceConfig.ICON_NAMES.forEach { iconKey ->
                        val isSel = draftConfig.iconName == iconKey
                        Surface(
                            onClick = { if (isAuthorizedAdmin) draftConfig = draftConfig.copy(iconName = iconKey) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) Color(0xFFDBEAFE) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (isSel) Color(0xFF2563EB) else Color(0xFFCBD5E1)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = resolvePdfCardIcon(iconKey),
                                    contentDescription = iconKey,
                                    tint = if (isSel) Color(0xFF1D4ED8) else Color(0xFF475569),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                designErrorMessage?.let { msg ->
                    Text(text = msg, color = Color(0xFFDC2626), fontSize = 11.5.sp)
                }
                designStatusMessage?.let { msg ->
                    Text(text = msg, color = Color(0xFF047857), fontSize = 11.5.sp)
                }

                // Action Row: Preview, Cancel, Reset App Design, Apply Design (App-Scoped)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasUnsavedDraftChanges) {
                        OutlinedButton(
                            onClick = {
                                draftConfig = savedConfig.copy(appId = normalizedAppId, tenantId = resolvedTenantId)
                                designErrorMessage = null
                                designStatusMessage = "Reverted unsaved changes for $selectedAppName."
                            },
                            enabled = isAuthorizedAdmin && !isSavingDesign && !isUploadingArtwork,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF94A3B8)),
                            modifier = Modifier.weight(1f).testTag("cancel_pdf_design_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            designErrorMessage = null
                            SampleData.resetPdfCardAppearanceConfigForApp(
                                appId = normalizedAppId,
                                context = context,
                                onSuccess = {
                                    draftConfig = SampleData.getPdfCardAppearanceConfigForApp(normalizedAppId)
                                    designStatusMessage = "Reset $selectedAppName PDF cards to default Subject Card styling."
                                    Toast.makeText(context, "Reset PDF card design for $selectedAppName", Toast.LENGTH_SHORT).show()
                                },
                                onFailure = { err ->
                                    designErrorMessage = err.message ?: "Unable to reset design."
                                }
                            )
                        },
                        enabled = isAuthorizedAdmin && !isSavingDesign && !isUploadingArtwork,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF64748B)),
                        modifier = Modifier.weight(1f).testTag("reset_pdf_design_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset App Design", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            isSavingDesign = true
                            designErrorMessage = null
                            SampleData.updatePdfCardAppearanceConfigForApp(
                                appId = normalizedAppId,
                                config = draftConfig.copy(appId = normalizedAppId, tenantId = resolvedTenantId),
                                context = context,
                                onSuccess = {
                                    isSavingDesign = false
                                    designStatusMessage = "Design applied exclusively to $selectedAppName (tenant: $resolvedTenantId)."
                                    Toast.makeText(context, "PDF card design applied for $selectedAppName", Toast.LENGTH_SHORT).show()
                                },
                                onFailure = { err ->
                                    isSavingDesign = false
                                    designErrorMessage = err.message ?: "Failed to save design."
                                }
                            )
                        },
                        enabled = isAuthorizedAdmin && !isSavingDesign && !isUploadingArtwork,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        modifier = Modifier.weight(1f).testTag("apply_pdf_design_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply Design", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorPaletteRow(
    label: String,
    selectedHex: String,
    enabled: Boolean,
    swatches: List<String>,
    onSelectHex: (String) -> Unit
) {
    var customHexInput by remember(selectedHex) { mutableStateOf(selectedHex.uppercase(Locale.US)) }
    val normalized = remember(customHexInput) { normalizePdfCardHexColor(customHexInput) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFF334155))
            OutlinedTextField(
                value = customHexInput,
                onValueChange = { raw ->
                    customHexInput = raw.take(9)
                    normalizePdfCardHexColor(raw)?.let { validHex ->
                        onSelectHex(validHex)
                    }
                },
                enabled = enabled,
                singleLine = true,
                placeholder = { Text("#RRGGBB", fontSize = 10.sp) },
                isError = customHexInput.isNotBlank() && normalized == null,
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.width(106.dp).height(46.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            swatches.forEach { hex ->
                val color = parsePdfCardColor(hex, Color.Black)
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color(0xFF2563EB) else Color(0xFFCBD5E1),
                            shape = CircleShape
                        )
                        .clickable(enabled = enabled) {
                            customHexInput = hex
                            onSelectHex(hex)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected $hex",
                            tint = if (hex.equals("#FFFFFF", true) || hex.equals("#FFD700", true) || hex.equals("#FDE68A", true) || hex.equals("#FEF3C7", true)) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
