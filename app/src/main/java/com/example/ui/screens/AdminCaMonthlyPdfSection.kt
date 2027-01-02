package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.MonthlyCurrentAffairsModel
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.FirebaseSyncManager
import com.example.util.PdfUploadMetricsCalculator
import kotlinx.coroutines.launch

/**
 * Independent Monthly PDF Management Module.
 * Uploads strictly to `apps/{appId}/current_affairs_pdfs/monthly/{month}_{year}/...`
 * and updates ONLY `pdfUrl` / `pdfStoragePath` / `pdfTitle` / `pdfStatus` — never touching Poster Magazine!
 */
@Composable
fun AdminCaMonthlyPdfSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId

    val editions = SampleData.monthlyCurrentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }.sortedByDescending { CurrentAffairsDepartmentEngine.monthSortKey(it.month, it.year) }

    var activeUploadEdition by remember { mutableStateOf<MonthlyCurrentAffairsModel?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    var failedUploadPair by remember { mutableStateOf<Pair<MonthlyCurrentAffairsModel, Uri>?>(null) }

    var previewPdf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingDeletePdfEdition by remember { mutableStateOf<MonthlyCurrentAffairsModel?>(null) }
    var publishToAll264Apps by remember { mutableStateOf(true) }

    fun executeMonthlyPdfUpload(targetEdition: MonthlyCurrentAffairsModel, uri: Uri) {
        isUploading = true
        uploadProgress = 4f
        uploadError = null
        failedUploadPair = null
        val isAll264 = publishToAll264Apps || targetEdition.mappedAppIds.contains("ALL")
        scope.launch {
            val uploadRes = FirebaseSyncManager.uploadCurrentAffairsModulePdfAndAwait(
                context = context,
                appId = activeAppId,
                month = targetEdition.month,
                year = targetEdition.year,
                pdfUri = uri,
                folderSegment = if (isAll264) "universal_monthly" else "monthly",
                targetScope = if (isAll264) "ALL_264" else "",
                onProgress = { pct -> uploadProgress = pct }
            )
            if (uploadRes.isFailure) {
                isUploading = false
                failedUploadPair = targetEdition to uri
                uploadError = uploadRes.exceptionOrNull()?.message ?: "Monthly PDF upload failed."
                return@launch
            }
            val uploaded = uploadRes.getOrThrow()
            val updated = targetEdition.copy(
                pdfUrl = uploaded.downloadUrl,
                pdfStoragePath = uploaded.storagePath,
                pdfTitle = targetEdition.pdfTitle.ifBlank { "${targetEdition.month} ${targetEdition.year} Monthly PDF" },
                pdfFileSizeBytes = uploaded.verifiedSizeBytes,
                pdfStatus = "PUBLISHED",
                pdfPublishedDate = CurrentAffairsDepartmentEngine.currentDateStr(),
                mappedAppIds = if (isAll264) listOf("ALL") else targetEdition.mappedAppIds.ifEmpty { listOf(activeAppId) }
            )
            val syncRes = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                edition = updated,
                auditAction = "UPLOAD_MONTHLY_PDF",
                targetType = "MONTHLY_PDF",
                details = "${updated.pdfTitle} (${PdfUploadMetricsCalculator.formatByteSize(uploaded.verifiedSizeBytes)})"
            )
            isUploading = false
            if (syncRes.isSuccess) {
                Toast.makeText(context, "Monthly PDF uploaded & synced to cloud.", Toast.LENGTH_SHORT).show()
            } else {
                failedUploadPair = targetEdition to uri
                uploadError = "File uploaded but Firestore metadata sync failed: ${syncRes.exceptionOrNull()?.message}"
            }
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = activeUploadEdition
        if (uri != null && target != null) {
            executeMonthlyPdfUpload(target, uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_monthly_pdf_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFFDF2F8),
            border = BorderStroke(1.dp, Color(0xFFFBCFE8)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFBE185D))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Independent Monthly PDF Repository",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF831843)
                    )
                    Text(
                        text = "Completely separate from Monthly Poster Magazine files. Upload once to universal_monthly/ with X-Target-Scope: ALL_264 to share across all 264 apps.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF9D174D)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Share 1× R2 PDF to All 264 Apps (universal_monthly / ALL_264)",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF831843),
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = publishToAll264Apps,
                onCheckedChange = { publishToAll264Apps = it }
            )
        }

        if (isUploading) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFA7F3D0))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Uploading Monthly PDF for ${activeUploadEdition?.month} ${activeUploadEdition?.year}... ${uploadProgress.toInt()}%",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF047857)
                    )
                    LinearProgressIndicator(
                        progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (uploadError != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFEF2F2),
                border = BorderStroke(1.dp, Color(0xFFFECACA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(uploadError!!, fontSize = 12.sp, color = Color(0xFFB91C1C), modifier = Modifier.weight(1f))
                    if (failedUploadPair != null) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            onClick = {
                                val (ed, uri) = failedUploadPair!!
                                activeUploadEdition = ed
                                executeMonthlyPdfUpload(ed, uri)
                            }
                        ) { Text("Retry", fontSize = 12.sp) }
                    }
                }
            }
        }

        if (editions.isEmpty()) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Text("Create a Monthly Edition in Dashboard first to upload Monthly PDFs.", fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
        } else {
            editions.forEach { ed ->
                var localPdfTitle by remember(ed.id, ed.pdfTitle) {
                    mutableStateOf(ed.pdfTitle.ifBlank { "${ed.month} ${ed.year} Monthly PDF" })
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${ed.month} ${ed.year}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
                                Text(
                                    text = if (ed.pdfUrl.isNotBlank()) {
                                        buildString {
                                            append("Uploaded")
                                            if (ed.pdfFileSizeBytes > 0L) append(" • ${PdfUploadMetricsCalculator.formatByteSize(ed.pdfFileSizeBytes)}")
                                            if (ed.pdfPublishedDate.isNotBlank()) append(" • ${ed.pdfPublishedDate}")
                                        }
                                    } else {
                                        "No Monthly PDF uploaded yet"
                                    },
                                    fontSize = 11.5.sp,
                                    color = if (ed.pdfUrl.isNotBlank()) Color(0xFF047857) else Color(0xFF64748B)
                                )
                            }
                            AdminCaStatusPill(
                                text = if (ed.pdfUrl.isBlank()) "MISSING" else ed.pdfStatus,
                                color = when {
                                    ed.pdfUrl.isBlank() -> Color(0xFF94A3B8)
                                    ed.pdfStatus == "PUBLISHED" -> Color(0xFF059669)
                                    else -> Color(0xFFD97706)
                                }
                            )
                        }

                        OutlinedTextField(
                            value = localPdfTitle,
                            onValueChange = { localPdfTitle = it },
                            label = { Text("PDF Display Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isUploading,
                                onClick = {
                                    activeUploadEdition = ed.copy(pdfTitle = localPdfTitle.trim())
                                    pdfPicker.launch(arrayOf("application/pdf", "application/octet-stream"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBE185D)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (ed.pdfUrl.isBlank()) "Upload Monthly PDF" else "Replace PDF", fontSize = 12.sp)
                            }
                            if (ed.pdfUrl.isNotBlank()) {
                                OutlinedButton(onClick = { previewPdf = localPdfTitle to ed.pdfUrl }) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Preview", fontSize = 12.sp)
                                }
                            }
                        }

                        if (ed.pdfUrl.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val isPublished = ed.pdfStatus.equals("PUBLISHED", true)
                                OutlinedButton(onClick = {
                                    val nextStatus = if (isPublished) "DRAFT" else "PUBLISHED"
                                    scope.launch {
                                        val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                            edition = ed.copy(pdfTitle = localPdfTitle.trim(), pdfStatus = nextStatus),
                                            auditAction = "TOGGLE_MONTHLY_PDF_STATUS",
                                            targetType = "MONTHLY_PDF",
                                            details = "${ed.month} ${ed.year} PDF -> $nextStatus"
                                        )
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "PDF status updated to $nextStatus." else "Update failed.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }) {
                                    Text(if (isPublished) "Unpublish" else "Publish", fontSize = 11.5.sp)
                                }
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                            edition = ed.copy(pdfTitle = localPdfTitle.trim()),
                                            auditAction = "UPDATE_MONTHLY_PDF_META",
                                            targetType = "MONTHLY_PDF"
                                        )
                                        if (res.isSuccess) Toast.makeText(context, "Metadata saved.", Toast.LENGTH_SHORT).show()
                                    }
                                }) { Text("Save Title", fontSize = 11.5.sp) }
                                TextButton(onClick = { pendingDeletePdfEdition = ed }) {
                                    Text("Remove PDF", fontSize = 11.5.sp, color = Color(0xFFDC2626))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingDeletePdfEdition != null) {
        val target = pendingDeletePdfEdition!!
        AlertDialog(
            onDismissRequest = { pendingDeletePdfEdition = null },
            title = { Text("Remove Monthly PDF?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove the Monthly PDF from ${target.month} ${target.year}? Poster Magazine content will remain untouched.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        pendingDeletePdfEdition = null
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = target.copy(pdfUrl = "", pdfStoragePath = "", pdfFileSizeBytes = 0L, pdfStatus = "DRAFT"),
                                auditAction = "REMOVE_MONTHLY_PDF",
                                targetType = "MONTHLY_PDF",
                                details = "Removed Monthly PDF for ${target.month} ${target.year}"
                            )
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "Monthly PDF removed from cloud." else "Removal failed.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingDeletePdfEdition = null }) { Text("Cancel") } }
        )
    }

    if (previewPdf != null) {
        val (title, url) = previewPdf!!
        Dialog(
            onDismissRequest = { previewPdf = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            PdfViewerScreen(
                pdfUrl = url,
                pdfTitle = title,
                onNavigateBack = { previewPdf = null },
                onNavigateHome = { previewPdf = null }
            )
        }
    }
}
