package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PdfCardAppearanceConfig
import com.example.model.PdfDocumentModel
import com.example.model.parsePdfCardColor
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.MontserratFontFamily
import com.example.ui.theme.OpenSansFontFamily
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.RobotoFontFamily

/**
 * Canonical Subject Card Design Tokens shared 1:1 between [HomeScreen] Subject Cards
 * and [SubjectStyledPdfCard]. Any change here keeps exact parity across both card types.
 */
object SubjectCardDesignTokens {
    const val IMAGE_HEIGHT_DP = 212
    const val FOOTER_HEIGHT_DP = 40
    const val TOTAL_HEIGHT_DP = IMAGE_HEIGHT_DP + FOOTER_HEIGHT_DP // 252.dp
    const val CORNER_RADIUS_DP = 18
    const val BORDER_WIDTH_DP = 2
    const val SHADOW_ELEVATION_DP = 6
    const val CARD_ELEVATION_DP = 4
    const val HEADER_HORIZONTAL_PADDING_DP = 12
    const val HEADER_VERTICAL_PADDING_DP = 10
    const val FOOTER_HORIZONTAL_PADDING_DP = 10
    const val GRID_ITEM_SPACING_DP = 12

    val ImageHeight = IMAGE_HEIGHT_DP.dp
    val FooterHeight = FOOTER_HEIGHT_DP.dp
    val TotalHeight = TOTAL_HEIGHT_DP.dp
    val CornerRadius = CORNER_RADIUS_DP.dp
    val BorderWidth = BORDER_WIDTH_DP.dp
    val ShadowElevation = SHADOW_ELEVATION_DP.dp
    val CardElevation = CARD_ELEVATION_DP.dp
    val HeaderHorizontalPadding = HEADER_HORIZONTAL_PADDING_DP.dp
    val HeaderVerticalPadding = HEADER_VERTICAL_PADDING_DP.dp
    val FooterHorizontalPadding = FOOTER_HORIZONTAL_PADDING_DP.dp
    val GridItemSpacing = GRID_ITEM_SPACING_DP.dp
}

fun resolvePdfCardFontFamily(fontName: String): FontFamily {
    return when (fontName.trim().lowercase()) {
        "cinzel" -> CinzelFontFamily
        "playfair display", "playfair" -> PlayfairDisplayFontFamily
        "montserrat" -> MontserratFontFamily
        "roboto" -> RobotoFontFamily
        "open sans", "opensans" -> OpenSansFontFamily
        "serif" -> FontFamily.Serif
        "sansserif", "sans-serif", "sans" -> FontFamily.SansSerif
        "monospace", "mono" -> FontFamily.Monospace
        else -> CinzelFontFamily
    }
}

fun resolvePdfCardFontWeight(weightName: String): FontWeight {
    return when (weightName.trim().uppercase()) {
        PdfCardAppearanceConfig.FONT_WEIGHT_NORMAL -> FontWeight.Normal
        PdfCardAppearanceConfig.FONT_WEIGHT_MEDIUM -> FontWeight.Medium
        PdfCardAppearanceConfig.FONT_WEIGHT_SEMIBOLD -> FontWeight.SemiBold
        PdfCardAppearanceConfig.FONT_WEIGHT_BOLD -> FontWeight.Bold
        else -> FontWeight.Black
    }
}

fun resolvePdfCardIcon(iconName: String): ImageVector {
    return when (iconName.trim()) {
        "MenuBook" -> Icons.Default.MenuBook
        "Description" -> Icons.Default.Description
        "AutoStories" -> Icons.Default.AutoStories
        "WorkspacePremium" -> Icons.Default.WorkspacePremium
        "LibraryBooks" -> Icons.Default.LibraryBooks
        else -> Icons.Default.PictureAsPdf
    }
}

/**
 * Reusable PDF Document Card matching the exact geometry, padding, aspect ratio,
 * corner radius, image height (150.dp), and footer strip height (56.dp) of Subject Cards.
 * Styled exclusively from per-app [PdfCardAppearanceConfig].
 */
