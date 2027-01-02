package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.ImportantFactItem
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyPosterItem
import com.example.model.PracticeSectionType
import com.example.model.parseHexColor
import com.example.util.CurrentAffairsDepartmentEngine

private sealed interface CaDestination {
    data object Home : CaDestination
    data class PosterMagazine(val editionId: String, val posterId: String? = null) : CaDestination
    data class ArticlesList(val initialMonthFilter: String = "All") : CaDestination
    data class ArticleDetail(val articleId: String) : CaDestination
    data class ExternalArticleReader(val articleId: String) : CaDestination
    data class WebUrlReader(val urlDocId: String) : CaDestination
    data class FactsList(val initialEditionId: String = "") : CaDestination
    data class FactDetail(val editionId: String, val factId: String) : CaDestination
    data class PracticeMcqs(val initialEditionId: String = "") : CaDestination
    data class QuickStudy(val initialEditionId: String = "") : CaDestination
}

@Composable
fun CurrentAffairsScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToPractice: (subjectId: String, unitId: String, topicId: String, setName: String) -> Unit,
    onNavigateToSubscription: () -> Unit = {},
    onNavigateToPdf: (pdfUrl: String, title: String) -> Unit = { _, _ -> },
    onNavigateToVoiceCa: (List<CurrentAffair>) -> Unit = {}
) {
    val context = LocalContext.current
    com.example.ui.components.LightStatusBarIcons()
    val activeAppId by SampleData.currentActiveAppId
    val departmentConfig = SampleData.getCurrentAffairsDepartmentConfig(activeAppId)

    // Snapshot-observed cloud/live datasets (zero dummy/hardcoded production content)
    val allEditions = SampleData.getMonthlyCurrentAffairs()
    val standaloneArticles = SampleData.getCurrentAffairsForApp(activeAppId)

    val liveEditions = remember(allEditions, SampleData.monthlyCurrentAffairsState.size) {
        CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(
            allEditions.filter { CurrentAffairsDepartmentEngine.isEditionVisibleToUsers(it) }
        )
    }

    val allPublishedArticles = remember(standaloneArticles, liveEditions, departmentConfig) {
        CurrentAffairsDepartmentEngine.sortArticlesLatestFirst(
            CurrentAffairsDepartmentEngine.resolvePublishedArticlesForUsers(
                standaloneArticles = standaloneArticles,
                editions = liveEditions,
                config = departmentConfig
            )
        )
    }

    // Internal full-screen navigation stack
    val navStack = remember { mutableStateListOf<CaDestination>(CaDestination.Home) }
    val currentDest = navStack.lastOrNull() ?: CaDestination.Home

    fun push(dest: CaDestination) {
        navStack.add(dest)
    }

    fun pop() {
        if (navStack.size > 1) {
            navStack.removeAt(navStack.lastIndex)
        } else {
            onBack()
        }
    }

    BackHandler {
        pop()
    }

    var selectedMonthId by remember(liveEditions.map { it.id }) {
        mutableStateOf(liveEditions.firstOrNull()?.id ?: "")
    }
    val selectedEdition = liveEditions.find { it.id == selectedMonthId } ?: liveEditions.firstOrNull()
    val selectedMonthLabel = selectedEdition?.let { "${it.month.trim()} ${it.year.trim()}" } ?: "All"

    // Filter Articles & Latest Articles strictly to the selected month when monthly editions exist
    val scopedArticlesForSelectedMonth = remember(standaloneArticles, liveEditions, selectedEdition, departmentConfig, allPublishedArticles) {
        if (selectedEdition != null) {
            CurrentAffairsDepartmentEngine.resolvePublishedArticlesForMonth(
                standaloneArticles = standaloneArticles,
                editions = liveEditions,
                month = selectedEdition.month,
                year = selectedEdition.year,
                config = departmentConfig
            )
        } else {
            allPublishedArticles
        }
    }

    val latestArticlesForHome = remember(standaloneArticles, liveEditions, selectedEdition, departmentConfig) {
        CurrentAffairsDepartmentEngine.resolveLatestArticlesForHome(
            standaloneArticles = standaloneArticles,
            editions = liveEditions,
            config = departmentConfig,
            selectedMonth = selectedEdition?.month,
            selectedYear = selectedEdition?.year
        )
    }

    var showMonthlyPdfPicker by remember { mutableStateOf(false) }

    when (val dest = currentDest) {
        is CaDestination.Home -> {
            CurrentAffairsHomeContent(
                liveEditions = liveEditions,
                selectedEdition = selectedEdition,
                onSelectEdition = { selectedMonthId = it.id },
                latestArticles = latestArticlesForHome,
                scopedArticlesCount = scopedArticlesForSelectedMonth.size,
                config = departmentConfig,
                onBack = onBack,
                onHome = onNavigateToHome,
                onOpenPosterMagazine = { edition, poster ->
                    push(CaDestination.PosterMagazine(edition.id, poster?.id))
                },
                onOpenArticlesList = { monthFilter ->
                    push(CaDestination.ArticlesList(monthFilter))
                },
                onOpenArticleDetail = { article ->
                    if (article.isExternalArticle) {
                        push(CaDestination.ExternalArticleReader(article.id))
                    } else {
                        push(CaDestination.ArticleDetail(article.id))
                    }
                },
                onOpenFactsList = { editionId ->
                    push(CaDestination.FactsList(editionId))
                },
                onOpenPracticeMcqs = { editionId ->
                    push(CaDestination.PracticeMcqs(editionId))
                },
                onOpenMonthlyPdf = {
                    if (selectedEdition != null) {
                        if (CurrentAffairsDepartmentEngine.isMonthlyPdfVisibleToUsers(selectedEdition)) {
                            onNavigateToPdf(
                                selectedEdition.pdfUrl,
                                selectedEdition.pdfTitle.ifBlank { "${selectedEdition.month} ${selectedEdition.year} Monthly PDF" }
                            )
                        } else {
                            Toast.makeText(
                                context,
                                "No Monthly PDF published for ${selectedEdition.month} ${selectedEdition.year} yet.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        val pdfEditions = liveEditions.filter { CurrentAffairsDepartmentEngine.isMonthlyPdfVisibleToUsers(it) }
                        when {
                            pdfEditions.size == 1 -> {
                                val only = pdfEditions.first()
                                onNavigateToPdf(
                                    only.pdfUrl,
                                    only.pdfTitle.ifBlank { "${only.month} ${only.year} Monthly PDF" }
                                )
                            }
                            pdfEditions.size > 1 -> showMonthlyPdfPicker = true
                            else -> Toast.makeText(
                                context,
                                "No Monthly PDF has been published yet.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onOpenQuickStudy = { editionId ->
                    push(CaDestination.QuickStudy(editionId))
                },
                onListenCaDigest = {
                    val articlesToSpeak = if (latestArticlesForHome.isNotEmpty()) {
                        latestArticlesForHome
                    } else {
                        scopedArticlesForSelectedMonth
                    }
                    onNavigateToVoiceCa(articlesToSpeak)
                }
            )
        }

        is CaDestination.PosterMagazine -> {
            val edition = liveEditions.find { it.id == dest.editionId } ?: selectedEdition
            if (edition != null) {
                MonthlyPosterMagazineScreen(
                    edition = edition,
                    initialPosterId = dest.posterId,
                    onBack = { pop() },
                    onHome = onNavigateToHome,
                    onOpenMagazinePdf = { title, url -> onNavigateToPdf(url, title) }
                )
            } else {
                LaunchedEffect(dest) { pop() }
            }
        }

        is CaDestination.ArticlesList -> {
            CurrentAffairsArticlesListScreen(
                articles = allPublishedArticles,
                initialMonthFilter = dest.initialMonthFilter,
                configuredCategories = departmentConfig.categories,
                onBack = { pop() },
                onHome = onNavigateToHome,
                onOpenArticle = { art ->
                    if (art.isExternalArticle) {
                        push(CaDestination.ExternalArticleReader(art.id))
                    } else {
                        push(CaDestination.ArticleDetail(art.id))
                    }
                }
            )
        }

        is CaDestination.ArticleDetail -> {
            val article = allPublishedArticles.find { it.id == dest.articleId }
            if (article != null) {
                CurrentAffairsArticleDetailScreen(
                    article = article,
                    onBack = { pop() },
                    onHome = onNavigateToHome,
                    onOpenAttachmentPdf = { title, url -> onNavigateToPdf(url, title) },
                    onListenArticle = null,
                    onOpenRelatedArticle = { related ->
                        if (related.isExternalArticle) {
                            push(CaDestination.ExternalArticleReader(related.id))
                        } else {
                            push(CaDestination.ArticleDetail(related.id))
                        }
                    },
                    onNavigateToSubscription = onNavigateToSubscription
                )
            } else {
                LaunchedEffect(dest) { pop() }
            }
        }

        is CaDestination.ExternalArticleReader -> {
            val article = standaloneArticles.find { it.id == dest.articleId }
                ?: liveEditions.asSequence().flatMap { it.articles.asSequence() }.find { it.id == dest.articleId }
            if (article != null) {
                ExternalArticleReaderScreen(
                    article = article,
                    onBack = { pop() },
                    onHome = onNavigateToHome,
                    onOpenRelatedArticle = { related ->
                        if (related.isExternalArticle) {
                            push(CaDestination.ExternalArticleReader(related.id))
                        } else {
                            push(CaDestination.ArticleDetail(related.id))
                        }
                    },
                    onNavigateToSubscription = onNavigateToSubscription
                )
            } else {
                LaunchedEffect(dest) { pop() }
            }
        }

        is CaDestination.WebUrlReader -> {
            WebUrlArticleReaderScreen(
                urlDocId = dest.urlDocId,
                isUniversalCa = true,
                levelLabel = "CURRENT AFFAIRS ARTICLE",
                onBack = { pop() },
                onHome = onNavigateToHome,
                onNavigateToSubscription = onNavigateToSubscription
            )
        }

        is CaDestination.FactsList -> {
            CurrentAffairsFactsListScreen(
                editions = liveEditions,
                initialEditionId = dest.initialEditionId,
                onBack = { pop() },
                onHome = onNavigateToHome,
                onOpenFactDetail = { edition, fact ->
                    push(CaDestination.FactDetail(edition.id, fact.id))
                }
            )
        }

        is CaDestination.FactDetail -> {
            val edition = liveEditions.find { it.id == dest.editionId }
            val fact = edition?.let {
                CurrentAffairsDepartmentEngine.resolveFactsForEdition(it, onlyPublishedForUsers = true)
                    .find { f -> f.id == dest.factId }
            }
            if (edition != null && fact != null) {
                CurrentAffairsFactDetailScreen(
                    edition = edition,
                    fact = fact,
                    onBack = { pop() },
                    onHome = onNavigateToHome
                )
            } else {
                LaunchedEffect(dest) { pop() }
            }
        }

        is CaDestination.PracticeMcqs -> {
            CurrentAffairsPracticeMcqsScreen(
                editions = liveEditions,
                initialEditionId = dest.initialEditionId,
                onBack = { pop() },
                onHome = onNavigateToHome,
                onLaunchPracticeSet = { edition, set ->
                    onNavigateToPractice(
                        "subj-current-affairs",
                        edition.id,
                        set.id,
                        set.title
                    )
                }
            )
        }

        is CaDestination.QuickStudy -> {
            CurrentAffairsQuickStudyScreen(
                editions = liveEditions,
                initialEditionId = dest.initialEditionId,
                onBack = { pop() },
                onHome = onNavigateToHome
            )
        }
    }

    if (showMonthlyPdfPicker) {
        val pdfEditions = liveEditions.filter { CurrentAffairsDepartmentEngine.isMonthlyPdfVisibleToUsers(it) }
        AlertDialog(
            onDismissRequest = { showMonthlyPdfPicker = false },
            containerColor = CaPalette.IvoryBg,
            title = {
                Text(
                    text = "Select Monthly PDF",
                    fontWeight = FontWeight.ExtraBold,
                    color = CaPalette.InkPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pdfEditions.forEach { ed ->
                        Surface(
                            onClick = {
                                showMonthlyPdfPicker = false
                                onNavigateToPdf(
                                    ed.pdfUrl,
                                    ed.pdfTitle.ifBlank { "${ed.month} ${ed.year} Monthly PDF" }
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = CaPalette.BlushBg.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, CaPalette.BlushBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = CaPalette.BlushAccent)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ed.pdfTitle.ifBlank { "${ed.month} ${ed.year} Monthly PDF" },
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CaPalette.InkPrimary
                                    )
                                    Text(
                                        text = "${ed.month} ${ed.year}",
                                        fontSize = 11.5.sp,
                                        color = CaPalette.InkSecondary
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = CaPalette.BlushAccent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMonthlyPdfPicker = false }) {
                    Text("Close", color = CaPalette.EmeraldDeep)
                }
            }
        )
    }
}

@Composable
private fun CurrentAffairsHomeContent(
    liveEditions: List<MonthlyCurrentAffairsModel>,
    selectedEdition: MonthlyCurrentAffairsModel?,
    onSelectEdition: (MonthlyCurrentAffairsModel) -> Unit,
    latestArticles: List<CurrentAffair>,
    scopedArticlesCount: Int,
    config: com.example.model.CurrentAffairsDepartmentConfig,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenPosterMagazine: (MonthlyCurrentAffairsModel, MonthlyPosterItem?) -> Unit,
    onOpenArticlesList: (String) -> Unit,
    onOpenArticleDetail: (CurrentAffair) -> Unit,
    onOpenFactsList: (String) -> Unit,
    onOpenPracticeMcqs: (String) -> Unit,
    onOpenMonthlyPdf: () -> Unit,
    onOpenQuickStudy: (String) -> Unit,
    onListenCaDigest: () -> Unit = {}
) {
    val selectedMonthLabel = selectedEdition?.let { "${it.month.trim()} ${it.year.trim()}" } ?: "All"

    val activePosters = remember(selectedEdition) {
        selectedEdition?.let { CurrentAffairsDepartmentEngine.resolveVisiblePostersForEdition(it) } ?: emptyList()
    }
    val hasQuickStudy = remember(selectedEdition) {
        selectedEdition != null && CurrentAffairsDepartmentEngine.isQuickStudyVisibleToUsers(selectedEdition)
    }
    val factsCount = remember(selectedEdition) {
        selectedEdition?.let { CurrentAffairsDepartmentEngine.resolveFactsForEdition(it, onlyPublishedForUsers = true).size } ?: 0
    }
    val mcqSetsCount = remember(selectedEdition) {
        selectedEdition?.sets?.count { it.questions.isNotEmpty() } ?: 0
    }
    val hasMonthlyPdf = remember(selectedEdition) {
        selectedEdition != null && CurrentAffairsDepartmentEngine.isMonthlyPdfVisibleToUsers(selectedEdition)
    }
    val activeAppId by SampleData.currentActiveAppId
    val cardRev = SampleData.cardImagesUpdateRevision.intValue
    val adminCaCards = remember(activeAppId, cardRev) {
        SampleData.getCardImagesForAppAndType(activeAppId, "CURRENT_AFFAIRS").filter { it.imageUrl.isNotBlank() }
    }

    val activeCaWallpaper = com.example.ui.theme.resolveActiveWallpaperForScreen(
        wallpapers = SampleData.appWallpapersState.toList(),
        rawAppId = activeAppId,
        screenName = "Current Affairs"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (activeCaWallpaper != null) {
            com.example.ui.components.AppFhdImage(
                imageUrl = activeCaWallpaper.url,
                contentDescription = "Current Affairs Wallpaper",
                contentScale = ContentScale.Crop,
                cacheBustKey = "wp_ca_${activeCaWallpaper.id}_${activeCaWallpaper.url.hashCode()}_${activeCaWallpaper.updatedAt}",
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.24f))
            )
        }
        Scaffold(
            containerColor = if (activeCaWallpaper != null) Color.Transparent else CaPalette.IvoryBg,
            topBar = {
                val caTheme = com.example.ui.components.PremiumHeaderThemes.CurrentAffairs
                com.example.ui.components.PremiumPastelHeaderSurface(
                    theme = caTheme,
                    modifier = Modifier.testTag("ca_home_top_bar")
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
                                .testTag("ca_home_back_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = caTheme.buttonBgColor,
                                border = BorderStroke(1.dp, caTheme.buttonBorderColor),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = caTheme.inkColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onHome,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ca_home_home_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = caTheme.buttonBgColor,
                                border = BorderStroke(1.dp, caTheme.buttonBorderColor),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = "Home",
                                        tint = caTheme.accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        // Properly positioned Monthly eyebrow + Current Affairs title — NO subtitle
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ca_home_header_title_block")
                        ) {
                            Text(
                                text = "MONTHLY",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.4.sp,
                                color = caTheme.accentColor,
                                maxLines = 1
                            )
                            Text(
                                text = "Current Affairs",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = caTheme.inkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ca_home_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Horizontal Monthly Selection Strip directly above Magazine Posters (Newest Month First -> Descending)
            if (liveEditions.isNotEmpty()) {
                item(key = "month_switcher_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("ca_month_selector_row"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        liveEditions.forEachIndexed { idx, edition ->
                            val isSelected = edition.id == selectedEdition?.id
                            Surface(
                                onClick = { onSelectEdition(edition) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) CaPalette.Emerald else CaPalette.CardWhite,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) CaPalette.EmeraldDeep else CaPalette.ChampagneBorder
                                ),
                                shadowElevation = if (isSelected) 3.dp else 1.dp,
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .testTag("ca_month_chip_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.EventAvailable else Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else CaPalette.ChampagneGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${edition.month} ${edition.year}",
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                        color = if (isSelected) Color.White else CaPalette.InkPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (adminCaCards.isNotEmpty()) {
                item(key = "admin_ca_uploaded_cards") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        adminCaCards.forEach { cardItem ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, CaPalette.ChampagneBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("student_ca_card_image_${cardItem.id}")
                            ) {
                                Column {
                                    com.example.ui.components.AppFhdImage(
                                        imageUrl = cardItem.imageUrl,
                                        contentDescription = cardItem.cardTitle,
                                        contentScale = ContentScale.Fit,
                                        preserveAspectRatio = true,
                                        cacheBustKey = "ca_card_${cardItem.id}_${cardRev}_${cardItem.imageUrl.hashCode()}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .background(Color(0xFFF8FAFC))
                                    )
                                    if (cardItem.cardTitle.isNotBlank()) {
                                        Text(
                                            text = cardItem.cardTitle,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CaPalette.InkPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Monthly Posters Showcase -> Opens Independent Monthly Poster Magazine
            if (config.showPosterSection && selectedEdition != null) {
                item(key = "monthly_posters_showcase") {
                    if (activePosters.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_monthly_posters_carousel")
                        ) {
                            itemsIndexed(activePosters, key = { _, p -> p.id }) { idx, poster ->
                                val cardWidth = if (activePosters.size == 1) 340.dp else 300.dp
                                MonthlyPosterCard(
                                    edition = selectedEdition,
                                    poster = poster,
                                    modifier = Modifier
                                        .widthIn(min = 280.dp, max = cardWidth)
                                        .fillParentMaxWidth(if (activePosters.size == 1) 1f else 0.88f)
                                        .testTag("ca_monthly_poster_card_$idx"),
                                    onClick = { onOpenPosterMagazine(selectedEdition, poster) }
                                )
                            }
                        }
                    } else if (CurrentAffairsDepartmentEngine.isMagazineVisibleToUsers(selectedEdition)) {
                        MonthlyPosterCard(
                            edition = selectedEdition,
                            poster = MonthlyPosterItem(
                                id = "mag-card-${selectedEdition.id}",
                                imageUrl = selectedEdition.magazine?.coverImageUrl ?: selectedEdition.cardImageUrl,
                                title = selectedEdition.magazine?.title?.ifBlank { "${selectedEdition.month} ${selectedEdition.year} Magazine" }
                                    ?: "${selectedEdition.month} ${selectedEdition.year} Edition",
                                caption = selectedEdition.magazine?.subtitle ?: selectedEdition.posterBannerText,
                                month = selectedEdition.month,
                                year = selectedEdition.year
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_monthly_poster_card_0"),
                            onClick = { onOpenPosterMagazine(selectedEdition, null) }
                        )
                    }
                }
            } else if (liveEditions.isEmpty() && latestArticles.isEmpty()) {
                item(key = "home_empty_editions") {
                    CaEmptyStateCard(
                        icon = Icons.Default.AutoStories,
                        title = "Monthly Editions Ready for Publishing",
                        message = "Monthly posters, magazines, articles, facts, practice MCQs, and PDFs published from the Admin Panel will appear here automatically.",
                        testTag = "ca_home_empty_state"
                    )
                }
            }

            // 4 Distinct Plain-Colour Luxury Pastel Feature Cards (Compact 2×2 Grid)
            val featureCards = buildList {
                if (config.showArticlesCard) {
                    add(
                        CaFeatureCardSpec(
                            tag = "ca_feature_articles",
                            title = "Articles",
                            meta = if (scopedArticlesCount > 0) "$scopedArticlesCount Published" else "Full Reader",
                            icon = Icons.Default.Article,
                            bg = CaPalette.MintBg,
                            border = CaPalette.MintBorder,
                            accent = CaPalette.EmeraldDeep,
                            onClick = { onOpenArticlesList(selectedMonthLabel) }
                        )
                    )
                }
                if (config.showImportantFactsCard) {
                    add(
                        CaFeatureCardSpec(
                            tag = "ca_feature_facts",
                            title = "Important Facts",
                            meta = if (factsCount > 0) "$factsCount Month Facts" else "Month-Wise",
                            icon = Icons.Default.FactCheck,
                            bg = CaPalette.PeachBg,
                            border = CaPalette.PeachBorder,
                            accent = CaPalette.PeachAccent,
                            onClick = { onOpenFactsList(selectedEdition?.id ?: "") }
                        )
                    )
                }
                if (config.showPracticeMcqsCard) {
                    add(
                        CaFeatureCardSpec(
                            tag = "ca_feature_mcqs",
                            title = "Practice MCQs",
                            meta = if (mcqSetsCount > 0) "$mcqSetsCount Practice Sets" else "Exam Sets",
                            icon = Icons.Default.Quiz,
                            bg = com.example.ui.theme.EntityColorScheme.Mcqs.softBg,
                            border = com.example.ui.theme.EntityColorScheme.Mcqs.border,
                            accent = com.example.ui.theme.EntityColorScheme.Mcqs.badgeBg,
                            useMcqSheetIcon = true,
                            onClick = { onOpenPracticeMcqs(selectedEdition?.id ?: "") }
                        )
                    )
                }
                if (config.showMonthlyPdfCard) {
                    add(
                        CaFeatureCardSpec(
                            tag = "ca_feature_monthly_pdf",
                            title = "Monthly PDF",
                            meta = if (hasMonthlyPdf) "Open Viewer" else "Independent PDF",
                            icon = Icons.Default.PictureAsPdf,
                            bg = CaPalette.BlushBg,
                            border = CaPalette.BlushBorder,
                            accent = CaPalette.BlushAccent,
                            onClick = onOpenMonthlyPdf
                        )
                    )
                }
            }

            if (featureCards.isNotEmpty()) {
                item(key = "feature_cards_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        featureCards.chunked(2).forEach { rowSpecs ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowSpecs.forEach { spec ->
                                    CaFeaturePastelCard(
                                        spec = spec,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowSpecs.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Quick Study Banner (when published)
            if (config.showQuickStudySection && hasQuickStudy) {
                item(key = "quick_study_banner") {
                    Surface(
                        onClick = { onOpenQuickStudy(selectedEdition?.id ?: "") },
                        shape = RoundedCornerShape(16.dp),
                        color = CaPalette.ChampagneBg,
                        border = BorderStroke(1.2.dp, CaPalette.ChampagneBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_quick_study_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CaPalette.ChampagneGold),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MenuBook,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Quick Study Revision",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CaPalette.InkPrimary
                                )
                                Text(
                                    text = "High-yield monthly executive summaries & rapid pointers",
                                    fontSize = 12.sp,
                                    color = CaPalette.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open Quick Study",
                                tint = CaPalette.ChampagneGold
                            )
                        }
                    }
                }
            }

            // Latest Articles (Dynamically up to 20 Published Articles + More Articles button)
            if (config.showLatestArticlesSection) {
                item(key = "latest_articles_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Latest Articles",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CaPalette.InkPrimary
                        )
                        if (latestArticles.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CaPalette.MintBg
                            ) {
                                Text(
                                    text = "Showing ${latestArticles.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CaPalette.EmeraldDeep,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (latestArticles.isEmpty()) {
                    item(key = "latest_articles_empty") {
                        CaEmptyStateCard(
                            icon = Icons.Default.Article,
                            title = "No Articles Published Yet",
                            message = "The latest 20 published Current Affairs articles will appear here dynamically.",
                            testTag = "ca_latest_articles_empty"
                        )
                    }
                } else {
                    itemsIndexed(latestArticles, key = { _, art -> "latest_${art.id}" }) { idx, article ->
                        CaArticleRowCard(
                            article = article,
                            onClick = { onOpenArticleDetail(article) },
                            modifier = Modifier.testTag("ca_latest_article_card_$idx")
                        )
                    }

                    item(key = "more_articles_button") {
                        OutlinedButton(
                            onClick = { onOpenArticlesList(selectedMonthLabel) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.3.dp, CaPalette.Emerald),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = CaPalette.MintBg,
                                contentColor = CaPalette.EmeraldDeep
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("ca_more_articles_button")
                        ) {
                            Text(
                                text = "More Articles",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }



            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
    }
}

private data class CaFeatureCardSpec(
    val tag: String,
    val title: String,
    val meta: String,
    val icon: ImageVector,
    val bg: Color,
    val border: Color,
    val accent: Color,
    val useMcqSheetIcon: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun CaFeaturePastelCard(
    spec: CaFeatureCardSpec,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = spec.onClick,
        shape = RoundedCornerShape(16.dp),
        color = spec.bg,
        border = BorderStroke(1.1.dp, spec.border),
        shadowElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 86.dp)
            .testTag(spec.tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                if (spec.useMcqSheetIcon) {
                    com.example.ui.components.PremiumMcqSheetIcon(
                        tint = spec.accent,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = spec.title,
                        tint = spec.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CaPalette.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = spec.meta,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = spec.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MonthlyPosterCard(
    edition: MonthlyCurrentAffairsModel,
    poster: MonthlyPosterItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = parseHexColor(poster.themeColorHex, CaPalette.Emerald)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = CaPalette.CardWhite,
        border = BorderStroke(1.2.dp, CaPalette.ChampagneBorder),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Column {
            if (poster.imageUrl.isNotBlank()) {
                com.example.ui.components.AppFhdImage(
                    imageUrl = poster.imageUrl,
                    contentDescription = poster.title.ifBlank { "${edition.month} ${edition.year} Poster" },
                    contentScale = ContentScale.Fit,
                    preserveAspectRatio = true,
                    cacheBustKey = "ca_poster_${poster.id}_${poster.imageUrl.hashCode()}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .background(Color(0xFFF8FAFC))
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                        .background(CaPalette.ChampagneBg)
                        .padding(16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = RoundedCornerShape(8.dp), color = accent) {
                            Text(
                                text = "${edition.month.uppercase()} ${edition.year} MAGAZINE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = poster.title.ifBlank { edition.title },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CaPalette.InkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CaPalette.CardWhite)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = poster.title.ifBlank { "${edition.month} ${edition.year} Poster Magazine" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CaPalette.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (poster.caption.isNotBlank()) {
                        Text(
                            text = poster.caption,
                            fontSize = 11.5.sp,
                            color = CaPalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CaPalette.MintBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Open",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CaPalette.EmeraldDeep
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = CaPalette.EmeraldDeep,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
