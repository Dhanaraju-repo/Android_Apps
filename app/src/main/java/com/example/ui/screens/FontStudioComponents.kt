package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.AppFontItem
import com.example.util.CategoryTypographyStyle
import com.example.util.FontCustomizationCategory
import com.example.util.TypographyStudioConfig
import com.example.util.TypographyStudioManager
import java.util.Locale

internal data class FontStudioTone(
    val fill: Color,
    val selectedFill: Color,
    val border: Color,
    val accent: Color
)

internal object FontStudioPalette {
    // Warm luxury canvas & bar (no pure white, no dark backgrounds)
    val ScreenCanvas = Color(0xFFF6EFE5)
    val TopBarSurface = Color(0xFFEFE3D3)
    val TopBarBorder = Color(0xFFD9C2A3)
    val SoftChipSurface = Color(0xFFFBF3E7)
    val SoftChipBorder = Color(0xFFD7C2A5)

    // Deep readable ink with high contrast across all plain pastel shades
    val InkPrimary = Color(0xFF211C26)
    val InkSecondary = Color(0xFF4F4557)
    val InkMuted = Color(0xFF675B70)

    // Distinct luxurious plain pastel tones
    val BlushPink = FontStudioTone(Color(0xFFFADEE7), Color(0xFFF3C3D3), Color(0xFFCE6A8A), Color(0xFF881B45))
    val Peach = FontStudioTone(Color(0xFFFCE2CE), Color(0xFFF7CCB0), Color(0xFFD68454), Color(0xFF8C3912))
    val Lavender = FontStudioTone(Color(0xFFEAE0F7), Color(0xFFD8C7F1), Color(0xFF967BC8), Color(0xFF4E2A84))
    val Champagne = FontStudioTone(Color(0xFFF5E6C8), Color(0xFFECD5A6), Color(0xFFC89F4E), Color(0xFF7B520B))
    val Coral = FontStudioTone(Color(0xFFFADDD6), Color(0xFFF4C3B7), Color(0xFFD57564), Color(0xFF922B21))
    val Sage = FontStudioTone(Color(0xFFDCEEE3), Color(0xFFC6E3D2), Color(0xFF5A9A77), Color(0xFF15563B))
    val DustyRose = FontStudioTone(Color(0xFFF3D9E0), Color(0xFFE7BECA), Color(0xFFBA6D83), Color(0xFF7C2741))
    val SoftTeal = FontStudioTone(Color(0xFFD6ECEB), Color(0xFFBCE0DE), Color(0xFF509793), Color(0xFF105452))
    val Buttercream = FontStudioTone(Color(0xFFFBF0CC), Color(0xFFF5E1A3), Color(0xFFCFA743), Color(0xFF7D590A))
    val PowderLilac = FontStudioTone(Color(0xFFE4E0F8), Color(0xFFD0C9F1), Color(0xFF847AC5), Color(0xFF3E3484))
    val ApricotMist = FontStudioTone(Color(0xFFFBE5D4), Color(0xFFF4CEB3), Color(0xFFD18655), Color(0xFF873D15))
    val MintDew = FontStudioTone(Color(0xFFD9F0E6), Color(0xFFBEE5D4), Color(0xFF4E9B7D), Color(0xFF115A41))
    val RoseQuartz = FontStudioTone(Color(0xFFF7DCE8), Color(0xFFEFC0D6), Color(0xFFC46894), Color(0xFF812051))
    val WarmAlmond = FontStudioTone(Color(0xFFF2E4D2), Color(0xFFE7D1B5), Color(0xFFC1A37D), Color(0xFF684A26))

    // 14 unique plain pastel tones — one dedicated shade per integrated font family
    val FontCardPalette14 = listOf(
        BlushPink,
        Peach,
        Lavender,
        Champagne,
        Coral,
        Sage,
        DustyRose,
        SoftTeal,
        Buttercream,
        PowderLilac,
        ApricotMist,
        MintDew,
        RoseQuartz,
        WarmAlmond
    )