@Composable
fun SubjectStyledPdfCard(
    pdfDoc: PdfDocumentModel,
    appearance: PdfCardAppearanceConfig,
    levelBadgeLabel: String = when {
        pdfDoc.isSubjectLevel -> "SUBJECT PDF"
        pdfDoc.isUnitLevel -> "UNIT PDF"
        else -> "TOPIC PDF"
    },
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLocked: Boolean = false
) {
    val cornerRadius = appearance.cornerRadiusDp.coerceIn(0, 32).dp
    val cardShape = RoundedCornerShape(cornerRadius)
    val cardElev = maxOf(
        appearance.cardElevationDp.coerceIn(0, 12),
        appearance.shadowElevationDp.coerceIn(0, 16)
    ).dp
    val borderWidth = appearance.borderThicknessDp.coerceIn(0f, 6f).dp

    val containerBg = remember(appearance.backgroundColorHex) {
        parsePdfCardColor(appearance.backgroundColorHex, Color(0xFF0F172A))
    }
    val imageContainerBg = remember(appearance.imageContainerBgHex) {
        parsePdfCardColor(appearance.imageContainerBgHex, Color(0xFF0B1120))
    }
    val footerBg = remember(appearance.footerBgColorHex) {
        parsePdfCardColor(appearance.footerBgColorHex, Color(0xFF0F172A))
    }
    val borderPrimary = remember(appearance.borderColorHex) {
        parsePdfCardColor(appearance.borderColorHex, Color(0xFFFFD700))
    }
    val borderSecondary = remember(appearance.borderSecondaryColorHex) {
        parsePdfCardColor(appearance.borderSecondaryColorHex, Color(0xFFF59E0B))
    }
    val gradientStart = remember(appearance.gradientStartHex) {
        parsePdfCardColor(appearance.gradientStartHex, Color.Black.copy(alpha = 0.60f))
    }
    val gradientEnd = remember(appearance.gradientEndHex) {
        parsePdfCardColor(appearance.gradientEndHex, Color.Black.copy(alpha = 0.45f))
    }
    val titleColor = remember(appearance.titleColorHex) {
        parsePdfCardColor(appearance.titleColorHex, Color.White)
    }
    val subtitleColor = remember(appearance.subtitleColorHex) {
        parsePdfCardColor(appearance.subtitleColorHex, Color(0xFFFDE68A))
    }
    val badgeBg = remember(appearance.badgeBgColorHex) {
        parsePdfCardColor(appearance.badgeBgColorHex, Color(0xFF2563EB))
    }
    val badgeText = remember(appearance.badgeTextColorHex) {
        parsePdfCardColor(appearance.badgeTextColorHex, Color.White)
    }

    val titleFontFamily = remember(appearance.fontFamily) {
        resolvePdfCardFontFamily(appearance.fontFamily)
    }
    val titleFontWeight = remember(appearance.titleFontWeight) {
        resolvePdfCardFontWeight(appearance.titleFontWeight)
    }
    val leadingIcon = remember(appearance.iconName) {
        resolvePdfCardIcon(appearance.iconName)
    }

    val isDashed = appearance.edgeStyle == PdfCardAppearanceConfig.EDGE_DASHED && appearance.borderThicknessDp > 0f
    val hasDoubleLine = appearance.edgeStyle == PdfCardAppearanceConfig.EDGE_DOUBLE_LINE && appearance.borderThicknessDp > 0f

    val borderBrush: Brush = remember(appearance.edgeStyle, borderPrimary, borderSecondary) {
        when (appearance.edgeStyle) {
            PdfCardAppearanceConfig.EDGE_SOLID,
            PdfCardAppearanceConfig.EDGE_DOUBLE_LINE,
            PdfCardAppearanceConfig.EDGE_DASHED -> SolidColor(borderPrimary)
            PdfCardAppearanceConfig.EDGE_GRADIENT -> Brush.linearGradient(
                colors = listOf(borderPrimary, borderSecondary, borderPrimary),
                start = Offset(0f, 0f),
                end = Offset(900f, 900f)
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    borderPrimary,
                    Color(0xFFFFFBEB),
                    borderSecondary,
                    borderPrimary,
                    Color(0xFFFEF3C7),
                    borderPrimary
                ),
                start = Offset(0f, 0f),
                end = Offset(1000f, 1000f)
            )
        }
    }

    val cardBorder = if (!isDashed && appearance.borderThicknessDp > 0f) {
        BorderStroke(borderWidth, borderBrush)
    } else null

    val resolvedContentScale = if (appearance.imageScaleMode.equals(PdfCardAppearanceConfig.SCALE_FIT, ignoreCase = true)) {
        ContentScale.Fit
    } else {
        ContentScale.Crop
    }
    val resolvedImageAlignment = when (appearance.imageAlignment.trim().uppercase()) {
        PdfCardAppearanceConfig.ALIGN_TOP -> Alignment.TopCenter
        PdfCardAppearanceConfig.ALIGN_BOTTOM -> Alignment.BottomCenter
        else -> Alignment.Center
    }
    val isCenteredHeader = appearance.contentAlignment.equals(PdfCardAppearanceConfig.TEXT_CENTER, ignoreCase = true)
    val effectiveBadgeText = when (appearance.badgeTag.trim().uppercase()) {
        PdfCardAppearanceConfig.BADGE_NONE -> null
        PdfCardAppearanceConfig.BADGE_NEW -> "NEW"
        PdfCardAppearanceConfig.BADGE_UPDATED -> "UPDATED"
        PdfCardAppearanceConfig.BADGE_PREMIUM -> "PREMIUM"
        else -> levelBadgeLabel
    }

    Card(
        shape = cardShape,
        modifier = modifier
            .fillMaxWidth()
            .testTag("pdf_card_${pdfDoc.id}")
            .clickable(onClick = onClick)
            .let { baseMod ->
                when {
                    isDashed -> {
                        baseMod.drawWithContent {
                            drawContent()
                            val strokePx = borderWidth.toPx()
                            if (strokePx > 0f) {
                                val radiusPx = cornerRadius.toPx()
                                val inset = strokePx / 2f
                                drawRoundRect(
                                    brush = borderBrush,
                                    topLeft = Offset(inset, inset),
                                    size = Size(size.width - strokePx, size.height - strokePx),
                                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                                    style = Stroke(
                                        width = strokePx,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), 0f)
                                    )
                                )
                            }
                        }
                    }
                    hasDoubleLine -> {
                        baseMod
                            .padding(1.dp)
                            .border(1.dp, borderSecondary.copy(alpha = 0.85f), cardShape)
                    }
                    else -> baseMod
                }
            },
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = cardElev),
        colors = CardDefaults.cardColors(containerColor = containerBg)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Image Area — Exact 150.dp height, full-bleed width matching Subject Cards
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SubjectCardDesignTokens.ImageHeight)
                    .background(imageContainerBg),
                contentAlignment = resolvedImageAlignment
            ) {
                val cleanArtwork = appearance.artworkUrl.trim()
                if (cleanArtwork.isNotBlank()) {
                    AppFhdImage(
                        imageUrl = cleanArtwork,
                        contentDescription = pdfDoc.title,
                        contentScale = resolvedContentScale,
                        alignment = resolvedImageAlignment,
                        cacheBustKey = appearance.artworkUpdatedAt.takeIf { it > 0L }?.toString(),
                        themeCategory = pdfDoc.title,
                        title = pdfDoc.title,
                        subtitle = pdfDoc.fileName,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SubjectCardDesignTokens.ImageHeight)
                    )
                } else {
                    // Rich decorative fallback banner respecting admin's background & secondary palette
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        imageContainerBg,
                                        containerBg,
                                        borderSecondary.copy(alpha = 0.28f)
                                    ),
                                    start = Offset(0f, 0f),
                                    end = Offset(900f, 600f)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = borderPrimary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, borderPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = leadingIcon,
                                    contentDescription = null,
                                    tint = borderPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }

                // Contrast gradient overlay matching Subject Cards with configurable direction
                if (appearance.useGradientOverlay) {
                    val midColor = gradientStart.copy(alpha = (gradientStart.alpha * 0.35f).coerceIn(0f, 1f))
                    val gradientBrush = when (appearance.gradientDirection.trim().uppercase()) {
                        PdfCardAppearanceConfig.GRADIENT_DIAGONAL -> Brush.linearGradient(
                            colors = listOf(gradientStart, midColor, gradientEnd),
                            start = Offset(0f, 0f),
                            end = Offset(900f, 600f)
                        )
                        PdfCardAppearanceConfig.GRADIENT_RADIAL -> Brush.radialGradient(
                            colors = listOf(midColor, gradientStart, gradientEnd)
                        )
                        else -> Brush.verticalGradient(
                            colors = listOf(gradientStart, midColor, gradientEnd)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .align(Alignment.TopCenter)
                            .background(gradientBrush)
                    )
                }

                // Top Row — Exact Subject Card Horizontal (12.dp) & Vertical (10.dp) Padding
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(
                            horizontal = SubjectCardDesignTokens.HeaderHorizontalPadding,
                            vertical = SubjectCardDesignTokens.HeaderVerticalPadding
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pdfDoc.title.uppercase(),
                        fontFamily = titleFontFamily,
                        fontWeight = titleFontWeight,
                        color = titleColor,
                        fontSize = appearance.titleFontSizeSp.coerceIn(11f, 20f).sp,
                        lineHeight = (appearance.titleFontSizeSp + 3.5f).sp,
                        textAlign = if (isCenteredHeader) TextAlign.Center else TextAlign.Start,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = if (effectiveBadgeText != null || isLocked) 8.dp else 0.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (effectiveBadgeText != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = badgeBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = leadingIcon,
                                        contentDescription = null,
                                        tint = badgeText,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = effectiveBadgeText,
                                        color = badgeText,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                        if (isLocked) {
                            PremiumCornerLockIcon(
                                contentDescription = "Premium PDF locked",
                                sizeDp = 26,
                                iconSizeDp = 14
                            )
                        }
                    }
                }
            }

            // 2. Footer Strip — Exact 40.dp compact height & 10.dp horizontal padding matching Subject Card footer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SubjectCardDesignTokens.FooterHeight)
                    .background(footerBg)
                    .padding(horizontal = SubjectCardDesignTokens.FooterHorizontalPadding),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(borderPrimary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = null,
                                tint = borderPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    pdfDoc.isSubjectLevel -> "Subject Study Material"
                                    pdfDoc.isUnitLevel -> "Unit Study Document"
                                    else -> "Topic Study Material"
                                },
                                color = titleColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                lineHeight = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${pdfDoc.fileName} • ${pdfDoc.formattedFileSize}",
                                color = subtitleColor,
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = "Read PDF",
                            color = badgeText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp)
                        )
                    }
                }
            }
        }
    }
}
