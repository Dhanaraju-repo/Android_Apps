package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.util.UniversalCurrentAffairsManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.ImportantFactItem
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.MonthlyPosterItem
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.model.parseHexColor
import com.example.ui.components.AppFhdImage
import com.example.ui.components.InstantLanguageSwitcher
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.theme.applyLanguageTypography
import com.example.util.ArticleFormatter
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.MultilingualExamManager
import com.example.util.PdfUploadMetricsCalculator

/**
 * Bright luxury palette shared across all Current Affairs user screens.
 */
object CaPalette {
    val IvoryBg = Color(0xFFFFFDF7)
    val WarmSurface = Color(0xFFFFF9EC)
    val CardWhite = Color(0xFFFFFFFF)
    val InkPrimary = Color(0xFF14241E)
    val InkSecondary = Color(0xFF4B5E56)
    val InkMuted = Color(0xFF6B7D75)

    val Emerald = Color(0xFF059669)
    val EmeraldDeep = Color(0xFF047857)
    val MintBg = Color(0xFFE6F7EF)
    val MintBorder = Color(0xFFA7E3C6)

    val ChampagneGold = Color(0xFFC58B2A)
    val ChampagneBg = Color(0xFFFBF1D8)
    val ChampagneBorder = Color(0xFFEBD196)

    val SoftYellowBg = Color(0xFFFEF7D6)
    val SoftYellowBorder = Color(0xFFF3DC86)
    val SoftYellowAccent = Color(0xFFB4690E)

    val PeachBg = Color(0xFFFFEFE4)
    val PeachBorder = Color(0xFFF6C6A7)
    val PeachAccent = Color(0xFFC2571A)

    val LavenderBg = Color(0xFFF0EBFE)
    val LavenderBorder = Color(0xFFD2C3FC)
    val LavenderAccent = Color(0xFF6D28D9)

    val BlushBg = Color(0xFFFCE7F3)
    val BlushBorder = Color(0xFFF6B9D9)
    val BlushAccent = Color(0xFFBE185D)

    val SubtleGoldBorder = Color(0xFFEADAB4)
}

@Composable
fun CaFullScreenTopBar(
    title: String,
    eyebrow: String? = null,
    onBack: () -> Unit,
    onHome: () -> Unit,
    testTagPrefix: String,
    headerTheme: com.example.ui.components.PremiumHeaderTheme = com.example.ui.components.PremiumHeaderThemes.CaArticles,
    trailingAction: (@Composable RowScope.() -> Unit)? = null
) {
    com.example.ui.components.PremiumPastelHeaderSurface(
        theme = headerTheme,
        modifier = Modifier.testTag("${testTagPrefix}_top_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_back_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = headerTheme.buttonBgColor,
                    border = BorderStroke(1.dp, headerTheme.buttonBorderColor),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = headerTheme.inkColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            IconButton(
                onClick = onHome,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_home_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = headerTheme.buttonBgColor,
                    border = BorderStroke(1.dp, headerTheme.buttonBorderColor),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = "Home",
                            tint = headerTheme.accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (!eyebrow.isNullOrBlank()) {
                    Text(
                        text = eyebrow.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        color = headerTheme.accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = headerTheme.inkColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingAction != null) {
                Row(verticalAlignment = Alignment.CenterVertically, content = trailingAction)
            }
        }
    }
}

@Composable
fun CaEmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    accentColor: Color = CaPalette.Emerald,
    containerColor: Color = CaPalette.MintBg,
    testTag: String = "ca_empty_state"
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CaPalette.CardWhite,
        border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = CaPalette.InkPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                fontSize = 13.sp,
                color = CaPalette.InkSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
        }
    }
}

// =============================================================================
// 1. MONTHLY POSTER MAGAZINE FULL-SCREEN (STRICTLY INDEPENDENT FROM MONTHLY PDF)
// =============================================================================

