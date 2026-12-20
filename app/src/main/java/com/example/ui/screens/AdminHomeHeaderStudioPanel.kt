package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.AppTenantModel
import com.example.model.TopBarConfig
import com.example.ui.components.PremiumTopBar
import com.example.ui.components.PremiumVisualColorPicker
import com.example.ui.components.adminOutlinedTextFieldColors
import com.example.ui.components.parseHexColor
import com.example.util.TypographyStudioManager
import kotlin.math.roundToInt

/**
 * Shared pastel-premium compact helpers for Header & Navigation Studio panels.
 */
internal fun hexStringToColorLong(hex: String?, fallback: Long): Long {
    val parsed = parseHexColor(hex, Color(fallback))
    return (parsed.toArgb().toLong() and 0xFFFFFFFFL)
}

internal fun colorLongToHex6(colorLong: Long): String {
    val r = (colorLong shr 16 and 0xFF).toInt()
    val g = (colorLong shr 8 and 0xFF).toInt()
    val b = (colorLong and 0xFF).toInt()
    return String.format("#%02X%02X%02X", r, g, b)
}

@Composable
internal fun StudioPastelSectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    borderColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1F2937),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 10.5.sp,
                            color = Color(0xFF4B5563),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
internal fun StudioCompactChipRow(
    label: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    accentColor: Color,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF374151)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (key, display) ->
                val selected = selectedKey.equals(key, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) accentColor else Color(0xFFFFFBF4),
                    border = BorderStroke(
                        if (selected) 1.2.dp else 1.dp,
                        if (selected) accentColor else Color(0xFFD6CBB8)
                    ),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clickable { onSelect(key) }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = display,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else Color(0xFF374151),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioCompactToggleRow(
    label: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFFBF4),
        border = BorderStroke(1.dp, Color(0xFFE5DAC8)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF1F2937),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accentColor,
                    uncheckedThumbColor = Color(0xFF64748B),
                    uncheckedTrackColor = Color(0xFFE2E8F0)
                )
            )
        }
    }
}

@Composable
internal fun StudioCompactSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF374151),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor.copy(alpha = 0.12f)
            ) {
                Text(
                    text = valueLabel,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = accentColor.copy(alpha = 0.22f)
            ),
            modifier = Modifier.height(28.dp)
        )
    }
}

@Composable
internal fun StudioCompactColorField(
    label: String,
    hexValue: String,
    fallbackLong: Long,
    onHexSelected: (String) -> Unit
) {
    PremiumVisualColorPicker(
        label = label,
        selectedColor = hexStringToColorLong(hexValue, fallbackLong),
        onColorSelected = { pickedLong ->
            onHexSelected(colorLongToHex6(pickedLong))
        }
    )
}

/**
 * Advanced Home Screen Header Customization Studio Panel.
 * Renders a live interactive PremiumTopBar preview and organized pastel-premium controls
 * for Texts, Fonts, Background (Solid / Gradient / Image), Colors & Borders, and Icons & Layout.
 */
