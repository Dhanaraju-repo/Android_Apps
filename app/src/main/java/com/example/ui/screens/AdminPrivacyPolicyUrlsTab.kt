package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.SampleData
import com.example.ui.theme.AdminPastelTokens
import com.example.util.PrivacyPolicyUrls
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException
import android.util.Log
import org.json.JSONObject
import java.util.Locale

data class PrivacyPolicyRegistryEntry(
    val serialNumber: Int,
    val appId: String,
    val appName: String,
    val packageName: String,
    val category: String,
    val languages: String,
    val firebaseProjectId: String,
    val admobRegistrationStatus: String,
    val adsStatus: String,
    val privacyPolicyUrl: String,
    val effectiveDate: String,
    val privacyEmail: String,
    val grievanceEmail: String,
    val supportPhone: String
)

data class PrivacyPolicyOverride(
    val appId: String,
    val isPublished: Boolean = true,
    val customIntro: String = "",
    val customRetentionNote: String = "",
    val privacyEmail: String = "",
    val grievanceEmail: String = "",
    val supportPhone: String = "",
    val updatedAtMs: Long = 0L
)

object PrivacyPolicyRegistryHelper {
    const val ASSET_FILE_NAME = "privacy_policy_registry.json"
    const val BASE_URL = PrivacyPolicyUrls.BASE_URL
    const val OVERRIDE_DOC_PREFIX = "privacy_policy_override__"
    private val EMAIL_RE = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val FORBIDDEN = listOf("[insert", "todo", "fixme", "{{", "razorpay", "cashfree", "urdu")

