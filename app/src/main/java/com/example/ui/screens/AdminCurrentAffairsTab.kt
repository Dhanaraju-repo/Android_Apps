package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import com.example.model.MonthlyCaCardAppearanceConfig
import com.example.util.UniversalCurrentAffairsManager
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
import com.example.data.SampleData
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.HighlightRange
import com.example.model.SupportedLanguageCatalog
import com.example.ui.components.AdminPaginationControls
import com.example.ui.components.MathAndHighlightText
import com.example.ui.components.AppFhdImage
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import com.example.util.AdminFirebaseAuthManager
import com.example.util.CurrentAffairsTranslationManager
import com.example.util.FirebaseSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCurrentAffairsTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val years = listOf("2024", "2025", "2026", "2027")
    
    // Multi-app selection state
    val allApps = SampleData.appsListState
    var selectedAppIds by remember {
        mutableStateOf(allApps.filter { it.isActive }.map { it.id }.toSet())
    }
    
    var selectedMonth by remember { mutableStateOf("September") }
    var selectedYear by remember { mutableStateOf("2026") }

    var jsonInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var validationSuccess by remember { mutableStateOf<String?>(null) }
    var englishPreview by remember { mutableStateOf<CurrentAffairsTranslationManager.EnglishCaUploadPreview?>(null) }
    var uploadProgressText by remember { mutableStateOf<String?>(null) }
    var lastAppOutcomes by remember { mutableStateOf<List<CurrentAffairsTranslationManager.PerAppUploadOutcome>>(emptyList()) }

    var uploadOption by remember { mutableIntStateOf(0) } // 0: Paste, 1: File
    var showEditAppsDialogForCA by remember { mutableStateOf<MonthlyCurrentAffairsModel?>(null) }
    var pendingDeleteCaEdition by remember { mutableStateOf<MonthlyCurrentAffairsModel?>(null) }
    var isDeletingCaEdition by remember { mutableStateOf(false) }

    var selectedPdfUri by remember { mutableStateOf<Uri?>(null) }
    var selectedPdfName by remember { mutableStateOf<String?>(null) }
    var selectedPdfSizeBytes by remember { mutableLongStateOf(0L) }
    var pdfUploadProgress by remember { mutableFloatStateOf(0f) }

    // Activation State
    var isActive by remember { mutableStateOf(true) }
    var startDate by remember { mutableStateOf(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())) }
    var startTime by remember { mutableStateOf("00:00") }
    var endDate by remember { mutableStateOf("9999-12-31") }
    var endTime by remember { mutableStateOf("23:59") }
    var cardImageUrl by remember { mutableStateOf("") }
    var isPublishingEnglishUpload by remember { mutableStateOf(false) }

    val launchCurrentAffairsCropPicker = com.example.ui.components.rememberAdminImageCropPicker(
        spec = com.example.ui.components.UploadImageType.CURRENT_AFFAIRS_CARD
    ) { croppedUri ->
        scope.launch {
            try {
                cardImageUrl = com.example.util.ImageStorageManager.persistPickedImage(
                    context,
                    croppedUri,
                    "ca_wallpaper",
                    awaitCloudSync = true
                )
            } catch (e: Exception) {
                Toast.makeText(context, "Error saving image: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(it)?.use { inputStream ->
                            inputStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                                reader.readText()
                            }.trimStart('\uFEFF')
                        } ?: throw IllegalStateException("Unable to open selected file stream.")
                    }
                    jsonInput = content
                    englishPreview = null
                    lastAppOutcomes = emptyList()
                    validationError = null
                    validationSuccess = "English JSON file loaded. Click 'Validate & Preview' to inspect MCQs."
                    uploadOption = 0 // Switch to editor view
                } catch (e: Exception) {
                    validationError = "Error reading file: ${e.message}"
                    validationSuccess = null
                }
            }
        }
    }

    val caPdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val meta = withContext(Dispatchers.IO) {
                    FirebaseSyncManager.validateCurrentAffairsPdfUri(context, uri)
                }
                if (meta.isValid) {
                    selectedPdfUri = uri
                    selectedPdfName = meta.fileName
                    selectedPdfSizeBytes = meta.sizeBytes
                    validationError = null
                    validationSuccess = "Validated PDF: ${meta.fileName} (${meta.sizeBytes / 1024} KB)."
                } else {
                    selectedPdfUri = null
                    selectedPdfName = null
                    selectedPdfSizeBytes = 0L
                    validationError = meta.errorMessage ?: "Invalid PDF file selected."
                }
            }
        }
    }
    
    val activeAppId by SampleData.currentActiveAppId
    val activeApp = SampleData.getActiveApp()
    val caEditions = SampleData.monthlyCurrentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }
    val caArticles = SampleData.currentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }
    val publishedArticlesCount = caArticles.count { !it.isExternalArticle && !it.isArchived && it.status.equals("PUBLISHED", true) }
    val externalArticlesCount = caArticles.count { it.isExternalArticle && !it.isArchived }
    val postersAndMagsCount = caEditions.sumOf { it.posters.size } + caEditions.count { it.magazine?.hasContent() == true }
    val totalFactsCount = caEditions.sumOf { com.example.util.CurrentAffairsDepartmentEngine.resolveFactsForEdition(it, onlyPublishedForUsers = false).size }
    val totalMcqSetsCount = caEditions.sumOf { it.sets.size }
    val totalPdfsCount = caEditions.count { it.pdfUrl.isNotBlank() }

    var activeCaSectionIndex by remember { mutableStateOf<Int?>(null) }

    androidx.activity.compose.BackHandler(enabled = activeCaSectionIndex != null) {
        activeCaSectionIndex = null
    }

    data class CaGridTool(
        val index: Int,
        val title: String,
        val subtitle: String,
        val badge: String,
        val group: String,
        val icon: androidx.compose.ui.graphics.vector.ImageVector,
        val cardBg: Color,
        val cardBorder: Color,
        val accent: Color,
        val badgeBg: Color
    )

    val caTools = listOf(
        // Group 1: Overview & Editorial
        CaGridTool(
            index = 0,
            title = "Operations Dashboard",
            subtitle = "Monthly editions, KPIs & sample pack",
            badge = "${caEditions.size} Months",
            group = "Overview & Editorial",
            icon = Icons.Default.Dashboard,
            cardBg = Color(0xFFE4F4F0),
            cardBorder = Color(0xFFADD9CE),
            accent = Color(0xFF0F766E),
            badgeBg = Color(0xFFCDEBE3)
        ),
        CaGridTool(
            index = 1,
            title = "Posters & Magazine",
            subtitle = "Monthly showcase banners & issues",
            badge = "$postersAndMagsCount Items",
            group = "Overview & Editorial",
            icon = Icons.Default.AutoStories,
            cardBg = Color(0xFFFFEFE2),
            cardBorder = Color(0xFFF3C69F),
            accent = Color(0xFFC25E1A),
            badgeBg = Color(0xFFFBDAC0)
        ),
        CaGridTool(
            index = 2,
            title = "Articles Studio",
            subtitle = "Create, schedule & publish articles",
            badge = "$publishedArticlesCount Live",
            group = "Overview & Editorial",
            icon = Icons.Default.Article,
            cardBg = Color(0xFFF2EEFC),
            cardBorder = Color(0xFFD5C8F2),
            accent = Color(0xFF6D28D9),
            badgeBg = Color(0xFFE3D9FA)
        ),
        CaGridTool(
            index = 3,
            title = "External Articles",
            subtitle = "Curated news links & web sources",
            badge = "$externalArticlesCount Links",
            group = "Overview & Editorial",
            icon = Icons.Default.Public,
            cardBg = Color(0xFFFAF3E6),
            cardBorder = Color(0xFFE0D1B8),
            accent = Color(0xFF8A4F17),
            badgeBg = Color(0xFFF0DFC2)
        ),
        // Group 2: Facts, MCQs & Study Packs
        CaGridTool(
            index = 4,
            title = "Important Facts",
            subtitle = "Month-wise high-yield revision facts",
            badge = "$totalFactsCount Facts",
            group = "Facts, MCQs & Study Packs",
            icon = Icons.Default.FactCheck,
            cardBg = Color(0xFFEBF5EA),
            cardBorder = Color(0xFFBBDDB8),
            accent = Color(0xFF166534),
            badgeBg = Color(0xFFD4EBD1)
        ),
        CaGridTool(
            index = 5,
            title = "Practice MCQs",
            subtitle = "Multilingual JSON upload & editor",
            badge = "$totalMcqSetsCount Sets",
            group = "Facts, MCQs & Study Packs",
            icon = Icons.Default.Quiz,
            cardBg = Color(0xFFFDECF0),
            cardBorder = Color(0xFFF2BFD0),
            accent = Color(0xFFBE185D),
            badgeBg = Color(0xFFF8D6E1)
        ),
        CaGridTool(
            index = 6,
            title = "Monthly PDFs",
            subtitle = "Upload downloadable PDF digests",
            badge = "$totalPdfsCount PDFs",
            group = "Facts, MCQs & Study Packs",
            icon = Icons.Default.PictureAsPdf,
            cardBg = Color(0xFFFFECE8),
            cardBorder = Color(0xFFF5BDB0),
            accent = Color(0xFFC2410C),
            badgeBg = Color(0xFFFCD6CD)
        ),
        CaGridTool(
            index = 8,
            title = "Quick Study",
            subtitle = "Rapid revision cards & summaries",
            badge = "Revision",
            group = "Facts, MCQs & Study Packs",
            icon = Icons.Default.MenuBook,
            cardBg = Color(0xFFE4F4F0),
            cardBorder = Color(0xFFADD9CE),
            accent = Color(0xFF0F766E),
            badgeBg = Color(0xFFCDEBE3)
        ),
        // Group 3: Curation & Card Styling
        CaGridTool(
            index = 7,
            title = "Latest Feed & Config",
            subtitle = "Top-20 curation, categories & toggles",
            badge = "Settings",
            group = "Curation & Card Styling",
            icon = Icons.Default.DynamicFeed,
            cardBg = Color(0xFFFFEFE2),
            cardBorder = Color(0xFFF3C69F),
            accent = Color(0xFF9A3412),
            badgeBg = Color(0xFFFBDAC0)
        ),
        CaGridTool(
            index = 9,
            title = "Monthly Card Appearance",
            subtitle = "Authoritative Monthly CA card designer",
            badge = "Design",
            group = "Curation & Card Styling",
            icon = Icons.Default.Palette,
            cardBg = Color(0xFFF2EEFC),
            cardBorder = Color(0xFFD5C8F2),
            accent = Color(0xFF6D28D9),
            badgeBg = Color(0xFFE3D9FA)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF6EE))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Pastel-Premium Current Affairs Header
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFF4E9D8),
            border = BorderStroke(1.2.dp, Color(0xFFDFCEB4)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0F766E)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Newspaper,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Current Affairs Management",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1F2937),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeApp.name} • ${caEditions.size} Months • $publishedArticlesCount Articles",
                            fontSize = 11.sp,
                            color = Color(0xFF6B543E),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (activeCaSectionIndex != null) {
                    Surface(
                        onClick = { activeCaSectionIndex = null },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFE4F4F0),
                        border = BorderStroke(1.2.dp, Color(0xFF0F766E))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = "All Current Affairs Tools",
                                tint = Color(0xFF0F766E),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "All Tools",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF064E3B),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFE4F4F0),
                        border = BorderStroke(1.dp, Color(0xFFADD9CE))
                    ) {
                        Text(
                            text = "${caTools.size} Tools",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F766E),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (activeCaSectionIndex == null) {
            // Responsive Grouped Pastel-Premium Grid Hub
            val groupedTools = caTools.groupBy { it.group }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 600.dp) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    groupedTools.forEach { (groupTitle, groupItems) ->
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0F766E))
                                )
                                Text(
                                    text = groupTitle.uppercase(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF6B543E),
                                    letterSpacing = 0.6.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            val rows = groupItems.chunked(columns)
                            rows.forEach { rowTools ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowTools.forEach { tool ->
                                        Surface(
                                            onClick = { activeCaSectionIndex = tool.index },
                                            shape = RoundedCornerShape(14.dp),
                                            color = tool.cardBg,
                                            border = BorderStroke(1.2.dp, tool.cardBorder),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(11.dp),
                                                verticalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(30.dp)
                                                            .clip(RoundedCornerShape(9.dp))
                                                            .background(tool.accent),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = tool.icon,
                                                            contentDescription = tool.title,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(7.dp),
                                                        color = tool.badgeBg
                                                    ) {
                                                        Text(
                                                            text = tool.badge,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = tool.accent,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }

                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        text = tool.title,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF1F2937),
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = tool.subtitle,
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF4B5563),
                                                        lineHeight = 14.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "Open",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = tool.accent,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                        contentDescription = null,
                                                        tint = tool.accent,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    repeat(columns - rowTools.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Compact Quick-Switch Chip Strip when inside a Current Affairs tool
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(caTools, key = { it.index }) { tool ->
                    val isSelected = activeCaSectionIndex == tool.index
                    Surface(
                        onClick = { activeCaSectionIndex = tool.index },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) tool.accent else tool.cardBg,
                        border = BorderStroke(
                            if (isSelected) 1.5.dp else 1.dp,
                            if (isSelected) tool.accent else tool.cardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else tool.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = tool.title,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isSelected) Color.White else Color(0xFF1F2937),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            when (activeCaSectionIndex) {
                0 -> {
                    AdminCaDashboardSection(
                        onSelectDepartmentTab = { targetTab -> activeCaSectionIndex = targetTab }
                    )
                }
                1 -> {
                    AdminCaPosterMagazineSection()
                }
                2 -> {
                    AdminCaArticlesSection()
                }
                3 -> {
                    AdminCaExternalArticlesSection()
                }
                4 -> {
                    AdminCaImportantFactsSection()
                }
                5 -> {
                    // Single-Language & Universal Multilingual MCQ JSON Upload (Preserved) + Inline Question Editor
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF2EEFC),
                        border = BorderStroke(1.2.dp, Color(0xFFD5C8F2)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = Color(0xFF4338CA),
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Current Affairs is published in each selected app's configured medium",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = Color(0xFF1E1B4B)
                            )
                            Text(
                                text = "Use the multilingual upload for mixed-medium selections. The legacy single-language path must match every selected app's medium.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF4338CA)
                            )
                        }
                    }
                }

                // 1. SELECT TARGET APPS (Multi-App Selection)
                Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "1. Select Target Apps for Publishing",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Choose which exam apps will receive this Current Affairs compilation",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    
                    val allSelected = selectedAppIds.size == allApps.size && allApps.isNotEmpty()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clickable {
                                if (allSelected) selectedAppIds = emptySet()
                                else selectedAppIds = allApps.map { it.id }.toSet()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = allSelected,
                            onCheckedChange = { checked ->
                                if (checked) selectedAppIds = allApps.map { it.id }.toSet()
                                else selectedAppIds = emptySet()
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Select All",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2563EB)
                        )
                    }
                }
                
                // Search & Paginated App selection checkboxes / cards (25 per page to prevent 264-app freeze)
                var appSearchQuery by remember { mutableStateOf("") }
                var appPage by remember(appSearchQuery) { mutableIntStateOf(0) }
                var appPageSize by remember { mutableIntStateOf(25) }
                val filteredApps = remember(allApps.size, appSearchQuery) {
                    val q = appSearchQuery.trim().lowercase()
                    if (q.isEmpty()) allApps.toList()
                    else allApps.filter {
                        it.name.lowercase().contains(q) ||
                            it.code.lowercase().contains(q) ||
                            it.examCategory.lowercase().contains(q) ||
                            it.id.lowercase().contains(q)
                    }
                }
                val pagedApps = remember(filteredApps, appPage, appPageSize) {
                    val start = (appPage * appPageSize).coerceAtMost(filteredApps.size)
                    val end = (start + appPageSize).coerceAtMost(filteredApps.size)
                    filteredApps.subList(start, end)
                }

                OutlinedTextField(
                    value = appSearchQuery,
                    onValueChange = { appSearchQuery = it },
                    placeholder = { Text("Search target exam apps (${allApps.size} total)...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    trailingIcon = {
                        if (appSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { appSearchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                AdminPaginationControls(
                    currentPage = appPage,
                    totalItems = filteredApps.size,
                    pageSize = appPageSize,
                    onPageChange = { appPage = it },
                    onPageSizeChange = {
                        appPageSize = it
                        appPage = 0
                    }
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pagedApps.forEach { app ->
                        val isSelected = selectedAppIds.contains(app.id)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFF3B82F6) else Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAppIds = if (isSelected) {
                                        selectedAppIds - app.id
                                    } else {
                                        selectedAppIds + app.id
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedAppIds = if (checked) {
                                                selectedAppIds + app.id
                                            } else {
                                                selectedAppIds - app.id
                                            }
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = app.name,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = Color(0xFF1E293B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                color = Color(app.primaryColorHex).copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = app.code.ifBlank { app.id },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(app.primaryColorHex),
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "ID: ${app.id} • ${app.examCategory}",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                
                if (selectedAppIds.isEmpty()) {
                    Text(
                        text = "⚠️ Please select at least one app to publish.",
                        color = Color(0xFFDC2626),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = "✓ ${selectedAppIds.size} Apps selected for publishing",
                        color = Color(0xFF16A34A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        
        // 2. TARGET MONTH & YEAR
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("2. Publication Settings", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Month Dropdown
                    var monthExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = monthExpanded,
                        onExpandedChange = { monthExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = selectedMonth,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Month") },
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                        )
                        ExposedDropdownMenu(
                            expanded = monthExpanded,
                            onDismissRequest = { monthExpanded = false },
                            containerColor = Color.White
                        ) {
                            months.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m) },
                                    onClick = {
                                        selectedMonth = m
                                        monthExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    
                    // Year Dropdown
                    var yearExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = yearExpanded,
                        onExpandedChange = { yearExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = selectedYear,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Year") },
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearExpanded) },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                        )
                        ExposedDropdownMenu(
                            expanded = yearExpanded,
                            onDismissRequest = { yearExpanded = false },
                            containerColor = Color.White
                        ) {
                            years.forEach { y ->
                                DropdownMenuItem(
                                    text = { Text(y) },
                                    onClick = {
                                        selectedYear = y
                                        yearExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFEFF6FF),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = Color(0xFF1D4ED8),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Upload in English only. Translations into each Exam App's 2 regional languages are auto-prepared for Admin approval.",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1E3A8A)
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFF1F5F9))

                // Activation Controls
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Enable Compilation Immediately", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                            Text("Visible to students after publishing", fontSize = 11.sp, color = Color.Gray)
                        }
                        Switch(
                            checked = isActive,
                            onCheckedChange = { isActive = it }
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("Start Date") },
                            placeholder = { Text("YYYY-MM-DD") },
                            modifier = Modifier.weight(1f),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
                        )
                        OutlinedTextField(
                            value = startTime,
                            onValueChange = { startTime = it },
                            label = { Text("Start Time") },
                            placeholder = { Text("HH:mm") },
                            modifier = Modifier.weight(0.7f),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("End Date") },
                            placeholder = { Text("YYYY-MM-DD") },
                            modifier = Modifier.weight(1f),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
                        )
                        OutlinedTextField(
                            value = endTime,
                            onValueChange = { endTime = it },
                            label = { Text("End Time") },
                            placeholder = { Text("HH:mm") },
                            modifier = Modifier.weight(0.7f),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
                        )
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    // Wallpaper Selection
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Card Background Wallpaper (Optional)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = Color(0xFF0F172A)
                        )
                        
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = cardImageUrl,
                                onValueChange = { cardImageUrl = it },
                                label = { Text("Wallpaper URL or Path") },
                                placeholder = { Text("https://example.com/image.jpg") },
                                modifier = Modifier.weight(1f),
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                                trailingIcon = {
                                    if (cardImageUrl.isNotEmpty()) {
                                        IconButton(onClick = { cardImageUrl = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                            
                            Button(
                                onClick = {
                                    launchCurrentAffairsCropPicker()
                                },
                                modifier = Modifier.height(56.dp).padding(top = 4.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569))
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Gallery", fontSize = 12.sp)
                            }
                        }
                        
                        if (cardImageUrl.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (cardImageUrl.startsWith("http")) "Remote URL linked" else "Local image selected",
                                    fontSize = 11.sp,
                                    color = Color(0xFF16A34A),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
        
        // 3. ENGLISH-ONLY CURRENT AFFAIRS UPLOAD & 2-LANGUAGE AUTO-TRANSLATION
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_ca_english_upload_card")
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "3. English Current Affairs MCQ Upload & Auto-Translation",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFF0F172A)
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Paste or upload English-only MCQs. Target Exam Apps automatically receive English live immediately, plus draft translations in their 2 configured languages (pending Admin verify/approve).",
                        fontSize = 11.5.sp,
                        color = Color(0xFF166534),
                        modifier = Modifier.padding(12.dp)
                    )
                }

                TabRow(
                    selectedTabIndex = uploadOption,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary,
                    divider = {}
                ) {
                    Tab(
                        selected = uploadOption == 0,
                        onClick = { uploadOption = 0 },
                        modifier = Modifier.testTag("ca_tab_paste_english_json"),
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Paste English JSON", fontSize = 12.sp)
                            }
                        }
                    )
                    Tab(
                        selected = uploadOption == 1,
                        onClick = { uploadOption = 1 },
                        modifier = Modifier.testTag("ca_tab_upload_english_file"),
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upload JSON File", fontSize = 12.sp)
                            }
                        }
                    )
                }

                if (uploadOption == 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(106.dp)
                            .background(Color(0xFFF1F5F9), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Button(
                                onClick = { filePickerLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ca_pick_english_json_file_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Select English JSON File")
                            }
                            Text(
                                text = "Loads English Current Affairs MCQs from device storage",
                                fontSize = 11.5.sp,
                                color = Color.Gray,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }

                // Optional Monthly PDF attachment
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { caPdfPickerLauncher.launch(arrayOf("application/pdf", "application/octet-stream")) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (selectedPdfUri == null) "Attach Optional Monthly PDF" else "Replace Attached PDF", fontSize = 12.sp)
                    }
                    if (selectedPdfUri != null) {
                        TextButton(
                            onClick = {
                                selectedPdfUri = null
                                selectedPdfName = null
                                selectedPdfSizeBytes = 0L
                                pdfUploadProgress = 0f
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Remove")
                        }
                    }
                }
                if (selectedPdfUri != null) {
                    Text(
                        text = "Attached PDF: ${selectedPdfName ?: "Document"} (${selectedPdfSizeBytes / 1024} KB)",
                        fontSize = 11.5.sp,
                        color = Color(0xFF334155)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "English MCQ JSON:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569)
                        )
                        TextButton(
                            onClick = {
                                jsonInput = CurrentAffairsTranslationManager.getSampleEnglishCaJson(selectedMonth, selectedYear)
                                validationError = null
                                validationSuccess = null
                                englishPreview = null
                                lastAppOutcomes = emptyList()
                            },
                            modifier = Modifier.testTag("ca_load_english_sample_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Load English Sample JSON", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = {
                            jsonInput = it
                            validationError = null
                            validationSuccess = null
                            englishPreview = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .testTag("ca_english_json_input"),
                        placeholder = { Text("Paste English MCQ JSON ({ \"title\": ..., \"questions\": [...] })...") },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                }

                if (validationError != null) {
                    Surface(
                        color = Color(0xFFFEF2F2),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Error, contentDescription = null, tint = Color(0xFFDC2626))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(validationError!!, color = Color(0xFFDC2626), fontSize = 12.sp)
                        }
                    }
                }

                if (validationSuccess != null) {
                    Surface(
                        color = Color(0xFFF0FDF4),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(validationSuccess!!, color = Color(0xFF16A34A), fontSize = 12.sp)
                        }
                    }
                }

                if (isPublishingEnglishUpload && uploadProgressText != null) {
                    Surface(
                        color = Color(0xFFF5F3FF),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PremiumRainbowLoader(
                                size = RainbowLoaderSize.SMALL,
                                contentDesc = "Preparing translations"
                            )
                            Text(
                                text = uploadProgressText!!,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF4C1D95)
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        enabled = !isPublishingEnglishUpload,
                        onClick = {
                            val parsed = CurrentAffairsTranslationManager.validateAndParseEnglishCaJson(
                                jsonString = jsonInput,
                                fallbackMonth = selectedMonth,
                                fallbackYear = selectedYear
                            )
                            parsed.fold(
                                onSuccess = { preview ->
                                    selectedMonth = preview.month
                                    selectedYear = preview.year
                                    englishPreview = preview
                                    validationError = null
                                    validationSuccess = "Validated ${preview.questions.size} English MCQs (${preview.setCount} Sets) for ${preview.month} ${preview.year}."
                                },
                                onFailure = { err ->
                                    englishPreview = null
                                    validationSuccess = null
                                    validationError = err.message ?: "Invalid English MCQ JSON."
                                }
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ca_validate_english_json_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Validate & Preview", fontSize = 12.sp)
                    }

                    Button(
                        enabled = !isPublishingEnglishUpload,
                        onClick = {
                            if (isPublishingEnglishUpload) return@Button
                            if (selectedAppIds.isEmpty()) {
                                validationError = "Please select at least one target Exam App."
                                return@Button
                            }
                            val parsed = CurrentAffairsTranslationManager.validateAndParseEnglishCaJson(
                                jsonString = jsonInput,
                                fallbackMonth = selectedMonth,
                                fallbackYear = selectedYear
                            )
                            val preview = parsed.getOrElse { err ->
                                validationError = err.message ?: "Invalid English MCQ JSON."
                                validationSuccess = null
                                return@Button
                            }
                            selectedMonth = preview.month
                            selectedYear = preview.year
                            englishPreview = preview
                            val targetIdsSnapshot = selectedAppIds.toList()
                            val pdfUriSnapshot = selectedPdfUri

                            scope.launch {
                                isPublishingEnglishUpload = true
                                uploadProgressText = "Checking Admin authorization…"
                                try {
                                    val primaryAppId = targetIdsSnapshot.firstOrNull() ?: SampleData.currentActiveAppId.value
                                    val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                                        context = context,
                                        appId = primaryAppId
                                    )
                                    if (authCheck.isFailure) {
                                        validationError = authCheck.exceptionOrNull()?.message ?: "Firebase Admin authorization required."
                                        validationSuccess = null
                                        return@launch
                                    }

                                    var uploadedPdfUrl = ""
                                    if (pdfUriSnapshot != null) {
                                        uploadProgressText = "Uploading attached monthly PDF…"
                                        val uploadResult = FirebaseSyncManager.uploadCurrentAffairsPdfStreamingAndAwait(
                                            context = context,
                                            appId = primaryAppId,
                                            month = preview.month,
                                            year = preview.year.toIntOrNull() ?: 2026,
                                            pdfUri = pdfUriSnapshot,
                                            isMultiApp = targetIdsSnapshot.size > 1,
                                            onProgress = { pct -> pdfUploadProgress = (pct / 100f).coerceIn(0f, 1f) }
                                        )
                                        if (uploadResult.isFailure) {
                                            validationError = "PDF upload failed: ${uploadResult.exceptionOrNull()?.message}"
                                            validationSuccess = null
                                            return@launch
                                        }
                                        uploadedPdfUrl = uploadResult.getOrThrow().downloadUrl
                                    }

                                    val outcomeResult = CurrentAffairsTranslationManager.uploadEnglishCaAndAutoTranslateForApps(
                                        preview = preview,
                                        targetAppIds = targetIdsSnapshot,
                                        isActive = isActive,
                                        startDate = startDate,
                                        startTime = startTime,
                                        endDate = endDate,
                                        endTime = endTime,
                                        cardImageUrl = cardImageUrl,
                                        pdfUrl = uploadedPdfUrl,
                                        syncToCloud = true,
                                        onProgress = { stepMsg -> uploadProgressText = stepMsg }
                                    )

                                    outcomeResult.fold(
                                        onSuccess = { outcome ->
                                            lastAppOutcomes = outcome.appOutcomes
                                            val totalDrafts = outcome.appOutcomes.sumOf { it.pendingDrafts }
                                            validationError = null
                                            validationSuccess = "Uploaded ${outcome.totalQuestionsUploaded} English MCQs to ${outcome.appOutcomes.size} Exam Apps & prepared $totalDrafts translation draft(s) for Admin approval below."
                                            jsonInput = ""
                                            englishPreview = null
                                            selectedPdfUri = null
                                            selectedPdfName = null
                                            selectedPdfSizeBytes = 0L
                                            Toast.makeText(
                                                context,
                                                "Uploaded English MCQs & auto-prepared regional drafts!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        onFailure = { err ->
                                            validationError = "Upload failed: ${err.message}"
                                            validationSuccess = null
                                        }
                                    )
                                } finally {
                                    isPublishingEnglishUpload = false
                                    uploadProgressText = null
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1.25f)
                            .heightIn(min = 48.dp)
                            .testTag("ca_upload_and_translate_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        if (isPublishingEnglishUpload) {
                            PremiumRainbowLoader(
                                size = RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false
                            )
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isPublishingEnglishUpload) "Translating…" else "Upload & Auto-Translate (${selectedAppIds.size})",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Parsed English Preview + Target Auto-Translation Languages
                val activePreview = englishPreview
                if (activePreview != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Preview: ${activePreview.title} • ${activePreview.questions.size} English MCQs (${activePreview.setCount} Sets)",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            val distinctTargetLangs = selectedAppIds
                                .flatMap { CurrentAffairsTranslationManager.getTargetTranslationLanguagesForApp(it) }
                                .distinct()
                                .map { SupportedLanguageCatalog.findByCode(it).nativeLabel }
                            if (distinctTargetLangs.isNotEmpty()) {
                                Text(
                                    text = "Auto-Translation Targets (Pending Approval): ${distinctTargetLangs.joinToString(", ")}",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF4338CA),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            activePreview.questions.take(3).forEachIndexed { idx, q ->
                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        MathAndHighlightText(
                                            text = "${idx + 1}. ${q.questionText}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = "Correct: Option ${q.correctOption}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF16A34A),
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (lastAppOutcomes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Per-App Auto-Translation Summary",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E3A8A)
                            )
                            lastAppOutcomes.forEach { out ->
                                Text(
                                    text = "• ${out.appId}: ${out.translatedLanguages.joinToString(", ")} (${out.pendingDrafts} pending review${if (out.failedDrafts > 0) ", ${out.failedDrafts} failed" else ""})",
                                    fontSize = 11.sp,
                                    color = Color(0xFF1E40AF)
                                )
                            }
                        }
                    }
                }

                // Medium-wise Translation, Manual Editor, Preview & Eligible App Publishing Studio
                var activeStudioEditionId by remember { mutableStateOf<String?>(null) }
                Button(
                    enabled = !isPublishingEnglishUpload && jsonInput.isNotBlank(),
                    onClick = {
                        val parsed = CurrentAffairsTranslationManager.validateAndParseEnglishCaJson(
                            jsonString = jsonInput,
                            fallbackMonth = selectedMonth,
                            fallbackYear = selectedYear
                        )
                        parsed.fold(
                            onSuccess = { preview ->
                                scope.launch {
                                    val savedRes = CurrentAffairsTranslationManager.saveMasterEnglishCaCompilation(
                                        preview = preview,
                                        isActive = isActive,
                                        startDate = startDate,
                                        startTime = startTime,
                                        endDate = endDate,
                                        endTime = endTime,
                                        cardImageUrl = cardImageUrl
                                    )
                                    savedRes.onSuccess { masterEd ->
                                        activeStudioEditionId = masterEd.id
                                        validationError = null
                                        validationSuccess = "Saved English Master (${preview.questions.size} MCQs) to File Manager (${preview.month} ${preview.year}). Select a translation medium below."
                                    }.onFailure { err ->
                                        validationError = err.message ?: "Failed to save English master."
                                    }
                                }
                            },
                            onFailure = { err ->
                                validationError = err.message ?: "Invalid English MCQ JSON."
                            }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .testTag("ca_save_master_open_medium_studio_btn")
                ) {
                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save English Master & Open Medium-Wise Studio", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                val studioEdition = remember(activeStudioEditionId, SampleData.monthlyCurrentAffairsState.size) {
                    SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == activeStudioEditionId }
                        ?: SampleData.monthlyCurrentAffairsState.firstOrNull { it.id.startsWith("ca-master-") }
                }
                if (studioEdition != null) {
                    CaMcqMediumTranslationStudioCard(
                        edition = studioEdition,
                        onEditionUpdated = { updated -> activeStudioEditionId = updated.id }
                    )
                }
            }
        }
        
        // 4. EXISTING PUBLISHED CURRENT AFFAIRS LIST
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Published Monthly Compilations",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                modifier = Modifier.padding(top = 8.dp)
            )
            Surface(
                color = Color(0xFFE0E7FF),
                shape = CircleShape
            ) {
                Text(
                    text = "${SampleData.monthlyCurrentAffairsState.size} Months Active",
                    color = Color(0xFF3730A3),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        
        val monthlyCA = SampleData.monthlyCurrentAffairsState
        if (monthlyCA.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No Current Affairs data available yet.", color = Color(0xFF64748B), fontSize = 13.sp)
                }
            }
        } else {
            monthlyCA.forEach { ca ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Wallpaper Thumbnail (Compact 48dp)
                            Card(
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.size(48.dp)
                            ) {
                                if (ca.cardImageUrl.isNotBlank()) {
                                    coil.compose.AsyncImage(
                                        model = if (ca.cardImageUrl.startsWith("http")) ca.cardImageUrl else java.io.File(ca.cardImageUrl),
                                        contentDescription = "Thumbnail",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else {
                                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF1F5F9)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Image, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ca.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val status = ca.getStatus()
                                val statusColor = when (status) {
                                    com.example.model.PromotionStatus.ACTIVE -> Color(0xFF16A34A)
                                    com.example.model.PromotionStatus.SCHEDULED -> Color(0xFF2563EB)
                                    com.example.model.PromotionStatus.EXPIRED -> Color(0xFFDC2626)
                                    com.example.model.PromotionStatus.INACTIVE -> Color(0xFF94A3B8)
                                }
                                val totalQuestions = if (ca.questions.isNotEmpty()) ca.questions.size else ca.sets.sumOf { it.questions.size }
                                val caLanguage = ca.sets.asSequence().flatMap { it.questions.asSequence() }.firstOrNull()?.language?.takeIf { it.isNotBlank() } ?: "English"
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Surface(
                                        color = statusColor.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = status.name,
                                            color = statusColor,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        color = Color(0xFFEEF2FF),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = caLanguage.uppercase(),
                                            color = Color(0xFF4338CA),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "$totalQuestions Questions",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF475569)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = { showEditAppsDialogForCA = ca },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Settings,
                                        contentDescription = "Edit Metadata & Apps",
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    enabled = !isDeletingCaEdition,
                                    onClick = { pendingDeleteCaEdition = ca },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete from all apps",
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Published To: Horizontal Wrapping Badges
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Published To: ",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF64748B),
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            if (ca.mappedAppIds.isEmpty()) {
                                Surface(
                                    color = Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "All Apps (Global)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB45309),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    items(ca.mappedAppIds) { targetId ->
                                        val app = allApps.find { it.id == targetId }
                                        // Compact horizontal badge label (e.g. "APPSC (EN)" instead of vertically wrapping multi-word)
                                        val label = app?.shortName?.ifBlank { app.name } ?: targetId
                                        val appColor = Color(app?.primaryColorHex ?: 0xFF2563EB)
                                        Surface(
                                            color = appColor.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(4.dp),
                                            border = BorderStroke(0.8.dp, appColor.copy(alpha = 0.3f))
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = appColor,
                                                    maxLines = 1
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Unlink from $label",
                                                    tint = appColor,
                                                    modifier = Modifier
                                                        .size(11.dp)
                                                        .clickable {
                                                            SampleData.unlinkMonthlyCurrentAffairFromApp(ca.id, targetId)
                                                            Toast.makeText(context, "Unlinked from $label", Toast.LENGTH_SHORT).show()
                                                        }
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
        Spacer(modifier = Modifier.height(14.dp))
        AdminCaTranslationReviewSection()
        Spacer(modifier = Modifier.height(14.dp))
        AdminCaMcqEditorSection()
    }
            6 -> {
                AdminCaMonthlyPdfSection()
            }
            7 -> {
                AdminCaLatestAndSettingsSection()
            }
            8 -> {
                AdminCaQuickStudySection()
            }
            9 -> {
                MonthlyCaAppearancePanel()
            }
        }
        }
    }

    if (pendingDeleteCaEdition != null) {
        val targetCa = pendingDeleteCaEdition!!
        AlertDialog(
            onDismissRequest = { if (!isDeletingCaEdition) pendingDeleteCaEdition = null },
            title = { Text("Delete Current Affairs From All Apps?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This permanently deletes '${targetCa.month} ${targetCa.year}' across all linked apps via the centralized backend and writes server tombstones so it will not reappear.")
            },
            confirmButton = {
                Button(
                    enabled = !isDeletingCaEdition,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        isDeletingCaEdition = true
                        val concreteTargets = if (
                            targetCa.mappedAppIds.isEmpty() ||
                            targetCa.mappedAppIds.any { it.equals("ALL", ignoreCase = true) }
                        ) {
                            allApps.map { it.id }.distinct().take(264)
                        } else {
                            targetCa.mappedAppIds.distinct().take(264)
                        }
                        scope.launch {
                            val backendRes = runCatching {
                                com.example.util.AdminContentLifecycleService.publishMultiAppContent(
                                    contentType = "MONTHLY_CURRENT_AFFAIRS",
                                    resourceId = targetCa.id,
                                    targetAppIds = concreteTargets,
                                    action = "DELETE"
                                )
                            }
                            com.example.util.ContentFileRegistryEngine.recordDeletedResourceTombstones(
                                ids = listOf(targetCa.id, "file_ca_${targetCa.id}"),
                                context = context
                            )
                            SampleData.deleteMonthlyCurrentAffairs(targetCa.id)
                            isDeletingCaEdition = false
                            pendingDeleteCaEdition = null
                            if (backendRes.isSuccess) {
                                Toast.makeText(
                                    context,
                                    "Deleted ${targetCa.month} ${targetCa.year} from ${concreteTargets.size} app(s).",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Local delete done; backend sync warning: ${backendRes.exceptionOrNull()?.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                ) {
                    Text(if (isDeletingCaEdition) "Deleting..." else "Delete Everywhere")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingCaEdition,
                    onClick = { pendingDeleteCaEdition = null }
                ) { Text("Cancel") }
            }
        )
    }

    // Edit Current Affairs Metadata Dialog
    if (showEditAppsDialogForCA != null) {
        val ca = showEditAppsDialogForCA!!
        var tempTitle by remember(ca.id) { mutableStateOf(ca.title) }
        var tempDisplayOrder by remember(ca.id) { mutableStateOf(ca.displayOrder.toString()) }
        var tempWallpaper by remember(ca.id) { mutableStateOf(ca.cardImageUrl) }
        var tempIsActive by remember(ca.id) { mutableStateOf(ca.isActive) }
        var tempMapped by remember(ca.id) { mutableStateOf(ca.mappedAppIds.toSet()) }
        var tempStartD by remember(ca.id) { mutableStateOf(ca.startDate) }
        var tempStartT by remember(ca.id) { mutableStateOf(ca.startTime) }
        var tempEndD by remember(ca.id) { mutableStateOf(ca.endDate) }
        var tempEndT by remember(ca.id) { mutableStateOf(ca.endTime) }

        val launchEditCurrentAffairsCropPicker = com.example.ui.components.rememberAdminImageCropPicker(
            spec = com.example.ui.components.UploadImageType.CURRENT_AFFAIRS_CARD
        ) { croppedUri ->
            scope.launch {
                try {
                    tempWallpaper = com.example.util.ImageStorageManager.persistPickedImage(
                        context,
                        croppedUri,
                        "ca_wallpaper_edit",
                        awaitCloudSync = true
                    )
                } catch (e: Exception) {
                    Toast.makeText(context, "Error saving image: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showEditAppsDialogForCA = null },
            title = {
                Text(
                    text = "Edit Compilation Metadata",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = tempTitle,
                        onValueChange = { tempTitle = it },
                        label = { Text("Compilation Title") },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp)
                    )
                    OutlinedTextField(
                        value = tempDisplayOrder,
                        onValueChange = { tempDisplayOrder = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Display Order") },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp)
                    )

                    // Wallpaper Edit
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Card Wallpaper", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = tempWallpaper,
                                onValueChange = { tempWallpaper = it },
                                label = { Text("URL or Local Path") },
                                modifier = Modifier.weight(1f),
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                            )
                            IconButton(
                                onClick = {
                                    launchEditCurrentAffairsCropPicker()
                                }
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Pick Image", tint = Color(0xFF2563EB))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Status: ${if (tempIsActive) "Active" else "Inactive"}", fontSize = 13.5.sp)
                        Switch(checked = tempIsActive, onCheckedChange = { tempIsActive = it })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tempStartD,
                            onValueChange = { tempStartD = it },
                            label = { Text("Start Date") },
                            modifier = Modifier.weight(1f),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                        )
                        OutlinedTextField(
                            value = tempStartT,
                            onValueChange = { tempStartT = it },
                            label = { Text("Start Time") },
                            modifier = Modifier.weight(0.7f),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                        )
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    Text("App Visibility (${tempMapped.size}/${allApps.size} selected)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    var dialogAppQuery by remember { mutableStateOf("") }
                    var dialogAppPage by remember(dialogAppQuery) { mutableIntStateOf(0) }
                    val filteredDialogApps = remember(allApps.size, dialogAppQuery) {
                        val q = dialogAppQuery.trim().lowercase()
                        if (q.isEmpty()) allApps.toList()
                        else allApps.filter { it.name.lowercase().contains(q) || it.code.lowercase().contains(q) }
                    }
                    val pagedDialogApps = remember(filteredDialogApps, dialogAppPage) {
                        val start = (dialogAppPage * 25).coerceAtMost(filteredDialogApps.size)
                        val end = (start + 25).coerceAtMost(filteredDialogApps.size)
                        filteredDialogApps.subList(start, end)
                    }
                    OutlinedTextField(
                        value = dialogAppQuery,
                        onValueChange = { dialogAppQuery = it },
                        placeholder = { Text("Search apps...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    AdminPaginationControls(
                        currentPage = dialogAppPage,
                        totalItems = filteredDialogApps.size,
                        pageSize = 25,
                        onPageChange = { dialogAppPage = it }
                    )
                    pagedDialogApps.forEach { app ->
                        val isChecked = tempMapped.contains(app.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    tempMapped = if (isChecked) tempMapped - app.id else tempMapped + app.id
                                }
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    tempMapped = if (checked) tempMapped + app.id else tempMapped - app.id
                                }
                            )
                            Text(text = app.name, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        SampleData.updateMonthlyCurrentAffairs(
                            id = ca.id,
                            title = tempTitle,
                            isActive = tempIsActive,
                            cardImageUrl = tempWallpaper,
                            mappedAppIds = tempMapped.toList(),
                            startDate = tempStartD,
                            startTime = tempStartT,
                            endDate = tempEndD,
                            endTime = tempEndT,
                            displayOrder = tempDisplayOrder.toIntOrNull() ?: 0
                        )
                        showEditAppsDialogForCA = null
                        Toast.makeText(context, "Metadata updated!", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Update")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEditAppsDialogForCA = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyCaAppearancePanel() {
    val context = LocalContext.current
    val currentActiveAppId = SampleData.currentActiveAppId.value
    val currentConfig = SampleData.getMonthlyCaAppearanceConfigForApp(currentActiveAppId)
    
    var draft by remember(currentConfig) {
        mutableStateOf(currentConfig)
    }
    
    var isExpanded by remember { mutableStateOf(true) }
    
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Panel Header with expand toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Appearance",
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Monthly Current Affairs – Appearance Settings",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Customize card background, borders, badge, typography, progress bar & status colors",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
                IconButton(onClick = { isExpanded = !isExpanded }) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle",
                        tint = Color(0xFF64748B)
                    )
                }
            }

            if (isExpanded) {
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scope Selector Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. Target Publishing Scope", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val isNarrow = maxWidth < 480.dp
                            if (isNarrow) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = draft.targetScope == "CURRENT",
                                            onClick = { draft = draft.copy(targetScope = "CURRENT") },
                                            label = { Text("Active App ($currentActiveAppId)", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilterChip(
                                            selected = draft.targetScope == "SELECTED",
                                            onClick = { draft = draft.copy(targetScope = "SELECTED") },
                                            label = { Text("Selected Apps (${draft.selectedAppIds.size})", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    FilterChip(
                                        selected = draft.targetScope == "ALL",
                                        onClick = { draft = draft.copy(targetScope = "ALL") },
                                        label = { Text("All Tenant Apps", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = draft.targetScope == "CURRENT",
                                        onClick = { draft = draft.copy(targetScope = "CURRENT") },
                                        label = { Text("Active App ($currentActiveAppId)", fontSize = 11.5.sp) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = draft.targetScope == "SELECTED",
                                        onClick = { draft = draft.copy(targetScope = "SELECTED") },
                                        label = { Text("Selected Apps (${draft.selectedAppIds.size})", fontSize = 11.5.sp) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = draft.targetScope == "ALL",
                                        onClick = { draft = draft.copy(targetScope = "ALL") },
                                        label = { Text("All Tenant Apps", fontSize = 11.5.sp) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // LIVE PREVIEW CARD
                Text("2. Live Card Design Preview", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                
                val previewCardBg = safeParseColor(draft.cardBgColorHex, Color(0xFFFFF1F2)).copy(alpha = draft.cardOpacity.coerceIn(0.1f, 1.0f))
                val previewBorderColor = safeParseColor(draft.cardBorderColorHex, Color(0xFFE11D48))
                val previewBadgeBg = safeParseColor(draft.badgeBgColorHex, Color(0xFFE11D48))
                val previewBadgeText = safeParseColor(draft.badgeTextColorHex, Color.White)
                val previewTitleText = safeParseColor(draft.titleTextColorHex, Color(0xFF0F172A))
                val previewSubText = safeParseColor(draft.questionCountTextColorHex, Color(0xFF64748B))
                val previewCalendarIcon = safeParseColor(draft.calendarIconColorHex, Color(0xFF64748B))
                val previewStatusBg = safeParseColor(draft.statusInProgressBgHex, Color(0xFFF59E0B))
                val previewStatusText = safeParseColor(draft.statusInProgressTextHex, Color.White)
                val previewBarFill = safeParseColor(draft.progressBarColorHex, Color(0xFF16A34A))
                val previewTrackFill = safeParseColor(draft.progressTrackColorHex, Color(0xFFDCFCE7))
                val previewPercentColor = safeParseColor(draft.progressPercentTextColorHex, Color(0xFF15803D))
                val previewArrowBg = safeParseColor(draft.arrowBgColorHex, Color(0xFFE11D48))
                val previewArrowIcon = safeParseColor(draft.arrowIconColorHex, Color.White)

                val previewFontWeight = when (draft.titleFontWeight.lowercase()) {
                    "light" -> FontWeight.Light
                    "medium" -> FontWeight.Medium
                    "semibold", "semi-bold" -> FontWeight.SemiBold
                    "extrabold", "extra-bold" -> FontWeight.ExtraBold
                    "black" -> FontWeight.Black
                    "normal", "regular" -> FontWeight.Normal
                    else -> FontWeight.Bold
                }

                Card(
                    shape = RoundedCornerShape(draft.cardCornerRadiusDp.dp),
                    colors = CardDefaults.cardColors(containerColor = previewCardBg),
                    border = BorderStroke(draft.cardBorderWidthDp.dp, previewBorderColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = draft.cardElevationDp.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(draft.cardPaddingDp.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = previewBadgeBg,
                                modifier = Modifier.size(width = 72.dp, height = 72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("SEPTEMBER", color = previewBadgeText, fontSize = 12.sp, fontWeight = FontWeight.Black)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text("2026", color = previewBadgeText.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Current Affairs - September 2026",
                                    fontWeight = previewFontWeight,
                                    fontSize = draft.titleFontSizeSp.sp,
                                    color = previewTitleText
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Today, contentDescription = null, tint = previewCalendarIcon, modifier = Modifier.size(13.dp))
                                    Text("50 Questions • 25/50 attempted", fontSize = 12.sp, color = previewSubText, fontWeight = FontWeight.Medium)
                                }
                                Surface(shape = RoundedCornerShape(50), color = previewStatusBg) {
                                    Text("🕒 In Progress • 50%", color = previewStatusText, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LinearProgressIndicator(
                                        progress = { 0.5f },
                                        modifier = Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(50)),
                                        color = previewBarFill,
                                        trackColor = previewTrackFill,
                                        drawStopIndicator = {}
                                    )
                                    Text("50%", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = previewPercentColor)
                                }
                            }
                        }

                        Surface(shape = CircleShape, color = previewArrowBg, modifier = Modifier.size(36.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Open", tint = previewArrowIcon, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // CONTROLS FORM
                Text("3. Customize Card Properties", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Row 1: Card Background & Border Color
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HexColorPickerInput(
                            label = "Card Background Color",
                            value = draft.cardBgColorHex,
                            onValueChange = { draft = draft.copy(cardBgColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                        HexColorPickerInput(
                            label = "Card Border Color",
                            value = draft.cardBorderColorHex,
                            onValueChange = { draft = draft.copy(cardBorderColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Sliders: Border Width, Corner Radius, Elevation, Padding, Opacity
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Border Thickness: ${draft.cardBorderWidthDp} dp", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Slider(
                            value = draft.cardBorderWidthDp,
                            onValueChange = { draft = draft.copy(cardBorderWidthDp = (it * 2).toInt() / 2f) },
                            valueRange = 0f..6f
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Corner Radius: ${draft.cardCornerRadiusDp} dp", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Slider(
                                value = draft.cardCornerRadiusDp.toFloat(),
                                onValueChange = { draft = draft.copy(cardCornerRadiusDp = it.toInt()) },
                                valueRange = 0f..32f
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Elevation / Shadow: ${draft.cardElevationDp} dp", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Slider(
                                value = draft.cardElevationDp.toFloat(),
                                onValueChange = { draft = draft.copy(cardElevationDp = it.toInt()) },
                                valueRange = 0f..12f
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Card Padding: ${draft.cardPaddingDp} dp", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Slider(
                                value = draft.cardPaddingDp.toFloat(),
                                onValueChange = { draft = draft.copy(cardPaddingDp = it.toInt()) },
                                valueRange = 8f..24f
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Card Opacity: ${(draft.cardOpacity * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Slider(
                                value = draft.cardOpacity,
                                onValueChange = { draft = draft.copy(cardOpacity = (it * 100).toInt() / 100f) },
                                valueRange = 0.3f..1.0f
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    // Month Badge Colors
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HexColorPickerInput(
                            label = "Badge Background",
                            value = draft.badgeBgColorHex,
                            onValueChange = { draft = draft.copy(badgeBgColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                        HexColorPickerInput(
                            label = "Badge Text Color",
                            value = draft.badgeTextColorHex,
                            onValueChange = { draft = draft.copy(badgeTextColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Typography & Title
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HexColorPickerInput(
                            label = "Title Text Color",
                            value = draft.titleTextColorHex,
                            onValueChange = { draft = draft.copy(titleTextColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                        HexColorPickerInput(
                            label = "Question Count Text Color",
                            value = draft.questionCountTextColorHex,
                            onValueChange = { draft = draft.copy(questionCountTextColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Title Font Size: ${draft.titleFontSizeSp} sp", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Slider(
                                value = draft.titleFontSizeSp,
                                onValueChange = { draft = draft.copy(titleFontSizeSp = (it * 2).toInt() / 2f) },
                                valueRange = 12f..20f
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Title Font Weight", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            val weights = listOf("Normal", "Medium", "SemiBold", "Bold", "ExtraBold", "Black")
                            var weightMenuOpen by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(
                                    onClick = { weightMenuOpen = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(draft.titleFontWeight, fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = weightMenuOpen, onDismissRequest = { weightMenuOpen = false }) {
                                    weights.forEach { w ->
                                        DropdownMenuItem(
                                            text = { Text(w, fontSize = 12.sp) },
                                            onClick = {
                                                draft = draft.copy(titleFontWeight = w)
                                                weightMenuOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HexColorPickerInput(
                        label = "Calendar Icon Color",
                        value = draft.calendarIconColorHex,
                        onValueChange = { draft = draft.copy(calendarIconColorHex = it) }
                    )

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    // Status Badge & Progress Colors (Responsive 3-column / 2+1 column layout)
                    Text("Status Badge Colors", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF334155))
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isNarrow = maxWidth < 480.dp
                        if (isNarrow) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HexColorPickerInput(
                                        label = "In-Progress Bg",
                                        value = draft.statusInProgressBgHex,
                                        onValueChange = { draft = draft.copy(statusInProgressBgHex = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    HexColorPickerInput(
                                        label = "Completed Bg",
                                        value = draft.statusCompletedBgHex,
                                        onValueChange = { draft = draft.copy(statusCompletedBgHex = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HexColorPickerInput(
                                    label = "Not Started Bg",
                                    value = draft.statusNotStartedBgHex,
                                    onValueChange = { draft = draft.copy(statusNotStartedBgHex = it) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HexColorPickerInput(
                                    label = "In-Progress Bg",
                                    value = draft.statusInProgressBgHex,
                                    onValueChange = { draft = draft.copy(statusInProgressBgHex = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                HexColorPickerInput(
                                    label = "Completed Bg",
                                    value = draft.statusCompletedBgHex,
                                    onValueChange = { draft = draft.copy(statusCompletedBgHex = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                HexColorPickerInput(
                                    label = "Not Started Bg",
                                    value = draft.statusNotStartedBgHex,
                                    onValueChange = { draft = draft.copy(statusNotStartedBgHex = it) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Text("Progress Bar & Percentage", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF334155))
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isNarrow = maxWidth < 480.dp
                        if (isNarrow) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HexColorPickerInput(
                                        label = "Progress Bar Fill",
                                        value = draft.progressBarColorHex,
                                        onValueChange = { draft = draft.copy(progressBarColorHex = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    HexColorPickerInput(
                                        label = "Track Background",
                                        value = draft.progressTrackColorHex,
                                        onValueChange = { draft = draft.copy(progressTrackColorHex = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HexColorPickerInput(
                                    label = "Percentage Text",
                                    value = draft.progressPercentTextColorHex,
                                    onValueChange = { draft = draft.copy(progressPercentTextColorHex = it) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HexColorPickerInput(
                                    label = "Progress Bar Fill",
                                    value = draft.progressBarColorHex,
                                    onValueChange = { draft = draft.copy(progressBarColorHex = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                HexColorPickerInput(
                                    label = "Track Background",
                                    value = draft.progressTrackColorHex,
                                    onValueChange = { draft = draft.copy(progressTrackColorHex = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                HexColorPickerInput(
                                    label = "Percentage Text",
                                    value = draft.progressPercentTextColorHex,
                                    onValueChange = { draft = draft.copy(progressPercentTextColorHex = it) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Arrow Action Button
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HexColorPickerInput(
                            label = "Arrow Button Background",
                            value = draft.arrowBgColorHex,
                            onValueChange = { draft = draft.copy(arrowBgColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                        HexColorPickerInput(
                            label = "Arrow Icon Color",
                            value = draft.arrowIconColorHex,
                            onValueChange = { draft = draft.copy(arrowIconColorHex = it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Action Buttons Bar (Responsive single row vs 2-row layout)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isNarrow = maxWidth < 480.dp
                    if (isNarrow) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val defaultConf = MonthlyCaCardAppearanceConfig()
                                        draft = defaultConf
                                        SampleData.updateMonthlyCaAppearanceConfig(defaultConf)
                                        Toast.makeText(context, "Reset to default theme!", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reset to Default", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                OutlinedButton(
                                    onClick = {
                                        SampleData.updateMonthlyCaAppearanceConfig(draft)
                                        Toast.makeText(context, "Design draft saved!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save Draft", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            Button(
                                onClick = {
                                    val targetApps = when (draft.targetScope) {
                                        "ALL" -> (SampleData.appsListState.map { it.id } + listOf(currentActiveAppId, "global")).distinct()
                                        "SELECTED" -> draft.selectedAppIds.ifEmpty { listOf(currentActiveAppId) }
                                        else -> listOf(currentActiveAppId)
                                    }
                                    SampleData.updateMonthlyCaAppearanceConfig(draft, targetApps)
                                    targetApps.forEach { appId ->
                                        FirebaseSyncManager.syncMonthlyCaAppearanceConfigToFirestore(appId, draft)
                                    }
                                    Toast.makeText(
                                        context,
                                        "Published to ${targetApps.size} app(s)!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Publish Design", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val defaultConf = MonthlyCaCardAppearanceConfig()
                                    draft = defaultConf
                                    SampleData.updateMonthlyCaAppearanceConfig(defaultConf)
                                    Toast.makeText(context, "Reset to default theme!", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                            ) {
                                Text("Reset to Default", fontSize = 12.sp)
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            OutlinedButton(
                                onClick = {
                                    SampleData.updateMonthlyCaAppearanceConfig(draft)
                                    Toast.makeText(context, "Design draft saved!", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("Save Draft", fontSize = 12.sp)
                            }

                            Button(
                                onClick = {
                                    val targetApps = when (draft.targetScope) {
                                        "ALL" -> (SampleData.appsListState.map { it.id } + listOf(currentActiveAppId, "global")).distinct()
                                        "SELECTED" -> draft.selectedAppIds.ifEmpty { listOf(currentActiveAppId) }
                                        else -> listOf(currentActiveAppId)
                                    }
                                    SampleData.updateMonthlyCaAppearanceConfig(draft, targetApps)
                                    targetApps.forEach { appId ->
                                        FirebaseSyncManager.syncMonthlyCaAppearanceConfigToFirestore(appId, draft)
                                    }
                                    Toast.makeText(
                                        context,
                                        "Published to ${targetApps.size} app(s)!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) {
                                Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Publish Design", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HexColorPickerInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    presetSwatches: List<String> = listOf("#FFF1F2", "#E11D48", "#0F172A", "#16A34A", "#F59E0B", "#2563EB", "#7C3AED", "#FFFFFF", "#64748B")
) {
    val parsedColor = remember(value) { safeParseColor(value, Color.Gray) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(parsedColor)
                    .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
            )
            OutlinedTextField(
                value = value,
                onValueChange = { input ->
                    val clean = input.trim().uppercase()
                    onValueChange(if (clean.startsWith("#")) clean else "#$clean")
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF2563EB),
                    unfocusedBorderColor = Color(0xFFCBD5E1)
                )
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(presetSwatches) { hex ->
                val c = safeParseColor(hex, Color.Transparent)
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(1.dp, if (hex.equals(value, ignoreCase = true)) Color(0xFF2563EB) else Color(0xFFE2E8F0), CircleShape)
                        .clickable { onValueChange(hex) }
                )
            }
        }
    }
}

private fun safeParseColor(hexStr: String?, defaultColor: Color): Color {
    if (hexStr.isNullOrBlank()) return defaultColor
    return try {
        val cleaned = hexStr.trim()
            .removePrefix("#")
            .removePrefix("0x")
            .removePrefix("0X")
        val colorLong = when (cleaned.length) {
            3 -> {
                val r = cleaned[0].toString().repeat(2)
                val g = cleaned[1].toString().repeat(2)
                val b = cleaned[2].toString().repeat(2)
                ("FF" + r + g + b).toLong(16)
            }
            6 -> {
                ("FF" + cleaned).toLong(16)
            }
            8 -> {
                cleaned.toLong(16)
            }
            else -> return defaultColor
        }
        Color(colorLong)
    } catch (e: Exception) {
        defaultColor
    }
}

