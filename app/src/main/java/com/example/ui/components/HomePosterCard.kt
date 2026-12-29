package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PosterBottomHeadlineModel
import com.example.model.PromotionalPosterModel
import com.example.ui.screens.resolvePosterFooterPalette
import kotlin.math.roundToInt

/**
 * Canonical design tokens for the top Home Screen Poster Card.
 * Mirrors [SubjectCardDesignTokens] layout and geometry at exactly 15% smaller scale (0.85x),
 * ensuring consistent visual rhythm with Subjects Cards in both User App and Admin Panel preview.
 */
object HomePosterDesignTokens {
    const val SCALE_FACTOR = 0.85f // Exactly 15% smaller than SubjectCardDesignTokens
    val IMAGE_HEIGHT_DP = (SubjectCardDesignTokens.IMAGE_HEIGHT_DP * SCALE_FACTOR).roundToInt()
    val FOOTER_HEIGHT_DP = (SubjectCardDesignTokens.FOOTER_HEIGHT_DP * SCALE_FACTOR).roundToInt()
    val TOTAL_HEIGHT_DP = IMAGE_HEIGHT_DP + FOOTER_HEIGHT_DP
    val CORNER_RADIUS_DP = (SubjectCardDesignTokens.CORNER_RADIUS_DP * SCALE_FACTOR).roundToInt() // 15.dp
    const val BORDER_WIDTH_DP = SubjectCardDesignTokens.BORDER_WIDTH_DP // 2.dp
    val SHADOW_ELEVATION_DP = (SubjectCardDesignTokens.SHADOW_ELEVATION_DP * SCALE_FACTOR).roundToInt() // 5.dp
    const val CARD_ELEVATION_DP = SubjectCardDesignTokens.CARD_ELEVATION_DP // 4.dp
    val FOOTER_HORIZONTAL_PADDING_DP = (SubjectCardDesignTokens.FOOTER_HORIZONTAL_PADDING_DP * SCALE_FACTOR).roundToInt() // 8.dp
    const val PILL_HEIGHT_DP = 26

    val ImageHeight = IMAGE_HEIGHT_DP.dp
    val FooterHeight = FOOTER_HEIGHT_DP.dp
    val TotalHeight = TOTAL_HEIGHT_DP.dp
    val CornerRadius = CORNER_RADIUS_DP.dp
    val BorderWidth = BORDER_WIDTH_DP.dp
    val ShadowElevation = SHADOW_ELEVATION_DP.dp
    val CardElevation = CARD_ELEVATION_DP.dp
    val FooterHorizontalPadding = FOOTER_HORIZONTAL_PADDING_DP.dp
    val PillHeight = PILL_HEIGHT_DP.dp
}

/**
 * Returns true if [destination] points to Mock Tests / Mock Test Series.
 * All Mock Test redirection buttons, links, and navigation actions are strictly excluded
 * from the top Home Screen poster.
 */
fun isMockTestPosterDestination(destination: String): Boolean {
    val norm = destination.trim().lowercase()
    if (norm.isBlank()) return false
    return norm == "mock_tests" ||
        norm == "mock" ||
        norm == "mocktest" ||
        norm == "mock-test" ||
        norm == "mock_test" ||
        norm == "mock_test_series" ||
        norm == "mock_test_generator" ||
        norm == "available_mock_tests" ||
        norm == "test_series" ||
        norm.contains("mock") ||
        norm.contains("test_series") ||
        norm.contains("marathon")
}

/**
 * Returns the primary destination for a Home Screen poster only if it is valid and NOT a Mock Test route.
 */
fun resolveAllowedPrimaryPosterDestination(poster: PromotionalPosterModel): String? {
    val clean = poster.destinationPage.trim()
    if (clean.isBlank() || isMockTestPosterDestination(clean)) return null
    return clean
}

/**
 * Filters bottom poster headlines to enabled, non-blank items whose destination is NOT a Mock Test route.
 */
fun filterAllowedPosterHeadlines(
    headlines: List<PosterBottomHeadlineModel>
): List<PosterBottomHeadlineModel> {
    return headlines
        .filter { it.isEnabled && it.text.isNotBlank() && !isMockTestPosterDestination(it.destination) }
        .sortedBy { it.order }
}

data class HomePosterRedirectionOption(
    val id: String,
    val label: String,
    val destination: String,
    val icon: ImageVector,
    val accentColor: Color,
    val isPrimary: Boolean = false
)

/**
 * Builds the non-Mock-Test redirection options displayed in the bottom Subjects-Statistics-style strip.
 */
