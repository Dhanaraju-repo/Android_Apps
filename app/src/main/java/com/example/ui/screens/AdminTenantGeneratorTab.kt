package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.AppStatus
import com.example.ui.components.PremiumVisualColorPicker
import com.example.worker.DataSyncAndBackupWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTenantGeneratorTab() {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val totalApps = SampleData.appsListState.size
    val nextNumber = totalApps + 1
    val suggestedTenantId = "APP" + nextNumber.toString().padStart(3, '0')

    var tenantId by remember { mutableStateOf(suggestedTenantId) }
    var examName by remember { mutableStateOf("Railway RRB JE") }
    var category by remember { mutableStateOf("CENTRAL RAILWAYS") }
    var medium by remember { mutableStateOf("English") }
    var customPackageName by remember { mutableStateOf("") }
    var primaryColorHex by remember { mutableLongStateOf(0xFF0284C7) }
    var generatedSnippet by remember { mutableStateOf<String?>(null) }
    var showSuccessCard by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    var backupStatus by remember { mutableStateOf(DataSyncAndBackupWorker.getLastBackupStatus(context)) }
    var isAutoSyncActive by remember { mutableStateOf(DataSyncAndBackupWorker.isAutoSyncEnabled(context)) }
    var isRunningBackup by remember { mutableStateOf(false) }

    // Auto-compute unique package name based on input
    val cleanCategory = category.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
    val cleanExam = examName.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
    val cleanMedium = com.example.util.MediumStandardizer.standardizeLanguageName(medium)
    val mediumCode = when (cleanMedium.lowercase()) {
        "telugu" -> "te"
        "hindi" -> "hi"
        "tamil" -> "ta"
        "kannada" -> "kn"
        "malayalam" -> "ml"
        "marathi" -> "mr"
        "gujarati" -> "gu"
        "bengali" -> "bn"
        else -> "en"
    }
    val autoPackage = "com.independent.examapps.$cleanCategory.$cleanExam.$mediumCode"
    val finalPackage = customPackageName.ifBlank { autoPackage }
    val fullAppName = com.example.util.MediumStandardizer.standardizeAppName(examName, cleanMedium, mediumCode)
    val shortName = fullAppName
    val uniqueAppId = "$cleanCategory-$cleanExam-$mediumCode"
    val policyLanguages = com.example.util.LanguagePolicyEngine.resolveLanguageCodes(
        appId = uniqueAppId,
        category = category,
        examName = examName,
        explicitSecondaryCode = mediumCode.takeIf { it != "en" }
    )
    val policyLabel = policyLanguages.joinToString(" + ") { code ->
        com.example.model.SupportedLanguageCatalog.findByCode(code).englishName
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF6EE)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            // Stats Card (Champagne Pastel Surface)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF6ECD9)),
                border = BorderStroke(1.dp, Color(0xFFE0CEAE)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Multi-Tenant App Platform",
                                color = Color(0xFF0F6A53),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "$totalApps Apps Configured",
                                color = Color(0xFF1A2A24),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = Color(0xFFD9F2E6),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFF9CD9BE))
                        ) {
                            Text(
                                text = "Next: $suggestedTenantId",
                                color = Color(0xFF0E5E45),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = "Deploy $totalApps independent Play Store APKs/AABs from this single Kotlin + Jetpack Compose codebase.",
                        color = Color(0xFF33413B),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // WorkManager Storage Audit & Backup Snapshot Card (Soft Teal Pastel Surface)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE6F4F1)),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFB5DDD5)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(Color(0xFFCDEBE4), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = "WorkManager Auto-Sync & Backup",
                                    tint = Color(0xFF0F6A5B),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "WorkManager Auto-Sync & Backup",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF102A27),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "24h file scan & multi-tenant backup",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF3A5753),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Compact, strictly horizontal Active/Paused pill + sleek compact toggle (never wraps or oversizes)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isAutoSyncActive) Color(0xFFD2F4E3) else Color(0xFFFCE7EA),
                            border = BorderStroke(
                                1.dp,
                                if (isAutoSyncActive) Color(0xFF7BC9A6) else Color(0xFFE9A8B4)
                            ),
                            onClick = {
                                val enabled = !isAutoSyncActive
                                isAutoSyncActive = enabled
                                DataSyncAndBackupWorker.setAutoSyncEnabled(context, enabled)
                                Toast.makeText(
                                    context,
                                    if (enabled) "WorkManager Auto-Sync & Backup enabled" else "WorkManager Auto-Sync & Backup paused",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(
                                            if (isAutoSyncActive) Color(0xFF0E7A4D) else Color(0xFFBE123C),
                                            CircleShape
                                        )
                                )
                                Text(
                                    text = if (isAutoSyncActive) "Active" else "Paused",
                                    color = if (isAutoSyncActive) Color(0xFF0B5C3B) else Color(0xFF9F1239),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                // Sleek compact horizontal toggle thumb track (30x16dp)
                                Box(
                                    modifier = Modifier
                                        .width(30.dp)
                                        .height(16.dp)
                                        .background(
                                            color = if (isAutoSyncActive) Color(0xFF0F766E) else Color(0xFFC998A2),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .padding(2.dp),
                                    contentAlignment = if (isAutoSyncActive) Alignment.CenterEnd else Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .background(Color.White, CircleShape)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF3FAF8),
                            border = BorderStroke(1.dp, Color(0xFFC5E3DC)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Text(
                                    text = "Storage Audit",
                                    fontSize = 10.sp,
                                    color = Color(0xFF3E5E59),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (backupStatus.scannedFileCount > 0) "${backupStatus.scannedFileCount} files (${backupStatus.formattedSize})" else "Awaiting scan",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF102A27),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF3FAF8),
                            border = BorderStroke(1.dp, Color(0xFFC5E3DC)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Text(
                                    text = "Latest Snapshot",
                                    fontSize = 10.sp,
                                    color = Color(0xFF3E5E59),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (backupStatus.lastBackupTimestamp > 0) backupStatus.formattedDate else "No backup yet",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF102A27),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Status: ${backupStatus.lastStatus}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (backupStatus.lastStatus.contains("SUCCESS")) Color(0xFF0E7A4D) else Color(0xFF3E5E59),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (backupStatus.lastBackupFileName.isNotBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = backupStatus.lastBackupFileName,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF52726D),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (!isRunningBackup) {
                                isRunningBackup = true
                                DataSyncAndBackupWorker.runImmediate(context)
                                Toast.makeText(context, "WorkManager file scan & snapshot started", Toast.LENGTH_SHORT).show()
                                coroutineScope.launch {
                                    delay(2000)
                                    backupStatus = DataSyncAndBackupWorker.getLastBackupStatus(context)
                                    isRunningBackup = false
                                }
                            }
                        },
                        enabled = !isRunningBackup,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0F766E),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        if (isRunningBackup) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Running backup"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Running Background Scan & Backup...", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Trigger WorkManager Scan & Backup Now", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Generate New Tenant Form Card (Peach Pastel Surface)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEFE2)),
                border = BorderStroke(1.dp, Color(0xFFF3C69F)),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Generate New Unique App Tenant",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF3E1F0D)
                    )

                    OutlinedTextField(
                        value = tenantId,
                        onValueChange = { tenantId = it },
                        label = { Text("Tenant / App ID (Immutable)") },
                        colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Fingerprint, contentDescription = null, tint = Color(0xFFC25E1A)) }
                    )

                    OutlinedTextField(
                        value = examName,
                        onValueChange = { examName = it },
                        label = { Text("Exam Name (e.g. Railway RRB, SSC CGL)") },
                        colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.School, contentDescription = null, tint = Color(0xFF9A4612)) }
                    )

                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category / State / Agency") },
                        colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Category, contentDescription = null, tint = Color(0xFF9A4612)) }
                    )

                    PremiumVisualColorPicker(
                        label = "Primary App Brand Color",
                        selectedColor = primaryColorHex,
                        onColorSelected = { primaryColorHex = it }
                    )

                    val mediums = com.example.util.MediumStandardizer.STANDARDIZED_LANGUAGES
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Select Medium / Language", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B442A))
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(mediums.size) { idx ->
                                val m = mediums[idx]
                                val isSel = cleanMedium.equals(m, ignoreCase = true)
                                FilterChip(
                                    selected = isSel,
                                    onClick = { medium = m },
                                    label = { Text(m, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = finalPackage,
                        onValueChange = { customPackageName = it },
                        label = { Text("Unique Play Store Package ID") },
                        colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        supportingText = { Text("Auto-generated compliant package namespace", fontSize = 10.5.sp) },
                        leadingIcon = { Icon(Icons.Default.Apps, contentDescription = null, tint = Color(0xFF9A4612)) }
                    )

                    // Lavender Generated Profile Preview
                    Surface(
                        color = Color(0xFFF2EEFC),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFD5C8F2)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Generated Profile Preview", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF2E1065))
                            Text("• App Name: $fullAppName", fontSize = 11.5.sp, color = Color(0xFF4C1D95))
                            Text("• Tenant ID: $tenantId  |  Slug: $uniqueAppId", fontSize = 11.5.sp, color = Color(0xFF4C1D95))
                            Text("• Package ID: $finalPackage", fontSize = 11.sp, color = Color(0xFF4C1D95))
                            Text("• Medium: $cleanMedium ($mediumCode)", fontSize = 11.5.sp, color = Color(0xFF4C1D95))
                            Text("• Policy Languages: $policyLabel", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF4C1D95))
                        }
                    }

                    Button(
                        onClick = {
                            val newTenant = AppTenantModel(
                                id = uniqueAppId,
                                name = fullAppName,
                                shortName = shortName,
                                category = category,
                                examName = examName,
                                medium = cleanMedium,
                                primaryLanguage = cleanMedium,
                                allowedLanguages = listOf(cleanMedium),
                                languageCode = mediumCode,
                                packageName = finalPackage,
                                primaryColorHex = primaryColorHex,
                                status = AppStatus.ACTIVE
                            )
                            if (SampleData.appsListState.any { it.id == uniqueAppId || it.packageName == finalPackage }) {
                                Toast.makeText(context, "An app with this ID/Package already exists!", Toast.LENGTH_SHORT).show()
                            } else {
                                SampleData.appsListState.add(newTenant)
                                showSuccessCard = true
                                generatedSnippet = """
                                    # --- Gradle Build Command ---
                                    ./gradlew assembleRelease -PappId="$uniqueAppId" -PtenantId="$tenantId" -PappPackage="$finalPackage"

                                    # --- .env Configuration ---
                                    APP_ID=$uniqueAppId
                                    TENANT_ID=$tenantId
                                    PACKAGE_NAME=$finalPackage
                                    EXAM_NAME="$examName"
                                    MEDIUM="$cleanMedium"
                                    API_BASE_URL="https://api.aspirantportal.com"
                                """.trimIndent()
                                Toast.makeText(context, "✅ App Tenant '$fullAppName' generated successfully!", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E), contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate & Register App Tenant", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (showSuccessCard && generatedSnippet != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Tenant Registered! Build Ready", fontWeight = FontWeight.Bold, color = Color(0xFF15803D), fontSize = 14.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = generatedSnippet ?: "",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF1E293B),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White, RoundedCornerShape(6.dp))
                                .padding(8.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(generatedSnippet ?: ""))
                                    Toast.makeText(context, "Build snippet copied to clipboard!", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy CLI", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = {
                                    SampleData.setActiveApp(uniqueAppId, preserveAdminSession = true)
                                    Toast.makeText(context, "Switched active app to $fullAppName", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF16A34A),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Preview App", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

