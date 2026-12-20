package com.example.ui.components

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.data.SampleData
import com.example.model.CardTypeAppearanceConfig
import com.example.util.FontCustomizationCategory
import com.example.util.ImageStorageManager
import com.example.util.TypographyStudioManager
import kotlinx.coroutines.launch

private data class StudioColorSwatch(
    val name: String,
    val hex: String
)

private val PREMIUM_PLAIN_SWATCHES = listOf(
    StudioColorSwatch("Champagne", "#F6E7D4"),
    StudioColorSwatch("Blush Pink", "#FADADD"),
    StudioColorSwatch("Soft Peach", "#FDE2CF"),
    StudioColorSwatch("Lavender", "#E9E1F8"),
    StudioColorSwatch("Soft Coral", "#F9C6BA"),
    StudioColorSwatch("Sage Mist", "#D8ECE3"),
    StudioColorSwatch("Dusty Rose", "#E8C1C9"),
    StudioColorSwatch("Soft Teal", "#CCEAE7"),
    StudioColorSwatch("Buttercream", "#FAF0C8"),
    StudioColorSwatch("Imperial Gold", "#D4AF37"),
    StudioColorSwatch("Warm Terracotta", "#C97B63"),
    StudioColorSwatch("Royal Plum", "#4C1D95"),
    StudioColorSwatch("Deep Teal", "#115E59"),
    StudioColorSwatch("Midnight Ink", "#0F172A"),
    StudioColorSwatch("Crisp Ivory", "#FFFDF7"),
    StudioColorSwatch("Charcoal", "#1E293B")
)

private val TITLE_BACKGROUND_STYLES = listOf(
    "SOLID" to "Solid",
    "SOFT_GLASS" to "Soft Glass",
    "PILL_RIBBON" to "Pill Ribbon",
    "OUTLINED_TAG" to "Outlined Tag",
    "UNDERLINE_ACCENT" to "Accent Bar",
    "HIGHLIGHT_STRIP" to "Highlight Strip"
)

private val TEXT_CASE_STYLES = listOf(
    "DEFAULT" to "Default",
    "UPPERCASE" to "UPPERCASE",
    "TITLE_CASE" to "Title Case"
)

/**
 * Premium Admin Card Design Studio for Subjects, Units & Topics Cards.
 * Features compact horizontal controls, warm plain-colour surfaces (no dark or stark-white
 * backgrounds), full background/border/shadow/opacity/title-area/text-effect controls,
 * and a real-time card preview. Strictly scoped to Subjects, Units & Topics only;
 * Sets & Subtopics names remain permanently shadow-free.
 */