fun buildPosterRedirectionOptions(poster: PromotionalPosterModel): List<HomePosterRedirectionOption> {
    val result = mutableListOf<HomePosterRedirectionOption>()
    val seenKeys = mutableSetOf<String>()

    val primaryDest = resolveAllowedPrimaryPosterDestination(poster)
    if (poster.showFooterButton && primaryDest != null) {
        val label = poster.ctaText.trim().ifBlank { resolveDefaultPosterCtaLabel(primaryDest) }
        val dedupeKey = "${primaryDest.lowercase()}|${label.lowercase()}"
        seenKeys.add(dedupeKey)
        result.add(
            HomePosterRedirectionOption(
                id = "primary_${poster.id}",
                label = label,
                destination = primaryDest,
                icon = resolvePosterDestinationIcon(primaryDest),
                accentColor = resolvePosterDestinationAccentColor(primaryDest),
                isPrimary = true
            )
        )
    }

    if (poster.showBottomHeadlines) {
        filterAllowedPosterHeadlines(poster.bottomHeadlines).forEach { headline ->
            val dest = headline.destination.trim()
            val label = headline.text.trim()
            val dedupeKey = "${dest.lowercase()}|${label.lowercase()}"
            if (seenKeys.add(dedupeKey)) {
                result.add(
                    HomePosterRedirectionOption(
                        id = headline.id,
                        label = label,
                        destination = dest,
                        icon = resolvePosterHeadlineIcon(headline.iconName, dest),
                        accentColor = posterColorFromHex(
                            headline.iconColorHex,
                            resolvePosterDestinationAccentColor(dest)
                        ),
                        isPrimary = false
                    )
                )
            }
        }
    }

    return result
}

private fun resolveDefaultPosterCtaLabel(destination: String): String {
    val norm = destination.trim().lowercase()
    return when {
        norm.contains("sub") || norm.contains("plan") || norm.contains("offer") -> "Explore Plans"
        norm.contains("daily") || norm.contains("quiz") -> "Daily Quiz"
        norm.contains("current") || norm.contains("affair") -> "Current Affairs"
        norm.contains("perform") || norm.contains("analytic") -> "Performance"
        norm.contains("profile") || norm.contains("account") -> "Profile"
        else -> "Open Now"
    }
}

private fun resolvePosterDestinationIcon(destination: String): ImageVector {
    val norm = destination.trim().lowercase()
    return when {
        norm.contains("sub") || norm.contains("plan") || norm.contains("offer") -> Icons.Default.WorkspacePremium
        norm.contains("daily") || norm.contains("quiz") -> Icons.Default.Bolt
        norm.contains("current") || norm.contains("affair") -> Icons.AutoMirrored.Filled.Article
        norm.contains("perform") || norm.contains("analytic") -> Icons.Default.Analytics
        norm.contains("profile") || norm.contains("account") -> Icons.Default.Person
        else -> Icons.Default.MenuBook
    }
}

private fun resolvePosterDestinationAccentColor(destination: String): Color {
    val norm = destination.trim().lowercase()
    return when {
        norm.contains("sub") || norm.contains("plan") || norm.contains("offer") -> Color(0xFFB45309) // Royal Amber Gold
        norm.contains("daily") || norm.contains("quiz") -> Color(0xFF047857) // Deep Emerald
        norm.contains("current") || norm.contains("affair") -> Color(0xFF7C3AED) // Royal Violet
        norm.contains("perform") || norm.contains("analytic") -> Color(0xFF0F766E) // Deep Teal
        norm.contains("profile") || norm.contains("account") -> Color(0xFF334155) // Slate
        else -> Color(0xFF1D4ED8) // Royal Cobalt Blue
    }
}

private fun resolvePosterHeadlineIcon(iconName: String, destination: String): ImageVector {
    return when (iconName.trim().lowercase()) {
        "trendingup", "trending", "trend" -> Icons.Default.TrendingUp
        "campaign", "announcement", "notice" -> Icons.Default.Campaign
        "localfiredepartment", "fire", "hot" -> Icons.Default.LocalFireDepartment
        "autoawesome", "sparkle", "star" -> Icons.Default.AutoAwesome
        "workspacepremium", "premium", "crown" -> Icons.Default.WorkspacePremium
        "menubook", "book", "syllabus" -> Icons.Default.MenuBook
        "notifications", "bell", "alert" -> Icons.Default.Notifications
        "article", "news", "current_affairs" -> Icons.AutoMirrored.Filled.Article
        "school", "grad" -> Icons.Default.School
        "lightbulb", "tip" -> Icons.Default.Lightbulb
        "checkcircle", "verified" -> Icons.Default.CheckCircle
        else -> resolvePosterDestinationIcon(destination)
    }
}

