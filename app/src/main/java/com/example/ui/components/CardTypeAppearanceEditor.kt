package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CardTypeAppearanceConfig
import com.example.util.FontCustomizationCategory
import com.example.util.TypographyStudioManager
import kotlin.math.abs

@Composable
fun CardTypeAppearanceEditor(
    selectedType: String,
    appearance: CardTypeAppearanceConfig,
    onSelectedType: (String) -> Unit,
    onAppearanceChanged: (CardTypeAppearanceConfig) -> Unit,
    onCopyToAllTypes: (() -> Unit)? = null,
    onResetSelectedType: (() -> Unit)? = null,
    title: String = "Subjects, Units & Topics Card Design Studio",
    typeOptions: List<String> = listOf("SUBJECT", "UNIT", "TOPIC")
) {
    AdminCardDesignStudio(
        selectedType = selectedType,
        appearance = appearance,
        onSelectedType = onSelectedType,
        onAppearanceChanged = onAppearanceChanged,
        onCopyToAllTypes = onCopyToAllTypes,
        onResetSelectedType = onResetSelectedType,
        title = title,
        typeOptions = typeOptions
    )
}

@Composable
fun CardTitleBadge(
    text: String,
    appearance: CardTypeAppearanceConfig,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    maxLines: Int = 2,
    typographyCategory: FontCustomizationCategory? = null,
    allowTextShadow: Boolean = true,
    overrideFontSizeSp: Float = 0f
) {
    val typographyConfig by TypographyStudioManager.config.collectAsState()
    val customCategoryStyle = remember(typographyConfig, typographyCategory) {
        typographyCategory?.let { TypographyStudioManager.customizedCategoryStyleOrNull(typographyConfig, it) }
    }

    // Unified clean card layout (matching Ancient History Unit card):
    // Remove extra background boxes, gradients, borders, highlights, and shadows behind
    // Subject, Unit, Topic, Sets, and Subtopics names while preserving all card & ink colours.
    val isCleanCardCategory = typographyCategory == FontCustomizationCategory.SETS ||
        typographyCategory == FontCustomizationCategory.SUBTOPICS ||
        typographyCategory == FontCustomizationCategory.SUBJECTS ||
        typographyCategory == FontCustomizationCategory.UNITS ||
        typographyCategory == FontCustomizationCategory.TOPICS
    val isShadowRestrictedCategory = isCleanCardCategory
    val effectiveTitleBackgroundEnabled = appearance.titleBackgroundEnabled && !isCleanCardCategory
    val effectiveShadowAllowed = allowTextShadow && !isCleanCardCategory

    val styleKey = appearance.titleBackgroundStyle.uppercase()
    val effectiveRadiusDp = when (styleKey) {
        "PILL_RIBBON" -> appearance.titleCornerRadiusDp.coerceAtLeast(20)
        "UNDERLINE_ACCENT" -> appearance.titleCornerRadiusDp.coerceAtMost(8)
        else -> appearance.titleCornerRadiusDp.coerceIn(0, 28)
    }
    val shape = RoundedCornerShape(effectiveRadiusDp.dp)

    val rawTitleBgColor = parseAppearanceColor(appearance.titleBackgroundColorHex, Color.Black)
    val effectiveTitleBgAlpha = when (styleKey) {
        "SOFT_GLASS" -> (appearance.titleBackgroundOpacity.coerceIn(0f, 1f) * 0.72f).coerceIn(0.12f, 0.85f)
        "OUTLINED_TAG" -> (appearance.titleBackgroundOpacity.coerceIn(0f, 1f) * 0.35f).coerceIn(0.08f, 0.5f)
        "UNDERLINE_ACCENT" -> (appearance.titleBackgroundOpacity.coerceIn(0f, 1f) * 0.65f).coerceIn(0.1f, 0.85f)
        else -> appearance.titleBackgroundOpacity.coerceIn(0f, 1f)
    }
    val backgroundColor = rawTitleBgColor.copy(alpha = effectiveTitleBgAlpha)

    val fontFamily = customCategoryStyle?.let {
        TypographyStudioManager.resolveFontFamily(it.fontFamily)
    } ?: resolveCardTitleFontFamily(appearance.fontFamily)

    val fontWeight = customCategoryStyle?.let {
        TypographyStudioManager.resolveFontWeight(it.fontWeight)
    } ?: when (appearance.fontWeight.uppercase()) {
        "MEDIUM" -> FontWeight.Medium
        "SEMIBOLD" -> FontWeight.SemiBold
        "BLACK", "EXTRABOLD" -> FontWeight.Black
        "BOLD" -> FontWeight.Bold
        else -> if (appearance.isBold) FontWeight.Bold else FontWeight.Normal
    }

    val resolvedFontStyle = customCategoryStyle?.let {
        TypographyStudioManager.resolveFontStyle(it.isItalic)
    } ?: if (appearance.isItalic) FontStyle.Italic else FontStyle.Normal

    val resolvedFontSizeSp = if (overrideFontSizeSp > 0f) {
        overrideFontSizeSp.coerceIn(12f, 32f)
    } else {
        customCategoryStyle?.fontSizeSp ?: appearance.fontSizeSp.coerceIn(10f, 34f)
    }
    val resolvedLetterSpacingSp = customCategoryStyle?.letterSpacingSp ?: appearance.letterSpacingSp
    val resolvedLineHeightSp = (resolvedFontSizeSp * appearance.lineHeightMultiplier.coerceIn(1.0f, 1.8f)).sp

    val textAlign = when (appearance.textAlignment.uppercase()) {
        "CENTER" -> TextAlign.Center
        "END", "RIGHT" -> TextAlign.End
        else -> TextAlign.Start
    }
    val titleAlignment = when (appearance.titlePosition.uppercase()) {
        "CENTER" -> Alignment.Center
        "END", "RIGHT" -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    // Apply requested text casing style for Subjects/Units/Topics (leave Sets/Subtopics exact)
    val displayText = if (isShadowRestrictedCategory) {
        text
    } else {
        when (appearance.textCaseStyle.uppercase()) {
            "UPPERCASE" -> text.uppercase()
            "TITLE_CASE" -> text.lowercase().split(" ").joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            else -> text
        }
    }

    // Text colour with optional smart readability contrast boost
    val configuredTextColor = parseAppearanceColor(appearance.fontColorHex, Color.White)
    val resolvedTextColor = if (appearance.autoContrastEnabled) {
        val referenceBg = if (effectiveTitleBackgroundEnabled) rawTitleBgColor else parseAppearanceColor(appearance.cardBackgroundColorHex, Color(0xFF0F172A))
        val contrastDiff = abs(configuredTextColor.luminance() - referenceBg.luminance())
        if (contrastDiff < 0.35f) {
            if (referenceBg.luminance() > 0.45f) Color(0xFF0F172A) else Color(0xFFFFFDF7)
        } else {
            configuredTextColor
        }
    } else {
        configuredTextColor
    }

    // Text shadow strictly gated: NEVER applied to Sets or Subtopics, and completely removed when shadowEnabled is false.
    val shadowColor = parseAppearanceColor(appearance.shadowColorHex, Color.Black)
        .copy(alpha = appearance.shadowOpacity.coerceIn(0f, 1f))
    val textShadow: Shadow? = if (effectiveShadowAllowed && appearance.shadowEnabled) {
        Shadow(
            color = shadowColor,
            offset = Offset(appearance.shadowOffsetXDp.coerceIn(-6f, 6f), appearance.shadowOffsetYDp.coerceIn(-6f, 6f)),
            blurRadius = (appearance.shadowBlurDp.coerceIn(0, 24) * 1.5f)
        )
    } else {
        null
    }

    // Inline text highlight colour behind characters (disabled for Sets/Subtopics only)
    val inlineTextBg = if (!isShadowRestrictedCategory && appearance.textHighlightEnabled) {
        parseAppearanceColor(appearance.textHighlightColorHex, Color(0xFFFEF3C7))
            .copy(alpha = appearance.textHighlightOpacity.coerceIn(0f, 1f))
    } else {
        Color.Unspecified
    }

    // Title area backdrop shadow (disabled for Sets/Subtopics, clean Subject/Unit/Topic titles, and whenever toggle is off)
    val titleBackdropShadowModifier = if (
        effectiveShadowAllowed &&
        effectiveTitleBackgroundEnabled &&
        appearance.titleBackgroundShadowEnabled &&
        appearance.titleBackgroundShadowBlurDp > 0
    ) {
        val backdropShadowColor = parseAppearanceColor(
            appearance.titleBackgroundShadowColorHex,
            Color(0xFF0F172A)
        ).copy(alpha = appearance.titleBackgroundShadowIntensity.coerceIn(0f, 1f))
        Modifier.shadow(
            elevation = appearance.titleBackgroundShadowBlurDp.coerceIn(0, 20).dp,
            shape = shape,
            ambientColor = backdropShadowColor,
            spotColor = backdropShadowColor
        )
    } else {
        Modifier
    }

    // Title area border (from explicit toggle or OUTLINED_TAG / SOFT_GLASS style)
    val titleBorderColor = parseAppearanceColor(appearance.titleBorderColorHex, Color(0xFFFDE68A))
    val titleBorderModifier = when {
        effectiveTitleBackgroundEnabled && appearance.titleBorderEnabled && appearance.titleBorderThicknessDp > 0f -> {
            Modifier.border(
                BorderStroke(appearance.titleBorderThicknessDp.coerceIn(0.5f, 4f).dp, titleBorderColor),
                shape
            )
        }
        effectiveTitleBackgroundEnabled && styleKey == "OUTLINED_TAG" -> {
            Modifier.border(
                BorderStroke(1.25.dp, titleBorderColor.copy(alpha = 0.85f)),
                shape
            )
        }
        effectiveTitleBackgroundEnabled && styleKey == "SOFT_GLASS" -> {
            Modifier.border(
                BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                shape
            )
        }
        else -> Modifier
    }

    // Visual treatment background modifier for the title area
    val accentBarColor = parseAppearanceColor(appearance.titleBorderColorHex, Color(0xFFF59E0B))
    val backgroundModifier = if (effectiveTitleBackgroundEnabled) {
        val baseBg = when (styleKey) {
            "HIGHLIGHT_STRIP" -> {
                Modifier
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                backgroundColor,
                                backgroundColor.copy(alpha = (effectiveTitleBgAlpha * 0.72f).coerceIn(0f, 1f)),
                                backgroundColor.copy(alpha = (effectiveTitleBgAlpha * 0.25f).coerceIn(0f, 1f))
                            )
                        )
                    )
            }
            "UNDERLINE_ACCENT" -> {
                Modifier
                    .clip(shape)
                    .background(backgroundColor)
                    .drawBehind {
                        val barH = 3.dp.toPx()
                        drawRect(
                            color = accentBarColor,
                            topLeft = Offset(0f, size.height - barH),
                            size = Size(size.width, barH)
                        )
                    }
            }
            "SOFT_GLASS" -> {
                Modifier
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                backgroundColor.copy(alpha = (effectiveTitleBgAlpha + 0.12f).coerceAtMost(1f)),
                                backgroundColor
                            )
                        )
                    )
            }
            else -> Modifier.clip(shape).background(backgroundColor)
        }
        titleBackdropShadowModifier
            .then(baseBg)
            .then(titleBorderModifier)
    } else {
        Modifier
    }

    val effectiveHorizPad = if (effectiveTitleBackgroundEnabled) {
        if (styleKey == "PILL_RIBBON") appearance.titlePaddingHorizontalDp.coerceAtLeast(10).dp
        else appearance.titlePaddingHorizontalDp.coerceIn(0, 28).dp
    } else 0.dp
    val effectiveVertPad = if (effectiveTitleBackgroundEnabled) {
        if (styleKey == "UNDERLINE_ACCENT") (appearance.titlePaddingVerticalDp + 2).coerceIn(2, 22).dp
        else appearance.titlePaddingVerticalDp.coerceIn(0, 22).dp
    } else 0.dp

    Box(
        modifier = if (titleAlignment == Alignment.CenterStart) modifier else modifier.fillMaxWidth(),
        contentAlignment = titleAlignment
    ) {
        val isEntityTitleCategory =
            typographyCategory == FontCustomizationCategory.SUBJECTS ||
            typographyCategory == FontCustomizationCategory.UNITS ||
            typographyCategory == FontCustomizationCategory.TOPICS
        val effectiveTitleMaxWidthDp = if (isEntityTitleCategory) {
            appearance.titleMaxWidthDp.coerceAtLeast(360)
        } else {
            appearance.titleMaxWidthDp.coerceAtLeast(1)
        }
        Column(
            modifier = Modifier
                .wrapContentWidth()
                .widthIn(max = effectiveTitleMaxWidthDp.dp)
                .then(backgroundModifier)
                .heightIn(min = appearance.titleMinHeightDp.dp)
                .padding(horizontal = effectiveHorizPad, vertical = effectiveVertPad),
            horizontalAlignment = when (textAlign) {
                TextAlign.Center -> Alignment.CenterHorizontally
                TextAlign.End -> Alignment.End
                else -> Alignment.Start
            }
        ) {
            Text(
                text = displayText,
                color = resolvedTextColor,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    fontStyle = resolvedFontStyle,
                    fontSize = resolvedFontSizeSp.sp,
                    lineHeight = resolvedLineHeightSp,
                    letterSpacing = resolvedLetterSpacingSp.sp,
                    textAlign = textAlign,
                    background = inlineTextBg,
                    shadow = textShadow
                ),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = resolvedTextColor.copy(alpha = 0.88f),
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = (resolvedFontSizeSp * 0.75f).sp,
                        letterSpacing = resolvedLetterSpacingSp.sp,
                        textAlign = textAlign,
                        shadow = textShadow
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun cardContainerColor(appearance: CardTypeAppearanceConfig, fallback: Color): Color {
    val base = parseAppearanceColor(appearance.cardBackgroundColorHex, fallback)
    return base.copy(alpha = appearance.cardBackgroundOpacity.coerceIn(0f, 1f))
}

fun cardElevationDp(appearance: CardTypeAppearanceConfig): Dp {
    if (!appearance.cardShadowEnabled) return 0.dp
    val blurDerived = (appearance.cardShadowBlurDp.coerceIn(0, 24) / 2).coerceIn(0, 16)
    return maxOf(appearance.cardElevationDp.coerceIn(0, 16), blurDerived).dp
}

fun Modifier.applyCardBackgroundShadow(
    appearance: CardTypeAppearanceConfig,
    shape: Shape
): Modifier {
    if (!appearance.cardShadowEnabled) return this
    val elevation = appearance.cardShadowBlurDp.coerceIn(0, 24).dp
    if (elevation <= 0.dp) return this
    val shadowColor = parseAppearanceColor(appearance.cardShadowColorHex, Color(0xFF0F172A))
        .copy(alpha = appearance.cardShadowIntensity.coerceIn(0f, 1f))
    return this.shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = shadowColor,
        spotColor = shadowColor
    )
}

fun cardAppearanceBrush(appearance: CardTypeAppearanceConfig): Brush {
    val opacity = appearance.cardBackgroundOpacity.coerceIn(0f, 1f)
    val start = parseAppearanceColor(appearance.cardBackgroundColorHex, Color(0xFF0F172A)).copy(alpha = opacity)
    return if (appearance.useCardGradient) {
        Brush.verticalGradient(
            listOf(
                start,
                parseAppearanceColor(appearance.cardGradientEndHex, Color(0xFF1E293B)).copy(alpha = opacity)
            )
        )
    } else SolidColor(start)
}

fun parseAppearanceColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return fallback
    return try {
        if (clean.length == 6) Color(("FF$clean").toLong(16)) else Color(clean.toLong(16))
    } catch (_: NumberFormatException) {
        fallback
    }
}

private fun resolveCardTitleFontFamily(name: String): FontFamily =
    TypographyStudioManager.resolveFontFamily(name)