@Composable
fun AdminHomeHeaderStudioPanel(
    config: TopBarConfig,
    previewApp: AppTenantModel,
    onConfigChange: (TopBarConfig) -> Unit,
    onUploadHeaderImage: () -> Unit,
    isUploadingImage: Boolean
) {
    var activeSubTab by remember { mutableIntStateOf(0) }
    var previewBackdropIdx by remember { mutableIntStateOf(0) }

    val backdropColors = listOf(
        Pair("Champagne", Color(0xFFFAF3E6)),
        Pair("Soft Teal", Color(0xFFE4F4F0)),
        Pair("Lavender", Color(0xFFF2EEFC))
    )
    val fontOptions = remember {
        TypographyStudioManager.availableFonts.map { font -> font.displayName to font.displayName }
    }
    val weightOptions = listOf(
        "Normal" to "Regular",
        "Medium" to "Medium",
        "SemiBold" to "SemiBold",
        "Bold" to "Bold",
        "ExtraBold" to "ExtraBold",
        "Black" to "Black"
    )
    val subTabs = listOf(
        "Texts",
        "Fonts",
        "Background",
        "Colors",
        "Icons & Layout"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // LIVE PREVIEW CARD
        StudioPastelSectionCard(
            title = "Live Home Header Preview",
            subtitle = "Previewing for ${previewApp.name} • Real-time sync",
            icon = Icons.Default.Visibility,
            containerColor = Color(0xFFEDE8FA),
            borderColor = Color(0xFFD5C8F2),
            accentColor = Color(0xFF6D28D9)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    backdropColors.forEachIndexed { idx, (name, swatch) ->
                        val active = previewBackdropIdx == idx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = swatch,
                            border = BorderStroke(
                                if (active) 1.5.dp else 1.dp,
                                if (active) Color(0xFF6D28D9) else Color(0xFFCABCE8)
                            ),
                            modifier = Modifier.clickable { previewBackdropIdx = idx }
                        ) {
                            Text(
                                text = name,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = Color(0xFF2D2345),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (config.useCustomStyling) Color(0xFFD9F2E6) else Color(0xFFFFE9D6),
                    border = BorderStroke(
                        1.dp,
                        if (config.useCustomStyling) Color(0xFF8CCFB0) else Color(0xFFF0C298)
                    ),
                    modifier = Modifier.clickable {
                        onConfigChange(config.copy(useCustomStyling = !config.useCustomStyling))
                    }
                ) {
                    Text(
                        text = if (config.useCustomStyling) "Custom: ON" else "Classic Gold",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (config.useCustomStyling) Color(0xFF0E5E45) else Color(0xFF9A4612),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(backdropColors[previewBackdropIdx].second)
                    .border(1.dp, Color(0xFFD5C8F2), RoundedCornerShape(12.dp))
                    .padding(vertical = 8.dp, horizontal = 4.dp)
            ) {
                if (config.isEnabled) {
                    PremiumTopBar(
                        tenantConfig = previewApp,
                        config = config,
                        unreadNotifications = 2
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Home Header Hidden (Enable below)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF6B7280)
                        )
                    }
                }
            }
        }

        // HORIZONTAL SUB-SECTION TABS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            subTabs.forEachIndexed { idx, label ->
                val selected = activeSubTab == idx
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) Color(0xFF0F766E) else Color(0xFFFAF3E6),
                    border = BorderStroke(
                        1.dp,
                        if (selected) Color(0xFF0F766E) else Color(0xFFDFD2BC)
                    ),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("home_header_subtab_$idx")
                        .clickable { activeSubTab = idx }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else Color(0xFF2B3530),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        when (activeSubTab) {
            // 0: TEXTS
            0 -> StudioPastelSectionCard(
                title = "Header Titles, Subtitle & Slogan",
                subtitle = "Leave Title blank to use the app name; leave Subtitle blank to display nothing",
                icon = Icons.Default.Title,
                containerColor = Color(0xFFFFEFE2),
                borderColor = Color(0xFFF3C69F),
                accentColor = Color(0xFFC25E1A)
            ) {
                StudioCompactToggleRow(
                    label = "Show Home Top Header",
                    checked = config.isEnabled,
                    accentColor = Color(0xFFC25E1A),
                    onCheckedChange = { onConfigChange(config.copy(isEnabled = it)) }
                )
                OutlinedTextField(
                    value = config.title,
                    onValueChange = { onConfigChange(config.copy(title = it)) },
                    label = { Text("Main Header Title") },
                    placeholder = { Text(previewApp.name.uppercase()) },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth().testTag("header_main_title_field"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = config.subtitle,
                    onValueChange = { onConfigChange(config.copy(subtitle = it)) },
                    label = { Text("Header Subtitle (Optional)") },
                    placeholder = { Text("Optional — leave blank to hide subtitle") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth().testTag("header_subtitle_field"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = config.additionalText,
                    onValueChange = { onConfigChange(config.copy(additionalText = it, useCustomStyling = true)) },
                    label = { Text("Additional Text / Slogan") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = config.premiumBadgeText,
                    onValueChange = { onConfigChange(config.copy(premiumBadgeText = it, useCustomStyling = true)) },
                    label = { Text("Premium Badge Label") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                StudioCompactChipRow(
                    label = "Text Alignment",
                    options = listOf("LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right"),
                    selectedKey = config.textAlignment,
                    accentColor = Color(0xFFC25E1A),
                    onSelect = { onConfigChange(config.copy(textAlignment = it, useCustomStyling = true)) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("Title", config.showTitle, Color(0xFFC25E1A)) {
                            onConfigChange(config.copy(showTitle = it, useCustomStyling = true))
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("Subtitle", config.showSubtitle, Color(0xFFC25E1A)) {
                            onConfigChange(config.copy(showSubtitle = it, useCustomStyling = true))
                        }
                    }
                }
                StudioCompactToggleRow("Show Slogan Line", config.showAdditionalText, Color(0xFFC25E1A)) {
                    onConfigChange(config.copy(showAdditionalText = it, useCustomStyling = true))
                }
            }

            // 1: FONTS
            1 -> StudioPastelSectionCard(
                title = "Typography, Weights & Sizing",
                subtitle = "Applies bundled Google Fonts with live size, weight & italic styling",
                icon = Icons.Default.FontDownload,
                containerColor = Color(0xFFE4F4F0),
                borderColor = Color(0xFFADD9CE),
                accentColor = Color(0xFF0F766E)
            ) {
                StudioCompactChipRow(
                    label = "Title Font Family",
                    options = fontOptions,
                    selectedKey = config.titleFontFamily,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(titleFontFamily = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Subtitle Font Family",
                    options = fontOptions,
                    selectedKey = config.subtitleFontFamily,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(subtitleFontFamily = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Title Weight",
                    options = weightOptions,
                    selectedKey = config.titleFontWeight,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(titleFontWeight = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Subtitle Weight",
                    options = weightOptions,
                    selectedKey = config.subtitleFontWeight,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(subtitleFontWeight = it, useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Title Size",
                    value = config.titleFontSizeSp.toFloat(),
                    valueRange = 10f..22f,
                    valueLabel = "${config.titleFontSizeSp} sp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onConfigChange(config.copy(titleFontSizeSp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Subtitle Size",
                    value = config.subtitleFontSizeSp.toFloat(),
                    valueRange = 7f..14f,
                    valueLabel = "${config.subtitleFontSizeSp} sp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onConfigChange(config.copy(subtitleFontSizeSp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Slogan Size",
                    value = config.additionalFontSizeSp.toFloat(),
                    valueRange = 6f..13f,
                    valueLabel = "${config.additionalFontSizeSp} sp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onConfigChange(config.copy(additionalFontSizeSp = it.roundToInt(), useCustomStyling = true)) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow(
                            label = "Italic Title",
                            checked = config.titleFontStyle.equals("Italic", ignoreCase = true),
                            accentColor = Color(0xFF0F766E),
                            onCheckedChange = {
                                onConfigChange(config.copy(titleFontStyle = if (it) "Italic" else "Normal", useCustomStyling = true))
                            }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow(
                            label = "Italic Subtitle",
                            checked = config.subtitleFontStyle.equals("Italic", ignoreCase = true),
                            accentColor = Color(0xFF0F766E),
                            onCheckedChange = {
                                onConfigChange(config.copy(subtitleFontStyle = if (it) "Italic" else "Normal", useCustomStyling = true))
                            }
                        )
                    }
                }
            }

            // 2: BACKGROUND
            2 -> StudioPastelSectionCard(
                title = "Header Background (Solid, Gradient & Image)",
                subtitle = "Customize background mode, gradient direction, or upload a custom banner image",
                icon = Icons.Default.Wallpaper,
                containerColor = Color(0xFFFDECF0),
                borderColor = Color(0xFFF2BFD0),
                accentColor = Color(0xFFBE185D)
            ) {
                StudioCompactChipRow(
                    label = "Background Mode",
                    options = listOf("SOLID" to "Solid Color", "GRADIENT" to "Gradient", "IMAGE" to "Image Banner"),
                    selectedKey = config.backgroundType,
                    accentColor = Color(0xFFBE185D),
                    onSelect = { onConfigChange(config.copy(backgroundType = it, useCustomStyling = true)) }
                )

                when (config.backgroundType.uppercase()) {
                    "SOLID" -> {
                        StudioCompactColorField(
                            label = "Header Solid Background Color",
                            hexValue = config.backgroundColorStringHex,
                            fallbackLong = 0xFFFFB300,
                            onHexSelected = { onConfigChange(config.copy(backgroundColorStringHex = it, useCustomStyling = true)) }
                        )
                    }
                    "GRADIENT" -> {
                        StudioCompactChipRow(
                            label = "Gradient Preset",
                            options = listOf(
                                "CUSTOM" to "Custom Colors",
                                "SUNSET_GOLD" to "Sunset Gold",
                                "ROYAL_GOLD" to "Royal Indigo",
                                "EMERALD_LUX" to "Emerald Lux",
                                "CRIMSON_SUNSET" to "Crimson",
                                "MIDNIGHT_PURPLE" to "Amethyst",
                                "NAVY_GOLD" to "Navy Gold"
                            ),
                            selectedKey = config.gradientPreset,
                            accentColor = Color(0xFFBE185D),
                            onSelect = { onConfigChange(config.copy(gradientPreset = it, useCustomStyling = true)) }
                        )
                        StudioCompactChipRow(
                            label = "Gradient Direction",
                            options = listOf("HORIZONTAL" to "Horizontal", "VERTICAL" to "Vertical", "DIAGONAL" to "Diagonal"),
                            selectedKey = config.gradientDirection,
                            accentColor = Color(0xFFBE185D),
                            onSelect = { onConfigChange(config.copy(gradientDirection = it, useCustomStyling = true)) }
                        )
                        if (config.gradientPreset.equals("CUSTOM", ignoreCase = true)) {
                            StudioCompactColorField(
                                label = "Gradient Start Color",
                                hexValue = config.gradientStartColorHex,
                                fallbackLong = 0xFFFF9800,
                                onHexSelected = { onConfigChange(config.copy(gradientStartColorHex = it, useCustomStyling = true)) }
                            )
                            StudioCompactColorField(
                                label = "Gradient End Color",
                                hexValue = config.gradientEndColorHex,
                                fallbackLong = 0xFFF57C00,
                                onHexSelected = { onConfigChange(config.copy(gradientEndColorHex = it, useCustomStyling = true)) }
                            )
                        }
                    }
                    "IMAGE" -> {
                        if (config.backgroundImageUrl.isNotBlank()) {
                            AsyncImage(
                                model = config.backgroundImageUrl,
                                contentDescription = "Header background banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, Color(0xFFF2BFD0), RoundedCornerShape(10.dp))
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onUploadHeaderImage,
                                enabled = !isUploadingImage,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBE185D)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isUploadingImage) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 18.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Uploading banner"
                                    )
                                } else {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (config.backgroundImageUrl.isBlank()) "Upload Banner" else "Replace Banner",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (config.backgroundImageUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onConfigChange(config.copy(backgroundImageUrl = "", backgroundType = "GRADIENT", useCustomStyling = true)) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFBE185D)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text("Remove", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBE185D), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        StudioCompactSlider(
                            label = "Image Opacity",
                            value = config.imageOpacity,
                            valueRange = 0.2f..1f,
                            valueLabel = "${(config.imageOpacity * 100).roundToInt()}%",
                            accentColor = Color(0xFFBE185D),
                            onValueChange = { onConfigChange(config.copy(imageOpacity = it, useCustomStyling = true)) }
                        )
                        StudioCompactColorField(
                            label = "Image Tint Overlay Color",
                            hexValue = config.imageOverlayColorHex,
                            fallbackLong = 0xFF071224,
                            onHexSelected = { onConfigChange(config.copy(imageOverlayColorHex = it, useCustomStyling = true)) }
                        )
                        StudioCompactSlider(
                            label = "Overlay Opacity",
                            value = config.overlayOpacity,
                            valueRange = 0f..0.85f,
                            valueLabel = "${(config.overlayOpacity * 100).roundToInt()}%",
                            accentColor = Color(0xFFBE185D),
                            onValueChange = { onConfigChange(config.copy(overlayOpacity = it, useCustomStyling = true)) }
                        )
                    }
                }
            }

            // 3: COLORS & BORDERS
            3 -> StudioPastelSectionCard(
                title = "Text Colors, Center Pill & Borders",
                subtitle = "Fine-tune title/subtitle colors, text highlight, center capsule & outer frame",
                icon = Icons.Default.Palette,
                containerColor = Color(0xFFEBF5EA),
                borderColor = Color(0xFFBBDDB8),
                accentColor = Color(0xFF2E7D32)
            ) {
                StudioCompactColorField("Title Prefix Color", config.titleColorHex, 0xFF880E4F) {
                    onConfigChange(config.copy(titleColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Title Suffix Color", config.titleSuffixColorHex, 0xFFE65100) {
                    onConfigChange(config.copy(titleSuffixColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Subtitle Color", config.subtitleColorHex, 0xFF5D1049) {
                    onConfigChange(config.copy(subtitleColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Slogan Color", config.additionalColorHex, 0xFFB45309) {
                    onConfigChange(config.copy(additionalColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Title Text Highlight Color", config.titleTextHighlightColorHex, 0xFFFFF3C4) {
                    onConfigChange(config.copy(titleTextHighlightColorHex = it, titleTextHighlightOpacity = config.titleTextHighlightOpacity.coerceAtLeast(0.35f), useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Title Highlight Opacity",
                    value = config.titleTextHighlightOpacity,
                    valueRange = 0f..1f,
                    valueLabel = "${(config.titleTextHighlightOpacity * 100).roundToInt()}%",
                    accentColor = Color(0xFF2E7D32),
                    onValueChange = { onConfigChange(config.copy(titleTextHighlightOpacity = it, useCustomStyling = true)) }
                )
                StudioCompactColorField("Center Pill Background", config.titleContainerBgColorHex, 0xFFFFFFFF) {
                    onConfigChange(config.copy(titleContainerBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Center Pill Opacity",
                    value = config.titleContainerOpacity,
                    valueRange = 0f..1f,
                    valueLabel = "${(config.titleContainerOpacity * 100).roundToInt()}%",
                    accentColor = Color(0xFF2E7D32),
                    onValueChange = { onConfigChange(config.copy(titleContainerOpacity = it, useCustomStyling = true)) }
                )
                StudioCompactColorField("Center Pill Border", config.titleContainerBorderColorHex, 0xFFFFB300) {
                    onConfigChange(config.copy(titleContainerBorderColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Outer Header Border", config.headerBorderColorHex, 0xFFFFD700) {
                    onConfigChange(config.copy(headerBorderColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Premium Badge Background", config.premiumBgColorHex, 0xFF880E4F) {
                    onConfigChange(config.copy(premiumBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Premium Badge Text/Icon", config.premiumTextColorHex, 0xFFFFE082) {
                    onConfigChange(config.copy(premiumTextColorHex = it, useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Outer Corner Radius",
                    value = config.cornerRadiusDp.toFloat(),
                    valueRange = 0f..36f,
                    valueLabel = "${config.cornerRadiusDp} dp",
                    accentColor = Color(0xFF2E7D32),
                    onValueChange = { onConfigChange(config.copy(cornerRadiusDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Center Pill Radius",
                    value = config.titleContainerCornerRadiusDp.toFloat(),
                    valueRange = 4f..30f,
                    valueLabel = "${config.titleContainerCornerRadiusDp} dp",
                    accentColor = Color(0xFF2E7D32),
                    onValueChange = { onConfigChange(config.copy(titleContainerCornerRadiusDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Outer Border Thickness",
                    value = config.headerBorderThicknessDp.toFloat(),
                    valueRange = 0f..4f,
                    valueLabel = "${config.headerBorderThicknessDp} dp",
                    accentColor = Color(0xFF2E7D32),
                    onValueChange = { onConfigChange(config.copy(headerBorderThicknessDp = it.roundToInt(), useCustomStyling = true)) }
                )
            }

            // 4: ICONS & LAYOUT
            else -> StudioPastelSectionCard(
                title = "Action Buttons, Icons & Layout Spacing",
                subtitle = "Show/hide icons, pick icon styles, and tune button sizes & header spacing",
                icon = Icons.Default.Tune,
                containerColor = Color(0xFFFAF3E6),
                borderColor = Color(0xFFE0D1B8),
                accentColor = Color(0xFF9A4612)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("Menu Icon", config.showMenu, Color(0xFF9A4612)) {
                            onConfigChange(config.copy(showMenu = it, useCustomStyling = true))
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("App Icon", config.showAppIcon, Color(0xFF9A4612)) {
                            onConfigChange(config.copy(showAppIcon = it, useCustomStyling = true))
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("Premium", config.showPremium, Color(0xFF9A4612)) {
                            onConfigChange(config.copy(showPremium = it, useCustomStyling = true))
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("Alerts", config.showNotifications, Color(0xFF9A4612)) {
                            onConfigChange(config.copy(showNotifications = it, useCustomStyling = true))
                        }
                    }
                }
                StudioCompactChipRow(
                    label = "Menu Button Icon",
                    options = listOf("Menu" to "Menu", "MenuOpen" to "Menu Open", "Widgets" to "Widgets", "GridView" to "Grid", "Apps" to "Apps"),
                    selectedKey = config.iconSelectionMenu,
                    accentColor = Color(0xFF9A4612),
                    onSelect = { onConfigChange(config.copy(iconSelectionMenu = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "App Badge Icon",
                    options = listOf("School" to "Graduation", "AutoAwesome" to "Sparkle", "WorkspacePremium" to "Badge", "Star" to "Star", "Workspace" to "Briefcase"),
                    selectedKey = config.iconSelectionAppIcon,
                    accentColor = Color(0xFF9A4612),
                    onSelect = { onConfigChange(config.copy(iconSelectionAppIcon = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Notification Icon",
                    options = listOf("Notifications" to "Bell", "NotificationsActive" to "Ringing Bell"),
                    selectedKey = config.iconSelectionNotifications,
                    accentColor = Color(0xFF9A4612),
                    onSelect = { onConfigChange(config.copy(iconSelectionNotifications = it, useCustomStyling = true)) }
                )
                StudioCompactToggleRow("Header Star / Emblem Visible", config.headerEmblemEnabled, Color(0xFF9A4612)) {
                    onConfigChange(config.copy(headerEmblemEnabled = it, useCustomStyling = true))
                }
                StudioCompactChipRow(
                    label = "Header Star Icon Type",
                    options = listOf("AutoAwesome" to "Sparkles", "Star" to "Star", "Shield" to "Shield", "Crown" to "Crown", "WorkspacePremium" to "Badge"),
                    selectedKey = config.headerEmblemIcon,
                    accentColor = Color(0xFF9A4612),
                    onSelect = { onConfigChange(config.copy(headerEmblemIcon = it, useCustomStyling = true)) }
                )
                OutlinedTextField(
                    value = config.headerEmblemCustomImageUrl,
                    onValueChange = { onConfigChange(config.copy(headerEmblemCustomImageUrl = it, useCustomStyling = true)) },
                    label = { Text("Header Star Custom Image URL (Optional)") },
                    placeholder = { Text("https://example.com/custom-star.png") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF9A4612)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                StudioCompactColorField("Header Star / Emblem Color", config.headerEmblemColorHex, 0xFFE5A100) {
                    onConfigChange(config.copy(headerEmblemColorHex = it, useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Header Star Size",
                    value = config.headerEmblemSizeDp.toFloat(),
                    valueRange = 14f..36f,
                    valueLabel = "${config.headerEmblemSizeDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(headerEmblemSizeDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactColorField("Action Button Background", config.buttonBgColorHex, 0xFFFFFDF8) {
                    onConfigChange(config.copy(buttonBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Action Button Border", config.buttonBorderColorHex, 0xFFFFB300) {
                    onConfigChange(config.copy(buttonBorderColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Action Button Icon Color", config.buttonIconColorHex, 0xFFE65100) {
                    onConfigChange(config.copy(buttonIconColorHex = it, useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Button Size",
                    value = config.buttonSizeDp.toFloat(),
                    valueRange = 28f..42f,
                    valueLabel = "${config.buttonSizeDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(buttonSizeDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Icon Size",
                    value = config.iconSizeDp.toFloat(),
                    valueRange = 14f..24f,
                    valueLabel = "${config.iconSizeDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(iconSizeDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Button Corner Radius",
                    value = config.buttonCornerRadiusDp.toFloat(),
                    valueRange = 4f..22f,
                    valueLabel = "${config.buttonCornerRadiusDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(buttonCornerRadiusDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Header Vertical Padding",
                    value = config.headerPaddingVerticalDp.toFloat(),
                    valueRange = 2f..14f,
                    valueLabel = "${config.headerPaddingVerticalDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(headerPaddingVerticalDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Item Spacing",
                    value = config.itemSpacingDp.toFloat(),
                    valueRange = 2f..12f,
                    valueLabel = "${config.itemSpacingDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(itemSpacingDp = it.roundToInt(), useCustomStyling = true)) }
                )
            }
        }
    }
}
