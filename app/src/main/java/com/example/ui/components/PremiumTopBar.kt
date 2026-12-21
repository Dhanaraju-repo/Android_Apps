package com.example.ui.components

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import com.example.ui.theme.LocalWindowSizeClass
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.TopBarConfig

// Helper functions for parsing
fun parseHexColor(hexString: String?, defaultColor: Color): Color {
    if (hexString.isNullOrBlank()) return defaultColor
    return try {
        val cleanHex = hexString.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        val colorInt = when (cleanHex.length) {
            6 -> (0xFF000000 or cleanHex.toLong(16)).toInt()
            8 -> cleanHex.toLong(16).toInt()
            else -> return defaultColor
        }
        Color(colorInt)
    } catch (e: Exception) {
        defaultColor
    }
}

fun getTopBarFontFamilyByName(fontName: String?): FontFamily {
    val clean = fontName?.trim().orEmpty()
    if (clean.isBlank()) return FontFamily.Default
    return when (clean.lowercase()) {
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        "sans-serif", "sansserif" -> FontFamily.SansSerif
        else -> com.example.util.TypographyStudioManager.resolveFontFamily(clean)
    }
}

fun getTopBarFontWeightByName(weightName: String?): FontWeight {
    return when (weightName?.lowercase()?.trim()) {
        "light" -> FontWeight.Light
        "normal" -> FontWeight.Normal
        "medium" -> FontWeight.Medium
        "semibold" -> FontWeight.SemiBold
        "bold" -> FontWeight.Bold
        "extrabold" -> FontWeight.ExtraBold
        "black" -> FontWeight.Black
        else -> FontWeight.Bold
    }
}

fun getTopBarIconByName(iconName: String?, defaultIcon: ImageVector): ImageVector {
    return when (iconName?.lowercase()?.trim()) {
        "menu" -> Icons.Default.Menu
        "menuopen" -> Icons.Default.MenuOpen
        "widgets" -> Icons.Default.Widgets
        "gridview" -> Icons.Default.GridView
        "apps" -> Icons.Default.Apps
        "school" -> Icons.Default.School
        "autoawesome" -> Icons.Default.AutoAwesome
        "workspacepremium", "crown" -> Icons.Default.WorkspacePremium
        "star" -> Icons.Default.Star
        "workspace" -> Icons.Default.Work
        "notifications", "bell" -> Icons.Default.Notifications
        "notificationsactive" -> Icons.Default.NotificationsActive
        "settings" -> Icons.Default.Settings
        "formatsize" -> Icons.Default.FormatSize
        "fontdownload" -> Icons.Default.FontDownload
        else -> defaultIcon
    }
}

fun getGradientBrushForTopBar(config: TopBarConfig): Brush {
    val preset = config.gradientPreset.uppercase()
    val colors = when (preset) {
        "NAVY_GOLD" -> listOf(Color(0xFF071224), Color(0xFF0B192C), Color(0xFF1E3E62), Color(0xFF0B192C), Color(0xFF071224))
        "ROYAL_GOLD" -> listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF4338CA), Color(0xFF312E81))
        "MIDNIGHT_PURPLE" -> listOf(Color(0xFF0F0728), Color(0xFF1E0A3C), Color(0xFF3B0764), Color(0xFF1E0A3C))
        "EMERALD_LUX" -> listOf(Color(0xFF022C22), Color(0xFF064E3B), Color(0xFF047857), Color(0xFF064E3B))
        "CRIMSON_SUNSET" -> listOf(Color(0xFF450A0A), Color(0xFF7F1D1D), Color(0xFF991B1B), Color(0xFF7F1D1D))
        "SUNSET_GOLD" -> listOf(Color(0xFF7C2D12), Color(0xFF9A3412), Color(0xFFC2410C), Color(0xFF9A3412))
        "DARK_SLATE" -> listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF334155), Color(0xFF1E293B))
        else -> {
            val start = parseHexColor(config.gradientStartColorHex, Color(0xFF071224))
            val end = parseHexColor(config.gradientEndColorHex, Color(0xFF1E3E62))
            listOf(start, end)
        }
    }

    return when (config.gradientDirection.uppercase()) {
        "VERTICAL" -> Brush.verticalGradient(colors)
        "DIAGONAL" -> Brush.linearGradient(colors)
        else -> Brush.horizontalGradient(colors)
    }
}

