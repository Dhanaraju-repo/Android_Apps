package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.ui.theme.EntityColorPalette
import com.example.ui.theme.EntityColorScheme

/**
 * Renders the admin-uploaded image cleanly with graceful title fallback if network load fails.
 */
@Composable
fun UploadedEntityImageOnly(
    imageUrl: String?,
    contentDescription: String,
    cacheBustKey: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val rev = SampleData.subjectUpdateRevision.intValue
    AppFhdImage(
        imageUrl = imageUrl,
        imageRes = null,
        contentDescription = contentDescription,
        title = "",
        modifier = modifier.fillMaxSize(),
        contentScale = contentScale,
        preserveAspectRatio = false,
        cacheBustKey = "${cacheBustKey}_${rev}_${imageUrl.orEmpty().hashCode()}"
    )
}

/**
 * Renders an uploaded-image Subject, Unit, or Topic card with:
 * 1. Top enlarged edge-to-edge admin-uploaded image filling the full card width without gaps
 * 2. Bottom compact 40.dp statistics footer strip honoring Design Studio appearance colors
 */
@Composable
fun UploadedEntityCardLayout(
    imageUrl: String?,
    contentDescription: String,
    cacheBustKey: String,
    isLocked: Boolean,
    isDownloaded: Boolean = false,
    onDownloadClick: (() -> Unit)? = null,
    downloadContentDescription: String = "Download",
    statsFooterContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    appearance: com.example.model.CardTypeAppearanceConfig? = null,
    category: String = "SUBJECT"
) {
    val categoryPalette = EntityColorScheme.paletteForCategory(category)
    val footerBrush = remember(
        appearance?.useCustomBackground,
        appearance?.cardBackgroundColorHex,
        appearance?.cardGradientEndHex,
        appearance?.useCardGradient,
        appearance?.cardBackgroundOpacity,
        category
    ) {
        buildEntityAppearanceBrush(appearance, categoryPalette)
    }
    val statisticsBackgroundColor = appearance?.statisticsBackgroundColorHex
        ?.takeIf { it.isNotBlank() }
        ?.let { com.example.model.parseHexColor(it, Color.Transparent) }
    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SubjectCardDesignTokens.ImageHeight)
                .background(footerBrush)
        ) {
            UploadedEntityImageOnly(
                imageUrl = imageUrl,
                contentDescription = contentDescription,
                cacheBustKey = cacheBustKey,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
            UploadedImageCornerActionIcon(
                isLocked = isLocked,
                isDownloaded = isDownloaded,
                onDownloadClick = onDownloadClick,
                downloadContentDescription = downloadContentDescription,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SubjectCardDesignTokens.FooterHeight)
                .then(
                    if (statisticsBackgroundColor != null) {
                        Modifier.background(statisticsBackgroundColor)
                    } else {
                        Modifier.background(footerBrush)
                    }
                )
                .padding(horizontal = SubjectCardDesignTokens.FooterHorizontalPadding),
            contentAlignment = Alignment.Center
        ) {
            statsFooterContent()
        }
    }
}

/**
 * Resolves the background brush for Subject, Unit, and Topic cards from the Admin Design Studio's
 * [com.example.model.CardTypeAppearanceConfig], falling back to the default Subject palette only
 * when no custom appearance is configured.
 */
fun buildEntityAppearanceBrush(
    appearance: com.example.model.CardTypeAppearanceConfig?,
    fallbackPalette: com.example.ui.theme.EntityColorPalette = EntityColorScheme.Subjects
): Brush {
    if (appearance == null) {
        return Brush.horizontalGradient(
            colors = listOf(
                fallbackPalette.gradientEnd,
                fallbackPalette.primary,
                fallbackPalette.gradientStart
            )
        )
    }
    val isUntouchedDefault = !appearance.useCustomBackground &&
        (appearance.cardBackgroundColorHex.equals("#0F172A", ignoreCase = true) ||
            appearance.cardBackgroundColorHex.equals("#FFFFFF", ignoreCase = true)) &&
        !appearance.useCardGradient &&
        appearance.cardBackgroundOpacity >= 0.99f
    if (isUntouchedDefault) {
        return Brush.horizontalGradient(
            colors = listOf(
                fallbackPalette.gradientEnd,
                fallbackPalette.primary,
                fallbackPalette.gradientStart
            )
        )
    }
    val opacity = appearance.cardBackgroundOpacity.coerceIn(0.1f, 1f)
    val startColor = com.example.model.parseHexColor(
        appearance.cardBackgroundColorHex,
        fallbackPalette.primary
    ).copy(alpha = opacity)
    return if (appearance.useCardGradient) {
        val endColor = com.example.model.parseHexColor(
            appearance.cardGradientEndHex,
            fallbackPalette.gradientEnd
        ).copy(alpha = opacity)
        Brush.horizontalGradient(colors = listOf(startColor, endColor))
    } else {
        Brush.horizontalGradient(colors = listOf(startColor, startColor))
    }
}