    fun parseRegistryJson(raw: String): List<PrivacyPolicyRegistryEntry> {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("apps") ?: return emptyList()
        val result = mutableListOf<PrivacyPolicyRegistryEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            result += PrivacyPolicyRegistryEntry(
                serialNumber = o.optInt("serialNumber", i + 1),
                appId = o.optString("appId", "").trim(),
                appName = o.optString("appName", "").trim(),
                packageName = o.optString("packageName", "").trim(),
                category = o.optString("category", "").trim(),
                languages = o.optString("languages", "").trim(),
                firebaseProjectId = o.optString("firebaseProjectId", "android-apps-001").trim(),
                admobRegistrationStatus = o.optString(
                    "admobRegistrationStatus",
                    o.optString("admobStatus", "PARTIAL")
                ).trim(),
                adsStatus = o.optString("adsStatus", "ADS_DISABLED").trim(),
                privacyPolicyUrl = o.optString("privacyPolicyUrl", "").trim(),
                effectiveDate = o.optString("effectiveDate", "").trim(),
                privacyEmail = o.optString("privacyEmail", "sobhadhanaraju1@gmail.com").trim(),
                grievanceEmail = o.optString("grievanceEmail", "sobhadhanaraju1@gmail.com").trim(),
                supportPhone = o.optString("supportPhone", "+91 94935 12768").trim()
            )
        }
        return result
    }

    fun loadFromAssets(context: Context): List<PrivacyPolicyRegistryEntry> {
        return try {
            val raw = context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
            parseRegistryJson(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun validateEntry(entry: PrivacyPolicyRegistryEntry, override: PrivacyPolicyOverride?): List<String> {
        val issues = mutableListOf<String>()
        val expectedUrl = PrivacyPolicyUrls.forApp(entry.appId)
        if (entry.appId.isBlank()) issues += "Missing appId"
        if (entry.appName.isBlank()) issues += "Missing appName"
        if (entry.packageName.isBlank()) issues += "Missing packageName"
        if (expectedUrl == null || entry.privacyPolicyUrl != expectedUrl) {
            issues += "URL mismatch (expected ${expectedUrl ?: "a valid app-specific HTTPS URL"})"
        }
        if (!entry.privacyPolicyUrl.startsWith("https://")) issues += "URL must use HTTPS"

        val effPrivacyEmail = override?.privacyEmail?.ifBlank { entry.privacyEmail } ?: entry.privacyEmail
        val effGrievanceEmail = override?.grievanceEmail?.ifBlank { entry.grievanceEmail } ?: entry.grievanceEmail
        if (!EMAIL_RE.matches(effPrivacyEmail)) issues += "Invalid privacy email"
        if (!EMAIL_RE.matches(effGrievanceEmail)) issues += "Invalid grievance email"
        if ((override?.customIntro?.length ?: 0) > 4000) issues += "Custom intro exceeds 4,000 characters"
        if ((override?.customRetentionNote?.length ?: 0) > 4000) issues += "Retention note exceeds 4,000 characters"
        if ((override?.supportPhone?.length ?: 0) > 40) issues += "Support phone exceeds 40 characters"

        val combinedText = listOf(
            entry.appName,
            entry.languages,
            override?.customIntro.orEmpty(),
            override?.customRetentionNote.orEmpty()
        ).joinToString(" ").lowercase(Locale.US)
        FORBIDDEN.forEach { marker ->
            if (combinedText.contains(marker)) issues += "Contains disallowed text: $marker"
        }
        return issues
    }
}

/**
 * Centralized Admin Panel sub-tab for previewing, editing, publishing, and validating
 * all 264 app-specific permanent Privacy Policy URLs under `https://privacy.learning-academy.in/privacy/{appId}`.
 */
@Composable
fun AdminPrivacyPolicyUrlsTab() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val registry = remember(context) { PrivacyPolicyRegistryHelper.loadFromAssets(context) }

    var searchQuery by remember { mutableStateOf("") }
    var projectFilter by remember { mutableStateOf("ALL") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, PUBLISHED, DRAFT, CUSTOM
    var showLimit by remember { mutableIntStateOf(30) }
    var validationBanner by remember { mutableStateOf<String?>(null) }

    val overrides = remember { mutableStateMapOf<String, PrivacyPolicyOverride>() }
    var previewTarget by remember { mutableStateOf<PrivacyPolicyRegistryEntry?>(null) }
    var editTarget by remember { mutableStateOf<PrivacyPolicyRegistryEntry?>(null) }

    // Fetch existing Firestore overrides once on open
    LaunchedEffect(Unit) {
        try {
            val snap = FirebaseFirestore.getInstance()
                .collection("global_admin_configs")
                .get()
                .await()
            snap.documents.forEach { doc ->
                if (doc.id.startsWith(PrivacyPolicyRegistryHelper.OVERRIDE_DOC_PREFIX)) {
                    val appId = doc.id.removePrefix(PrivacyPolicyRegistryHelper.OVERRIDE_DOC_PREFIX)
                    overrides[appId] = PrivacyPolicyOverride(
                        appId = appId,
                        isPublished = doc.getBoolean("isPublished") ?: true,
                        customIntro = doc.getString("customIntro").orEmpty(),
                        customRetentionNote = doc.getString("customRetentionNote").orEmpty(),
                        privacyEmail = doc.getString("privacyEmail").orEmpty(),
                        grievanceEmail = doc.getString("grievanceEmail").orEmpty(),
                        supportPhone = doc.getString("supportPhone").orEmpty(),
                        updatedAtMs = doc.getLong("updatedAtMs") ?: 0L
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("AdminPrivacyPolicies", "Unable to load saved privacy-policy overrides.", e)
            validationBanner = "Saved policy updates could not be loaded. Check your connection and reopen this panel."
        }
    }

    val projects = remember(registry) {
        listOf("ALL") + registry.map { it.firebaseProjectId }.distinct().sorted()
    }
    val filtered = remember(registry, searchQuery, projectFilter, statusFilter, overrides.size) {
        val q = searchQuery.trim().lowercase(Locale.US)
        registry.filter { entry ->
            val ov = overrides[entry.appId]
            val published = ov?.isPublished ?: true
            val matchProj = projectFilter == "ALL" || entry.firebaseProjectId == projectFilter
            val matchStatus = when (statusFilter) {
                "PUBLISHED" -> published
                "DRAFT" -> !published
                "CUSTOM" -> ov != null
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                entry.appName.lowercase(Locale.US).contains(q) ||
                entry.appId.lowercase(Locale.US).contains(q) ||
                entry.packageName.lowercase(Locale.US).contains(q)
            matchProj && matchStatus && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AdminPastelTokens.CanvasWarm),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SkyBg),
                border = BorderStroke(1.dp, AdminPastelTokens.SkyBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Privacy Policy URLs (${registry.size} Apps)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = AdminPastelTokens.InkPrimary
                            )
                            Text(
                                text = "https://privacy.learning-academy.in/privacy/{appId}",
                                fontSize = 11.5.sp,
                                color = AdminPastelTokens.SkyAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val invalidCount = registry.count {
                                    PrivacyPolicyRegistryHelper.validateEntry(it, overrides[it.appId]).isNotEmpty()
                                }
                                validationBanner = if (invalidCount == 0) {
                                    "PASS: All ${registry.size} registry entries have valid app mappings, HTTPS URLs, contact emails, and no disallowed placeholders."
                                } else {
                                    "WARNING: $invalidCount app(s) have validation issues. Inspect highlighted entries."
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Validate All", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }

                    validationBanner?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (msg.startsWith("PASS")) AdminPastelTokens.MintBg else AdminPastelTokens.PeachBg,
                            border = BorderStroke(1.dp, if (msg.startsWith("PASS")) AdminPastelTokens.MintBorder else AdminPastelTokens.PeachBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (msg.startsWith("PASS")) AdminPastelTokens.MintAccent else AdminPastelTokens.PeachAccent,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    if (registry.isEmpty()) {
                        Text(
                            text = "The 264-app Privacy Policy registry asset is bundled exclusively in the APPSC Group 2 Super Admin app.",
                            fontSize = 12.sp,
                            color = AdminPastelTokens.PeachAccent
                        )
                    } else {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it; showLimit = 30 },
                            placeholder = { Text("Search app name, ID, or package...", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ALL" to "All (${registry.size})", "PUBLISHED" to "Published", "DRAFT" to "Draft", "CUSTOM" to "Custom (${overrides.size})")
                                .forEach { (k, label) ->
                                    item {
                                        FilterChip(
                                            selected = statusFilter == k,
                                            onClick = { statusFilter = k; showLimit = 30 },
                                            label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            projects.forEach { proj ->
                                item {
                                    FilterChip(
                                        selected = projectFilter == proj,
                                        onClick = { projectFilter = proj; showLimit = 30 },
                                        label = {
                                            Text(
                                                if (proj == "ALL") "All Projects" else proj.replace("android-apps-", "P"),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val visible = filtered.take(showLimit)
        items(visible, key = { it.appId }) { entry ->
            val ov = overrides[entry.appId]
            val published = ov?.isPublished ?: true
            val issues = remember(entry, ov) { PrivacyPolicyRegistryHelper.validateEntry(entry, ov) }

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                border = BorderStroke(
                    1.dp,
                    if (issues.isNotEmpty()) AdminPastelTokens.PeachBorder else AdminPastelTokens.LavenderBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = "${entry.serialNumber}. ${entry.appName}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = AdminPastelTokens.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.packageName} • ${entry.firebaseProjectId}",
                                fontSize = 10.5.sp,
                                color = AdminPastelTokens.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (published) AdminPastelTokens.MintBg else AdminPastelTokens.ButterBg
                        ) {
                            Text(
                                text = if (published) "PUBLISHED" else "DRAFT",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (published) AdminPastelTokens.MintAccent else AdminPastelTokens.ButterAccent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Text(
                        text = entry.privacyPolicyUrl,
                        fontSize = 11.sp,
                        color = AdminPastelTokens.SkyAccent,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (issues.isNotEmpty()) {
                        Text(
                            text = "Issues: ${issues.joinToString("; ")}",
                            fontSize = 10.5.sp,
                            color = AdminPastelTokens.PeachAccent
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { previewTarget = entry },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Preview", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { editTarget = entry },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Edit", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Privacy Policy URL", entry.privacyPolicyUrl))
                                Toast.makeText(context, "Copied URL for ${entry.appName}", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Copy URL", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (filtered.size > showLimit) {
            item {
                OutlinedButton(
                    onClick = { showLimit += 50 },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load More (${filtered.size - showLimit} remaining)")
                }
            }
        }
    }

    previewTarget?.let { entry ->
        val ov = overrides[entry.appId]
        val issues = PrivacyPolicyRegistryHelper.validateEntry(entry, ov)
        Dialog(onDismissRequest = { previewTarget = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${entry.appName} — Privacy Policy Preview",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = AdminPastelTokens.InkPrimary
                    )
                    Text("URL: ${entry.privacyPolicyUrl}", fontSize = 11.5.sp, color = AdminPastelTokens.SkyAccent)
                    Text("Package: ${entry.packageName} • Languages: ${entry.languages}", fontSize = 11.5.sp, color = AdminPastelTokens.InkSecondary)
                    Text("Firebase Project: ${entry.firebaseProjectId} (Central Auth: android-apps-001)", fontSize = 11.5.sp, color = AdminPastelTokens.InkSecondary)
                    Text(
                        "AdMob IDs: ${entry.admobRegistrationStatus} • Ads: ${entry.adsStatus} • Billing: Google Play Billing v8.0.0",
                        fontSize = 11.5.sp,
                        color = AdminPastelTokens.InkSecondary
                    )
                    HorizontalDivider(color = AdminPastelTokens.LavenderBorder)
                    if (!ov?.customIntro.isNullOrBlank()) {
                        Text(ov!!.customIntro, fontSize = 12.5.sp, color = AdminPastelTokens.InkPrimary)
                    } else {
                        Text(
                            "The app and public URL display the same hosted policy. Published Admin Panel contact, introductory, and retention updates are synchronized automatically.",
                            fontSize = 12.sp,
                            color = AdminPastelTokens.InkMuted
                        )
                    }
                    if (!ov?.customRetentionNote.isNullOrBlank()) {
                        Text("Retention Note: ${ov!!.customRetentionNote}", fontSize = 12.sp, color = AdminPastelTokens.InkSecondary)
                    }
                    Text(
                        text = "Privacy / Deletion Email: ${ov?.privacyEmail?.ifBlank { entry.privacyEmail } ?: entry.privacyEmail}\nGrievance Email: ${ov?.grievanceEmail?.ifBlank { entry.grievanceEmail } ?: entry.grievanceEmail}\nWhatsApp: ${ov?.supportPhone?.ifBlank { entry.supportPhone } ?: entry.supportPhone}",
                        fontSize = 11.5.sp,
                        color = AdminPastelTokens.InkSecondary
                    )
                    Text(
                        text = if (issues.isEmpty()) {
                            "Validation: PASS (registry and policy metadata are valid; public reachability is checked separately)"
                        } else {
                            "Validation Issues: ${issues.joinToString("; ")}"
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (issues.isEmpty()) AdminPastelTokens.MintAccent else AdminPastelTokens.PeachAccent
                    )
                    TextButton(
                        onClick = {
                            try {
                                uriHandler.openUri(entry.privacyPolicyUrl)
                            } catch (e: Exception) {
                                Log.e("AdminPrivacyPolicies", "Unable to open the published policy URL.", e)
                                Toast.makeText(context, "Could not open the published policy URL.", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Open Published Policy")
                    }
                    TextButton(onClick = { previewTarget = null }, modifier = Modifier.align(Alignment.End)) {
                        Text("Close")
                    }
                }
            }
        }
    }

    editTarget?.let { entry ->
        val existing = overrides[entry.appId]
        var isPublished by remember(entry.appId) { mutableStateOf(existing?.isPublished ?: true) }
        var customIntro by remember(entry.appId) { mutableStateOf(existing?.customIntro.orEmpty()) }
        var customRetention by remember(entry.appId) { mutableStateOf(existing?.customRetentionNote.orEmpty()) }
        var privacyEmail by remember(entry.appId) { mutableStateOf(existing?.privacyEmail?.ifBlank { entry.privacyEmail } ?: entry.privacyEmail) }
        var grievanceEmail by remember(entry.appId) { mutableStateOf(existing?.grievanceEmail?.ifBlank { entry.grievanceEmail } ?: entry.grievanceEmail) }
        var supportPhone by remember(entry.appId) { mutableStateOf(existing?.supportPhone?.ifBlank { entry.supportPhone } ?: entry.supportPhone) }
        var isSaving by remember(entry.appId) { mutableStateOf(false) }

        Dialog(onDismissRequest = { editTarget = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                border = BorderStroke(1.dp, AdminPastelTokens.MintBorder),
                modifier = Modifier.fillMaxWidth().heightIn(max = 580.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Edit Privacy Policy — ${entry.appName}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = AdminPastelTokens.InkPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Published Status", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Switch(checked = isPublished, onCheckedChange = { isPublished = it })
                    }
                    OutlinedTextField(
                        value = customIntro,
                        onValueChange = { customIntro = it },
                        label = { Text("Custom Intro Notice (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customRetention,
                        onValueChange = { customRetention = it },
                        label = { Text("Custom Retention Note (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = privacyEmail,
                        onValueChange = { privacyEmail = it },
                        label = { Text("Privacy & Deletion Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = grievanceEmail,
                        onValueChange = { grievanceEmail = it },
                        label = { Text("Grievance Officer Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = supportPhone,
                        onValueChange = { supportPhone = it },
                        label = { Text("Support Phone / WhatsApp") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editTarget = null }) { Text("Cancel") }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            enabled = !isSaving,
                            onClick = {
                                val nextOverride = PrivacyPolicyOverride(
                                    appId = entry.appId,
                                    isPublished = isPublished,
                                    customIntro = customIntro.trim(),
                                    customRetentionNote = customRetention.trim(),
                                    privacyEmail = privacyEmail.trim(),
                                    grievanceEmail = grievanceEmail.trim(),
                                    supportPhone = supportPhone.trim(),
                                    updatedAtMs = System.currentTimeMillis()
                                )
                                val issues = PrivacyPolicyRegistryHelper.validateEntry(entry, nextOverride)
                                if (issues.isNotEmpty()) {
                                    Toast.makeText(context, "Fix validation: ${issues.first()}", Toast.LENGTH_LONG).show()
                                    return@Button
                                }
                                isSaving = true
                                scope.launch {
                                    val payload = mapOf(
                                        "appId" to nextOverride.appId,
                                        "packageName" to entry.packageName,
                                        "privacyPolicyUrl" to entry.privacyPolicyUrl,
                                        "isPublished" to nextOverride.isPublished,
                                        "customIntro" to nextOverride.customIntro,
                                        "customRetentionNote" to nextOverride.customRetentionNote,
                                        "privacyEmail" to nextOverride.privacyEmail,
                                        "grievanceEmail" to nextOverride.grievanceEmail,
                                        "supportPhone" to nextOverride.supportPhone,
                                        "updatedAtMs" to nextOverride.updatedAtMs,
                                        "updatedBy" to SampleData.userProfileState.value.email.ifBlank { "super-admin" }
                                    )
                                    try {
                                        FirebaseFirestore.getInstance()
                                            .collection("global_admin_configs")
                                            .document("${PrivacyPolicyRegistryHelper.OVERRIDE_DOC_PREFIX}${entry.appId}")
                                            .set(payload, SetOptions.merge())
                                            .await()
                                        overrides[entry.appId] = nextOverride
                                        editTarget = null
                                        Toast.makeText(
                                            context,
                                            if (nextOverride.isPublished) {
                                                "Published ${entry.appName}; its public URL and in-app screen use the same policy page."
                                            } else {
                                                "Saved ${entry.appName} as a draft; the published policy remains available."
                                            },
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.e("AdminPrivacyPolicies", "Unable to save privacy policy for ${entry.appId}.", e)
                                        Toast.makeText(
                                            context,
                                            "Policy update failed and was not published. ${e.localizedMessage ?: "Check your connection and try again."}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            }
                        ) {
                            Text(if (isSaving) "Saving..." else "Save & Sync")
                        }
                    }
                }
            }
        }
    }
}
