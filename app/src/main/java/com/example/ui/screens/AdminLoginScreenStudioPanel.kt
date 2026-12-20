package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.AppTenantModel
import com.example.model.LoginHeaderConfigModel
import com.example.ui.components.AppscGroup2HeaderCard
import com.example.ui.components.AppscTopSlogan
import com.example.ui.components.adminOutlinedTextFieldColors
import com.example.ui.components.getTopBarFontFamilyByName
import com.example.ui.components.parseHexColor
import com.example.util.TypographyStudioManager
import kotlin.math.roundToInt

/**
 * Advanced Login Screen Customization Studio Panel.
 * Includes a faithful interactive Live Login Screen Preview and compact pastel-premium controls
 * for Texts, Typography, Buttons, Cards & Logo, and Screen Background & Layout.
 */
@Composable
fun AdminLoginScreenStudioPanel(
    config: LoginHeaderConfigModel,
    previewApp: AppTenantModel,
    onConfigChange: (LoginHeaderConfigModel) -> Unit,
    onUploadScreenBgImage: () -> Unit,
    onUploadLogoImage: () -> Unit,
    isUploadingImage: Boolean
) {
    var activeSubTab by remember { mutableIntStateOf(0) }

    val fontOptions = remember {
        listOf("Serif" to "Classic Serif") +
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
        "Typography",
        "Buttons",
        "Cards & Logo",
        "Background",
        "Carousel"
    )

    // Preview config resolving empty title/subtitle to selected app for authentic live preview
    val previewConfig = remember(config, previewApp) {
        config.copy(
            cardTitle = config.cardTitle.ifBlank { previewApp.name.uppercase() },
            cardSubtitle = config.cardSubtitle.ifBlank { previewApp.shortName.ifBlank { "PREPARATION PORTAL" }.uppercase() }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // LIVE LOGIN SCREEN PREVIEW
        StudioPastelSectionCard(
            title = "Live Login Screen Preview",
            subtitle = "Previewing ${previewApp.name} • Instant layout & theme reflection",
            icon = Icons.Default.PhoneAndroid,
            containerColor = Color(0xFFEDE8FA),
            borderColor = Color(0xFFD5C8F2),
            accentColor = Color(0xFF6D28D9)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Background: ${config.screenBgType}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF4C1D95),
                    maxLines = 1,
                    softWrap = false
                )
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
                        text = if (config.useCustomStyling) "Custom: ON" else "Classic Theme",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (config.useCustomStyling) Color(0xFF0E5E45) else Color(0xFF9A4612),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            LoginScreenLiveMiniPreview(config = previewConfig)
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
                    color = if (selected) Color(0xFF6D28D9) else Color(0xFFFAF3E6),
                    border = BorderStroke(
                        1.dp,
                        if (selected) Color(0xFF6D28D9) else Color(0xFFDFD2BC)
                    ),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("login_studio_subtab_$idx")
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
            // 0: TEXTS & LABELS
            0 -> StudioPastelSectionCard(
                title = "Login Texts, Labels & Button Copy",
                subtitle = "Customize every headline, slogan, badge, and action button label",
                icon = Icons.Default.EditNote,
                containerColor = Color(0xFFFFEFE2),
                borderColor = Color(0xFFF3C69F),
                accentColor = Color(0xFFC25E1A)
            ) {
                OutlinedTextField(
                    value = config.cardTitle,
                    onValueChange = { onConfigChange(config.copy(cardTitle = it, useCustomStyling = true)) },
                    label = { Text("Brand Title (blank = App Name)") },
                    placeholder = { Text(previewApp.name.uppercase()) },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = config.loginBadgeText,
                    onValueChange = { onConfigChange(config.copy(loginBadgeText = it, useCustomStyling = true)) },
                    label = { Text("Login Card Badge Label") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = config.googleButtonText,
                    onValueChange = { onConfigChange(config.copy(googleButtonText = it, useCustomStyling = true)) },
                    label = { Text("Google Sign-In Button Text") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = config.emailButtonText,
                    onValueChange = { onConfigChange(config.copy(emailButtonText = it, useCustomStyling = true)) },
                    label = { Text("Email Login Button Text") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = config.createAccountButtonText,
                    onValueChange = { onConfigChange(config.copy(createAccountButtonText = it, useCustomStyling = true)) },
                    label = { Text("Create Account Button Text") },
                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = config.forgotPasswordText,
                        onValueChange = { onConfigChange(config.copy(forgotPasswordText = it, useCustomStyling = true)) },
                        label = { Text("Forgot Password") },
                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = config.helpButtonText,
                        onValueChange = { onConfigChange(config.copy(helpButtonText = it, useCustomStyling = true)) },
                        label = { Text("Help Link") },
                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFC25E1A)),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            }

            // 1: TYPOGRAPHY & ALIGNMENT
            1 -> StudioPastelSectionCard(
                title = "Typography, Weights & Alignment",
                subtitle = "Choose bundled font family, text sizes, italic style & text alignment",
                icon = Icons.Default.FontDownload,
                containerColor = Color(0xFFE4F4F0),
                borderColor = Color(0xFFADD9CE),
                accentColor = Color(0xFF0F766E)
            ) {
                StudioCompactChipRow(
                    label = "Login Font Family",
                    options = fontOptions,
                    selectedKey = config.fontFamily,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(fontFamily = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Title Font Weight",
                    options = weightOptions,
                    selectedKey = config.titleFontWeight,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(titleFontWeight = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Subtitle Font Weight",
                    options = weightOptions,
                    selectedKey = config.subtitleFontWeight,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(subtitleFontWeight = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Header Content Alignment",
                    options = listOf("LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right"),
                    selectedKey = config.contentAlignment,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(contentAlignment = it, useCustomStyling = true)) }
                )
                StudioCompactChipRow(
                    label = "Slogan Alignment",
                    options = listOf("START" to "Left", "CENTER" to "Center", "END" to "Right"),
                    selectedKey = config.sloganAlignment,
                    accentColor = Color(0xFF0F766E),
                    onSelect = { onConfigChange(config.copy(sloganAlignment = it, useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Title Font Size",
                    value = config.titleFontSizeSp.toFloat(),
                    valueRange = 14f..28f,
                    valueLabel = "${config.titleFontSizeSp} sp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onConfigChange(config.copy(titleFontSizeSp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Subtitle Font Size",
                    value = config.subtitleFontSizeSp.toFloat(),
                    valueRange = 10f..18f,
                    valueLabel = "${config.subtitleFontSizeSp} sp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onConfigChange(config.copy(subtitleFontSizeSp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Button Text Size",
                    value = config.buttonFontSizeSp.toFloat(),
                    valueRange = 12f..18f,
                    valueLabel = "${config.buttonFontSizeSp} sp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onConfigChange(config.copy(buttonFontSizeSp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Slogan Font Size",
                    value = config.sloganFontSizeSp.toFloat(),
                    valueRange = 11f..22f,
                    valueLabel = "${config.sloganFontSizeSp} sp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onConfigChange(config.copy(sloganFontSizeSp = it.roundToInt(), useCustomStyling = true)) }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("Italic Title", config.isTitleItalic, Color(0xFF0F766E)) {
                            onConfigChange(config.copy(isTitleItalic = it, useCustomStyling = true))
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        StudioCompactToggleRow("Italic Slogan", config.isSloganItalic, Color(0xFF0F766E)) {
                            onConfigChange(config.copy(isSloganItalic = it, useCustomStyling = true))
                        }
                    }
                }
            }

            // 2: BUTTONS STYLING
            2 -> StudioPastelSectionCard(
                title = "Login Buttons Colors, Borders & Radius",
                subtitle = "Customize Google, Email, and Create Account buttons independently",
                icon = Icons.Default.SmartButton,
                containerColor = Color(0xFFFDECF0),
                borderColor = Color(0xFFF2BFD0),
                accentColor = Color(0xFFBE185D)
            ) {
                StudioCompactColorField("Google Button Background", config.googleBtnBgColorHex, 0xFFFFE8D6) {
                    onConfigChange(config.copy(googleBtnBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Google Button Text", config.googleBtnTextColorHex, 0xFF2B1A12) {
                    onConfigChange(config.copy(googleBtnTextColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Google Button Border", config.googleBtnBorderColorHex, 0xFFE6C687) {
                    onConfigChange(config.copy(googleBtnBorderColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Email Button Background", config.emailBtnBgColorHex, 0xFF6B114D) {
                    onConfigChange(config.copy(emailBtnBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Email Button Text", config.emailBtnTextColorHex, 0xFFFFFFFF) {
                    onConfigChange(config.copy(emailBtnTextColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Create Account Background", config.createAccountBtnBgColorHex, 0xFFFCE4EC) {
                    onConfigChange(config.copy(createAccountBtnBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Create Account Text", config.createAccountBtnTextColorHex, 0xFF520935) {
                    onConfigChange(config.copy(createAccountBtnTextColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Create Account Border", config.createAccountBtnBorderColorHex, 0xFF520935) {
                    onConfigChange(config.copy(createAccountBtnBorderColorHex = it, useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Button Corner Radius",
                    value = config.buttonCornerRadiusDp.toFloat(),
                    valueRange = 8f..32f,
                    valueLabel = "${config.buttonCornerRadiusDp} dp",
                    accentColor = Color(0xFFBE185D),
                    onValueChange = { onConfigChange(config.copy(buttonCornerRadiusDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Button Border Thickness",
                    value = config.buttonBorderThicknessDp.toFloat(),
                    valueRange = 0f..4f,
                    valueLabel = "${config.buttonBorderThicknessDp} dp",
                    accentColor = Color(0xFFBE185D),
                    onValueChange = { onConfigChange(config.copy(buttonBorderThicknessDp = it.roundToInt(), useCustomStyling = true)) }
                )
            }

            // 3: CURRENT LOGIN CARD & BRAND COLORS
            3 -> StudioPastelSectionCard(
                title = "Current Login Card & Brand Colors",
                subtitle = "Customize the live brand title, badge, login card, and action colors",
                icon = Icons.Default.Palette,
                containerColor = Color(0xFFEBF5EA),
                borderColor = Color(0xFFBBDDB8),
                accentColor = Color(0xFF2E7D32)
            ) {
                StudioCompactColorField("Brand Accent / Border", config.cardBorderColorHex, 0xFFD4AF37) {
                    onConfigChange(config.copy(cardBorderColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Brand Title Color", config.headerTitleColorHex, 0xFF520935) {
                    onConfigChange(config.copy(headerTitleColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Login Card Surface", config.loginCardBgColorHex, 0xFFFBF3E4) {
                    onConfigChange(config.copy(loginCardBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Login Card Border", config.loginCardBorderColorHex, 0xFFD4AF37) {
                    onConfigChange(config.copy(loginCardBorderColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Login Badge Background", config.loginBadgeBgColorHex, 0xFFFCE4EC) {
                    onConfigChange(config.copy(loginBadgeBgColorHex = it, useCustomStyling = true))
                }
                StudioCompactColorField("Login Badge Text", config.loginBadgeTextColorHex, 0xFF520935) {
                    onConfigChange(config.copy(loginBadgeTextColorHex = it, useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Login Card Radius",
                    value = config.loginCardCornerRadiusDp.toFloat(),
                    valueRange = 10f..34f,
                    valueLabel = "${config.loginCardCornerRadiusDp} dp",
                    accentColor = Color(0xFF2E7D32),
                    onValueChange = {
                        val r = it.roundToInt()
                        onConfigChange(config.copy(loginCardCornerRadiusDp = r, cardCornerRadiusDp = r, useCustomStyling = true))
                    }
                )
            }

            // 4: SCREEN BACKGROUND & LAYOUT SPACING
            4 -> StudioPastelSectionCard(
                title = "Screen Background, Spacing & Padding",
                subtitle = "Solid color, smooth gradient, or full-screen background image with overlay",
                icon = Icons.Default.Wallpaper,
                containerColor = Color(0xFFFAF3E6),
                borderColor = Color(0xFFE0D1B8),
                accentColor = Color(0xFF9A4612)
            ) {
                StudioCompactChipRow(
                    label = "Screen Background Mode",
                    options = listOf("SOLID" to "Solid Color", "GRADIENT" to "Gradient", "IMAGE" to "Background Image"),
                    selectedKey = config.screenBgType,
                    accentColor = Color(0xFF9A4612),
                    onSelect = { onConfigChange(config.copy(screenBgType = it, useCustomStyling = true)) }
                )
                when (config.screenBgType.uppercase()) {
                    "SOLID" -> {
                        StudioCompactColorField("Screen Background Color", config.screenBgColorHex, 0xFFF37000) {
                            onConfigChange(config.copy(screenBgColorHex = it, useCustomStyling = true))
                        }
                    }
                    "GRADIENT" -> {
                        StudioCompactColorField("Gradient Top Color", config.screenBgColorHex, 0xFFF37000) {
                            onConfigChange(config.copy(screenBgColorHex = it, useCustomStyling = true))
                        }
                        StudioCompactColorField("Gradient Bottom Color", config.screenBgGradientEndHex, 0xFFF59E0B) {
                            onConfigChange(config.copy(screenBgGradientEndHex = it, useCustomStyling = true))
                        }
                    }
                    "IMAGE" -> {
                        if (config.screenBgImageUrl.isNotBlank()) {
                            AsyncImage(
                                model = config.screenBgImageUrl,
                                contentDescription = "Login screen background",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(84.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, Color(0xFFE0D1B8), RoundedCornerShape(10.dp))
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onUploadScreenBgImage,
                                enabled = !isUploadingImage,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9A4612)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isUploadingImage) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 18.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Uploading background"
                                    )
                                } else {
                                    Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (config.screenBgImageUrl.isBlank()) "Upload Background" else "Replace Background",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (config.screenBgImageUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onConfigChange(config.copy(screenBgImageUrl = "", screenBgType = "SOLID", useCustomStyling = true)) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF9A4612)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text("Remove", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9A4612), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        StudioCompactColorField("Overlay Tint Color", config.screenBgOverlayColorHex, 0xFF000000) {
                            onConfigChange(config.copy(screenBgOverlayColorHex = it, useCustomStyling = true))
                        }
                        StudioCompactSlider(
                            label = "Overlay Opacity",
                            value = config.screenBgOverlayOpacity,
                            valueRange = 0f..0.8f,
                            valueLabel = "${(config.screenBgOverlayOpacity * 100).roundToInt()}%",
                            accentColor = Color(0xFF9A4612),
                            onValueChange = { onConfigChange(config.copy(screenBgOverlayOpacity = it, useCustomStyling = true)) }
                        )
                    }
                    else -> {}
                }
                StudioCompactSlider(
                    label = "Section Vertical Spacing",
                    value = config.sectionSpacingDp.toFloat(),
                    valueRange = 4f..22f,
                    valueLabel = "${config.sectionSpacingDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(sectionSpacingDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Login Card Horizontal Padding",
                    value = config.cardPaddingHorizontalDp.toFloat(),
                    valueRange = 10f..28f,
                    valueLabel = "${config.cardPaddingHorizontalDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(cardPaddingHorizontalDp = it.roundToInt(), useCustomStyling = true)) }
                )
                StudioCompactSlider(
                    label = "Login Card Vertical Padding",
                    value = config.cardPaddingVerticalDp.toFloat(),
                    valueRange = 8f..24f,
                    valueLabel = "${config.cardPaddingVerticalDp} dp",
                    accentColor = Color(0xFF9A4612),
                    onValueChange = { onConfigChange(config.copy(cardPaddingVerticalDp = it.roundToInt(), useCustomStyling = true)) }
                )
            }
            5 -> StudioPastelSectionCard(
                title = "Login Carousel",
                subtitle = "Control the current login poster carousel",
                icon = Icons.Default.ViewCarousel,
                containerColor = Color(0xFFE8F5F2),
                borderColor = Color(0xFFADD9CE),
                accentColor = Color(0xFF0F766E)
            ) {
                StudioCompactToggleRow(
                    "Show Login Carousel",
                    config.isCarouselEnabled,
                    Color(0xFF0F766E)
                ) {
                    onConfigChange(config.copy(isCarouselEnabled = it, useCustomStyling = true))
                }
                StudioCompactSlider(
                    label = "Carousel Height",
                    value = config.carouselHeightDp.toFloat(),
                    valueRange = 120f..320f,
                    valueLabel = "${config.carouselHeightDp} dp",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = {
                        onConfigChange(
                            config.copy(
                                carouselHeightDp = it.roundToInt(),
                                useCustomStyling = true
                            )
                        )
                    }
                )
                StudioCompactSlider(
                    label = "Auto-scroll Delay",
                    value = config.carouselAutoScrollMs.toFloat(),
                    valueRange = 1500f..15000f,
                    valueLabel = "${config.carouselAutoScrollMs / 1000L}s",
                    accentColor = Color(0xFF0F766E),
                    onValueChange = {
                        onConfigChange(
                            config.copy(
                                carouselAutoScrollMs = it.toLong(),
                                useCustomStyling = true
                            )
                        )
                    }
                )
            }
            else -> {}
        }
    }
}

@Composable
private fun LoginScreenLiveMiniPreview(config: LoginHeaderConfigModel) {
    val isCustom = config.useCustomStyling
    val bgStart = if (isCustom) parseHexColor(config.screenBgColorHex, Color(0xFFF37000)) else Color(0xFFF37000)
    val bgEnd = if (isCustom) parseHexColor(config.screenBgGradientEndHex, Color(0xFFF59E0B)) else Color(0xFFF59E0B)
    val resolvedFont = remember(config.fontFamily, isCustom) {
        if (isCustom) getTopBarFontFamilyByName(config.fontFamily) else androidx.compose.ui.text.font.FontFamily.Serif
    }
    val cardBg = if (isCustom) parseHexColor(config.loginCardBgColorHex, Color(0xFFFBF3E4)) else Color(0xFFFBF3E4)
    val cardBorder = if (isCustom) parseHexColor(config.loginCardBorderColorHex, Color(0xFFD4AF37)) else Color(0xFFD4AF37)
    val cardRadius = if (isCustom) config.loginCardCornerRadiusDp.coerceIn(10, 34).dp else 22.dp
    val badgeBg = if (isCustom) parseHexColor(config.loginBadgeBgColorHex, Color(0xFFFCE4EC)) else Color(0xFFFCE4EC)
    val badgeText = if (isCustom) parseHexColor(config.loginBadgeTextColorHex, Color(0xFF520935)) else Color(0xFF520935)
    val brandText = if (isCustom) parseHexColor(config.headerTitleColorHex, Color(0xFF0A2B7E)) else Color(0xFF0A2B7E)
    val btnRadius = if (isCustom) config.buttonCornerRadiusDp.coerceIn(8, 32).dp else 22.dp
    val btnBorderWidth = if (isCustom) config.buttonBorderThicknessDp.coerceIn(0, 4).dp else 1.5.dp

    val gBg = if (isCustom) parseHexColor(config.googleBtnBgColorHex, Color(0xFFFFE8D6)) else Color(0xFFFFE8D6)
    val gTxt = if (isCustom) parseHexColor(config.googleBtnTextColorHex, Color(0xFF2B1A12)) else Color(0xFF2B1A12)
    val gBdr = if (isCustom) parseHexColor(config.googleBtnBorderColorHex, Color(0xFFE6C687)) else Color(0xFFE6C687)
    val eBg = if (isCustom) parseHexColor(config.emailBtnBgColorHex, Color(0xFF6B114D)) else Color(0xFF6B114D)
    val eTxt = if (isCustom) parseHexColor(config.emailBtnTextColorHex, Color.White) else Color.White
    val eBdr = if (isCustom) parseHexColor(config.emailBtnBorderColorHex, Color(0xFF470836)) else Color(0xFF470836)
    val cBg = if (isCustom) parseHexColor(config.createAccountBtnBgColorHex, Color(0xFFFCE4EC)) else Color(0xFFFCE4EC)
    val cTxt = if (isCustom) parseHexColor(config.createAccountBtnTextColorHex, Color(0xFF520935)) else Color(0xFF520935)
    val cBdr = if (isCustom) parseHexColor(config.createAccountBtnBorderColorHex, Color(0xFF520935)) else Color(0xFF520935)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(
                when {
                    isCustom && config.screenBgType.equals("GRADIENT", ignoreCase = true) ->
                        Modifier.background(Brush.verticalGradient(listOf(bgStart, bgEnd)))
                    else ->
                        Modifier.background(bgStart)
                }
            )
            .border(1.dp, Color(0xFFD5C8F2), RoundedCornerShape(14.dp))
    ) {
        if (isCustom && config.screenBgType.equals("IMAGE", ignoreCase = true) && config.screenBgImageUrl.isNotBlank()) {
            AsyncImage(
                model = config.screenBgImageUrl,
                contentDescription = "Preview login background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        parseHexColor(config.screenBgOverlayColorHex, Color.Black)
                            .copy(alpha = config.screenBgOverlayOpacity.coerceIn(0f, 0.85f))
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(config.sectionSpacingDp.coerceIn(4, 16).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = config.cardTitle.ifBlank { "LEARNING ACADEMY" },
                fontSize = config.titleFontSizeSp.coerceIn(20, 40).sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = resolvedFont,
                color = brandText,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeBg,
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Text(
                    text = config.loginBadgeText.ifBlank { "CANDIDATE LOGIN" },
                    fontSize = config.subtitleFontSizeSp.coerceIn(11, 28).sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = resolvedFont,
                    color = badgeText,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            if (config.isCarouselEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(config.carouselHeightDp.coerceIn(120, 220).dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    parseHexColor(config.screenBgColorHex, Color(0xFFFF8638)),
                                    parseHexColor(config.screenBgGradientEndHex, Color(0xFF7ED8C8))
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Login poster carousel",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(cardRadius),
                color = cardBg,
                border = BorderStroke(1.5.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = config.cardPaddingHorizontalDp.coerceIn(10, 24).dp,
                            vertical = config.cardPaddingVerticalDp.coerceIn(8, 18).dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeBg,
                        border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = config.loginBadgeText.ifBlank { "CANDIDATE LOGIN" },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = resolvedFont,
                            color = badgeText,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }

                    // Google button preview
                    Surface(
                        shape = RoundedCornerShape(btnRadius),
                        color = gBg,
                        border = if (btnBorderWidth > 0.dp) BorderStroke(btnBorderWidth, gBdr) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = config.googleButtonText.ifBlank { "Continue with Google" },
                            fontSize = (config.buttonFontSizeSp.coerceIn(11, 16) - 2).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = resolvedFont,
                            color = gTxt,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 10.dp)
                        )
                    }

                    // Email button preview
                    Surface(
                        shape = RoundedCornerShape(btnRadius),
                        color = eBg,
                        border = if (btnBorderWidth > 0.dp) BorderStroke(btnBorderWidth, eBdr) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = config.emailButtonText.ifBlank { "Login with Email" },
                            fontSize = (config.buttonFontSizeSp.coerceIn(11, 16) - 2).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = resolvedFont,
                            color = eTxt,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 10.dp)
                        )
                    }

                    // Create account button preview
                    Surface(
                        shape = RoundedCornerShape(btnRadius),
                        color = cBg,
                        border = if (btnBorderWidth > 0.dp) BorderStroke(btnBorderWidth, cBdr) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = config.createAccountButtonText.ifBlank { "Create New Account (Sign Up)" },
                            fontSize = (config.buttonFontSizeSp.coerceIn(11, 16) - 2).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = resolvedFont,
                            color = cTxt,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp, horizontal = 10.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = config.forgotPasswordText.ifBlank { "Forgot Password?" },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = config.helpButtonText.ifBlank { "Login & Account Help" },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