    // 8 unique plain pastel tones — one dedicated shade per independent content category
    val CategoryCardPalette8 = mapOf(
        FontCustomizationCategory.SUBJECTS to BlushPink,
        FontCustomizationCategory.UNITS to Peach,
        FontCustomizationCategory.TOPICS to Lavender,
        FontCustomizationCategory.SETS to Champagne,
        FontCustomizationCategory.SUBTOPICS to SoftTeal,
        FontCustomizationCategory.QUESTIONS to Coral,
        FontCustomizationCategory.OPTIONS to Sage,
        FontCustomizationCategory.EXPLANATIONS to DustyRose
    )

    fun toneForCategory(category: FontCustomizationCategory): FontStudioTone =
        CategoryCardPalette8[category] ?: WarmAlmond

    fun iconForCategory(category: FontCustomizationCategory): ImageVector = when (category) {
        FontCustomizationCategory.SUBJECTS -> Icons.Default.MenuBook
        FontCustomizationCategory.UNITS -> Icons.Default.Layers
        FontCustomizationCategory.TOPICS -> Icons.Default.Topic
        FontCustomizationCategory.SETS -> Icons.Default.GridView
        FontCustomizationCategory.SUBTOPICS -> Icons.Default.Segment
        FontCustomizationCategory.QUESTIONS -> Icons.Default.FactCheck
        FontCustomizationCategory.OPTIONS -> Icons.Default.RadioButtonChecked
        FontCustomizationCategory.EXPLANATIONS -> Icons.Default.Lightbulb
    }
}