// Luxury Golden-Orange & Metallic Gold Color Palette matching the exact reference design
val AmberGoldDarkest = Color(0xFFE65100)
val AmberGoldDeep = Color(0xFFF57C00)
val AmberGoldMedium = Color(0xFFFFA000)
val AmberGoldLight = Color(0xFFFFB300)
val AmberGoldBright = Color(0xFFFFCA28)

val GoldMetallicLight = Color(0xFFFFF9C4)
val GoldMetallicBright = Color(0xFFFFE082)
val GoldMetallicPrimary = Color(0xFFFFB300)
val GoldMetallicDark = Color(0xFFFFA000)
val GoldMetallicShadow = Color(0xFFC67D00)

val PearlIvoryLight = Color(0xFFFFFFFF)
val PearlIvoryMedium = Color(0xFFFFFDF8)
val PearlIvoryEdge = Color(0xFFFFF8E7)
val PearlIvoryBorder = Color(0xFFFFC107)

val LuxuryHeaderBackgroundGradient = Brush.horizontalGradient(
    listOf(
        Color(0xFFFF9800),
        Color(0xFFFFB300),
        Color(0xFFFFCA28),
        Color(0xFFFFB300),
        Color(0xFFF57C00)
    )
)

val HeaderGoldMetallicBorderGradient = Brush.horizontalGradient(
    listOf(
        Color(0xFFFFD54F),
        Color(0xFFFFF9C4),
        Color(0xFFFFB300),
        Color(0xFFFFF9C4),
        Color(0xFFFFD54F)
    )
)

val ButtonGoldMetallicBorderGradient = Brush.verticalGradient(
    listOf(
        Color(0xFFFFE082),
        Color(0xFFFFB300),
        Color(0xFFFFA000)
    )
)

val IvoryButtonBackgroundGradient = Brush.verticalGradient(
    listOf(
        Color(0xFFFFFFFF),
        Color(0xFFFFFDF8),
        Color(0xFFFFF8EC)
    )
)

val WineMagentaPremiumGradient = Brush.verticalGradient(
    listOf(
        Color(0xFF9C27B0),
        Color(0xFF880E4F),
        Color(0xFF4A0028)
    )
)

/**
 * PremiumTopBar:
 * Matches the exact design reference for the APPSC GROUP-2 app header:
 * - Rich warm golden-amber-orange gradient background with metallic gold highlights
 * - Large rounded horizontal capsule with a layered gold border
 * - Left side: White circular Menu icon (orange lines) and Purple Education/Graduation Cap icon
 * - Center: Pure white glowing capsule with Gold Academic Laurel Emblem, "APPSC GROUP-2" in magenta-to-orange gradient, and "EXECUTIVE & NON-EXECUTIVE"
 * - Right side: Text Size (Tt), Premium (Wine/Magenta with Crown), and Notifications (with red badge)
 */