/**
 * Returns true when a Topic Card should automatically use the premium soft-gradient cycle
 * (Peach, Mint Green, Lavender, Pastel Pink, Sky Blue) rather than a plain/white background.
 */
fun shouldUseTopicPastelGradient(
    appearance: com.example.model.CardTypeAppearanceConfig?,
    category: String
): Boolean {
    val normCategory = category.trim().uppercase()
    if (normCategory != "TOPIC" && normCategory != "TOPICS") return false
    if (appearance == null) return true
    if (appearance.backgroundImageUrl.trim().isNotBlank()) return false
    val bgHex = appearance.cardBackgroundColorHex.trim()
    val isBlankOrWhiteOrDefault = bgHex.isBlank() ||
        bgHex.equals("#FFFFFF", ignoreCase = true) ||
        bgHex.equals("#FFF", ignoreCase = true) ||
        bgHex.equals("#FFFFFFFF", ignoreCase = true) ||
        bgHex.equals("#FEFEFE", ignoreCase = true) ||
        bgHex.equals("#FDFDFD", ignoreCase = true) ||
        (!appearance.useCustomBackground && (
            bgHex.equals("#0F172A", ignoreCase = true) ||
                bgHex.equals("#FFFFFF", ignoreCase = true)
            ) && !appearance.useCardGradient)
    return isBlankOrWhiteOrDefault
}

/**
 * Adjusts title text styling for high-contrast legibility when a Topic Card uses a light
 * premium soft-gradient background (Peach, Mint Green, Lavender, Pastel Pink, Sky Blue).
 */
fun resolveTopicCardTitleAppearance(
    appearance: com.example.model.CardTypeAppearanceConfig,
    entityId: String,
    entityName: String
): com.example.model.CardTypeAppearanceConfig {
    if (!shouldUseTopicPastelGradient(appearance, "TOPIC")) return appearance
    val pastel = EntityColorScheme.topicPastelGradientPalette(entityId, entityName)
    val inkHex = String.format(
        "#%02X%02X%02X",
        (pastel.titleColor.red * 255).toInt().coerceIn(0, 255),
        (pastel.titleColor.green * 255).toInt().coerceIn(0, 255),
        (pastel.titleColor.blue * 255).toInt().coerceIn(0, 255)
    )
    return appearance.copy(
        fontColorHex = inkHex,
        titleBackgroundEnabled = false,
        shadowEnabled = false
    )
}

/**
 * Renders the Subject, Unit, or Topic container background when no per-entity uploaded image is present.
 * Display priority:
 * 1. Admin-selected premium gradient preset for this individual Subject/Unit/Topic (`selectedGradientThemeName`).
 * 2. Admin Design Studio custom background (when explicitly configured).
 * 3. Default Premium Gradient theme from the 10 authoritative presets (never blank/empty).
 */
@Composable
fun UniqueSolidEntityContainer(
    entityId: String,
    entityName: String,
    modifier: Modifier = Modifier,
    appearance: com.example.model.CardTypeAppearanceConfig? = null,
    category: String = "SUBJECT",
    selectedGradientThemeName: String? = null,
    defaultGradientIndex: Int = 0
) {
    val categoryPalette = EntityColorScheme.paletteForCategory(category)
    val explicitPreset = remember(selectedGradientThemeName) {
        com.example.util.ContentDesignStudioManager.findPremiumGradientPreset(selectedGradientThemeName)
    }
    val hasExplicitCustomStudioBg = appearance?.useCustomBackground == true &&
        appearance.cardBackgroundColorHex.isNotBlank()
    val resolvedDefaultPreset = remember(selectedGradientThemeName, entityId, defaultGradientIndex) {
        com.example.util.ContentDesignStudioManager.resolvePremiumGradientPreset(
            selectedThemeName = selectedGradientThemeName,
            fallbackSeed = entityId,
            defaultIndex = defaultGradientIndex
        )
    }
    val gradientBrush = remember(
        entityId,
        entityName,
        explicitPreset,
        hasExplicitCustomStudioBg,
        resolvedDefaultPreset,
        appearance?.cardBackgroundColorHex,
        appearance?.cardGradientEndHex,
        appearance?.useCardGradient,
        appearance?.cardBackgroundOpacity,
        category
    ) {
        when {
            explicitPreset != null -> {
                val startColor = com.example.model.parseHexColor(explicitPreset.startHex, Color(0xFF1D4ED8))
                val endColor = com.example.model.parseHexColor(explicitPreset.endHex, Color(0xFF3B82F6))
                Brush.linearGradient(
                    colors = listOf(startColor, endColor),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 650f)
                )
            }
            hasExplicitCustomStudioBg -> {
                buildEntityAppearanceBrush(appearance, categoryPalette)
            }
            else -> {
                val startColor = com.example.model.parseHexColor(resolvedDefaultPreset.startHex, Color(0xFF1D4ED8))
                val endColor = com.example.model.parseHexColor(resolvedDefaultPreset.endHex, Color(0xFF3B82F6))
                Brush.linearGradient(
                    colors = listOf(startColor, endColor),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 650f)
                )
            }
        }
    }
    Box(
        modifier = modifier.background(gradientBrush)
    ) {
        val categoryBgImage = if (explicitPreset == null) {
            appearance?.backgroundImageUrl?.trim().orEmpty()
        } else {
            ""
        }
        if (categoryBgImage.isNotBlank()) {
            AppFhdImage(
                imageUrl = categoryBgImage,
                contentDescription = entityName,
                contentScale = ContentScale.Crop,
                preserveAspectRatio = false,
                cacheBustKey = "entity_bg_${entityId}_${categoryBgImage.hashCode()}",
                modifier = Modifier.fillMaxSize()
            )
            // Keep title/stat overlays legible over custom category background images
            val overlayAlpha = (1f - (appearance?.cardBackgroundOpacity ?: 1f) * 0.65f).coerceIn(0.18f, 0.55f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = overlayAlpha))
            )
        }
    }
}