@Composable
internal fun CompactPresetModesCard(
    activeMode: String,
    overrideState: com.example.util.PreferenceOverrideState = com.example.util.PreferenceOverrideState.ADMIN_DEFAULT,
    onResetGlobalMode: () -> Unit = {},
    onSelectMode: (String, String) -> Unit
) {
    val containerTone = FontStudioPalette.WarmAlmond
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerTone.fill),
        border = BorderStroke(1.2.dp, containerTone.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("font_studio_preset_modes_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = containerTone.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Quick Reading Modes",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = FontStudioPalette.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    com.example.ui.components.PreferenceSourceBadge(
                        state = overrideState,
                        compact = true
                    )
                    if (overrideState.isUserCustom) {
                        Surface(
                            onClick = onResetGlobalMode,
                            shape = RoundedCornerShape(8.dp),
                            color = FontStudioPalette.Coral.fill,
                            border = BorderStroke(1.dp, FontStudioPalette.Coral.border),
                            modifier = Modifier.testTag("font_reset_reading_mode_admin_default")
                        ) {
                            Text(
                                text = "Reset",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = FontStudioPalette.Coral.accent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val modes = listOf(
                    Triple("STANDARD", "Standard", FontStudioPalette.SoftTeal),
                    Triple("PREMIUM_TYPOGRAPHY", "Premium", FontStudioPalette.Lavender),
                    Triple("READING_COMFORT", "Reading", FontStudioPalette.Sage)
                )
                modes.forEach { (modeId, label, modeTone) ->
                    val isSelected = activeMode == modeId
                    Surface(
                        onClick = { onSelectMode(modeId, label) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) modeTone.accent else modeTone.fill,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) modeTone.accent else modeTone.border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("font_mode_${modeId.lowercase(Locale.ROOT)}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.TextFormat,
                                contentDescription = label,
                                tint = if (isSelected) Color.White else modeTone.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else FontStudioPalette.InkPrimary,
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

private val FontStudioSyllabusCategories = listOf(
    FontCustomizationCategory.SUBJECTS,
    FontCustomizationCategory.UNITS,
    FontCustomizationCategory.TOPICS,
    FontCustomizationCategory.SETS,
    FontCustomizationCategory.SUBTOPICS
)

@Composable
internal fun CategorySelectorSection(
    config: TypographyStudioConfig,
    selectedCategory: FontCustomizationCategory,
    onSelectCategory: (FontCustomizationCategory) -> Unit
) {
    val visibleCategories = FontStudioSyllabusCategories
    val customizedCount = visibleCategories.count {
        TypographyStudioManager.customizedCategoryStyleOrNull(config, it) != null
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "1. Select Syllabus Category",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = FontStudioPalette.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FontStudioPalette.Lavender.fill,
                border = BorderStroke(1.dp, FontStudioPalette.Lavender.border)
            ) {
                Text(
                    text = if (customizedCount > 0) "$customizedCount / ${visibleCategories.size} Custom" else "${visibleCategories.size} Independent",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = FontStudioPalette.Lavender.accent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            visibleCategories.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    pair.forEach { category ->
                        val tone = FontStudioPalette.toneForCategory(category)
                        val style = TypographyStudioManager.effectiveCategoryStyle(config, category)
                        val isSelected = selectedCategory == category
                        val isCustom = style.isCustomized

                        Surface(
                            onClick = { onSelectCategory(category) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) tone.selectedFill else tone.fill,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) tone.accent else tone.border
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("font_category_${category.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 9.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) tone.accent else tone.accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = FontStudioPalette.iconForCategory(category),
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else tone.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = category.displayName,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = FontStudioPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isCustom) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(tone.accent)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${style.fontFamily} • ${if (isCustom) "My Custom" else "Admin Default"}",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tone.accent,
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

@Composable
internal fun CategoryLivePreviewCard(
    category: FontCustomizationCategory,
    style: CategoryTypographyStyle,
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit
) {
    val tone = FontStudioPalette.toneForCategory(category)
    val resolvedFamily = remember(style.fontFamily) {
        TypographyStudioManager.resolveFontFamily(style.fontFamily)
    }
    val resolvedWeight = remember(style.fontWeight) {
        TypographyStudioManager.resolveFontWeight(style.fontWeight)
    }
    val resolvedFontStyle = remember(style.isItalic) {
        TypographyStudioManager.resolveFontStyle(style.isItalic)
    }
    val sampleContent = remember(selectedLanguage) {
        TypographyStudioManager.getSampleContent(selectedLanguage)
    }
    val previewText = remember(category, selectedLanguage, sampleContent) {
        if (selectedLanguage == "English") {
            category.samplePreview
        } else {
            when (category) {
                FontCustomizationCategory.SUBJECTS,
                FontCustomizationCategory.UNITS,
                FontCustomizationCategory.TOPICS -> sampleContent.heading
                FontCustomizationCategory.SETS,
                FontCustomizationCategory.SUBTOPICS -> sampleContent.paragraph.take(64)
                FontCustomizationCategory.QUESTIONS -> sampleContent.mcqQuestion
                FontCustomizationCategory.OPTIONS -> sampleContent.optionB
                FontCustomizationCategory.EXPLANATIONS -> sampleContent.explanation
            }
        }
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = FontStudioPalette.Champagne.fill),
        border = BorderStroke(1.2.dp, FontStudioPalette.Champagne.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("font_studio_live_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        tint = FontStudioPalette.Champagne.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Live Preview • ${category.displayName}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = FontStudioPalette.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tone.accent
                ) {
                    Text(
                        text = style.fontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // Compact horizontal language preview switcher (2 rows x 3 chips — never wraps vertically)
            val langOptions = listOf("English", "Telugu", "Hindi", "Tamil", "Kannada", "Malayalam")
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                langOptions.chunked(3).forEach { rowLangs ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowLangs.forEach { lang ->
                            val isLangActive = selectedLanguage == lang
                            Surface(
                                onClick = { onSelectLanguage(lang) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isLangActive) FontStudioPalette.Champagne.accent else FontStudioPalette.SoftChipSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isLangActive) FontStudioPalette.Champagne.accent else FontStudioPalette.SoftChipBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = lang,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isLangActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isLangActive) Color.White else FontStudioPalette.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Preview Canvas Box (tinted with the active category's plain shade — never pure white)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(tone.fill)
                    .border(1.2.dp, tone.border, RoundedCornerShape(11.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = category.displayName.uppercase(Locale.ROOT),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tone.accent,
                            maxLines = 1
                        )
                        Text(
                            text = "${style.fontWeight}${if (style.isItalic) " Italic" else ""} • ${style.fontSizeSp.toInt()}sp",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = FontStudioPalette.InkSecondary,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = previewText,
                        fontFamily = resolvedFamily,
                        fontWeight = resolvedWeight,
                        fontStyle = resolvedFontStyle,
                        fontSize = style.fontSizeSp.sp,
                        letterSpacing = style.letterSpacingSp.sp,
                        lineHeight = (style.fontSizeSp * 1.38f).sp,
                        color = FontStudioPalette.InkPrimary
                    )
                }
            }
        }
    }
}

@Composable
internal fun IntegratedFontFamilyGridSection(
    selectedCategory: FontCustomizationCategory,
    activeFontName: String,
    onSelectFont: (AppFontItem) -> Unit
) {
    val fonts = TypographyStudioManager.availableFonts // Strictly all 14 integrated fonts
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("integrated_font_family_grid"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "2. Font Family (${selectedCategory.shortLabel})",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = FontStudioPalette.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FontStudioPalette.BlushPink.fill,
                border = BorderStroke(1.dp, FontStudioPalette.BlushPink.border)
            ) {
                Text(
                    text = "${fonts.size} Integrated",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = FontStudioPalette.BlushPink.accent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        // Compact, premium 2-column grid (7 rows x 2 columns) with unique plain background per font
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fonts.chunked(2).forEachIndexed { rowIdx, rowFonts ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowFonts.forEachIndexed { colIdx, fontItem ->
                        val globalIdx = rowIdx * 2 + colIdx
                        val cardTone = FontStudioPalette.FontCardPalette14[globalIdx % FontStudioPalette.FontCardPalette14.size]
                        val isSelected = activeFontName.equals(fontItem.displayName, ignoreCase = true)
                        val fontFamily = remember(fontItem.displayName) {
                            TypographyStudioManager.resolveFontFamily(fontItem.displayName)
                        }
                        val previewSample = remember(fontItem.id) {
                            TypographyStudioManager.getFontPreviewSample(fontItem)
                        }

                        Surface(
                            onClick = { onSelectFont(fontItem) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) cardTone.selectedFill else cardTone.fill,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) cardTone.accent else cardTone.border
                            ),
                            shadowElevation = if (isSelected) 3.dp else 0.5.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("font_grid_card_${fontItem.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = fontItem.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = FontStudioPalette.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(cardTone.accent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .border(1.3.dp, cardTone.border, CircleShape)
                                        )
                                    }
                                }

                                // Clear typography preview rendered in the actual integrated font family
                                Text(
                                    text = previewSample,
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp,
                                    color = cardTone.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = fontItem.category,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = FontStudioPalette.InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isSelected) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = cardTone.accent
                                        ) {
                                            Text(
                                                text = "Active",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (rowFonts.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun CategoryStyleControlsCard(
    category: FontCustomizationCategory,
    style: CategoryTypographyStyle,
    onUpdateWeight: (String) -> Unit,
    onToggleItalic: (Boolean) -> Unit,
    onUpdateSize: (Float) -> Unit,
    onUpdateLetterSpacing: (Float) -> Unit,
    onResetCategory: () -> Unit,
    onConfirmSave: () -> Unit
) {
    val cardTone = FontStudioPalette.Sage
    val catTone = FontStudioPalette.toneForCategory(category)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "3. Style Controls (${category.shortLabel})",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = FontStudioPalette.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = catTone.fill,
                border = BorderStroke(1.dp, catTone.border)
            ) {
                Text(
                    text = if (style.isCustomized) "Customized" else "Default",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = catTone.accent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = cardTone.fill),
            border = BorderStroke(1.2.dp, cardTone.border),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("font_style_controls_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Font Weight & Italic in 2 compact horizontal 3-column rows (no vertical text!)
                Text(
                    text = "Weight & Style",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = FontStudioPalette.InkPrimary,
                    maxLines = 1
                )

                val row1Weights = listOf("Light", "Regular", "Medium")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row1Weights.forEach { weightName ->
                        val isChosen = style.fontWeight.equals(weightName, ignoreCase = true)
                        Surface(
                            onClick = { onUpdateWeight(weightName) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (isChosen) cardTone.accent else FontStudioPalette.SoftChipSurface,
                            border = BorderStroke(1.dp, if (isChosen) cardTone.accent else cardTone.border),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = weightName,
                                    fontSize = 11.5.sp,
                                    fontWeight = TypographyStudioManager.resolveFontWeight(weightName),
                                    color = if (isChosen) Color.White else FontStudioPalette.InkPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("SemiBold", "Bold").forEach { weightName ->
                        val isChosen = style.fontWeight.equals(weightName, ignoreCase = true)
                        Surface(
                            onClick = { onUpdateWeight(weightName) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (isChosen) cardTone.accent else FontStudioPalette.SoftChipSurface,
                            border = BorderStroke(1.dp, if (isChosen) cardTone.accent else cardTone.border),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = weightName,
                                    fontSize = 11.5.sp,
                                    fontWeight = TypographyStudioManager.resolveFontWeight(weightName),
                                    color = if (isChosen) Color.White else FontStudioPalette.InkPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Independent Italic Style toggle
                    Surface(
                        onClick = { onToggleItalic(!style.isItalic) },
                        shape = RoundedCornerShape(9.dp),
                        color = if (style.isItalic) FontStudioPalette.Lavender.accent else FontStudioPalette.Lavender.fill,
                        border = BorderStroke(
                            1.dp,
                            if (style.isItalic) FontStudioPalette.Lavender.accent else FontStudioPalette.Lavender.border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("font_style_italic_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (style.isItalic) "Italic: On" else "Italic",
                                fontSize = 11.5.sp,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Bold,
                                color = if (style.isItalic) Color.White else FontStudioPalette.Lavender.accent,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Compact Font Size Control
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Font Size",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = FontStudioPalette.InkPrimary,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = { onUpdateSize((style.fontSizeSp - 1f).coerceIn(11f, 26f)) },
                                shape = CircleShape,
                                color = FontStudioPalette.SoftChipSurface,
                                border = BorderStroke(1.dp, cardTone.border),
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease size", tint = cardTone.accent, modifier = Modifier.size(15.dp))
                                }
                            }
                            Text(
                                text = "${style.fontSizeSp.toInt()} sp",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = cardTone.accent,
                                maxLines = 1
                            )
                            Surface(
                                onClick = { onUpdateSize((style.fontSizeSp + 1f).coerceIn(11f, 26f)) },
                                shape = CircleShape,
                                color = FontStudioPalette.SoftChipSurface,
                                border = BorderStroke(1.dp, cardTone.border),
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase size", tint = cardTone.accent, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                    Slider(
                        value = style.fontSizeSp.coerceIn(11f, 26f),
                        onValueChange = { onUpdateSize(it) },
                        valueRange = 11f..26f,
                        colors = SliderDefaults.colors(
                            thumbColor = cardTone.accent,
                            activeTrackColor = cardTone.accent,
                            inactiveTrackColor = cardTone.border.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Compact Letter Spacing Control
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Letter Spacing",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = FontStudioPalette.InkPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = String.format(Locale.US, "%.2f sp", style.letterSpacingSp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = cardTone.accent,
                            maxLines = 1
                        )
                    }
                    Slider(
                        value = style.letterSpacingSp.coerceIn(-0.2f, 1.2f),
                        onValueChange = { onUpdateLetterSpacing(it) },
                        valueRange = -0.2f..1.2f,
                        colors = SliderDefaults.colors(
                            thumbColor = cardTone.accent,
                            activeTrackColor = cardTone.accent,
                            inactiveTrackColor = cardTone.border.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Side-by-side compact Reset Category & Save buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onResetCategory,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, FontStudioPalette.Coral.border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = FontStudioPalette.Coral.fill,
                            contentColor = FontStudioPalette.Coral.accent
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("reset_category_font_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Admin Default",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onConfirmSave,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cardTone.accent,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("apply_category_font_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Apply ${category.shortLabel}",
                            fontSize = 12.sp,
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