@Composable
fun MonthlyPosterMagazineScreen(
    edition: MonthlyCurrentAffairsModel,
    initialPosterId: String? = null,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenMagazinePdf: (title: String, pdfUrl: String) -> Unit
) {
    BackHandler { onBack() }

    val posters = remember(edition) {
        CurrentAffairsDepartmentEngine.resolveVisiblePostersForEdition(edition)
    }
    var selectedPosterId by remember(edition.id, initialPosterId) {
        mutableStateOf(
            initialPosterId?.takeIf { id -> posters.any { it.id == id } }
                ?: posters.firstOrNull()?.id
                ?: ""
        )
    }
    val activePoster = posters.find { it.id == selectedPosterId } ?: posters.firstOrNull()
    val magazine = edition.magazine
    val magazineVisible = remember(edition) {
        CurrentAffairsDepartmentEngine.isMagazineVisibleToUsers(edition)
    }

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = magazine?.title?.ifBlank { "${edition.month} ${edition.year} Magazine" }
                    ?: "${edition.month} ${edition.year} Magazine",
                eyebrow = "MONTHLY POSTER MAGAZINE",
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_magazine",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.CaMagazine
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ca_magazine_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Active Poster Hero Visual
            if (activePoster != null) {
                item(key = "active_poster_hero") {
                    val accent = parseHexColor(activePoster.themeColorHex, CaPalette.Emerald)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = CaPalette.CardWhite,
                        border = BorderStroke(1.2.dp, CaPalette.ChampagneBorder),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            if (activePoster.imageUrl.isNotBlank()) {
                                AppFhdImage(
                                    imageUrl = activePoster.imageUrl,
                                    contentDescription = activePoster.title.ifBlank { "${edition.month} Poster" },
                                    contentScale = ContentScale.Fit,
                                    preserveAspectRatio = true,
                                    cacheBustKey = "ca_mag_poster_${activePoster.id}_${activePoster.imageUrl.hashCode()}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 180.dp, max = 300.dp)
                                        .background(Color(0xFFF8FAFC))
                                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .background(CaPalette.PeachBg)
                                        .padding(20.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = accent
                                        ) {
                                            Text(
                                                text = "${edition.month.uppercase()} ${edition.year}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = activePoster.title.ifBlank { edition.title },
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CaPalette.InkPrimary
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = activePoster.title.ifBlank { "${edition.month} ${edition.year} Edition" },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CaPalette.InkPrimary
                                )
                                if (activePoster.caption.isNotBlank()) {
                                    Text(
                                        text = activePoster.caption,
                                        fontSize = 13.sp,
                                        color = CaPalette.InkSecondary,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Multiple Posters Selector Strip
            if (posters.size > 1) {
                item(key = "poster_gallery_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Month Posters (${posters.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = CaPalette.InkPrimary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(posters) { index, poster ->
                                val isSelected = poster.id == activePoster?.id
                                Surface(
                                    onClick = { selectedPosterId = poster.id },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) CaPalette.MintBg else CaPalette.CardWhite,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) CaPalette.Emerald else CaPalette.SubtleGoldBorder
                                    ),
                                    modifier = Modifier
                                        .width(136.dp)
                                        .testTag("ca_magazine_poster_thumb_$index")
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = poster.title.ifBlank { "Poster ${index + 1}" },
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CaPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (poster.caption.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = poster.caption,
                                                fontSize = 11.sp,
                                                color = CaPalette.InkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Separate Magazine PDF CTA (Strictly Independent from Monthly PDF)
            if (magazineVisible && magazine != null) {
                if (magazine.magazinePdfUrl.isNotBlank()) {
                    item(key = "magazine_pdf_cta") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CaPalette.ChampagneBg,
                            border = BorderStroke(1.2.dp, CaPalette.ChampagneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CaPalette.ChampagneGold),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoStories,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = magazine.title.ifBlank { "${edition.month} ${edition.year} Magazine Issue" },
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CaPalette.InkPrimary
                                    )
                                    Text(
                                        text = buildString {
                                            append("Independent Poster Magazine Edition")
                                            if (magazine.magazineFileSizeBytes > 0L) {
                                                append(" • ${PdfUploadMetricsCalculator.formatByteSize(magazine.magazineFileSizeBytes)}")
                                            }
                                        },
                                        fontSize = 11.5.sp,
                                        color = CaPalette.InkSecondary
                                    )
                                }
                                Button(
                                    onClick = {
                                        onOpenMagazinePdf(
                                            magazine.title.ifBlank { "${edition.month} ${edition.year} Magazine" },
                                            magazine.magazinePdfUrl
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CaPalette.Emerald),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("ca_open_magazine_pdf_button")
                                ) {
                                    Text("Read Issue", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Editorial Summary
                if (magazine.editorialSummary.isNotBlank()) {
                    item(key = "magazine_editorial_summary") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CaPalette.CardWhite,
                            border = BorderStroke(1.dp, CaPalette.MintBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "EDITORIAL OVERVIEW",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp,
                                    color = CaPalette.Emerald
                                )
                                RichFormattedText(
                                    rawText = magazine.editorialSummary,
                                    baseColor = CaPalette.InkPrimary
                                )
                            }
                        }
                    }
                }

                // Magazine Sections
                itemsIndexed(
                    magazine.sections.sortedBy { it.displayOrder },
                    key = { _, sec -> sec.id }
                ) { idx, section ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CaPalette.CardWhite,
                        border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_magazine_section_$idx")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = CaPalette.MintBg
                                ) {
                                    Text(
                                        text = "%02d".format(idx + 1),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = CaPalette.EmeraldDeep,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = section.heading.ifBlank { "Magazine Section ${idx + 1}" },
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CaPalette.InkPrimary
                                )
                            }
                            if (section.imageUrl.isNotBlank()) {
                                AppFhdImage(
                                    imageUrl = section.imageUrl,
                                    contentDescription = section.heading,
                                    contentScale = ContentScale.Fit,
                                    preserveAspectRatio = true,
                                    cacheBustKey = "ca_mag_sec_${edition.id}_${idx}_${section.imageUrl.hashCode()}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .background(Color(0xFFF8FAFC))
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            if (section.body.isNotBlank()) {
                                RichFormattedText(rawText = section.body, baseColor = CaPalette.InkSecondary)
                            }
                        }
                    }
                }
            } else {
                item(key = "magazine_empty") {
                    CaEmptyStateCard(
                        icon = Icons.Default.AutoStories,
                        title = "Magazine Content Coming Soon",
                        message = "No magazine editorial issue has been published for ${edition.month} ${edition.year} yet.",
                        accentColor = CaPalette.ChampagneGold,
                        containerColor = CaPalette.ChampagneBg,
                        testTag = "ca_magazine_empty_state"
                    )
                }
            }
        }
    }
}

// =============================================================================
// 2. FULL-SCREEN ARTICLES LIST & ARTICLE DETAIL (NO "Practice Questions on this Topic")
// =============================================================================

@Composable
fun CurrentAffairsArticlesListScreen(
    articles: List<CurrentAffair>,
    initialMonthFilter: String = "All",
    configuredCategories: List<String> = com.example.model.CurrentAffairsDepartmentConfig.DEFAULT_CA_CATEGORIES,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenArticle: (CurrentAffair) -> Unit
) {
    BackHandler { onBack() }

    var searchQuery by remember { mutableStateOf("") }
    var selectedMonth by remember(initialMonthFilter) { mutableStateOf(initialMonthFilter.ifBlank { "All" }) }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedLanguage by remember { mutableStateOf("All") }
    var visibleCount by remember(
        searchQuery,
        selectedMonth,
        selectedCategory,
        selectedLanguage
    ) { mutableIntStateOf(15) }

    val mainArticles = remember(articles) {
        articles
    }

    val availableMonths = remember(mainArticles, initialMonthFilter) {
        val monthPairs = mainArticles
            .map { it.month.trim() to it.year.trim() }
            .filter { it.first.isNotBlank() && it.second.isNotBlank() }
            .distinctBy { "${it.first.lowercase()}_${it.second}" }
            .sortedByDescending { CurrentAffairsDepartmentEngine.monthSortKey(it.first, it.second) }
            .map { "${it.first} ${it.second}" }
            .toMutableList()
        if (initialMonthFilter != "All" && initialMonthFilter.isNotBlank() && monthPairs.none { it.equals(initialMonthFilter, ignoreCase = true) }) {
            monthPairs.add(0, initialMonthFilter)
        }
        listOf("All") + monthPairs
    }

    val availableCategories = remember(mainArticles, configuredCategories) {
        CurrentAffairsDepartmentEngine.resolveAvailableCategories(
            articles = mainArticles,
            config = com.example.model.CurrentAffairsDepartmentConfig(categories = configuredCategories)
        )
    }

    val availableLanguages = remember(mainArticles) {
        val langs = mainArticles
            .map { it.language.trim().ifBlank { "English" } }
            .distinct()
        listOf("All") + langs
    }

    val filteredArticles = remember(
        mainArticles,
        searchQuery,
        selectedMonth,
        selectedCategory,
        selectedLanguage
    ) {
        val q = searchQuery.trim()
        val matched = mainArticles.filter { art ->
            val monthMatch = selectedMonth == "All" || "${art.month.trim()} ${art.year.trim()}".equals(selectedMonth.trim(), ignoreCase = true)
            val catMatch = selectedCategory == "All" || art.category.trim().equals(selectedCategory.trim(), ignoreCase = true)
            val langMatch = selectedLanguage == "All" || art.language.trim().ifBlank { "English" }.equals(selectedLanguage.trim(), ignoreCase = true)
            val searchMatch = q.isBlank() ||
                art.title.contains(q, ignoreCase = true) ||
                art.subtitle.contains(q, ignoreCase = true) ||
                art.summary.contains(q, ignoreCase = true) ||
                art.content.contains(q, ignoreCase = true) ||
                art.category.contains(q, ignoreCase = true) ||
                art.authorName.contains(q, ignoreCase = true) ||
                art.sourceWebsiteName.contains(q, ignoreCase = true) ||
                art.language.contains(q, ignoreCase = true) ||
                art.localizedTitles.values.any { it.contains(q, ignoreCase = true) } ||
                art.tags.any { it.contains(q, ignoreCase = true) }
            monthMatch && catMatch && langMatch && searchMatch
        }
        // Strictly descending publication-date order (newest published first)
        CurrentAffairsDepartmentEngine.sortArticlesLatestFirst(matched)
    }

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = "Articles (${filteredArticles.size})",
                eyebrow = if (selectedMonth == "All") "CURRENT AFFAIRS" else selectedMonth.uppercase(),
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_articles_list",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.CaArticles
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ca_articles_list_container"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search articles, tags, or topics...", fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = CaPalette.Emerald)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = CaPalette.Emerald,
                            unfocusedBorderColor = CaPalette.SubtleGoldBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_articles_search_input")
                    )

                    if (availableMonths.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("ca_articles_month_filter_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableMonths.forEach { monthLabel ->
                                val isMonthSelected = selectedMonth.equals(monthLabel, ignoreCase = true)
                                Surface(
                                    onClick = { selectedMonth = monthLabel },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isMonthSelected) CaPalette.Emerald else CaPalette.CardWhite,
                                    border = BorderStroke(
                                        width = if (isMonthSelected) 1.3.dp else 1.dp,
                                        color = if (isMonthSelected) CaPalette.EmeraldDeep else CaPalette.SubtleGoldBorder
                                    ),
                                    shadowElevation = if (isMonthSelected) 2.dp else 0.5.dp,
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("ca_articles_month_chip_$monthLabel")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = monthLabel,
                                            fontSize = 12.sp,
                                            fontWeight = if (isMonthSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (isMonthSelected) Color.White else CaPalette.InkPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Category Filter Row (Default: All, followed by AP Current Affairs, National, Economy, Science & Technology, Environment, etc.)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("ca_articles_category_filter_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        availableCategories.forEach { cat ->
                            val isCatSelected = selectedCategory.equals(cat, ignoreCase = true)
                            Surface(
                                onClick = { selectedCategory = cat },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCatSelected) CaPalette.ChampagneBg else CaPalette.CardWhite,
                                border = BorderStroke(
                                    width = if (isCatSelected) 1.4.dp else 1.dp,
                                    color = if (isCatSelected) CaPalette.ChampagneGold else CaPalette.SubtleGoldBorder
                                ),
                                shadowElevation = if (isCatSelected) 1.5.dp else 0.5.dp,
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .testTag("ca_category_chip_$cat")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = cat,
                                        fontSize = 12.sp,
                                        fontWeight = if (isCatSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isCatSelected) CaPalette.InkPrimary else CaPalette.InkSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Optional Language Filter Row when articles exist in multiple languages
                    if (availableLanguages.size > 2) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("ca_articles_language_filter_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            availableLanguages.forEach { lang ->
                                val isLangSelected = selectedLanguage.equals(lang, ignoreCase = true)
                                Surface(
                                    onClick = { selectedLanguage = lang },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isLangSelected) Color(0xFFEEF2FF) else CaPalette.CardWhite,
                                    border = BorderStroke(
                                        width = if (isLangSelected) 1.3.dp else 1.dp,
                                        color = if (isLangSelected) Color(0xFF4338CA) else CaPalette.SubtleGoldBorder
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .testTag("ca_language_chip_$lang")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (lang == "All") "All Languages" else lang,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isLangSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isLangSelected) Color(0xFF3730A3) else CaPalette.InkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
            }

            if (filteredArticles.isEmpty()) {
                item(key = "articles_empty") {
                    CaEmptyStateCard(
                        icon = Icons.Default.Article,
                        title = "No Published Articles Found",
                        message = if (articles.isEmpty()) {
                            "Published Current Affairs articles will appear here as soon as they are released."
                        } else {
                            "No articles match your current category, month, or search filter."
                        },
                        testTag = "ca_articles_empty_state"
                    )
                }
            } else {
                val visibleArticles = filteredArticles.take(visibleCount)
                itemsIndexed(visibleArticles, key = { _, art -> art.id }) { idx, article ->
                    CaArticleRowCard(
                        article = article,
                        onClick = { onOpenArticle(article) },
                        modifier = Modifier.testTag("ca_article_list_item_$idx")
                    )
                }
                if (filteredArticles.size > visibleCount) {
                    item(key = "articles_load_more") {
                        OutlinedButton(
                            onClick = { visibleCount += 15 },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ca_articles_load_more_btn")
                        ) {
                            Text(
                                text = "Load More (${filteredArticles.size - visibleCount} remaining)",
                                fontWeight = FontWeight.Bold,
                                color = CaPalette.EmeraldDeep
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CaArticleRowCard(
    article: CurrentAffair,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = CaPalette.CardWhite,
        border = BorderStroke(
            width = if (article.isFeatured) 1.3.dp else 1.dp,
            color = if (article.isFeatured) CaPalette.ChampagneGold else CaPalette.SubtleGoldBorder
        ),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!article.imageUrl.isNullOrBlank()) {
                AppFhdImage(
                    imageUrl = article.imageUrl,
                    contentDescription = article.title,
                    contentScale = ContentScale.Fit,
                    preserveAspectRatio = true,
                    cacheBustKey = "ca_row_art_${article.id}_${article.imageUrl.hashCode()}",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF8FAFC))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (article.isExternalArticle) Color(0xFFEEF2FF) else CaPalette.MintBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (article.isExternalArticle) Icons.Default.Public else Icons.Default.Article,
                        contentDescription = null,
                        tint = if (article.isExternalArticle) Color(0xFF3730A3) else CaPalette.Emerald,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CaPalette.MintBg
                    ) {
                        Text(
                            text = article.category,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CaPalette.EmeraldDeep,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (article.isFeatured) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CaPalette.ChampagneBg
                        ) {
                            Text(
                                text = "Featured",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = CaPalette.ChampagneGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = article.title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CaPalette.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 19.sp
                )
                if (article.subtitle.isNotBlank()) {
                    Text(
                        text = article.subtitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CaPalette.EmeraldDeep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (article.summary.isNotBlank()) {
                    Text(
                        text = article.summary,
                        fontSize = 12.sp,
                        color = CaPalette.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp
                    )
                }
                val metaParts = buildList {
                    val editionStr = "${article.month} ${article.year}".trim()
                    if (editionStr.isNotBlank()) add(editionStr)
                    if (article.publishedDate.isNotBlank()) add(article.publishedDate)
                    add("${article.readTimeMinutes.coerceAtLeast(1)} min read")
                    if (article.authorName.isNotBlank()) add(article.authorName)
                    if (article.isExternalArticle && article.sourceWebsiteName.isNotBlank()) add(article.sourceWebsiteName)
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    fontSize = 11.sp,
                    color = CaPalette.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!article.isExternalArticle) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open article",
                    tint = CaPalette.InkMuted
                )
            }
        }
    }
}

@Composable
fun CurrentAffairsArticleDetailScreen(
    article: CurrentAffair,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenAttachmentPdf: (title: String, pdfUrl: String) -> Unit,
    onListenArticle: (() -> Unit)? = null,
    onOpenRelatedArticle: ((CurrentAffair) -> Unit)? = null,
    onNavigateToSubscription: () -> Unit = {}
) {
    LightStatusBarIcons()
    BackHandler { onBack() }

    val context = LocalContext.current
    val activeAppId by SampleData.currentActiveAppId
    val userProfile by SampleData.userProfileState
    val isVipUser = remember(
        activeAppId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) { SampleData.hasPremiumEntitlementForApp(activeAppId) }
    val visibilityConfig by MultilingualExamManager.visibilityConfig.collectAsState()
    var isBookmarked by remember(article.id) { mutableStateOf(false) }
    var openLinkedArticleUrl by remember { mutableStateOf<String?>(null) }

    val scrollState = rememberScrollState()
    var pendingScrollRatio by remember(article.id) { mutableStateOf<Float?>(null) }

    val primaryLinkedUrl = remember(article.externalUrl, article.sourceUrl) {
        article.externalUrl.ifBlank { article.sourceUrl.orEmpty() }.trim()
    }
    val normalizedPrimaryLinkedUrl = remember(primaryLinkedUrl) {
        com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(primaryLinkedUrl)
    }
    val matchedLinkedExternalArticle = remember(
        normalizedPrimaryLinkedUrl,
        article.title,
        SampleData.currentAffairsState.size
    ) {
        SampleData.currentAffairsState.firstOrNull { candidate ->
            if (!candidate.isExternalArticle || candidate.id == article.id) return@firstOrNull false
            val statusUpper = candidate.status.trim().uppercase()
            val isPublished = statusUpper == "PUBLISHED" || statusUpper.isBlank()
            if (!isPublished) return@firstOrNull false
            val candidateUrl = com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(
                candidate.externalUrl.ifBlank { candidate.sourceUrl.orEmpty() }
            )
            when {
                normalizedPrimaryLinkedUrl.isNotBlank() && candidateUrl.isNotBlank() ->
                    candidateUrl.equals(normalizedPrimaryLinkedUrl, ignoreCase = true)
                article.title.isNotBlank() ->
                    candidate.title.trim().equals(article.title.trim(), ignoreCase = true)
                else -> false
            }
        }
    }
    val matchedLinkedCaWebUrl = remember(
        normalizedPrimaryLinkedUrl,
        article.title,
        activeAppId,
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.size
    ) {
        val scopedUrls = UniversalCurrentAffairsManager
            .getCurrentAffairsWebsiteUrlsForApp(activeAppId)
            .filter { it.isPublished }
        scopedUrls.firstOrNull { candidate ->
            val candidateUrl = com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(
                candidate.normalizedUrl.ifBlank { candidate.url }
            )
            when {
                normalizedPrimaryLinkedUrl.isNotBlank() && candidateUrl.isNotBlank() ->
                    candidateUrl.equals(normalizedPrimaryLinkedUrl, ignoreCase = true)
                article.title.isNotBlank() ->
                    candidate.title.trim().equals(article.title.trim(), ignoreCase = true)
                else -> false
            }
        }
    }
    val linkedArticleUrl = remember(primaryLinkedUrl, matchedLinkedExternalArticle, matchedLinkedCaWebUrl) {
        primaryLinkedUrl
            .ifBlank { matchedLinkedExternalArticle?.externalUrl.orEmpty().ifBlank { matchedLinkedExternalArticle?.sourceUrl.orEmpty() } }
            .ifBlank { matchedLinkedCaWebUrl?.url.orEmpty() }
            .trim()
    }
    val linkedArticleLabel = "Read related article"

    val readerLanguages = remember(activeAppId, visibilityConfig) {
        MultilingualExamManager.getReaderLanguagesForExam(activeAppId, respectStudentVisibility = true)
    }
    var selectedLangCode by remember(article.id, activeAppId) {
        val persisted = MultilingualExamManager.getPreferredArticleLanguage(context, activeAppId)
        mutableStateOf(
            if (readerLanguages.any { it.code.equals(persisted, ignoreCase = true) }) persisted else "en"
        )
    }
    LaunchedEffect(readerLanguages) {
        if (readerLanguages.none { it.code.equals(selectedLangCode, ignoreCase = true) }) {
            selectedLangCode = "en"
        }
    }
    val effectiveLangCode = remember(article, selectedLangCode, activeAppId, visibilityConfig) {
        article.resolveStudentLanguageCode(selectedLangCode, appIdOverride = activeAppId)
    }
    LaunchedEffect(effectiveLangCode, pendingScrollRatio) {
        val ratio = pendingScrollRatio
        if (ratio != null) {
            kotlinx.coroutines.delay(40L)
            if (scrollState.maxValue > 0) {
                scrollState.scrollTo((ratio * scrollState.maxValue).toInt().coerceIn(0, scrollState.maxValue))
            }
            pendingScrollRatio = null
        }
    }
    val isPendingApproval = remember(selectedLangCode, effectiveLangCode, activeAppId, visibilityConfig) {
        selectedLangCode != "en" &&
            MultilingualExamManager.isLanguageVisibleForStudent(activeAppId, selectedLangCode) &&
            !effectiveLangCode.equals(selectedLangCode, ignoreCase = true)
    }
    val displayTitle = remember(article, effectiveLangCode) {
        article.resolveLocalizedTitle(effectiveLangCode)
    }
    val displaySubtitle = remember(article, effectiveLangCode) {
        article.resolveLocalizedSubtitle(effectiveLangCode)
    }
    val displaySummary = remember(article, effectiveLangCode) {
        article.resolveLocalizedSummary(effectiveLangCode)
    }
    val displayContent = remember(article, effectiveLangCode) {
        article.resolveLocalizedContent(effectiveLangCode)
    }
    val displayKeyPoints = remember(article, effectiveLangCode) {
        article.resolveLocalizedKeyPoints(effectiveLangCode)
    }
    val displayExplanation = remember(article, effectiveLangCode) {
        article.resolveLocalizedExplanation(effectiveLangCode)
    }
    val inlineImageItems = remember(article) {
        article.resolveImageItems()
            .filter { it.url.isNotBlank() && it.url != article.imageUrl }
    }
    val relatedArticles = remember(article.id, article.category, article.tags, SampleData.currentAffairsState.size, activeAppId) {
        SampleData.currentAffairsState
            .asSequence()
            .filter { cand ->
                cand.id != article.id &&
                    !cand.isArchived &&
                    (cand.status.equals("PUBLISHED", ignoreCase = true) || cand.status.isBlank()) &&
                    (cand.appId.isBlank() || cand.appId == activeAppId || cand.mappedAppIds.contains(activeAppId))
            }
            .sortedByDescending { cand ->
                var score = 0
                if (cand.category.equals(article.category, ignoreCase = true)) score += 3
                val sharedTags = cand.tags.count { t -> article.tags.any { it.equals(t, ignoreCase = true) } }
                score += sharedTags * 2
                if (cand.isFeatured) score += 1
                score
            }
            .take(4)
            .toList()
    }
    val isTranslationIncomplete = remember(article, selectedLangCode) {
        selectedLangCode != "en" &&
            article.resolvedTranslationStatus(selectedLangCode) == TranslationWorkflowStatus.INCOMPLETE
    }
    val isRtl = SupportedLanguageCatalog.findByCode(effectiveLangCode).isRtl

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = "Article",
                eyebrow = article.category,
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_article_detail",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.CaArticleReader,
                trailingAction = {
                    IconButton(
                        onClick = {
                            isBookmarked = !isBookmarked
                            Toast.makeText(
                                context,
                                if (isBookmarked) "Bookmarked for revision" else "Bookmark removed",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ca_article_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Bookmark article",
                            tint = if (isBookmarked) CaPalette.ChampagneGold else CaPalette.InkSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            val shareText = buildString {
                                appendLine(displayTitle)
                                if (displaySummary.isNotBlank()) appendLine("\n$displaySummary")
                                appendLine("\n$displayContent")
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, displayTitle)
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Article"))
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ca_article_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share article",
                            tint = CaPalette.InkSecondary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(16.dp)
                .testTag("ca_article_detail_scroll"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Prominent Soft-Gradient Unified 2-Language Reader Switcher
            Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CaPalette.MintBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFFECFDF5), Color(0xFFFFFBEB))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = CaPalette.EmeraldDeep,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Reading Language",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CaPalette.InkPrimary
                        )
                    }
                    InstantLanguageSwitcher(
                        supportedLanguages = readerLanguages,
                        selectedLanguageCode = selectedLangCode,
                        accentColor = CaPalette.Emerald,
                        compact = true,
                        onLanguageSelected = { newCode ->
                            if (!newCode.equals(selectedLangCode, ignoreCase = true)) {
                                pendingScrollRatio = if (scrollState.maxValue > 0) {
                                    scrollState.value.toFloat() / scrollState.maxValue.toFloat()
                                } else {
                                    null
                                }
                                selectedLangCode = newCode
                                MultilingualExamManager.setPreferredArticleLanguage(context, newCode, activeAppId)
                            }
                        },
                        modifier = Modifier.testTag("ca_article_language_switcher")
                    )
                }
            }

            if (isPendingApproval) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isTranslationIncomplete) {
                                "${SupportedLanguageCatalog.findByCode(selectedLangCode).nativeLabel} translation is incomplete. Showing English until all article fields are translated and approved."
                            } else {
                                "${SupportedLanguageCatalog.findByCode(selectedLangCode).nativeLabel} version pending Admin review & approval. Showing English."
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            }

            if (!article.imageUrl.isNullOrBlank()) {
                AppFhdImage(
                    imageUrl = article.imageUrl,
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Fit,
                    preserveAspectRatio = true,
                    cacheBustKey = "ca_det_art_${article.id}_${article.imageUrl.hashCode()}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFFF8FAFC))
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = CaPalette.MintBg) {
                    Text(
                        text = article.category,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CaPalette.EmeraldDeep,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = CaPalette.ChampagneBg) {
                    Text(
                        text = "${article.month} ${article.year}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CaPalette.ChampagneGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "${article.readTimeMinutes} min read",
                    fontSize = 11.5.sp,
                    color = CaPalette.InkMuted
                )
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .align(Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = displayTitle,
                        style = applyLanguageTypography(
                            base = LocalTextStyle.current.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CaPalette.InkPrimary,
                                lineHeight = 28.sp,
                                textAlign = TextAlign.Start
                            ),
                            languageCode = effectiveLangCode
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_article_detail_title")
                    )

                    if (displaySubtitle.isNotBlank()) {
                        Text(
                            text = displaySubtitle,
                            style = applyLanguageTypography(
                                base = LocalTextStyle.current.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = CaPalette.InkSecondary,
                                    lineHeight = 22.sp,
                                    textAlign = TextAlign.Start
                                ),
                                languageCode = effectiveLangCode
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_article_detail_subtitle")
                        )
                    }

                    val authorAndDate = buildList {
                        if (article.authorName.isNotBlank()) add("By ${article.authorName}")
                        if (article.publishedDate.isNotBlank()) add("Published ${article.publishedDate}")
                        add("${article.readTimeMinutes.coerceAtLeast(1)} min read")
                    }.joinToString(" • ")
                    Text(
                        text = authorAndDate,
                        fontSize = 12.sp,
                        color = CaPalette.InkMuted
                    )

                    if (displaySummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CaPalette.SoftYellowBg,
                            border = BorderStroke(1.dp, CaPalette.SoftYellowBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "QUICK SUMMARY",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    color = CaPalette.SoftYellowAccent
                                )
                                Text(
                                    text = displaySummary,
                                    style = applyLanguageTypography(
                                        base = LocalTextStyle.current.copy(
                                            fontSize = 14.sp,
                                            color = CaPalette.InkPrimary,
                                            lineHeight = 21.sp,
                                            textAlign = TextAlign.Start
                                        ),
                                        languageCode = effectiveLangCode
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    val shouldGateFullArticle = com.example.ui.components.CurrentAffairsPaywallHelper.shouldGateArticle(
                        isVip = isVipUser,
                        fullContent = displayContent
                    )
                    val shownContent = if (shouldGateFullArticle) {
                        com.example.ui.components.CurrentAffairsPaywallHelper.buildPreviewContent(displayContent)
                    } else {
                        displayContent
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CaPalette.CardWhite,
                        border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            RichFormattedText(
                                rawText = shownContent,
                                baseColor = CaPalette.InkPrimary,
                                languageCode = effectiveLangCode
                            )
                        }
                    }

                    if (shouldGateFullArticle) {
                        com.example.ui.components.VipUnlockFullArticleCard(
                            onUnlockClick = onNavigateToSubscription
                        )
                    }

                    // Inline Editorial Images Gallery with Localized Captions
                    if (isVipUser && inlineImageItems.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_article_inline_images_section"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            inlineImageItems.forEachIndexed { idx, imgItem ->
                                val localizedCap = article.resolveLocalizedCaption(imgItem, effectiveLangCode)
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = CaPalette.CardWhite,
                                    border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AppFhdImage(
                                            imageUrl = imgItem.url,
                                            contentDescription = imgItem.altText.ifBlank { localizedCap.ifBlank { "Article image ${idx + 1}" } },
                                            contentScale = ContentScale.Fit,
                                            preserveAspectRatio = true,
                                            cacheBustKey = "ca_inline_${article.id}_${imgItem.id}_${imgItem.url.hashCode()}",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 140.dp, max = 260.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFFF8FAFC))
                                        )
                                        if (localizedCap.isNotBlank()) {
                                            Text(
                                                text = localizedCap,
                                                style = applyLanguageTypography(
                                                    base = LocalTextStyle.current.copy(
                                                        fontSize = 12.sp,
                                                        fontStyle = FontStyle.Italic,
                                                        color = CaPalette.InkSecondary,
                                                        lineHeight = 17.sp
                                                    ),
                                                    languageCode = effectiveLangCode
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp)
                                                    .testTag("ca_article_inline_caption_$idx")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isVipUser && displayKeyPoints.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CaPalette.MintBg,
                            border = BorderStroke(1.dp, CaPalette.MintBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "KEY EXAM TAKEAWAYS",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    color = CaPalette.EmeraldDeep
                                )
                                displayKeyPoints.forEach { point ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = CaPalette.Emerald,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Text(
                                            text = point,
                                            style = applyLanguageTypography(
                                                base = LocalTextStyle.current.copy(
                                                    fontSize = 14.sp,
                                                    color = CaPalette.InkPrimary,
                                                    lineHeight = 21.sp,
                                                    textAlign = TextAlign.Start
                                                ),
                                                languageCode = effectiveLangCode
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isVipUser && displayExplanation.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CaPalette.LavenderBg,
                    border = BorderStroke(1.dp, CaPalette.LavenderBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "EXAM RELEVANCE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = CaPalette.LavenderAccent
                        )
                        Text(
                            text = displayExplanation,
                            fontSize = 13.5.sp,
                            color = CaPalette.InkPrimary,
                            lineHeight = 20.sp
                        )
                    }
                }
            }

            if (article.attachments.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CaPalette.CardWhite,
                    border = BorderStroke(1.dp, CaPalette.BlushBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ATTACHMENTS (${article.attachments.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CaPalette.BlushAccent
                        )
                        article.attachments.forEach { att ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CaPalette.BlushBg.copy(alpha = 0.55f))
                                    .clickable { onOpenAttachmentPdf(att.name.ifBlank { article.title }, att.url) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = CaPalette.BlushAccent)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(att.name.ifBlank { "Document Attachment" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CaPalette.InkPrimary)
                                    if (att.sizeBytes > 0L) {
                                        Text(PdfUploadMetricsCalculator.formatByteSize(att.sizeBytes), fontSize = 11.sp, color = CaPalette.InkMuted)
                                    }
                                }
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open attachment", tint = CaPalette.BlushAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (article.tags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    article.tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = CaPalette.WarmSurface,
                            border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder)
                        ) {
                            Text(
                                text = "#$tag",
                                fontSize = 11.5.sp,
                                color = CaPalette.InkSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (linkedArticleUrl.isNotBlank()) {
                Surface(
                    onClick = { openLinkedArticleUrl = linkedArticleUrl },
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF5F3FF),
                    border = BorderStroke(1.2.dp, Color(0xFFDDD6FE)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ca_linked_article_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFEDE9FE)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = "Linked Article",
                                tint = Color(0xFF6D28D9),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LINKED ARTICLE",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = Color(0xFF6D28D9)
                            )
                            Text(
                                text = linkedArticleLabel,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CaPalette.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Supports 2-Language Translation (EN • Regional Language)",
                                fontSize = 11.sp,
                                color = CaPalette.InkSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Linked Article",
                            tint = Color(0xFF6D28D9),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Source Attribution & Original Article URL Card
            if (article.sourceWebsiteName.isNotBlank() || primaryLinkedUrl.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CaPalette.WarmSurface,
                    border = BorderStroke(1.dp, CaPalette.ChampagneBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ca_article_source_attribution_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = null,
                            tint = CaPalette.ChampagneGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "SOURCE ATTRIBUTION",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = CaPalette.ChampagneGold
                            )
                            Text(
                                text = article.sourceWebsiteName.ifBlank {
                                    runCatching { Uri.parse(primaryLinkedUrl).host.orEmpty() }.getOrDefault("Original Publisher")
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = CaPalette.InkPrimary
                            )
                            if (primaryLinkedUrl.isNotBlank()) {
                                Text(
                                    text = primaryLinkedUrl,
                                    fontSize = 11.sp,
                                    color = Color(0xFF2563EB),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (primaryLinkedUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    openLinkedArticleUrl = primaryLinkedUrl
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Text("Source", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Related Articles Section
            if (relatedArticles.isNotEmpty() && onOpenRelatedArticle != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ca_article_related_section"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "RELATED ARTICLES",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.9.sp,
                        color = CaPalette.EmeraldDeep
                    )
                    relatedArticles.forEachIndexed { idx, rel ->
                        CaArticleRowCard(
                            article = rel,
                            onClick = { onOpenRelatedArticle(rel) },
                            modifier = Modifier.testTag("ca_related_article_card_$idx")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    openLinkedArticleUrl?.let { linkUrl ->
        LinkedArticleOverlay(
            linkUrl = linkUrl,
            fallbackTitle = linkedArticleLabel.ifBlank { article.title.ifBlank { "Linked Article" } },
            onDismiss = { openLinkedArticleUrl = null }
        )
    }
}

// =============================================================================
// 3. FULL-SCREEN IMPORTANT FACTS LIST & FACT DETAIL
// =============================================================================

@Composable
fun CurrentAffairsFactsListScreen(
    editions: List<MonthlyCurrentAffairsModel>,
    initialEditionId: String = "",
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenFactDetail: (edition: MonthlyCurrentAffairsModel, fact: ImportantFactItem) -> Unit
) {
    BackHandler { onBack() }

    val sortedEditions = remember(editions) {
        CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(editions)
    }
    val editionsForSelector = remember(sortedEditions, initialEditionId) {
        val withFacts = sortedEditions.filter {
            CurrentAffairsDepartmentEngine.resolveFactsForEdition(it, onlyPublishedForUsers = true).isNotEmpty()
        }
        val initialMatch = sortedEditions.find { it.id == initialEditionId }
        if (initialMatch != null && withFacts.none { it.id == initialMatch.id }) {
            CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(withFacts + initialMatch)
        } else {
            withFacts
        }
    }
    var selectedEditionId by remember(initialEditionId, editionsForSelector) {
        mutableStateOf(
            initialEditionId.takeIf { id -> editionsForSelector.any { it.id == id } }
                ?: editionsForSelector.firstOrNull()?.id
                ?: ""
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var highlightedOnly by remember { mutableStateOf(false) }

    val activeEdition = editionsForSelector.find { it.id == selectedEditionId } ?: editionsForSelector.firstOrNull()
    val facts = remember(activeEdition, searchQuery, highlightedOnly) {
        val raw = activeEdition?.let {
            CurrentAffairsDepartmentEngine.resolveFactsForEdition(it, onlyPublishedForUsers = true)
        } ?: emptyList()
        val q = searchQuery.trim()
        raw.filter { fact ->
            (!highlightedOnly || fact.isHighlighted) &&
                (q.isBlank() ||
                    fact.title.contains(q, ignoreCase = true) ||
                    fact.text.contains(q, ignoreCase = true) ||
                    fact.details.contains(q, ignoreCase = true) ||
                    fact.category.contains(q, ignoreCase = true))
        }
    }

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = "Important Facts",
                eyebrow = activeEdition?.let { "${it.month} ${it.year}" } ?: "MONTH-WISE FACTS",
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_facts_list",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.CaFacts
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ca_facts_list_container"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (editionsForSelector.isNotEmpty()) {
                item(key = "facts_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            editionsForSelector.forEach { ed ->
                                FilterChip(
                                    selected = ed.id == activeEdition?.id,
                                    onClick = { selectedEditionId = ed.id },
                                    label = { Text("${ed.month} ${ed.year}", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CaPalette.SoftYellowAccent,
                                        selectedLabelColor = Color.White,
                                        containerColor = CaPalette.CardWhite
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search facts...", fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CaPalette.SoftYellowAccent) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = CaPalette.SoftYellowAccent,
                                    unfocusedBorderColor = CaPalette.SubtleGoldBorder
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = highlightedOnly,
                                onClick = { highlightedOnly = !highlightedOnly },
                                label = { Text("Starred", fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (highlightedOnly) Color.White else CaPalette.ChampagneGold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CaPalette.ChampagneGold,
                                    selectedLabelColor = Color.White,
                                    containerColor = CaPalette.CardWhite
                                )
                            )
                        }
                    }
                }
            }

            if (facts.isEmpty() || activeEdition == null) {
                item(key = "facts_empty") {
                    CaEmptyStateCard(
                        icon = Icons.Default.FactCheck,
                        title = "No Important Facts Published",
                        message = "Month-wise important facts will appear here once published.",
                        accentColor = CaPalette.SoftYellowAccent,
                        containerColor = CaPalette.SoftYellowBg,
                        testTag = "ca_facts_empty_state"
                    )
                }
            } else {
                itemsIndexed(facts, key = { _, f -> f.id }) { index, fact ->
                    Surface(
                        onClick = { onOpenFactDetail(activeEdition, fact) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (fact.isHighlighted) CaPalette.SoftYellowBg.copy(alpha = 0.65f) else CaPalette.CardWhite,
                        border = BorderStroke(
                            width = if (fact.isHighlighted) 1.3.dp else 1.dp,
                            color = if (fact.isHighlighted) CaPalette.ChampagneGold else CaPalette.SubtleGoldBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_fact_item_$index")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (fact.isHighlighted) CaPalette.ChampagneGold else CaPalette.SoftYellowBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (fact.isHighlighted) Color.White else CaPalette.SoftYellowAccent
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = CaPalette.WarmSurface) {
                                        Text(
                                            text = fact.category.ifBlank { "General" },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CaPalette.SoftYellowAccent,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (fact.isHighlighted) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = CaPalette.ChampagneGold) {
                                            Text(
                                                text = "High Yield",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (fact.title.isNotBlank()) {
                                    Text(
                                        text = fact.title,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CaPalette.InkPrimary
                                    )
                                }
                                Text(
                                    text = fact.text,
                                    fontSize = 13.5.sp,
                                    color = CaPalette.InkSecondary,
                                    lineHeight = 19.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "View fact details",
                                tint = CaPalette.InkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CurrentAffairsFactDetailScreen(
    edition: MonthlyCurrentAffairsModel,
    fact: ImportantFactItem,
    onBack: () -> Unit,
    onHome: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = "Fact Detail",
                eyebrow = "${edition.month} ${edition.year} • ${fact.category}",
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_fact_detail",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.CaFactDetail,
                trailingAction = {
                    IconButton(
                        onClick = {
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val payload = buildString {
                                if (fact.title.isNotBlank()) appendLine(fact.title)
                                appendLine(fact.text)
                                if (fact.details.isNotBlank()) appendLine("\n${fact.details}")
                            }
                            clip.setPrimaryClip(ClipData.newPlainText("Important Fact", payload))
                            Toast.makeText(context, "Fact copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy fact", tint = CaPalette.InkSecondary)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("ca_fact_detail_content"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CaPalette.CardWhite,
                border = BorderStroke(1.2.dp, CaPalette.ChampagneBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(8.dp), color = CaPalette.SoftYellowBg) {
                            Text(
                                text = fact.category.ifBlank { "General" },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CaPalette.SoftYellowAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        if (fact.isHighlighted) {
                            Surface(shape = RoundedCornerShape(8.dp), color = CaPalette.ChampagneGold) {
                                Text(
                                    text = "Exam Priority",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (fact.title.isNotBlank()) {
                        Text(
                            text = fact.title,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CaPalette.InkPrimary,
                            lineHeight = 26.sp
                        )
                    }

                    Text(
                        text = fact.text,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = CaPalette.InkPrimary,
                        lineHeight = 23.sp
                    )
                }
            }

            if (fact.details.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CaPalette.MintBg,
                    border = BorderStroke(1.dp, CaPalette.MintBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "DETAILED EXPLANATION & CONTEXT",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = CaPalette.EmeraldDeep
                        )
                        RichFormattedText(rawText = fact.details, baseColor = CaPalette.InkPrimary)
                    }
                }
            }

            if (fact.source.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CaPalette.WarmSurface,
                    border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Source: ${fact.source}",
                        fontSize = 12.5.sp,
                        color = CaPalette.InkSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

// =============================================================================
// 4. PRACTICE MCQs SCREEN — EXACT MATCH TO EXISTING SETS CARD DESIGN (`CompactGridSetCard`)
// =============================================================================

@Composable
fun CurrentAffairsPracticeMcqsScreen(
    editions: List<MonthlyCurrentAffairsModel>,
    initialEditionId: String = "",
    onBack: () -> Unit,
    onHome: () -> Unit,
    onLaunchPracticeSet: (edition: MonthlyCurrentAffairsModel, set: MonthlyMcqSetModel) -> Unit
) {
    BackHandler { onBack() }

    val activeAppId by SampleData.currentActiveAppId
    val sortedEditions = remember(editions) {
        CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(editions)
    }
    val editionsWithSets = remember(sortedEditions, initialEditionId) {
        val withSets = sortedEditions.filter { ed -> ed.sets.any { it.questions.isNotEmpty() } }
        val initialMatch = sortedEditions.find { it.id == initialEditionId }
        if (initialMatch != null && withSets.none { it.id == initialMatch.id }) {
            CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(withSets + initialMatch)
        } else {
            withSets
        }
    }
    var selectedEditionId by remember(initialEditionId, editionsWithSets) {
        mutableStateOf(
            initialEditionId.takeIf { id -> editionsWithSets.any { it.id == id } }
                ?: editionsWithSets.firstOrNull()?.id
                ?: ""
        )
    }
    val activeEdition = editionsWithSets.find { it.id == selectedEditionId } ?: editionsWithSets.firstOrNull()

    // Keep monthly Current Affairs card colors independently configurable from topic sets.
    val adminThemeConfig = SampleData.getDynamicThemeConfigForApp(activeAppId)
    val adminBorderConfig = SampleData.getCardBorderConfigForApp(activeAppId)
    val monthlyCardBgColor = remember(adminThemeConfig.monthlyCardBgColorHex) {
        parseHexColor(adminThemeConfig.monthlyCardBgColorHex, Color(0xFFF3F4F6))
    }
    val monthlyCardBorderColor = remember(adminThemeConfig.monthlyCardBorderColorHex) {
        parseHexColor(adminThemeConfig.monthlyCardBorderColorHex, Color(0xFFE5E7EB))
    }
    val monthlyCardTitleColor = remember(adminThemeConfig.monthlyCardTitleColorHex) {
        parseHexColor(adminThemeConfig.monthlyCardTitleColorHex, Color(0xFF1F2937))
    }
    val monthlyCardBadgeColor = remember(adminThemeConfig.monthlyCardBadgeColorHex) {
        parseHexColor(adminThemeConfig.monthlyCardBadgeColorHex, Color(0xFF6B7280))
    }
    val completedTitles = remember(SampleData.testResultsState.size, activeAppId) {
        SampleData.testResultsState
            .filter { it.appId == activeAppId }
            .map { it.testName.lowercase() }
            .toSet()
    }

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = "Practice MCQs",
                eyebrow = activeEdition?.let { "${it.month} ${it.year} • ${it.sets.size} SETS" } ?: "CURRENT AFFAIRS SETS",
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_practice_mcqs",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.CaPracticeMcqs
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ca_practice_mcqs_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (editionsWithSets.isNotEmpty()) {
                item(key = "mcq_month_selector") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        editionsWithSets.forEach { ed ->
                            val isSelected = ed.id == activeEdition?.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedEditionId = ed.id },
                                label = {
                                    Text(
                                        text = "${ed.month} ${ed.year} (${ed.sets.sumOf { it.questions.size }} Qs)",
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CaPalette.LavenderAccent,
                                    selectedLabelColor = Color.White,
                                    containerColor = CaPalette.CardWhite
                                )
                            )
                        }
                    }
                }
            }

            if (activeEdition == null || activeEdition.sets.isEmpty()) {
                item(key = "mcq_sets_empty") {
                    CaEmptyStateCard(
                        icon = Icons.Default.Quiz,
                        title = "No MCQ Practice Sets Published",
                        message = "Monthly MCQ sets will appear here once uploaded and published from Admin.",
                        accentColor = CaPalette.LavenderAccent,
                        containerColor = CaPalette.LavenderBg,
                        testTag = "ca_practice_mcqs_empty"
                    )
                }
            } else {
                // Exact 2-column grid matching TopicSetsScreen CompactGridSetCard layout
                val setRows = activeEdition.sets.chunked(2)
                itemsIndexed(setRows, key = { rowIdx, _ -> "mcq_set_row_${activeEdition.id}_$rowIdx" }) { rowIdx, rowSets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowSets.forEachIndexed { colIdx, mcqSet ->
                            val globalIdx = rowIdx * 2 + colIdx
                            val serialStr = "%02d".format(globalIdx + 1)
                            val expectedTitleKey = "${activeEdition.month} ${activeEdition.year} ${mcqSet.title}".lowercase()
                            val status = if (completedTitles.any { it.contains(mcqSet.title.lowercase()) && it.contains(activeEdition.month.lowercase()) } ||
                                completedTitles.contains(expectedTitleKey)
                            ) {
                                "Completed"
                            } else {
                                "Not Started"
                            }
                            val cardBg = mcqSet.appearanceConfig?.backgroundColor
                                ?.takeIf { it.isNotBlank() }
                                ?.let { parseHexColor(it, monthlyCardBgColor) }
                                ?: monthlyCardBgColor

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ca_mcq_set_card_$globalIdx")
                            ) {
                                CompactGridSetCard(
                                    serialNumber = serialStr,
                                    title = "${activeEdition.month} • ${mcqSet.title}",
                                    subtitle = "${mcqSet.questions.size} Questions",
                                    status = status,
                                    backgroundColor = cardBg,
                                    borderColor = monthlyCardBorderColor,
                                    textColor = monthlyCardTitleColor,
                                    badgeColor = monthlyCardBadgeColor,
                                    borderWidthDp = adminBorderConfig.otherBorderWidthDp,
                                    cornerRadiusDp = adminBorderConfig.cornerRadiusDp,
                                    isDownloaded = false,
                                    onDownloadClick = null,
                                    onClick = { onLaunchPracticeSet(activeEdition, mcqSet) }
                                )
                            }
                        }
                        if (rowSets.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 5. FULL-SCREEN QUICK STUDY REVISION
// =============================================================================

@Composable
fun CurrentAffairsQuickStudyScreen(
    editions: List<MonthlyCurrentAffairsModel>,
    initialEditionId: String = "",
    onBack: () -> Unit,
    onHome: () -> Unit
) {
    BackHandler { onBack() }

    val quickEditions = remember(editions, initialEditionId) {
        val sorted = CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(editions)
        val withQs = sorted.filter { CurrentAffairsDepartmentEngine.isQuickStudyVisibleToUsers(it) }
        val initialMatch = sorted.find { it.id == initialEditionId }
        if (initialMatch != null && withQs.none { it.id == initialMatch.id }) {
            CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(withQs + initialMatch)
        } else {
            withQs
        }
    }
    var selectedEditionId by remember(initialEditionId, quickEditions) {
        mutableStateOf(
            initialEditionId.takeIf { id -> quickEditions.any { it.id == id } }
                ?: quickEditions.firstOrNull()?.id
                ?: ""
        )
    }
    val activeEdition = quickEditions.find { it.id == selectedEditionId } ?: quickEditions.firstOrNull()

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = "Quick Study",
                eyebrow = activeEdition?.let { "${it.month} ${it.year} REVISION" } ?: "HIGH-YIELD NOTES",
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_quick_study",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.CaQuickStudy
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ca_quick_study_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (quickEditions.size > 1) {
                item(key = "qs_month_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickEditions.forEach { ed ->
                            FilterChip(
                                selected = ed.id == activeEdition?.id,
                                onClick = { selectedEditionId = ed.id },
                                label = { Text("${ed.month} ${ed.year}", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CaPalette.Emerald,
                                    selectedLabelColor = Color.White,
                                    containerColor = CaPalette.CardWhite
                                )
                            )
                        }
                    }
                }
            }

            if (activeEdition == null) {
                item(key = "qs_empty") {
                    CaEmptyStateCard(
                        icon = Icons.Default.MenuBook,
                        title = "No Quick Study Notes Published",
                        message = "High-yield monthly revision summaries will appear here once published.",
                        testTag = "ca_quick_study_empty"
                    )
                }
            } else {
                if (activeEdition.quickStudySummary.isNotBlank()) {
                    item(key = "qs_summary") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CaPalette.ChampagneBg,
                            border = BorderStroke(1.dp, CaPalette.ChampagneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "EXECUTIVE SUMMARY",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    color = CaPalette.ChampagneGold
                                )
                                RichFormattedText(rawText = activeEdition.quickStudySummary, baseColor = CaPalette.InkPrimary)
                            }
                        }
                    }
                }
                itemsIndexed(activeEdition.quickStudyNotes, key = { i, _ -> "qs_note_${activeEdition.id}_$i" }) { idx, note ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CaPalette.CardWhite,
                        border = BorderStroke(1.dp, CaPalette.MintBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(CaPalette.MintBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CaPalette.EmeraldDeep
                                )
                            }
                            Text(
                                text = note,
                                fontSize = 14.sp,
                                color = CaPalette.InkPrimary,
                                lineHeight = 20.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// RICH TEXT RENDERER (#..#### Heading, **Bold**, [Link](url), Bullet/Ordered, > Quote, ![Image](url))
// =============================================================================

@Composable
fun RichFormattedText(
    rawText: String,
    baseColor: Color = CaPalette.InkPrimary,
    languageCode: String = "en",
    designTheme: com.example.util.ContentDesignTheme? = null
) {
    val context = LocalContext.current
    val lines = remember(rawText) { rawText.lines() }
    val imageRegex = remember {
        Regex("^!\\[([^\\]]*)\\]\\((https://app-cdn\\.learning-academy\\.in/[^)\\s]+)\\)$")
    }
    val orderedListRegex = remember { Regex("^(\\d+)\\.\\s+(.+)$") }
    val tableSeparatorRegex = remember { Regex("^\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)+\\|?$") }
    var clickedLinkUrl by remember { mutableStateOf<String?>(null) }
    val openLink: (String) -> Unit = remember(context) {
        { url ->
            val clean = url.trim()
            if (clean.isNotBlank()) {
                clickedLinkUrl = clean
            }
        }
    }
    fun inlineText(text: String) = parseRichInlineText(text, openLink)


    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(designTheme?.paragraphSpacingDp?.dp ?: 8.dp)
        ) {
            lines.forEachIndexed { lineIndex, rawLine ->
                val trimmed = rawLine.trim()
                val imgMatch = imageRegex.matchEntire(trimmed)
                val ordMatch = orderedListRegex.matchEntire(trimmed)
                val isTableSeparator = tableSeparatorRegex.matches(trimmed)
                val isTableRow = !isTableSeparator &&
                    (trimmed.startsWith("|") || trimmed.endsWith("|")) &&
                    trimmed.count { it == '|' } >= 2
                val isTableHeader = isTableRow &&
                    lines.getOrNull(lineIndex + 1)?.trim()?.let(tableSeparatorRegex::matches) == true
                when {
                    trimmed.isEmpty() -> Spacer(modifier = Modifier.height(2.dp))
                    isTableSeparator -> Unit
                    isTableRow -> {
                        val cells = trimmed.trim('|').split('|').map { it.trim() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .background(
                                    if (isTableHeader) CaPalette.WarmSurface else Color.Transparent
                                )
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            cells.forEach { cell ->
                                Text(
                                    text = inlineText(cell),
                                    fontSize = 13.sp,
                                    fontWeight = if (isTableHeader) FontWeight.Bold else FontWeight.Normal,
                                    color = CaPalette.InkPrimary,
                                    modifier = Modifier
                                        .widthIn(min = 120.dp)
                                        .background(Color.White.copy(alpha = 0.72f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    imgMatch != null -> {
                        val altText = imgMatch.groupValues[1].trim()
                        val imgUrl = imgMatch.groupValues[2].trim()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AppFhdImage(
                                imageUrl = imgUrl,
                                contentDescription = altText.ifBlank { "Article image" },
                                contentScale = ContentScale.Fit,
                                preserveAspectRatio = true,
                                cacheBustKey = "rich_img_${imgUrl.hashCode()}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 240.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF8FAFC))
                            )
                            if (altText.isNotBlank() && !altText.equals("Article figure", ignoreCase = true)) {
                                Text(
                                    text = altText,
                                    fontSize = 11.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = CaPalette.InkMuted
                                )
                            }
                        }
                    }
                    trimmed.startsWith("# ") -> {
                        Text(
                            text = inlineText(trimmed.removePrefix("# ").trim()),
                            style = applyLanguageTypography(
                                base = LocalTextStyle.current.copy(
                                    fontSize = (designTheme?.titleFontSizeSp ?: 18.5f).sp,
                                    fontWeight = designTheme?.titleFontWeight?.toDesignFontWeight() ?: FontWeight.ExtraBold,
                                    fontFamily = designTheme?.titleFontFamily?.toContentFontFamily(),
                                    textAlign = designTheme?.headingAlignment?.toContentTextAlign() ?: TextAlign.Start,
                                    color = designTheme?.let {
                                        com.example.model.parseHexColor(it.titleTextHex, CaPalette.EmeraldDeep)
                                    } ?: CaPalette.EmeraldDeep,
                                    lineHeight = ((designTheme?.titleFontSizeSp ?: 18.5f) * (designTheme?.titleLineHeightMultiplier ?: 1.35f)).sp,
                                    letterSpacing = (designTheme?.titleLetterSpacingSp ?: 0f).sp
                                ),
                                languageCode = languageCode
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    designTheme?.let {
                                        com.example.model.parseHexColor(it.titleBackgroundHex, Color.Transparent)
                                    } ?: Color.Transparent,
                                    RoundedCornerShape(designTheme?.borderRadiusDp?.dp ?: 8.dp)
                                )
                                .padding(designTheme?.cardPaddingDp?.dp ?: 0.dp)
                        )
                    }
                    trimmed.startsWith("## ") -> {
                        val headingText = trimmed.removePrefix("## ").trim()
                        val headingLower = headingText.lowercase()
                        val headingBackground = designTheme?.let {
                            val backgroundHex = when {
                                headingLower.contains("definition") -> it.definitionBackgroundHex
                                headingLower.contains("example") -> it.exampleBackgroundHex
                                headingLower.contains("takeaway") || headingLower.contains("key point") ||
                                    headingLower.contains("summary") -> it.takeawayBackgroundHex
                                headingLower.contains("important") || headingLower.contains("fact") -> it.importantBackgroundHex
                                else -> it.sectionBackgroundHex
                            }
                            com.example.model.parseHexColor(backgroundHex, Color.Transparent)
                        } ?: Color.Transparent
                        Text(
                            text = inlineText(headingText),
                            style = applyLanguageTypography(
                                base = LocalTextStyle.current.copy(
                                    fontSize = (designTheme?.sectionFontSizeSp ?: 17f).sp,
                                    fontWeight = designTheme?.sectionFontWeight?.toDesignFontWeight() ?: FontWeight.ExtraBold,
                                    fontFamily = designTheme?.sectionFontFamily?.toContentFontFamily(),
                                    textAlign = designTheme?.headingAlignment?.toContentTextAlign() ?: TextAlign.Start,
                                    color = designTheme?.let {
                                        com.example.model.parseHexColor(it.sectionTextHex, CaPalette.EmeraldDeep)
                                    } ?: CaPalette.EmeraldDeep,
                                    lineHeight = ((designTheme?.sectionFontSizeSp ?: 17f) * (designTheme?.sectionLineHeightMultiplier ?: 1.35f)).sp,
                                    letterSpacing = (designTheme?.sectionLetterSpacingSp ?: 0f).sp
                                ),
                                languageCode = languageCode
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    headingBackground,
                                    RoundedCornerShape(designTheme?.borderRadiusDp?.dp ?: 8.dp)
                                )
                                .padding(designTheme?.cardPaddingDp?.dp ?: 0.dp)
                        )
                    }
                    trimmed.startsWith("### ") || trimmed.startsWith("#### ") -> {
                        val cleanHeading = trimmed.removePrefix("#### ").removePrefix("### ").trim()
                        Text(
                            text = inlineText(cleanHeading),
                            style = applyLanguageTypography(
                                base = LocalTextStyle.current.copy(
                                    fontSize = (designTheme?.subheadingFontSizeSp ?: 15f).sp,
                                    fontWeight = designTheme?.subheadingFontWeight?.toDesignFontWeight() ?: FontWeight.Bold,
                                    fontFamily = designTheme?.subheadingFontFamily?.toContentFontFamily(),
                                    textAlign = designTheme?.headingAlignment?.toContentTextAlign() ?: TextAlign.Start,
                                    color = designTheme?.let {
                                        com.example.model.parseHexColor(it.subheadingTextHex, CaPalette.InkPrimary)
                                    } ?: CaPalette.InkPrimary,
                                    lineHeight = ((designTheme?.subheadingFontSizeSp ?: 15f) * (designTheme?.subheadingLineHeightMultiplier ?: 1.4f)).sp,
                                    letterSpacing = (designTheme?.subheadingLetterSpacingSp ?: 0f).sp
                                ),
                                languageCode = languageCode
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    designTheme?.let {
                                        com.example.model.parseHexColor(it.subheadingBackgroundHex, Color.Transparent)
                                    } ?: Color.Transparent,
                                    RoundedCornerShape(designTheme?.borderRadiusDp?.dp ?: 8.dp)
                                )
                                .padding(designTheme?.cardPaddingDp?.dp ?: 0.dp)
                        )
                    }
                    trimmed.startsWith("> ") -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    designTheme?.let {
                                        com.example.model.parseHexColor(it.importantBackgroundHex, CaPalette.WarmSurface)
                                    } ?: CaPalette.WarmSurface
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(20.dp)
                                    .background(CaPalette.ChampagneGold)
                            )
                            Text(
                                text = inlineText(trimmed.removePrefix("> ").trim()),
                                style = applyLanguageTypography(
                                    base = LocalTextStyle.current.copy(
                                        fontSize = 13.5.sp,
                                        fontStyle = FontStyle.Italic,
                                        color = CaPalette.InkSecondary,
                                        lineHeight = 20.sp
                                    ),
                                    languageCode = languageCode
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    ordMatch != null -> {
                        val itemNumber = ordMatch.groupValues[1]
                        val itemBody = ordMatch.groupValues[2].trim()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = inlineText("$itemNumber."),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = CaPalette.Emerald
                            )
                            Text(
                                text = inlineText(itemBody),
                                style = applyLanguageTypography(
                                    base = LocalTextStyle.current.copy(
                                        fontSize = designTheme?.bodyFontSizeSp?.sp ?: 14.sp,
                                        fontWeight = designTheme?.bodyFontWeight?.toDesignFontWeight() ?: FontWeight.Normal,
                                        fontFamily = designTheme?.bodyFontFamily?.toContentFontFamily(),
                                        textAlign = designTheme?.textAlignment?.toContentTextAlign() ?: TextAlign.Start,
                                        color = designTheme?.let {
                                            com.example.model.parseHexColor(it.contentTextHex, baseColor)
                                        } ?: baseColor,
                                        lineHeight = ((designTheme?.bodyFontSizeSp ?: 14f) * (designTheme?.bodyLineHeightMultiplier ?: 1.5f)).sp,
                                        letterSpacing = (designTheme?.bodyLetterSpacingSp ?: 0f).sp
                                    ),
                                    languageCode = languageCode
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    trimmed.startsWith("• ") || trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text("•", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CaPalette.Emerald)
                            Text(
                                text = inlineText(trimmed.drop(2).trim()),
                                style = applyLanguageTypography(
                                    base = LocalTextStyle.current.copy(
                                        fontSize = designTheme?.bodyFontSizeSp?.sp ?: 14.sp,
                                        fontWeight = designTheme?.bodyFontWeight?.toDesignFontWeight() ?: FontWeight.Normal,
                                        fontFamily = designTheme?.bodyFontFamily?.toContentFontFamily(),
                                        textAlign = designTheme?.textAlignment?.toContentTextAlign() ?: TextAlign.Start,
                                        color = designTheme?.let {
                                            com.example.model.parseHexColor(it.contentTextHex, baseColor)
                                        } ?: baseColor,
                                        lineHeight = ((designTheme?.bodyFontSizeSp ?: 14f) * (designTheme?.bodyLineHeightMultiplier ?: 1.5f)).sp,
                                        letterSpacing = (designTheme?.bodyLetterSpacingSp ?: 0f).sp
                                    ),
                                    languageCode = languageCode
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = inlineText(rawLine),
                            style = applyLanguageTypography(
                                base = LocalTextStyle.current.copy(
                                    fontSize = designTheme?.bodyFontSizeSp?.sp ?: 14.5.sp,
                                    fontWeight = designTheme?.bodyFontWeight?.toDesignFontWeight() ?: FontWeight.Normal,
                                    fontFamily = designTheme?.bodyFontFamily?.toContentFontFamily(),
                                    textAlign = designTheme?.textAlignment?.toContentTextAlign() ?: TextAlign.Start,
                                    color = designTheme?.let {
                                        com.example.model.parseHexColor(it.contentTextHex, baseColor)
                                    } ?: baseColor,
                                    lineHeight = ((designTheme?.bodyFontSizeSp ?: 14.5f) * (designTheme?.bodyLineHeightMultiplier ?: 1.5f)).sp,
                                    letterSpacing = (designTheme?.bodyLetterSpacingSp ?: 0f).sp
                                ),
                                languageCode = languageCode
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    clickedLinkUrl?.let { linkUrl ->
        LinkedArticleOverlay(
            linkUrl = linkUrl,
            fallbackTitle = "Linked Article",
            onDismiss = { clickedLinkUrl = null }
        )
    }
}


private fun Int.toDesignFontWeight(): FontWeight = when {
    this >= 800 -> FontWeight.ExtraBold
    this >= 700 -> FontWeight.Bold
    this >= 600 -> FontWeight.SemiBold
    this >= 500 -> FontWeight.Medium
    else -> FontWeight.Normal
}

private fun String.toContentFontFamily(): FontFamily = when {
    contains("serif", ignoreCase = true) && !contains("sans", ignoreCase = true) -> FontFamily.Serif
    contains("mono", ignoreCase = true) -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}

private fun String.toContentTextAlign(): TextAlign = when (uppercase()) {
    "CENTER" -> TextAlign.Center
    "END" -> TextAlign.End
    "JUSTIFY" -> TextAlign.Justify
    else -> TextAlign.Start
}

private val INLINE_LINK_OR_URL_REGEX = Regex(
    "\\[([^\\]]+)\\]\\((learning://article/[a-z0-9]+|https?://[^\\s)]+)(?:\\s+[\"'][^\"']*[\"'])?\\)|(https?://[^\\s)]+)",
    RegexOption.IGNORE_CASE
)

private fun parseRichInlineText(
    text: String,
    onOpenUrl: (String) -> Unit
) = buildAnnotatedString {
    var cursor = 0
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = Color(0xFF1D4ED8),
            fontWeight = FontWeight.SemiBold,
            textDecoration = TextDecoration.Underline
        )
    )
    INLINE_LINK_OR_URL_REGEX.findAll(text).forEach { match ->
        if (match.range.first > cursor) {
            appendRichInlineSegments(text.substring(cursor, match.range.first))
        }
        val label = match.groupValues[1].ifBlank { match.groupValues[3] }
        val url = match.groupValues[2].ifBlank { match.groupValues[3] }
        if (url.startsWith("learning://article/", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
        ) {
            withLink(
                LinkAnnotation.Url(
                    url = url,
                    styles = linkStyles,
                    linkInteractionListener = { _ -> onOpenUrl(url) }
                )
            ) {
                append(label)
            }
        } else {
            appendRichInlineSegments(match.value)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        appendRichInlineSegments(text.substring(cursor))
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendRichInlineSegments(segment: String) {
    val formattingRegex = Regex("\\*\\*([^*]+)\\*\\*|\\*([^*]+)\\*")
    var cursor = 0
    formattingRegex.findAll(segment).forEach { match ->
        if (match.range.first > cursor) {
            append(segment.substring(cursor, match.range.first))
        }
        val boldText = match.groupValues[1]
        if (boldText.isNotEmpty()) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(boldText)
            }
        } else {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                append(match.groupValues[2])
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < segment.length) {
        append(segment.substring(cursor))
    }
}