/**
 * Ensures crisp high-contrast white titles on rich premium gradient cards without unwanted text patches.
 */
fun resolveGradientCardTitleAppearance(
    appearance: com.example.model.CardTypeAppearanceConfig,
    hasUploadedImage: Boolean,
    selectedGradientThemeName: String?
): com.example.model.CardTypeAppearanceConfig {
    if (hasUploadedImage) return appearance
    val explicitPreset = com.example.util.ContentDesignStudioManager.findPremiumGradientPreset(selectedGradientThemeName)
    val usesRichGradient = explicitPreset != null ||
        !(appearance.useCustomBackground && appearance.cardBackgroundColorHex.isNotBlank())
    return if (usesRichGradient) {
        appearance.copy(
            fontColorHex = "#FFFFFF",
            titleBackgroundEnabled = false,
            shadowEnabled = false
        )
    } else {
        appearance
    }
}

/**
 * Small non-text icon indicator in the top-right corner of uploaded-image cards
 * so no text overlays uploaded images. Download icons are intentionally hidden.
 */
@Composable
fun UploadedImageCornerActionIcon(
    isLocked: Boolean,
    isDownloaded: Boolean,
    onDownloadClick: (() -> Unit)? = null,
    downloadContentDescription: String = "Download",
    modifier: Modifier = Modifier
) {
    if (isLocked) {
        PremiumCornerLockIcon(
            contentDescription = "Premium content locked",
            sizeDp = 28,
            iconSizeDp = 14,
            modifier = modifier
        )
    }
}

/**
 * Retained signature for backwards compatibility; Download icon is intentionally removed
 * across the app while loaded content remains automatically cached for offline reading.
 */
@Composable
fun PremiumEntityDownloadButton(
    isDownloaded: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    accentColor: Color = EntityColorScheme.Subjects.ink,
    borderColor: Color = EntityColorScheme.Subjects.primary.copy(alpha = 0.45f),
    modifier: Modifier = Modifier
) {
    // Download icon intentionally omitted per UI specification.
}

data class CompactDashboardStat(
    val label: String,
    val value: String,
    val color: Color,
    val icon: ImageVector? = null,
    val isMcq: Boolean = false
)

/**
 * Uniform, equal-dimension dashboard header (~20% enlarged to 104.dp)
 * for Subject, Unit, Topic, and Practice Set screens.
 */
@Composable
fun CompactEntityDashboardCard(
    title: String,
    subtitle: String? = null,
    palette: EntityColorPalette,
    borderColor: Color,
    cornerRadiusDp: Int = 16,
    borderThicknessDp: Float = 2f,
    stats: List<CompactDashboardStat>,
    dashboardTestTag: String,
    isDownloaded: Boolean = false,
    downloadContentDescription: String? = null,
    onDownloadClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadiusDp.coerceIn(10, 24).dp)
    val effectiveBorder = borderThicknessDp.coerceAtLeast(1.5f).dp
    val gradientBrush = remember(palette) {
        Brush.horizontalGradient(
            colors = listOf(palette.gradientEnd, palette.primary, palette.gradientStart)
        )
    }

    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(effectiveBorder, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(86.dp)
            .testTag(dashboardTestTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(gradientBrush)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (stats.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        stats.forEach { stat ->
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = Color.White.copy(alpha = 0.95f),
                                border = BorderStroke(1.dp, stat.color.copy(alpha = 0.45f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (stat.isMcq) {
                                        PremiumMcqSheetIcon(
                                            tint = stat.color,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = stat.icon ?: when {
                                                stat.label.contains("Unit", ignoreCase = true) -> Icons.Default.MenuBook
                                                stat.label.contains("Topic", ignoreCase = true) -> Icons.Default.Layers
                                                else -> Icons.Default.Category
                                            },
                                            contentDescription = null,
                                            tint = stat.color,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${stat.value} ${stat.label}",
                                        color = stat.color,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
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
}