@Composable
fun PremiumTopBar(
    modifier: Modifier = Modifier,
    tenantConfig: AppTenantModel? = null,
    config: TopBarConfig = SampleData.topBarConfigState.value,
    onMenuClick: () -> Unit = {},
    onAppIconClick: () -> Unit = {},
    onTextSettingsClick: () -> Unit = {},
    onPremiumClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    unreadNotifications: Int = 1
) {
    if (!config.isEnabled) return

    val activeTenant = tenantConfig ?: SampleData.getActiveApp()

    val isGroup2 = activeTenant.id.contains("group2", ignoreCase = true) ||
            activeTenant.examCategory.contains("Group 2", ignoreCase = true) ||
            activeTenant.name.contains("Group 2", ignoreCase = true)

    val isGroup1 = activeTenant.id.contains("group1", ignoreCase = true) ||
            activeTenant.examCategory.contains("Group 1", ignoreCase = true)

    val resolvedTitle = remember(activeTenant.id, activeTenant.name, config.title) {
        if (config.title.isNotBlank() && config.title != "APPSC GROUP-2" && config.title != "Prep Portal" && config.title != "My Application") {
            config.title
        } else if (activeTenant.name.isNotBlank()) {
            activeTenant.name.uppercase()
        } else {
            "PREP PORTAL"
        }
    }

    val resolvedSubtitle = remember(config.subtitle) {
        resolveHomeHeaderSubtitle(config.subtitle)
    }

    val fontConfig by com.example.util.UnicodeFontStudioManager.config.collectAsState()

    // Split title into prefix ("APPSC") and suffix ("GROUP-2") if formatted with a space
    val (titlePrefix, titleSuffix) = remember(resolvedTitle, fontConfig) {
        val parts = resolvedTitle.trim().split(" ", limit = 2)
        val styledFirst = com.example.util.UnicodeFontStudioManager.convertIfAllowed(parts[0], fontConfig)
        if (parts.size == 2) {
            val styledSecond = com.example.util.UnicodeFontStudioManager.convertIfAllowed(parts[1], fontConfig)
            Pair(styledFirst, styledSecond)
        } else {
            Pair(styledFirst, "")
        }
    }

    val isCustom = config.useCustomStyling
    val windowSizeClass = LocalWindowSizeClass.current

    val titleFontFamily = remember(config.titleFontFamily, isCustom) {
        if (isCustom) getTopBarFontFamilyByName(config.titleFontFamily) else FontFamily.Default
    }
    val subtitleFontFamily = remember(config.subtitleFontFamily, isCustom) {
        if (isCustom) getTopBarFontFamilyByName(config.subtitleFontFamily) else FontFamily.Default
    }
    val additionalFontFamily = remember(config.additionalFontFamily, isCustom) {
        if (isCustom) getTopBarFontFamilyByName(config.additionalFontFamily) else FontFamily.Default
    }
    val titleWeight = remember(config.titleFontWeight, isCustom) {
        if (isCustom) getTopBarFontWeightByName(config.titleFontWeight) else FontWeight.Black
    }
    val subtitleWeight = remember(config.subtitleFontWeight, isCustom) {
        if (isCustom) getTopBarFontWeightByName(config.subtitleFontWeight) else FontWeight.Bold
    }
    val additionalWeight = remember(config.additionalFontWeight, isCustom) {
        if (isCustom) getTopBarFontWeightByName(config.additionalFontWeight) else FontWeight.SemiBold
    }
    val titleStyle = if (isCustom && config.titleFontStyle.equals("Italic", ignoreCase = true)) FontStyle.Italic else FontStyle.Normal
    val subtitleStyle = if (isCustom && config.subtitleFontStyle.equals("Italic", ignoreCase = true)) FontStyle.Italic else FontStyle.Normal
    val additionalStyle = if (isCustom && config.additionalFontStyle.equals("Italic", ignoreCase = true)) FontStyle.Italic else FontStyle.Normal
    val contentHorizontalAlign = when (config.textAlignment.uppercase()) {
        "LEFT" -> Alignment.Start
        "RIGHT" -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val rowHorizontalArrangement = when (config.textAlignment.uppercase()) {
        "LEFT" -> Arrangement.Start
        "RIGHT" -> Arrangement.End
        else -> Arrangement.Center
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isCustom) config.headerMarginHorizontalDp.coerceIn(0, 20).dp + 6.dp else 6.dp,
                vertical = if (isCustom) config.headerPaddingVerticalDp.coerceIn(2, 12).dp else 4.dp
            )
            .premiumTargetAnimation(
                target = com.example.model.AnimatableTarget.TOP_APP_BAR_HEADER,
                index = 0
            )
    ) {
        val screenWidth = maxWidth
        val isCompactWidth = windowSizeClass == WindowWidthSizeClass.Compact
        val isMobileScreen = isCompactWidth || screenWidth < 480.dp
        val isVeryNarrow = screenWidth < 380.dp

        val baseHeight = when {
            isVeryNarrow -> 52.dp
            isMobileScreen -> 56.dp
            else -> 64.dp
        }
        val headerHeight = if (isCustom && config.headerHeightDp in 48..92) {
            config.headerHeightDp.dp
        } else {
            baseHeight
        }
        val circleButtonSize = if (isCustom) {
            config.buttonSizeDp.coerceIn(28, 44).dp
        } else {
            when {
                isVeryNarrow -> 32.dp
                isMobileScreen -> 36.dp
                else -> 42.dp
            }
        }
        val squareButtonSize = if (isCustom) {
            config.buttonSizeDp.coerceIn(28, 42).dp
        } else {
            when {
                isVeryNarrow -> 30.dp
                isMobileScreen -> 34.dp
                else -> 40.dp
            }
        }
        val premiumButtonWidth = when {
            isVeryNarrow -> 40.dp
            isMobileScreen -> 46.dp
            else -> 54.dp
        }
        val resolvedCornerRadius = if (isCustom) config.cornerRadiusDp.coerceIn(0, 36).dp else 32.dp
        val resolvedElevation = if (isCustom) config.elevationDp.coerceIn(0, 16).dp else 6.dp
        val resolvedOuterBorderColor = parseHexColor(config.headerBorderColorHex, Color(0xFFFFD700))
        val resolvedOuterBorderThickness = if (isCustom) config.headerBorderThicknessDp.coerceIn(0, 4).dp else 1.5.dp
        val resolvedSolidBg = parseHexColor(config.backgroundColorStringHex, AmberGoldMedium)
        val resolvedBtnBg = parseHexColor(config.buttonBgColorHex, Color(0xFFFFFDF8))
        val resolvedBtnBorder = parseHexColor(config.buttonBorderColorHex, Color(0xFFFFB300))
        val resolvedBtnIcon = parseHexColor(config.buttonIconColorHex, Color(0xFF0F172A))
        val resolvedBtnRadius = if (isCustom) config.buttonCornerRadiusDp.coerceIn(4, 24).dp else 10.dp
        val resolvedBtnBorderWidth = if (isCustom) config.buttonBorderThicknessDp.coerceIn(0, 3).dp else 1.2.dp
        val resolvedIconSize = if (isCustom) config.iconSizeDp.coerceIn(13, 24).dp else if (isMobileScreen) 17.dp else 20.dp
        val resolvedItemGap = if (isCustom) config.itemSpacingDp.coerceIn(2, 10).dp else if (isVeryNarrow) 3.dp else if (isMobileScreen) 4.dp else 6.dp

        val resolvedPillBg = parseHexColor(config.titleContainerBgColorHex, Color.White)
            .copy(alpha = if (isCustom) config.titleContainerOpacity.coerceIn(0.15f, 1f) else 1f)
        val resolvedPillBorder = parseHexColor(config.titleContainerBorderColorHex, Color(0xFFFFB300))
        val resolvedPillBorderWidth = if (isCustom) config.titleContainerBorderThicknessDp.coerceIn(0, 3).dp else 1.3.dp
        val resolvedPillRadius = if (isCustom) config.titleContainerCornerRadiusDp.coerceIn(4, 30).dp else 24.dp

        val resolvedTitleColor = if (isCustom) parseHexColor(config.titleColorHex, Color(0xFF0F172A)) else Color(0xFF0F172A)
        val resolvedTitleSuffixColor = if (isCustom) parseHexColor(config.titleSuffixColorHex, resolvedTitleColor) else Color(0xFF0F172A)
        val resolvedSubtitleColor = if (isCustom) parseHexColor(config.subtitleColorHex, Color(0xFF0F172A)) else Color(0xFF0F172A)
        val resolvedAdditionalColor = if (isCustom) parseHexColor(config.additionalColorHex, Color(0xFFB45309)) else Color(0xFFB45309)

        val resolvedPremiumBg = parseHexColor(config.premiumBgColorHex, Color(0xFF880E4F))
        val resolvedPremiumText = parseHexColor(config.premiumTextColorHex, Color(0xFFFFE082))
        val resolvedPremiumLabel = config.premiumBadgeText.ifBlank { "PREMIUM" }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .shadow(
                    elevation = resolvedElevation,
                    shape = RoundedCornerShape(resolvedCornerRadius),
                    ambientColor = if (isCustom) parseHexColor(config.glowColorHex, AmberGoldDarkest).copy(alpha = 0.35f) else AmberGoldDarkest.copy(alpha = 0.4f),
                    spotColor = if (isCustom) parseHexColor(config.glowColorHex, AmberGoldMedium).copy(alpha = 0.35f) else AmberGoldMedium.copy(alpha = 0.4f)
                )
                .then(
                    if (resolvedOuterBorderThickness > 0.dp) {
                        Modifier.border(
                            border = if (isCustom) BorderStroke(resolvedOuterBorderThickness, resolvedOuterBorderColor)
                            else BorderStroke(1.5.dp, HeaderGoldMetallicBorderGradient),
                            shape = RoundedCornerShape(resolvedCornerRadius)
                        )
                    } else Modifier
                ),
            color = if (isCustom) resolvedSolidBg else AmberGoldMedium,
            shape = RoundedCornerShape(resolvedCornerRadius)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        when {
                            !isCustom -> Modifier.background(LuxuryHeaderBackgroundGradient)
                            config.backgroundType.equals("SOLID", ignoreCase = true) -> Modifier.background(resolvedSolidBg)
                            config.backgroundType.equals("IMAGE", ignoreCase = true) -> Modifier.background(resolvedSolidBg)
                            else -> Modifier.background(getGradientBrushForTopBar(config))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Optional Uploaded Background Image Layer
                if (isCustom && config.backgroundType.equals("IMAGE", ignoreCase = true) && config.backgroundImageUrl.isNotBlank()) {
                    AppFhdImage(
                        imageUrl = config.backgroundImageUrl,
                        contentDescription = null,
                        contentScale = when (config.imageScale.lowercase()) {
                            "fit" -> ContentScale.Fit
                            "fillbounds" -> ContentScale.FillBounds
                            "inside" -> ContentScale.Inside
                            else -> ContentScale.Crop
                        },
                        cacheBustKey = "topbar_bg_${config.backgroundImageUrl.hashCode()}",
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = config.imageOpacity.coerceIn(0.15f, 1f) }
                    )
                    if (config.overlayOpacity > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    parseHexColor(config.imageOverlayColorHex, Color(0xFF071224))
                                        .copy(alpha = config.overlayOpacity.coerceIn(0f, 0.85f))
                                )
                        )
                    }
                }

                // Subtle top specular edge highlight
                if (!isCustom || config.glowEffectEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.55f),
                                        Color.White.copy(alpha = 0.85f),
                                        Color.White.copy(alpha = 0.55f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .align(Alignment.TopCenter)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = if (isCustom) config.headerPaddingHorizontalDp.coerceIn(4, 16).dp else if (isVeryNarrow) 4.dp else if (isMobileScreen) 6.dp else 8.dp,
                            vertical = 2.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // ==========================================
                    // 1. LEFT SECTION: Menu & Education Cap
                    // ==========================================
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(resolvedItemGap)
                    ) {
                        if (config.showMenu) {
                            Box(
                                modifier = Modifier
                                    .size(circleButtonSize)
                                    .shadow(2.dp, if (isCustom) RoundedCornerShape(resolvedBtnRadius) else CircleShape)
                                    .clip(if (isCustom) RoundedCornerShape(resolvedBtnRadius) else CircleShape)
                                    .then(
                                        if (isCustom) Modifier.background(resolvedBtnBg)
                                        else Modifier.background(IvoryButtonBackgroundGradient)
                                    )
                                    .then(
                                        if (resolvedBtnBorderWidth > 0.dp) {
                                            Modifier.border(
                                                if (isCustom) BorderStroke(resolvedBtnBorderWidth, resolvedBtnBorder)
                                                else BorderStroke(1.2.dp, ButtonGoldMetallicBorderGradient),
                                                if (isCustom) RoundedCornerShape(resolvedBtnRadius) else CircleShape
                                            )
                                        } else Modifier
                                    )
                                    .clickable { onMenuClick() }
                                    .testTag("premium_topbar_menu_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isCustom) {
                                    Icon(
                                        imageVector = getTopBarIconByName(config.iconSelectionMenu, Icons.Default.Menu),
                                        contentDescription = "Menu",
                                        tint = resolvedBtnIcon,
                                        modifier = Modifier.size(resolvedIconSize)
                                    )
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(if (isMobileScreen) 2.2.dp else 2.8.dp)
                                    ) {
                                        repeat(3) {
                                            Box(
                                                modifier = Modifier
                                                    .width(if (isVeryNarrow) 12.dp else if (isMobileScreen) 14.dp else 17.dp)
                                                    .height(if (isMobileScreen) 2.dp else 2.4.dp)
                                                    .clip(RoundedCornerShape(1.dp))
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            listOf(Color(0xFFFF8F00), Color(0xFFE65100))
                                                        )
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (config.showAppIcon && !isVeryNarrow) {
                            Box(
                                modifier = Modifier
                                    .size(circleButtonSize)
                                    .shadow(2.dp, if (isCustom) RoundedCornerShape(resolvedBtnRadius) else CircleShape)
                                    .clip(if (isCustom) RoundedCornerShape(resolvedBtnRadius) else CircleShape)
                                    .then(
                                        if (isCustom) Modifier.background(resolvedBtnBg)
                                        else Modifier.background(IvoryButtonBackgroundGradient)
                                    )
                                    .then(
                                        if (resolvedBtnBorderWidth > 0.dp) {
                                            Modifier.border(
                                                if (isCustom) BorderStroke(resolvedBtnBorderWidth, resolvedBtnBorder)
                                                else BorderStroke(1.2.dp, ButtonGoldMetallicBorderGradient),
                                                if (isCustom) RoundedCornerShape(resolvedBtnRadius) else CircleShape
                                            )
                                        } else Modifier
                                    )
                                    .clickable { onAppIconClick() }
                                    .testTag("premium_topbar_logo_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = getTopBarIconByName(config.iconSelectionAppIcon, Icons.Default.School),
                                    contentDescription = "Education / Syllabus",
                                    tint = if (isCustom) resolvedBtnIcon else Color(0xFF6A1B9A),
                                    modifier = Modifier.size(resolvedIconSize)
                                )
                            }
                        }

                        if (!isVeryNarrow && (!isCustom || !config.dividerStyle.equals("NONE", ignoreCase = true))) {
                            Box(
                                modifier = Modifier
                                    .width(1.2.dp)
                                    .height(if (isMobileScreen) 18.dp else 24.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                (if (isCustom) parseHexColor(config.dividerColorHex, Color(0xFFFFB300)) else Color(0xFFFFB300)).copy(alpha = 0.8f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }
                    }

                    // ==========================================
                    // 2. CENTER SECTION: Header Title, Subtitle & Optional Slogan
                    // ==========================================
                    if (config.showTitle || config.showSubtitle || (config.showAdditionalText && config.additionalText.isNotBlank())) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(if (isVeryNarrow) 40.dp else if (isMobileScreen) 44.dp else 52.dp)
                                .padding(horizontal = if (isVeryNarrow) 2.dp else if (isMobileScreen) 3.dp else 5.dp)
                                .shadow(
                                    elevation = if (isCustom) (config.elevationDp / 2).coerceIn(0, 6).dp else 3.dp,
                                    shape = RoundedCornerShape(resolvedPillRadius),
                                    ambientColor = Color(0xFFE65100).copy(alpha = 0.2f),
                                    spotColor = Color(0xFFFFB300).copy(alpha = 0.25f)
                                )
                                .clip(RoundedCornerShape(resolvedPillRadius))
                                .then(
                                    if (isCustom) Modifier.background(resolvedPillBg)
                                    else Modifier.background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFFFFFFFF), Color(0xFFFFFDF8), Color(0xFFFFFFFF))
                                        )
                                    )
                                )
                                .then(
                                    if (resolvedPillBorderWidth > 0.dp) {
                                        Modifier.border(
                                            if (isCustom) BorderStroke(resolvedPillBorderWidth, resolvedPillBorder)
                                            else BorderStroke(
                                                1.3.dp,
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        Color(0xFFFFD54F),
                                                        Color(0xFFFFB300),
                                                        Color(0xFFFFE082),
                                                        Color(0xFFFFB300),
                                                        Color(0xFFFFD54F)
                                                    )
                                                )
                                            ),
                                            RoundedCornerShape(resolvedPillRadius)
                                        )
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = rowHorizontalArrangement
                            ) {
                                if (!isCustom || config.textAlignment.equals("CENTER", ignoreCase = true)) {
                                    val emblemContainerSize = if (isVeryNarrow) 20.dp else if (isMobileScreen) 24.dp else 30.dp
                                    val emblemIconSize = if (isVeryNarrow) 13.dp else if (isMobileScreen) 15.dp else 19.dp
                                    val isDarkPill = isCustom && resolvedPillBg.luminance() < 0.4f
                                    val emblemBrush = if (isDarkPill) {
                                        Brush.linearGradient(
                                            listOf(Color(0xFFFFD54F), Color(0xFFF59E0B))
                                        )
                                    } else {
                                        Brush.linearGradient(
                                            listOf(Color(0xFFD97706), Color(0xFFB45309), Color(0xFF92400E))
                                        )
                                    }
                                    val emblemBorderColor = if (isDarkPill) Color(0xFFFFF8E1) else Color(0xFFFCD34D)
                                    val emblemIconTint = if (isDarkPill) Color(0xFF451A03) else Color.White

                                    Box(
                                        modifier = Modifier
                                            .size(emblemContainerSize)
                                            .shadow(elevation = 1.5.dp, shape = CircleShape)
                                            .clip(CircleShape)
                                            .background(emblemBrush)
                                            .border(BorderStroke(1.dp, emblemBorderColor), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Academic Emblem",
                                            tint = emblemIconTint,
                                            modifier = Modifier.size(emblemIconSize)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(if (isVeryNarrow) 4.dp else 6.dp))
                                }

                                val highlightBg = if (isCustom && config.titleTextHighlightColorHex.isNotBlank() && config.titleTextHighlightOpacity > 0f) {
                                    parseHexColor(config.titleTextHighlightColorHex, Color.Transparent)
                                        .copy(alpha = config.titleTextHighlightOpacity.coerceIn(0f, 1f))
                                } else Color.Transparent

                                Column(
                                    horizontalAlignment = contentHorizontalAlign,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(highlightBg)
                                        .padding(horizontal = if (highlightBg != Color.Transparent) 4.dp else 0.dp)
                                ) {
                                    if (config.showTitle) {
                                        val titleSize = if (isCustom) {
                                            config.titleFontSizeSp.coerceIn(10, 20).sp
                                        } else {
                                            if (isVeryNarrow) 11.5.sp else if (isMobileScreen) 13.5.sp else 17.5.sp
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = rowHorizontalArrangement
                                        ) {
                                            Text(
                                                text = titlePrefix,
                                                color = resolvedTitleColor,
                                                fontFamily = titleFontFamily,
                                                fontWeight = titleWeight,
                                                fontStyle = titleStyle,
                                                fontSize = titleSize,
                                                letterSpacing = if (isMobileScreen) 0.3.sp else 0.8.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (titleSuffix.isNotBlank()) {
                                                Spacer(modifier = Modifier.width(if (isVeryNarrow) 2.dp else 3.dp))
                                                Text(
                                                    text = titleSuffix,
                                                    color = resolvedTitleSuffixColor,
                                                    fontFamily = titleFontFamily,
                                                    fontWeight = titleWeight,
                                                    fontStyle = titleStyle,
                                                    fontSize = titleSize,
                                                    letterSpacing = if (isMobileScreen) 0.3.sp else 0.8.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    if (config.showSubtitle && resolvedSubtitle.isNotBlank()) {
                                        val subtitleSize = if (isCustom) {
                                            config.subtitleFontSizeSp.coerceIn(7, 13).sp
                                        } else {
                                            if (isVeryNarrow) 6.5.sp else if (isMobileScreen) 7.5.sp else 8.5.sp
                                        }
                                        Text(
                                            text = resolvedSubtitle,
                                            color = resolvedSubtitleColor,
                                            fontFamily = subtitleFontFamily,
                                            fontWeight = subtitleWeight,
                                            fontStyle = subtitleStyle,
                                            fontSize = subtitleSize,
                                            letterSpacing = if (isMobileScreen) 0.3.sp else 1.0.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (isCustom && config.showAdditionalText && config.additionalText.isNotBlank()) {
                                        Text(
                                            text = config.additionalText,
                                            color = resolvedAdditionalColor,
                                            fontFamily = additionalFontFamily,
                                            fontWeight = additionalWeight,
                                            fontStyle = additionalStyle,
                                            fontSize = config.additionalFontSizeSp.coerceIn(6, 11).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ==========================================
                    // 3. RIGHT SECTION: PREMIUM & Notifications Bell
                    // ==========================================
                    Row(
                        modifier = Modifier.padding(end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(resolvedItemGap)
                    ) {
                        if (config.showPremium) {
                            Box(
                                modifier = Modifier
                                    .size(width = premiumButtonWidth, height = squareButtonSize)
                                    .shadow(2.dp, RoundedCornerShape(resolvedBtnRadius))
                                    .clip(RoundedCornerShape(resolvedBtnRadius))
                                    .then(
                                        if (isCustom) Modifier.background(resolvedPremiumBg)
                                        else Modifier.background(WineMagentaPremiumGradient)
                                    )
                                    .then(
                                        if (resolvedBtnBorderWidth > 0.dp) {
                                            Modifier.border(
                                                if (isCustom) BorderStroke(resolvedBtnBorderWidth, resolvedBtnBorder)
                                                else BorderStroke(1.3.dp, ButtonGoldMetallicBorderGradient),
                                                RoundedCornerShape(resolvedBtnRadius)
                                            )
                                        } else Modifier
                                    )
                                    .clickable { onPremiumClick() }
                                    .testTag("premium_topbar_subscription_badge"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(vertical = 1.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = getTopBarIconByName(config.iconSelectionPremium, Icons.Default.WorkspacePremium),
                                        contentDescription = "Premium Crown",
                                        tint = if (isCustom) resolvedPremiumText else Color(0xFFFFF3B0),
                                        modifier = Modifier.size(if (isVeryNarrow) 13.dp else if (isMobileScreen) 15.dp else 17.dp)
                                    )
                                    Text(
                                        text = resolvedPremiumLabel.take(9).uppercase(),
                                        color = resolvedPremiumText,
                                        fontWeight = FontWeight.Black,
                                        fontSize = if (isVeryNarrow) 6.sp else if (isMobileScreen) 6.5.sp else 8.sp,
                                        letterSpacing = 0.2.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (config.showNotifications) {
                            Box(
                                modifier = Modifier
                                    .size(squareButtonSize)
                                    .shadow(2.dp, RoundedCornerShape(resolvedBtnRadius))
                                    .clip(RoundedCornerShape(resolvedBtnRadius))
                                    .then(
                                        if (isCustom) Modifier.background(resolvedBtnBg)
                                        else Modifier.background(IvoryButtonBackgroundGradient)
                                    )
                                    .then(
                                        if (resolvedBtnBorderWidth > 0.dp) {
                                            Modifier.border(
                                                if (isCustom) BorderStroke(resolvedBtnBorderWidth, resolvedBtnBorder)
                                                else BorderStroke(1.2.dp, ButtonGoldMetallicBorderGradient),
                                                RoundedCornerShape(resolvedBtnRadius)
                                            )
                                        } else Modifier
                                    )
                                    .clickable { onNotificationsClick() }
                                    .testTag("premium_topbar_notification_bell"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = getTopBarIconByName(config.iconSelectionNotifications, Icons.Default.Notifications),
                                        contentDescription = "Notifications",
                                        tint = if (isCustom) resolvedBtnIcon else Color(0xFF0F172A),
                                        modifier = Modifier.size(resolvedIconSize)
                                    )
                                    if (unreadNotifications > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (isMobileScreen) 7.dp else 8.dp)
                                                .align(Alignment.TopEnd)
                                                .offset(x = 3.dp, y = (-2).dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFE53935))
                                                .border(BorderStroke(1.dp, Color.White), CircleShape)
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

/**
 * Resolves the Home Screen Header Subtitle strictly from Admin input.
 * When the Admin has not entered a subtitle (blank or legacy placeholder),
 * returns an empty string so nothing is displayed.
 */
fun resolveHomeHeaderSubtitle(rawSubtitle: String): String {
    val trimmed = rawSubtitle.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.equals("EXECUTIVE & NON - EXECUTIVE", ignoreCase = true) ||
        trimmed.equals("EXECUTIVE & NON-EXECUTIVE", ignoreCase = true)
    ) {
        return ""
    }
    return trimmed
}