/**
 * Unified Home Screen Poster Card shared 1:1 between User App ([com.example.ui.screens.HomeScreen])
 * and Admin Panel Live Preview ([com.example.ui.screens.AdminPosterManagement]).
 *
 * Design rules:
 * - Mirrors the Subjects Card layout & premium gold-bordered aesthetic at 15% smaller scale
 *   ([HomePosterDesignTokens]: 180.dp image + 34.dp base footer = 214.dp vs 252.dp Subjects Card).
 * - Top image area is edge-to-edge (`ContentScale.Crop`, zero side gaps) and completely separate
 *   from the bottom title & navigation area.
 * - Bottom area renders the poster title and all non-Mock-Test redirection options using luminous
 *   rounded pills modeled directly after the Subjects Statistics Cards area ([ExactCardStatBox]).
 * - Strictly removes all Mock Test redirection buttons, links, and tap navigation.
 */
@Composable
fun HomeScreenPosterCard(
    poster: PromotionalPosterModel,
    modifier: Modifier = Modifier,
    onPosterClick: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(HomePosterDesignTokens.CornerRadius)
    val primaryDestination = remember(poster.id, poster.destinationPage) {
        resolveAllowedPrimaryPosterDestination(poster)
    }
    val redirectionOptions = remember(
        poster.id,
        poster.destinationPage,
        poster.ctaText,
        poster.showFooterButton,
        poster.showBottomHeadlines,
        poster.bottomHeadlines
    ) {
        buildPosterRedirectionOptions(poster)
    }
    val resolvedPalette = remember(
        poster.footerBackgroundColorHex,
        poster.footerGradientEndColorHex,
        poster.footerGradientEnabled,
        poster.footerTextColorHex,
        poster.footerAccentColorHex,
        poster.footerButtonTextColorHex,
        poster.footerBackgroundOpacity
    ) {
        resolvePosterFooterPalette(poster)
    }

    val footerBackground = when {
        !poster.footerBackgroundEnabled -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
        resolvedPalette.useGradient -> Brush.horizontalGradient(listOf(resolvedPalette.startColor, resolvedPalette.endColor))
        else -> Brush.horizontalGradient(listOf(resolvedPalette.startColor, resolvedPalette.startColor))
    }
    val footerLabelVisible = poster.showFooterLabel && poster.posterType.isNotBlank()
    val footerTitleVisible = poster.showFooterTitle && poster.title.isNotBlank()
    val footerDescription = listOf(poster.promotionalText, poster.offerDetails)
        .filter { it.isNotBlank() }
        .joinToString(" • ")
    val footerDescriptionVisible = poster.showFooterDescription && footerDescription.isNotBlank()
    val isSelfContainedImage = poster.imageUrl.contains("cropped_poster_only") || poster.imageUrl == "cropped_poster_only"
    val showBottomPanel = !isSelfContainedImage && (
        (poster.showFooter && (footerLabelVisible || footerTitleVisible || footerDescriptionVisible)) ||
            redirectionOptions.isNotEmpty()
        )

    val goldBorderBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFD700),
                Color(0xFFFFFBEB),
                Color(0xFFF59E0B),
                Color(0xFFD4AF37),
                Color(0xFFFEF3C7),
                Color(0xFFFFD700)
            ),
            start = Offset(0f, 0f),
            end = Offset(1000f, 1000f)
        )
    }

    Card(
        shape = cardShape,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(
                elevation = HomePosterDesignTokens.ShadowElevation,
                shape = cardShape,
                ambientColor = Color(0x330F172A),
                spotColor = Color(0x3D000000)
            )
            .testTag("home_poster_card_${poster.id}")
            .semantics {
                contentDescription = poster.title.ifBlank { "Promotional Poster" }
            }
            .then(
                if (primaryDestination != null) {
                    Modifier.clickable(role = Role.Button) {
                        onPosterClick(primaryDestination)
                    }
                } else {
                    Modifier
                }
            ),
        border = BorderStroke(HomePosterDesignTokens.BorderWidth, goldBorderBrush),
        elevation = CardDefaults.cardElevation(defaultElevation = HomePosterDesignTokens.CardElevation),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
        ) {
            // 1. TOP EDGE-TO-EDGE IMAGE AREA (15% smaller than Subjects Card: 180.dp vs 212.dp)
            // Strictly separate from the bottom title and redirection area — zero overlaid clutter.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomePosterDesignTokens.ImageHeight)
                    .testTag("home_poster_image_area_${poster.id}")
            ) {
                PosterFhdCardImage(
                    poster = poster,
                    contentScale = ContentScale.Crop,
                    useFixedContainerSize = true,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // 2. BOTTOM TITLE & REDIRECTION AREA (Subjects Statistics Cards area style)
            if (showBottomPanel) {
                // Crisp metallic gold separator keeping image and footer clearly distinct
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFFD4AF37).copy(alpha = 0.25f),
                                    Color(0xFFFDE68A).copy(alpha = 0.85f),
                                    Color(0xFFD4AF37).copy(alpha = 0.25f)
                                )
                            )
                        )
                )

                val footerCornerShape = RoundedCornerShape(
                    bottomStart = HomePosterDesignTokens.CornerRadius,
                    bottomEnd = HomePosterDesignTokens.CornerRadius
                )
                val isSingleLineFooter = redirectionOptions.size <= 1 && !footerDescriptionVisible

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = HomePosterDesignTokens.FooterHeight)
                        .background(footerBackground)
                        .then(
                            if (poster.footerBorderThicknessDp > 0.0) {
                                Modifier.border(
                                    poster.footerBorderThicknessDp.toFloat().coerceIn(0f, 6f).dp,
                                    posterColorFromHex(poster.footerBorderColorHex, Color(0xFFD4AF37)),
                                    footerCornerShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(
                            horizontal = HomePosterDesignTokens.FooterHorizontalPadding,
                            vertical = if (isSingleLineFooter) 4.dp else 6.dp
                        )
                        .testTag("home_poster_footer_area_${poster.id}"),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isSingleLineFooter) {
                        // Ultra-compact Subjects-Card-parity bottom strip (total height = 214.dp, 85% of 252.dp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (footerLabelVisible && !footerTitleVisible) {
                                    PosterCompactCategoryBadge(
                                        text = poster.posterType,
                                        bgColor = resolvedPalette.accentColor,
                                        textColor = resolvedPalette.buttonTextColor
                                    )
                                }
                                if (footerTitleVisible) {
                                    Text(
                                        text = poster.title,
                                        color = when (resolvedPalette.textColor) {
                                            Color.Black, Color(0xFF000000), Color(0xFF0F172A), Color(0xFF111827) ->
                                                Color(0xFF5B21B6)
                                            else -> resolvedPalette.textColor
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            redirectionOptions.firstOrNull()?.let { option ->
                                PosterRedirectionStatPill(
                                    option = option,
                                    onClick = { onPosterClick(option.destination) },
                                    modifier = Modifier.testTag("home_poster_redirect_pill_${option.id}")
                                )
                            }
                        }
                    } else {
                        // Title + optional category badge + optional subtitle row
                        if (footerTitleVisible || footerLabelVisible) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (footerLabelVisible) {
                                    PosterCompactCategoryBadge(
                                        text = poster.posterType,
                                        bgColor = resolvedPalette.accentColor,
                                        textColor = resolvedPalette.buttonTextColor
                                    )
                                }
                                if (footerTitleVisible) {
                                    Text(
                                        text = poster.title,
                                        color = when (resolvedPalette.textColor) {
                                            Color.Black, Color(0xFF000000), Color(0xFF0F172A), Color(0xFF111827) ->
                                                Color(0xFF5B21B6)
                                            else -> resolvedPalette.textColor
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        if (footerDescriptionVisible) {
                            Text(
                                text = footerDescription,
                                color = resolvedPalette.textColor.copy(alpha = 0.88f),
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Subjects Statistics Cards–style redirection pills row
                        if (redirectionOptions.isNotEmpty()) {
                            PosterRedirectionStatsStrip(
                                options = redirectionOptions,
                                onOptionClick = onPosterClick
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterCompactCategoryBadge(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor
    ) {
        Text(
            text = text.uppercase(),
            color = textColor,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * Renders poster redirection options following the exact visual language of the
 * Subjects Statistics Cards area ([ExactCardCountRow] + [ExactCardStatBox]).
 */
@Composable
private fun PosterRedirectionStatsStrip(
    options: List<HomePosterRedirectionOption>,
    onOptionClick: (String) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val useEqualGrid = options.size in 1..3 && maxWidth >= 260.dp
        if (useEqualGrid) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEach { option ->
                    PosterRedirectionStatPill(
                        option = option,
                        onClick = { onOptionClick(option.destination) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_poster_redirect_pill_${option.id}")
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEach { option ->
                    PosterRedirectionStatPill(
                        option = option,
                        onClick = { onOptionClick(option.destination) },
                        modifier = Modifier.testTag("home_poster_redirect_pill_${option.id}")
                    )
                }
            }
        }
    }
}

/**
 * Luminous rounded pill chip matching [ExactCardStatBox] from Subjects Statistics Cards area.
 */
@Composable
private fun PosterRedirectionStatPill(
    option: HomePosterRedirectionOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, option.accentColor.copy(alpha = 0.55f)),
        shadowElevation = 1.dp,
        modifier = modifier
            .height(HomePosterDesignTokens.PillHeight)
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = option.icon,
                contentDescription = null,
                tint = option.accentColor,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = option.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp
                ),
                color = option.accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = option.accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(10.dp)
            )
        }
    }
}
