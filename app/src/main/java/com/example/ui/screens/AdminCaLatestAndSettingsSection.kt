package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.CurrentAffairsDepartmentConfig
import com.example.util.CurrentAffairsDepartmentEngine
import kotlinx.coroutines.launch

/**
 * Latest Articles (Top 20) Curation + Department Configuration:
 * - Shows live Top 20 published articles automatically
 * - Pin/Unpin Featured, Hide/Show from Latest 20, Reorder Up/Down
 * - Configure Categories, Accent Color, Icon Style, Section Visibility & Navigation Destinations
 */
@Composable
fun AdminCaLatestAndSettingsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId
    val storedConfig = SampleData.getCurrentAffairsDepartmentConfig(activeAppId)

    var latestLimitText by remember(storedConfig) { mutableStateOf(storedConfig.latestArticlesLimit.toString()) }
    var featuredIds by remember(storedConfig) { mutableStateOf(storedConfig.featuredArticleIds) }
    var hiddenIds by remember(storedConfig) { mutableStateOf(storedConfig.hiddenArticleIds) }
    var customOrder by remember(storedConfig) { mutableStateOf(storedConfig.customArticleOrder) }
    var categoriesCsv by remember(storedConfig) { mutableStateOf(storedConfig.categories.joinToString(", ")) }
    var newCategoryInput by remember { mutableStateOf("") }
    var accentHex by remember(storedConfig) { mutableStateOf(storedConfig.accentColorHex) }
    var iconStyle by remember(storedConfig) { mutableStateOf(storedConfig.iconStyle) }

    var showPosters by remember(storedConfig) { mutableStateOf(storedConfig.showPosterSection) }
    var showArticles by remember(storedConfig) { mutableStateOf(storedConfig.showArticlesCard) }
    var showFacts by remember(storedConfig) { mutableStateOf(storedConfig.showImportantFactsCard) }
    var showMcqs by remember(storedConfig) { mutableStateOf(storedConfig.showPracticeMcqsCard) }
    var showMonthlyPdf by remember(storedConfig) { mutableStateOf(storedConfig.showMonthlyPdfCard) }
    var showLatest by remember(storedConfig) { mutableStateOf(storedConfig.showLatestArticlesSection) }
    var showQuickStudy by remember(storedConfig) { mutableStateOf(storedConfig.showQuickStudySection) }

    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val draftConfig = CurrentAffairsDepartmentConfig(
        appId = activeAppId,
        latestArticlesLimit = latestLimitText.toIntOrNull()?.coerceIn(1, 50) ?: 20,
        featuredArticleIds = featuredIds,
        hiddenArticleIds = hiddenIds,
        customArticleOrder = customOrder,
        categories = categoriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { CurrentAffairsDepartmentConfig.DEFAULT_CA_CATEGORIES },
        accentColorHex = accentHex.trim().ifBlank { "#059669" },
        iconStyle = iconStyle,
        showPosterSection = showPosters,
        showArticlesCard = showArticles,
        showImportantFactsCard = showFacts,
        showPracticeMcqsCard = showMcqs,
        showMonthlyPdfCard = showMonthlyPdf,
        showLatestArticlesSection = showLatest,
        showQuickStudySection = showQuickStudy
    )

    val allPublished = CurrentAffairsDepartmentEngine.resolvePublishedArticlesForUsers(
        standaloneArticles = SampleData.getCurrentAffairsForApp(activeAppId),
        editions = SampleData.getMonthlyCurrentAffairs(),
        config = draftConfig
    )
    val liveTop20 = CurrentAffairsDepartmentEngine.resolveLatestArticlesForHome(
        standaloneArticles = SampleData.getCurrentAffairsForApp(activeAppId),
        editions = SampleData.getMonthlyCurrentAffairs(),
        config = draftConfig
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_latest_settings_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // PART 1: LATEST ARTICLES (TOP 20) CURATION
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF3E6)),
            border = BorderStroke(1.2.dp, Color(0xFFE0D1B8))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = "Latest Articles Feed (Showing ${liveTop20.size} of ${allPublished.size} Published)",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Automatically displays the latest 20 published articles followed by 'More Articles'. Pin featured articles, hide items, or adjust custom order below.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )

                OutlinedTextField(
                    value = latestLimitText,
                    onValueChange = { latestLimitText = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("Home Latest Articles Count (Default: 20)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (allPublished.isEmpty()) {
                    Text("No published articles yet. Publish articles in the Articles tab.", fontSize = 12.5.sp, color = Color(0xFF64748B))
                } else {
                    allPublished.take(25).forEachIndexed { idx, art ->
                        val isFeat = art.isFeatured || featuredIds.contains(art.id)
                        val isHidden = hiddenIds.contains(art.id)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isHidden) Color(0xFFF1F5F9) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (isFeat) Color(0xFFF59E0B) else Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("#${idx + 1}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(art.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${art.category} • ${art.publishedDate}", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val ids = allPublished.map { it.id }.toMutableList()
                                        val prev = ids[idx - 1]
                                        ids[idx - 1] = ids[idx]
                                        ids[idx] = prev
                                        customOrder = ids
                                    }
                                ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp)) }
                                IconButton(onClick = {
                                    featuredIds = if (featuredIds.contains(art.id)) featuredIds - art.id else featuredIds + art.id
                                }) {
                                    Icon(
                                        imageVector = if (isFeat) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = "Toggle featured",
                                        tint = if (isFeat) Color(0xFFD97706) else Color(0xFF94A3B8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    hiddenIds = if (isHidden) hiddenIds - art.id else hiddenIds + art.id
                                }) {
                                    Icon(
                                        imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle visibility",
                                        tint = if (isHidden) Color(0xFFDC2626) else Color(0xFF059669),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // PART 2: DEPARTMENT CONFIGURATION (CATEGORIES, VISIBILITY, THEME, ICONS)
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF2EEFC)),
            border = BorderStroke(1.2.dp, Color(0xFFD5C8F2))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Department Visibility & Styling Config", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)

                Text("Categories Management", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newCategoryInput,
                        onValueChange = { newCategoryInput = it },
                        label = { Text("Add Category") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_ca_add_category_input")
                    )
                    Button(
                        onClick = {
                            val clean = newCategoryInput.trim()
                            if (clean.isNotBlank()) {
                                val current = categoriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                if (current.none { it.equals(clean, ignoreCase = true) }) {
                                    categoriesCsv = (current + clean).joinToString(", ")
                                }
                                newCategoryInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.testTag("admin_ca_add_category_button")
                    ) { Text("Add", fontSize = 12.sp) }
                }

                val parsedCategories = categoriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                if (parsedCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        parsedCategories.forEach { cat ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    categoriesCsv = parsedCategories.filterNot { it.equals(cat, ignoreCase = true) }.joinToString(", ")
                                },
                                label = { Text(cat, fontSize = 11.5.sp) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Remove $cat", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Or edit comma-separated list:", fontSize = 11.5.sp, color = Color(0xFF64748B))
                    TextButton(
                        onClick = {
                            categoriesCsv = CurrentAffairsDepartmentConfig.DEFAULT_CA_CATEGORIES.joinToString(", ")
                        }
                    ) { Text("Reset Defaults", fontSize = 11.5.sp) }
                }

                OutlinedTextField(
                    value = categoriesCsv,
                    onValueChange = { categoriesCsv = it },
                    label = { Text("Article & Fact Categories (comma separated)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = accentHex,
                        onValueChange = { accentHex = it },
                        label = { Text("Primary Accent Hex") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = iconStyle,
                        onValueChange = { iconStyle = it },
                        label = { Text("Icon Style") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                AdminSwitchRow("Show Monthly Posters Showcase", showPosters) { showPosters = it }
                AdminSwitchRow("Show Articles Feature Card", showArticles) { showArticles = it }
                AdminSwitchRow("Show Important Facts Card", showFacts) { showFacts = it }
                AdminSwitchRow("Show Practice MCQs Card", showMcqs) { showMcqs = it }
                AdminSwitchRow("Show Monthly PDF Card", showMonthlyPdf) { showMonthlyPdf = it }
                AdminSwitchRow("Show Latest Articles (Top 20)", showLatest) { showLatest = it }
                AdminSwitchRow("Show Quick Study Banner", showQuickStudy) { showQuickStudy = it }

                if (saveError != null) {
                    Text(saveError!!, fontSize = 12.sp, color = Color(0xFFDC2626))
                }

                Button(
                    enabled = !isSaving,
                    onClick = {
                        isSaving = true
                        saveError = null
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveDepartmentConfigConfirmed(draftConfig)
                            isSaving = false
                            if (res.isSuccess) {
                                Toast.makeText(context, "Department settings saved & synced to cloud.", Toast.LENGTH_SHORT).show()
                            } else {
                                saveError = res.exceptionOrNull()?.message ?: "Cloud save failed. Please retry."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSaving) {
                        com.example.ui.components.PremiumRainbowLoader(
                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                            customDiameter = 18.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Saving department settings"
                        )
                    } else {
                        Text("Save & Sync Department Settings", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = Color(0xFF1E293B))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