@Composable
fun AdminCardDesignStudio(
    selectedType: String,
    appearance: CardTypeAppearanceConfig,
    onSelectedType: (String) -> Unit,
    onAppearanceChanged: (CardTypeAppearanceConfig) -> Unit,
    onCopyToAllTypes: (() -> Unit)? = null,
    onResetSelectedType: (() -> Unit)? = null,
    title: String = "Subjects, Units & Topics Card Design Studio",
    typeOptions: List<String> = listOf("SUBJECT", "UNIT", "TOPIC"),
    appId: String = SampleData.currentActiveAppId.value
) {
    var activeSectionTab by remember { mutableIntStateOf(0) } // 0 = Background, 1 = Title Area, 2 = Typography & Effects

    val previewCategory = when (selectedType.uppercase()) {
        "UNIT" -> FontCustomizationCategory.UNITS
        "TOPIC" -> FontCustomizationCategory.TOPICS
        else -> FontCustomizationCategory.SUBJECTS
    }
    val previewTitle = when (selectedType.uppercase()) {
        "UNIT" -> "Unit 2 • Constitutional Framework"
        "TOPIC" -> "Fundamental Rights & Directive Principles"
        else -> "Indian Polity & Governance"
    }
    val previewSubtitle = when (selectedType.uppercase()) {
        "UNIT" -> "8 Topics • 24 Subtopics • 420 MCQs"
        "TOPIC" -> "Articles 12–51 • High-Yield Revision"
        else -> "6 Units • 32 Topics • 1,250 MCQs"
    }
    val previewLevel = when (selectedType.uppercase()) {
        "UNIT" -> HeaderLevel.UNIT
        "TOPIC" -> HeaderLevel.TOPIC
        else -> HeaderLevel.SUBJECT
    }

    val previewShape = RoundedCornerShape(appearance.cardCornerRadiusDp.coerceIn(0, 32).dp)
    val previewBorderColor = parseAppearanceColor(appearance.borderColorHex, Color(0xFFD4AF37))
    val previewContainerColor = cardContainerColor(appearance, Color(0xFF1E293B))

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFBF4E9), // Warm Champagne studio canvas
        border = BorderStroke(1.2.dp, Color(0xFFE3D2B7)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_card_design_studio")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Compact Header + Copy/Reset Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF3DEC0),
                        border = BorderStroke(1.dp, Color(0xFFDAB98A)),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF7C4A15),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = title,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            color = Color(0xFF2D1E12),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Admin-only styling synced to User App • Independent per card type",
                            fontSize = 10.5.sp,
                            color = Color(0xFF6B543E),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2. Card Type Switcher (Subjects / Units / Topics)
            if (typeOptions.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    typeOptions.forEach { type ->
                        val selected = selectedType.equals(type, ignoreCase = true)
                        val (label, chipBg, chipBorder, chipText) = when (type.uppercase()) {
                            "UNIT" -> Quad(
                                "Units Cards",
                                if (selected) Color(0xFF6D28D9) else Color(0xFFEDE6FA),
                                if (selected) Color(0xFF5B21B6) else Color(0xFFD0C0EE),
                                if (selected) Color(0xFFFFFDF7) else Color(0xFF4C1D95)
                            )
                            "TOPIC" -> Quad(
                                "Topics Cards",
                                if (selected) Color(0xFF0F766E) else Color(0xFFDDF1EE),
                                if (selected) Color(0xFF115E59) else Color(0xFFB4DDD7),
                                if (selected) Color(0xFFFFFDF7) else Color(0xFF115E59)
                            )
                            else -> Quad(
                                "Subjects Cards",
                                if (selected) Color(0xFFB45309) else Color(0xFFFBE6D4),
                                if (selected) Color(0xFF92400E) else Color(0xFFE7C2A2),
                                if (selected) Color(0xFFFFFDF7) else Color(0xFF7C2D12)
                            )
                        }
                        Surface(
                            onClick = { onSelectedType(type) },
                            shape = RoundedCornerShape(10.dp),
                            color = chipBg,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, chipBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .testTag("admin_card_type_${type.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = chipText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3. Live Realistic Card Preview
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF5EBDC),
                border = BorderStroke(1.dp, Color(0xFFDCC8A9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = null,
                                tint = Color(0xFF8A4F17),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "LIVE PREVIEW • ${selectedType.uppercase()} CARD",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF6B3E11),
                                maxLines = 1
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (onCopyToAllTypes != null) {
                                Surface(
                                    onClick = onCopyToAllTypes,
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFE6F3EE),
                                    border = BorderStroke(1.dp, Color(0xFFB3D8CB)),
                                    modifier = Modifier.testTag("admin_card_copy_all_btn")
                                ) {
                                    Text(
                                        text = "Apply to All 3",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F5C4A),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (onResetSelectedType != null) {
                                Surface(
                                    onClick = onResetSelectedType,
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFFCE7E9),
                                    border = BorderStroke(1.dp, Color(0xFFEABFC5)),
                                    modifier = Modifier.testTag("admin_card_reset_type_btn")
                                ) {
                                    Text(
                                        text = "Reset",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF9F1239),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Actual Rendered Card Preview matching HomeScreen / SyllabusExplorer
                    Card(
                        shape = previewShape,
                        colors = CardDefaults.cardColors(containerColor = previewContainerColor),
                        border = if (appearance.borderThicknessDp > 0f) {
                            BorderStroke(appearance.borderThicknessDp.dp, previewBorderColor)
                        } else null,
                        elevation = CardDefaults.cardElevation(defaultElevation = cardElevationDp(appearance)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .applyCardBackgroundShadow(appearance, previewShape)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(previewShape)
                        ) {
                            if (appearance.backgroundImageUrl.isNotBlank()) {
                                AppFhdImage(
                                    imageUrl = appearance.backgroundImageUrl,
                                    contentDescription = "${selectedType.uppercase()} background preview",
                                    cacheBustKey = "studio_bg_${selectedType}_${appearance.backgroundImageUrl.hashCode()}",
                                    contentScale = ContentScale.Crop,
                                    preserveAspectRatio = false,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (appearance.backgroundImageUrl.isNotBlank()) {
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    previewContainerColor.copy(alpha = (appearance.cardBackgroundOpacity * 0.45f).coerceIn(0.10f, 0.72f)),
                                                    previewContainerColor.copy(alpha = (appearance.cardBackgroundOpacity * 0.65f).coerceIn(0.18f, 0.85f))
                                                )
                                            )
                                        } else {
                                            cardAppearanceBrush(appearance)
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = Color(0xFFFDE68A).copy(alpha = 0.92f)
                                    ) {
                                        Text(
                                            text = "${selectedType.uppercase()} PREVIEW",
                                            color = Color(0xFF78350F),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = Color(0xFF16A34A)
                                    ) {
                                        Text(
                                            text = "100% FREE",
                                            color = Color.White,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                CardTitleBadge(
                                    text = previewTitle,
                                    subtitle = previewSubtitle,
                                    appearance = appearance,
                                    maxLines = 2,
                                    typographyCategory = previewCategory,
                                    allowTextShadow = true
                                )

                                    val statisticsBackgroundBrush =
                                        appearance.statisticsBackgroundColorHex
                                            .orEmpty()
                                            .takeIf { it.isNotBlank() }
                                            ?.let {
                                                val color = com.example.model.parseHexColor(it, Color.Transparent)
                                                Brush.horizontalGradient(listOf(color, color))
                                            }
                                            ?: buildEntityAppearanceBrush(
                                                appearance,
                                                com.example.ui.theme.EntityColorScheme.paletteForCategory(selectedType)
                                            )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(SubjectCardDesignTokens.FooterHeight)
                                            .background(statisticsBackgroundBrush),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ExactCardCountRow(
                                            unitsCount = 6,
                                            topicsCount = 18,
                                            subtopicsCount = 42,
                                            mcqsCount = 420,
                                            level = previewLevel,
                                            entityTitle = previewTitle.takeIf {
                                                appearance.showNameInStatisticsFooter
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Compact Horizontal Section Tabs (Background | Title Area | Text & Effects)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple(0, "Background", Color(0xFFF7DDE3) to Color(0xFF881337)),
                    Triple(1, "Title Area", Color(0xFFE7DFFA) to Color(0xFF4C1D95)),
                    Triple(2, "Text & Effects", Color(0xFFD6EEE7) to Color(0xFF115E59))
                ).forEach { (idx, label, colors) ->
                    val isSelected = activeSectionTab == idx
                    Surface(
                        onClick = { activeSectionTab = idx },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) colors.second else colors.first,
                        border = BorderStroke(1.dp, colors.second.copy(alpha = if (isSelected) 1f else 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .testTag("admin_card_section_tab_$idx")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color(0xFFFFFDF7) else colors.second,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 5. Active Control Panel
            when (activeSectionTab) {
                0 -> CardBackgroundControlsSection(
                    selectedType = selectedType,
                    appId = appId,
                    appearance = appearance,
                    onAppearanceChanged = onAppearanceChanged
                )
                1 -> TitleAreaControlsSection(
                    selectedType = selectedType,
                    appearance = appearance,
                    onAppearanceChanged = onAppearanceChanged
                )
                else -> TextAndEffectsControlsSection(
                    appearance = appearance,
                    onAppearanceChanged = onAppearanceChanged
                )
            }

            // 6. Strict Shadow Policy Guarantee Notice (Sets & Subtopics shadow-free)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFCEEE4),
                border = BorderStroke(1.dp, Color(0xFFE4BFA4)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = Color(0xFF9A3412),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Shadow Policy Enforced: Text & background shadow effects apply exclusively to Subjects, Units & Topics cards. Sets & Subtopics names always remain completely shadow-free.",
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF7C2D12)
                    )
                }
            }
        }
    }
}

@Composable
private fun CardBackgroundControlsSection(
    selectedType: String,
    appId: String,
    appearance: CardTypeAppearanceConfig,
    onAppearanceChanged: (CardTypeAppearanceConfig) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isUploadingBg by remember { mutableStateOf(false) }

    val uploadSpec = when (selectedType.uppercase()) {
        "UNIT" -> UploadImageType.UNIT_IMAGE
        "TOPIC" -> UploadImageType.TOPIC_IMAGE
        else -> UploadImageType.SUBJECT_IMAGE
    }

    val launchBgImagePicker = rememberAdminImageCropPicker(spec = uploadSpec) { croppedUri ->
        coroutineScope.launch {
            isUploadingBg = true
            try {
                val uploadedUrl = ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "card_style_${selectedType.lowercase()}",
                    awaitCloudSync = true,
                    appId = appId
                )
                onAppearanceChanged(
                    appearance.copy(
                        backgroundImageUrl = uploadedUrl,
                        useCustomBackground = true
                    )
                )
                Toast.makeText(context, "Card background image uploaded!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Background upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isUploadingBg = false
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFBECEF), // Blush Pink plain surface
        border = BorderStroke(1.dp, Color(0xFFE6C2CB)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            SectionMiniHeader(
                title = "Card Background, Image, Opacity, Borders & Shadows",
                accentColor = Color(0xFF881337)
            )

            // Custom Background Activation Toggle
            CompactStudioSwitch(
                label = "Apply Custom Card Background",
                subtitle = "Overrides default solid card colour on User App ${selectedType.lowercase()} cards",
                checked = appearance.useCustomBackground,
                accentColor = Color(0xFF9F1239),
                onCheckedChange = { onAppearanceChanged(appearance.copy(useCustomBackground = it)) }
            )

            CompactStudioSwitch(
                label = "Custom Statistics Background Colour",
                subtitle = "Changes the background behind this card type's statistics",
                checked = appearance.statisticsBackgroundColorHex.orEmpty().isNotBlank(),
                accentColor = Color(0xFF9F1239),
                onCheckedChange = { enabled ->
                    onAppearanceChanged(
                        appearance.copy(
                            statisticsBackgroundColorHex = if (enabled) {
                                appearance.statisticsBackgroundColorHex
                                    .orEmpty()
                                    .ifBlank { appearance.cardBackgroundColorHex.orEmpty() }
                            } else {
                                ""
                            }
                        )
                    )
                }
            )
            if (appearance.statisticsBackgroundColorHex.orEmpty().isNotBlank()) {
                PremiumColorPalettePicker(
                    label = "Statistics Background Colour",
                    selectedHex = appearance.statisticsBackgroundColorHex.orEmpty(),
                    onSelectHex = {
                        onAppearanceChanged(appearance.copy(statisticsBackgroundColorHex = it))
                    }
                )
            }

            // Card Background Colour Picker
            PremiumColorPalettePicker(
                label = "Card Background Colour",
                selectedHex = appearance.cardBackgroundColorHex,
                onSelectHex = {
                    onAppearanceChanged(
                        appearance.copy(
                            cardBackgroundColorHex = it,
                            useCustomBackground = true
                        )
                    )
                }
            )

            // Background Opacity Slider
            CompactStudioSlider(
                label = "Background Opacity",
                valueText = "${(appearance.cardBackgroundOpacity.coerceIn(0f, 1f) * 100).toInt()}%",
                value = appearance.cardBackgroundOpacity.coerceIn(0f, 1f),
                valueRange = 0f..1f,
                accentColor = Color(0xFF9F1239),
                onValueChange = {
                    onAppearanceChanged(
                        appearance.copy(
                            cardBackgroundOpacity = it,
                            useCustomBackground = true
                        )
                    )
                }
            )

            // Optional Gradient Blend Toggle
            CompactStudioSwitch(
                label = "Blend Secondary Background Tone",
                subtitle = "Soft vertical gradient over base colour",
                checked = appearance.useCardGradient,
                accentColor = Color(0xFF9F1239),
                onCheckedChange = {
                    onAppearanceChanged(
                        appearance.copy(
                            useCardGradient = it,
                            useCustomBackground = true
                        )
                    )
                }
            )
            if (appearance.useCardGradient) {
                PremiumColorPalettePicker(
                    label = "Secondary Tone Colour",
                    selectedHex = appearance.cardGradientEndHex,
                    onSelectHex = {
                        onAppearanceChanged(
                            appearance.copy(
                                cardGradientEndHex = it,
                                useCustomBackground = true
                            )
                        )
                    }
                )
            }

            HorizontalDivider(color = Color(0xFFE6C2CB))

            // Category Background Image (Optional - applies edge-to-edge to cards without individual images)
            Text(
                text = "Card Background Image (Optional)",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF881337)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { launchBgImagePicker() },
                    enabled = !isUploadingBg,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_card_bg_image_upload_btn")
                ) {
                    if (isUploadingBg) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Uploading...", fontSize = 11.sp)
                    } else {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload Background Image", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (appearance.backgroundImageUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            onAppearanceChanged(appearance.copy(backgroundImageUrl = ""))
                        },
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB91C1C)),
                        modifier = Modifier.testTag("admin_card_bg_image_clear_btn")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove background image", modifier = Modifier.size(15.dp))
                    }
                }
            }
            OutlinedTextField(
                value = appearance.backgroundImageUrl,
                onValueChange = { url ->
                    onAppearanceChanged(
                        appearance.copy(
                            backgroundImageUrl = url,
                            useCustomBackground = if (url.isNotBlank()) true else appearance.useCustomBackground
                        )
                    )
                },
                label = { Text("Background Image URL", fontSize = 10.5.sp) },
                placeholder = { Text("https://... (edge-to-edge card backdrop)", fontSize = 11.sp) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 11.5.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_card_bg_image_url_input")
            )

            HorizontalDivider(color = Color(0xFFE6C2CB))

            // Border Controls
            PremiumColorPalettePicker(
                label = "Card Border Colour",
                selectedHex = appearance.borderColorHex,
                onSelectHex = { onAppearanceChanged(appearance.copy(borderColorHex = it)) }
            )
            CompactStudioSlider(
                label = "Border Thickness",
                valueText = "${"%.1f".format(appearance.borderThicknessDp)} dp",
                value = appearance.borderThicknessDp.coerceIn(0f, 8f),
                valueRange = 0f..8f,
                accentColor = Color(0xFF9F1239),
                onValueChange = { onAppearanceChanged(appearance.copy(borderThicknessDp = it)) }
            )
            CompactStudioSlider(
                label = "Card Corner Radius",
                valueText = "${appearance.cardCornerRadiusDp} dp",
                value = appearance.cardCornerRadiusDp.coerceIn(0, 32).toFloat(),
                valueRange = 0f..32f,
                accentColor = Color(0xFF9F1239),
                onValueChange = { onAppearanceChanged(appearance.copy(cardCornerRadiusDp = it.toInt())) }
            )

            HorizontalDivider(color = Color(0xFFE6C2CB))

            // Card Background Shadow Controls (Enable/Remove + Intensity, Blur, Colour)
            CompactStudioSwitch(
                label = "Card Background Shadow",
                subtitle = "Turn off for a completely flat shadow-free card",
                checked = appearance.cardShadowEnabled,
                accentColor = Color(0xFF9F1239),
                onCheckedChange = { enabled ->
                    onAppearanceChanged(
                        appearance.copy(
                            cardShadowEnabled = enabled,
                            cardElevationDp = if (enabled) appearance.cardElevationDp.coerceAtLeast(3) else 0
                        )
                    )
                }
            )
            if (appearance.cardShadowEnabled) {
                PremiumColorPalettePicker(
                    label = "Card Shadow Colour",
                    selectedHex = appearance.cardShadowColorHex,
                    onSelectHex = { onAppearanceChanged(appearance.copy(cardShadowColorHex = it)) }
                )
                CompactStudioSlider(
                    label = "Shadow Intensity",
                    valueText = "${(appearance.cardShadowIntensity.coerceIn(0f, 1f) * 100).toInt()}%",
                    value = appearance.cardShadowIntensity.coerceIn(0f, 1f),
                    valueRange = 0f..1f,
                    accentColor = Color(0xFF9F1239),
                    onValueChange = { onAppearanceChanged(appearance.copy(cardShadowIntensity = it)) }
                )
                CompactStudioSlider(
                    label = "Shadow Blur & Spread",
                    valueText = "${appearance.cardShadowBlurDp} dp",
                    value = appearance.cardShadowBlurDp.coerceIn(0, 24).toFloat(),
                    valueRange = 0f..24f,
                    accentColor = Color(0xFF9F1239),
                    onValueChange = {
                        val dpVal = it.toInt()
                        onAppearanceChanged(
                            appearance.copy(
                                cardShadowBlurDp = dpVal,
                                cardElevationDp = (dpVal / 2).coerceIn(0, 16)
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun TitleAreaControlsSection(
    selectedType: String,
    appearance: CardTypeAppearanceConfig,
    onAppearanceChanged: (CardTypeAppearanceConfig) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF1ECFA), // Soft Lavender plain surface
        border = BorderStroke(1.dp, Color(0xFFD2C3EC)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            SectionMiniHeader(
                title = "Title Area Background, Visual Style, Borders & Shadows",
                accentColor = Color(0xFF4C1D95)
            )

            CompactStudioSwitch(
                label = "Show Name in Statistics Footer",
                subtitle = "Only applies to uploaded-image ${selectedType.lowercase()} cards",
                checked = appearance.showNameInStatisticsFooter,
                accentColor = Color(0xFF4C1D95),
                onCheckedChange = {
                    onAppearanceChanged(appearance.copy(showNameInStatisticsFooter = it))
                }
            )

            CompactStudioSwitch(
                label = "Enable Title Area Background",
                subtitle = "Styled backdrop behind Subject, Unit & Topic names",
                checked = appearance.titleBackgroundEnabled,
                accentColor = Color(0xFF6D28D9),
                onCheckedChange = { onAppearanceChanged(appearance.copy(titleBackgroundEnabled = it)) }
            )

            if (appearance.titleBackgroundEnabled) {
                // Visual Treatment / Style Selector (2-column compact grid)
                Text(
                    text = "Title Area Visual Treatment",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF4C1D95)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TITLE_BACKGROUND_STYLES.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { (key, label) ->
                                val selected = appearance.titleBackgroundStyle.equals(key, ignoreCase = true)
                                Surface(
                                    onClick = { onAppearanceChanged(appearance.copy(titleBackgroundStyle = key)) },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) Color(0xFF6D28D9) else Color(0xFFE7DFFA),
                                    border = BorderStroke(1.dp, if (selected) Color(0xFF4C1D95) else Color(0xFFCBB8EC)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color(0xFFFFFDF7) else Color(0xFF4C1D95),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                PremiumColorPalettePicker(
                    label = "Title Background Colour",
                    selectedHex = appearance.titleBackgroundColorHex,
                    onSelectHex = { onAppearanceChanged(appearance.copy(titleBackgroundColorHex = it)) }
                )

                CompactStudioSlider(
                    label = "Title Background Opacity",
                    valueText = "${(appearance.titleBackgroundOpacity.coerceIn(0f, 1f) * 100).toInt()}%",
                    value = appearance.titleBackgroundOpacity.coerceIn(0f, 1f),
                    valueRange = 0f..1f,
                    accentColor = Color(0xFF6D28D9),
                    onValueChange = { onAppearanceChanged(appearance.copy(titleBackgroundOpacity = it)) }
                )

                CompactStudioSlider(
                    label = "Title Corner Radius",
                    valueText = "${appearance.titleCornerRadiusDp} dp",
                    value = appearance.titleCornerRadiusDp.coerceIn(0, 28).toFloat(),
                    valueRange = 0f..28f,
                    accentColor = Color(0xFF6D28D9),
                    onValueChange = { onAppearanceChanged(appearance.copy(titleCornerRadiusDp = it.toInt())) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        CompactStudioSlider(
                            label = "Horizontal Pad",
                            valueText = "${appearance.titlePaddingHorizontalDp}dp",
                            value = appearance.titlePaddingHorizontalDp.coerceIn(0, 24).toFloat(),
                            valueRange = 0f..24f,
                            accentColor = Color(0xFF6D28D9),
                            onValueChange = { onAppearanceChanged(appearance.copy(titlePaddingHorizontalDp = it.toInt())) }
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        CompactStudioSlider(
                            label = "Vertical Pad",
                            valueText = "${appearance.titlePaddingVerticalDp}dp",
                            value = appearance.titlePaddingVerticalDp.coerceIn(0, 18).toFloat(),
                            valueRange = 0f..18f,
                            accentColor = Color(0xFF6D28D9),
                            onValueChange = { onAppearanceChanged(appearance.copy(titlePaddingVerticalDp = it.toInt())) }
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFD2C3EC))

                // Title Area Border Controls
                CompactStudioSwitch(
                    label = "Title Area Border",
                    subtitle = "Frame the title backdrop with custom border",
                    checked = appearance.titleBorderEnabled,
                    accentColor = Color(0xFF6D28D9),
                    onCheckedChange = { onAppearanceChanged(appearance.copy(titleBorderEnabled = it)) }
                )
                if (appearance.titleBorderEnabled) {
                    PremiumColorPalettePicker(
                        label = "Title Border Colour",
                        selectedHex = appearance.titleBorderColorHex,
                        onSelectHex = { onAppearanceChanged(appearance.copy(titleBorderColorHex = it)) }
                    )
                    CompactStudioSlider(
                        label = "Title Border Thickness",
                        valueText = "${"%.1f".format(appearance.titleBorderThicknessDp)} dp",
                        value = appearance.titleBorderThicknessDp.coerceIn(0.5f, 4f),
                        valueRange = 0.5f..4f,
                        accentColor = Color(0xFF6D28D9),
                        onValueChange = { onAppearanceChanged(appearance.copy(titleBorderThicknessDp = it)) }
                    )
                }

                HorizontalDivider(color = Color(0xFFD2C3EC))

                // Title Area Background Shadow
                CompactStudioSwitch(
                    label = "Title Backdrop Shadow",
                    subtitle = "Remove or tune soft depth behind the title box",
                    checked = appearance.titleBackgroundShadowEnabled,
                    accentColor = Color(0xFF6D28D9),
                    onCheckedChange = { onAppearanceChanged(appearance.copy(titleBackgroundShadowEnabled = it)) }
                )
                if (appearance.titleBackgroundShadowEnabled) {
                    PremiumColorPalettePicker(
                        label = "Backdrop Shadow Colour",
                        selectedHex = appearance.titleBackgroundShadowColorHex,
                        onSelectHex = { onAppearanceChanged(appearance.copy(titleBackgroundShadowColorHex = it)) }
                    )
                    CompactStudioSlider(
                        label = "Backdrop Shadow Intensity",
                        valueText = "${(appearance.titleBackgroundShadowIntensity.coerceIn(0f, 1f) * 100).toInt()}%",
                        value = appearance.titleBackgroundShadowIntensity.coerceIn(0f, 1f),
                        valueRange = 0f..1f,
                        accentColor = Color(0xFF6D28D9),
                        onValueChange = { onAppearanceChanged(appearance.copy(titleBackgroundShadowIntensity = it)) }
                    )
                    CompactStudioSlider(
                        label = "Backdrop Shadow Blur",
                        valueText = "${appearance.titleBackgroundShadowBlurDp} dp",
                        value = appearance.titleBackgroundShadowBlurDp.coerceIn(0, 20).toFloat(),
                        valueRange = 0f..20f,
                        accentColor = Color(0xFF6D28D9),
                        onValueChange = { onAppearanceChanged(appearance.copy(titleBackgroundShadowBlurDp = it.toInt())) }
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFD2C3EC))

            // Text Highlight Strip behind text characters
            CompactStudioSwitch(
                label = "Text Marker Highlight",
                subtitle = "Inline highlight colour directly behind text letters",
                checked = appearance.textHighlightEnabled,
                accentColor = Color(0xFF6D28D9),
                onCheckedChange = { onAppearanceChanged(appearance.copy(textHighlightEnabled = it)) }
            )
            if (appearance.textHighlightEnabled) {
                PremiumColorPalettePicker(
                    label = "Highlight Colour",
                    selectedHex = appearance.textHighlightColorHex,
                    onSelectHex = { onAppearanceChanged(appearance.copy(textHighlightColorHex = it)) }
                )
                CompactStudioSlider(
                    label = "Highlight Opacity",
                    valueText = "${(appearance.textHighlightOpacity.coerceIn(0f, 1f) * 100).toInt()}%",
                    value = appearance.textHighlightOpacity.coerceIn(0f, 1f),
                    valueRange = 0.05f..1f,
                    accentColor = Color(0xFF6D28D9),
                    onValueChange = { onAppearanceChanged(appearance.copy(textHighlightOpacity = it)) }
                )
            }
        }
    }
}

@Composable
private fun TextAndEffectsControlsSection(
    appearance: CardTypeAppearanceConfig,
    onAppearanceChanged: (CardTypeAppearanceConfig) -> Unit
) {
    val allFonts = remember { TypographyStudioManager.availableFonts }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFEAF5F2), // Soft Sage / Teal plain surface
        border = BorderStroke(1.dp, Color(0xFFBBDCD3)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            SectionMiniHeader(
                title = "Typography, Alignment, Contrast & Text Shadow",
                accentColor = Color(0xFF115E59)
            )

            // 14 Integrated Font Families in Compact 2-Column Grid
            Text(
                text = "Font Family (${allFonts.size} Integrated Fonts)",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF115E59)
            )
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                allFonts.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { fontOption ->
                            val selected = appearance.fontFamily.equals(fontOption.displayName, ignoreCase = true)
                            Surface(
                                onClick = { onAppearanceChanged(appearance.copy(fontFamily = fontOption.displayName)) },
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) Color(0xFF0F766E) else Color(0xFFDCF0EB),
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) Color(0xFF115E59) else Color(0xFFB4D8CE)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = fontOption.displayName,
                                        fontFamily = TypographyStudioManager.resolveFontFamily(fontOption.displayName),
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) Color(0xFFFFFDF7) else Color(0xFF134E4A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = Color(0xFFFDE68A),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Font Size & Weight
            CompactStudioSlider(
                label = "Font Size",
                valueText = "${"%.1f".format(appearance.fontSizeSp)} sp",
                value = appearance.fontSizeSp.coerceIn(11f, 26f),
                valueRange = 11f..26f,
                accentColor = Color(0xFF0F766E),
                onValueChange = { onAppearanceChanged(appearance.copy(fontSizeSp = it)) }
            )

            Text(
                text = "Font Weight & Style",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF115E59)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf("NORMAL", "MEDIUM", "SEMIBOLD", "BOLD", "BLACK").forEach { weight ->
                    val selected = appearance.fontWeight.equals(weight, ignoreCase = true)
                    Surface(
                        onClick = {
                            onAppearanceChanged(
                                appearance.copy(
                                    fontWeight = weight,
                                    isBold = weight == "BOLD" || weight == "BLACK"
                                )
                            )
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) Color(0xFF0F766E) else Color(0xFFDCF0EB),
                        border = BorderStroke(1.dp, if (selected) Color(0xFF115E59) else Color(0xFFB4D8CE)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (weight) {
                                    "SEMIBOLD" -> "Semi"
                                    else -> weight.lowercase().replaceFirstChar { it.uppercase() }
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color(0xFFFFFDF7) else Color(0xFF134E4A),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Italic + Text Casing Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { onAppearanceChanged(appearance.copy(isItalic = !appearance.isItalic)) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (appearance.isItalic) Color(0xFF0F766E) else Color(0xFFDCF0EB),
                    border = BorderStroke(1.dp, Color(0xFF0F766E).copy(alpha = 0.4f))
                ) {
                    Text(
                        text = if (appearance.isItalic) "Italic ✓" else "Italic",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (appearance.isItalic) Color(0xFFFFFDF7) else Color(0xFF134E4A),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
                TEXT_CASE_STYLES.forEach { (key, label) ->
                    val selected = appearance.textCaseStyle.equals(key, ignoreCase = true)
                    Surface(
                        onClick = { onAppearanceChanged(appearance.copy(textCaseStyle = key)) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) Color(0xFF0F766E) else Color(0xFFDCF0EB),
                        border = BorderStroke(1.dp, Color(0xFF0F766E).copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color(0xFFFFFDF7) else Color(0xFF134E4A),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Text Alignment
            Text(
                text = "Text Alignment & Position",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF115E59)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("START" to "Left", "CENTER" to "Center", "END" to "Right").forEach { (key, label) ->
                    val selected = appearance.textAlignment.equals(key, ignoreCase = true)
                    Surface(
                        onClick = {
                            onAppearanceChanged(appearance.copy(textAlignment = key, titlePosition = key))
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) Color(0xFF0F766E) else Color(0xFFDCF0EB),
                        border = BorderStroke(1.dp, Color(0xFF0F766E).copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color(0xFFFFFDF7) else Color(0xFF134E4A),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Letter Spacing & Line Height
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    CompactStudioSlider(
                        label = "Letter Space",
                        valueText = "${"%.1f".format(appearance.letterSpacingSp)}sp",
                        value = appearance.letterSpacingSp.coerceIn(0f, 3f),
                        valueRange = 0f..3f,
                        accentColor = Color(0xFF0F766E),
                        onValueChange = { onAppearanceChanged(appearance.copy(letterSpacingSp = it)) }
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    CompactStudioSlider(
                        label = "Line Height",
                        valueText = "${"%.2f".format(appearance.lineHeightMultiplier)}x",
                        value = appearance.lineHeightMultiplier.coerceIn(1.0f, 1.6f),
                        valueRange = 1.0f..1.6f,
                        accentColor = Color(0xFF0F766E),
                        onValueChange = { onAppearanceChanged(appearance.copy(lineHeightMultiplier = it)) }
                    )
                }
            }

            // Font Colour & Auto-Contrast Readability Guard
            PremiumColorPalettePicker(
                label = "Text Colour",
                selectedHex = appearance.fontColorHex,
                onSelectHex = { onAppearanceChanged(appearance.copy(fontColorHex = it)) }
            )

            CompactStudioSwitch(
                label = "Smart Contrast Readability Guard",
                subtitle = "Automatically ensures high contrast against title background",
                checked = appearance.autoContrastEnabled,
                accentColor = Color(0xFF0F766E),
                onCheckedChange = { onAppearanceChanged(appearance.copy(autoContrastEnabled = it)) }
            )

            HorizontalDivider(color = Color(0xFFBBDCD3))

            // Text Shadow Controls (ONLY for Subjects, Units, Topics)
            CompactStudioSwitch(
                label = "Enable Text Shadow",
                subtitle = "Subjects, Units & Topics only (never applied to Sets/Subtopics)",
                checked = appearance.shadowEnabled,
                accentColor = Color(0xFF0F766E),
                onCheckedChange = { onAppearanceChanged(appearance.copy(shadowEnabled = it)) }
            )

            if (appearance.shadowEnabled) {
                PremiumColorPalettePicker(
                    label = "Text Shadow Colour",
                    selectedHex = appearance.shadowColorHex,
                    onSelectHex = { onAppearanceChanged(appearance.copy(shadowColorHex = it)) }
                )
                CompactStudioSlider(
                    label = "Shadow Intensity",
                    valueText = "${(appearance.shadowOpacity.coerceIn(0f, 1f) * 100).toInt()}%",
                    value = appearance.shadowOpacity.coerceIn(0f, 1f),
                    valueRange = 0f..1f,
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onAppearanceChanged(appearance.copy(shadowOpacity = it)) }
                )
                CompactStudioSlider(
                    label = "Shadow Blur Radius",
                    valueText = "${appearance.shadowBlurDp} dp",
                    value = appearance.shadowBlurDp.coerceIn(0, 20).toFloat(),
                    valueRange = 0f..20f,
                    accentColor = Color(0xFF0F766E),
                    onValueChange = { onAppearanceChanged(appearance.copy(shadowBlurDp = it.toInt())) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        CompactStudioSlider(
                            label = "Offset X",
                            valueText = "${"%.1f".format(appearance.shadowOffsetXDp)}dp",
                            value = appearance.shadowOffsetXDp.coerceIn(-4f, 4f),
                            valueRange = -4f..4f,
                            accentColor = Color(0xFF0F766E),
                            onValueChange = { onAppearanceChanged(appearance.copy(shadowOffsetXDp = it)) }
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        CompactStudioSlider(
                            label = "Offset Y",
                            valueText = "${"%.1f".format(appearance.shadowOffsetYDp)}dp",
                            value = appearance.shadowOffsetYDp.coerceIn(-4f, 4f),
                            valueRange = -4f..4f,
                            accentColor = Color(0xFF0F766E),
                            onValueChange = { onAppearanceChanged(appearance.copy(shadowOffsetYDp = it)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionMiniHeader(title: String, accentColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Text(
            text = title,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PremiumColorPalettePicker(
    label: String,
    selectedHex: String,
    onSelectHex: (String) -> Unit
) {
    var showHexInput by remember { mutableStateOf(false) }
    val previewColor = parseAppearanceColor(selectedHex, Color(0xFFF6E7D4))

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF33261D)
            )
            Surface(
                onClick = { showHexInput = !showHexInput },
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF5EBDC),
                border = BorderStroke(1.dp, Color(0xFFD8C5A8))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(1.dp, Color(0xFF475569).copy(alpha = 0.5f), CircleShape)
                    )
                    Text(
                        text = selectedHex.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF33261D)
                    )
                    Icon(
                        imageVector = if (showHexInput) Icons.Default.ExpandLess else Icons.Default.Edit,
                        contentDescription = "Edit Hex",
                        tint = Color(0xFF6B543E),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        // Compact 8x2 plain-colour swatch grid
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            PREMIUM_PLAIN_SWATCHES.chunked(8).forEach { rowSwatches ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    rowSwatches.forEach { swatch ->
                        val isSelected = selectedHex.equals(swatch.hex, ignoreCase = true)
                        val swatchColor = parseAppearanceColor(swatch.hex, Color(0xFFF6E7D4))
                        val checkTint = if (swatchColor.luminance() > 0.5f) Color(0xFF0F172A) else Color(0xFFFFFDF7)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(swatchColor)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF0F172A) else Color(0xFF64748B).copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(7.dp)
                                )
                                .clickable { onSelectHex(swatch.hex) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = swatch.name,
                                    tint = checkTint,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showHexInput) {
            OutlinedTextField(
                value = selectedHex,
                onValueChange = onSelectHex,
                label = { Text("Custom Hex (#RRGGBB)", fontSize = 10.5.sp) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CompactStudioSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF33261D),
                maxLines = 1
            )
            Text(
                text = valueText,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1
            )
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
private fun CompactStudioSwitch(
    label: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF2D1E12),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = Color(0xFF6B543E),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFFFFFDF7),
                checkedTrackColor = accentColor
            )
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
