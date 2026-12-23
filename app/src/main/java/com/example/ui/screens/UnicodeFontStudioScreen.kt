package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.UnifiedTopLeftNavButtons
import com.example.util.FontCustomizationCategory
import com.example.util.TypographyStudioManager
import com.example.util.UnicodeFontConverter
import com.example.util.UnicodeFontStudioManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnicodeFontStudioScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {}
) {
    val context = LocalContext.current
    val typographyConfig by TypographyStudioManager.config.collectAsStateWithLifecycle()
    val unicodeConfig by UnicodeFontStudioManager.config.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf("Typography") } // "Typography" or "UnicodeStyles"
    var selectedCategory by remember { mutableStateOf(FontCustomizationCategory.SUBJECTS) }
    var selectedLanguage by remember(typographyConfig.activePreviewLanguage) {
        mutableStateOf(typographyConfig.activePreviewLanguage)
    }

    val activeCategoryStyle = remember(typographyConfig, selectedCategory) {
        TypographyStudioManager.effectiveCategoryStyle(typographyConfig, selectedCategory)
    }

    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = true
            }
        }
    }

    BackHandler { onBack() }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            val fontTheme = com.example.ui.components.PremiumHeaderThemes.FontStudio
            com.example.ui.components.PremiumPastelHeaderSurface(
                theme = fontTheme,
                modifier = Modifier.testTag("font_studio_top_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    ) {
                        UnifiedTopLeftNavButtons(
                            onBack = onBack,
                            onNavigateToHome = onNavigateToHome,
                            backBgColor = fontTheme.buttonBgColor,
                            backBorderColor = fontTheme.buttonBorderColor,
                            backTintColor = fontTheme.inkColor,
                            homeBgColor = fontTheme.buttonBgColor,
                            homeBorderColor = fontTheme.buttonBorderColor,
                            homeTintColor = fontTheme.accentColor
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Font Studio",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.5.sp,
                                color = fontTheme.inkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "14 Integrated Fonts • 5 Syllabus Categories",
                                fontSize = 11.sp,
                                color = fontTheme.subtitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            TypographyStudioManager.resetPersonalConfig(context)
                            Toast.makeText(context, "Restored all Font Studio categories to Admin Default", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = FontStudioPalette.Coral.fill,
                        border = BorderStroke(1.dp, FontStudioPalette.Coral.border),
                        modifier = Modifier.testTag("font_studio_reset_all_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "Reset All to Admin Default",
                                tint = FontStudioPalette.Coral.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Reset All",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = FontStudioPalette.Coral.accent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        },
        containerColor = FontStudioPalette.ScreenCanvas
    ) { paddingVals ->
        val globalPresetState = remember(typographyConfig) {
            TypographyStudioManager.getGlobalPresetOverrideState()
        }
        val selectedCategoryOverrideState = remember(typographyConfig, selectedCategory) {
            TypographyStudioManager.getCategoryOverrideState(selectedCategory)
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(FontStudioPalette.ScreenCanvas)
                .padding(paddingVals),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode Switcher Tabs (Font Studio vs Decorative Unicode Styles)
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FontStudioPalette.BlushPink.fill,
                    border = BorderStroke(1.dp, FontStudioPalette.BlushPink.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Typography" to "Font Studio",
                            "UnicodeStyles" to "Unicode Styles"
                        ).forEach { (id, label) ->
                            val isSelected = activeTab == id
                            Surface(
                                onClick = { activeTab = id },
                                shape = RoundedCornerShape(9.dp),
                                color = if (isSelected) FontStudioPalette.BlushPink.accent else FontStudioPalette.SoftChipSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) FontStudioPalette.BlushPink.accent else FontStudioPalette.BlushPink.border.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("font_studio_tab_${id.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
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

            if (activeTab == "Typography") {

                // Compact 3 Modes Quick Bar + Independent Global Mode Status
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactPresetModesCard(
                            activeMode = typographyConfig.presetMode,
                            overrideState = globalPresetState,
                            onResetGlobalMode = {
                                TypographyStudioManager.resetGlobalPresetToAdminDefault(context)
                                Toast.makeText(context, "Reading mode reset to Admin Default", Toast.LENGTH_SHORT).show()
                            },
                            onSelectMode = { modeId, label ->
                                TypographyStudioManager.applyPersonalPreset(context, modeId)
                                Toast.makeText(context, "Applied $label reading mode (My Custom Settings)", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }

                // 1. Independent Syllabus Categories Grid
                item {
                    CategorySelectorSection(
                        config = typographyConfig,
                        selectedCategory = selectedCategory,
                        onSelectCategory = { category -> selectedCategory = category }
                    )
                }

                // Active Category Override Status & Independent Reset to Admin Default
                item {
                    com.example.ui.components.PreferenceOverrideStatusBar(
                        categoryLabel = selectedCategory.displayName,
                        state = selectedCategoryOverrideState,
                        onResetToAdminDefault = {
                            TypographyStudioManager.resetCategoryStyle(context, selectedCategory)
                            Toast.makeText(
                                context,
                                "${selectedCategory.displayName} reset to Admin Default",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        resetTestTag = "font_reset_admin_default_${selectedCategory.id}"
                    )
                }

                // Live Preview for Selected Category
                item {
                    CategoryLivePreviewCard(
                        category = selectedCategory,
                        style = activeCategoryStyle,
                        selectedLanguage = selectedLanguage,
                        onSelectLanguage = { lang ->
                            selectedLanguage = lang
                            TypographyStudioManager.updatePreviewLanguage(context, lang)
                        }
                    )
                }

                // 2. 14 Integrated Font Families in Compact 2-Column Grid (NO Searchable Fonts)
                item {
                    IntegratedFontFamilyGridSection(
                        selectedCategory = selectedCategory,
                        activeFontName = activeCategoryStyle.fontFamily,
                        onSelectFont = { fontItem ->
                            TypographyStudioManager.updateCategoryStyle(
                                context = context,
                                category = selectedCategory
                            ) { current ->
                                current.copy(fontFamily = fontItem.displayName)
                            }
                            Toast.makeText(
                                context,
                                "${selectedCategory.displayName}: ${fontItem.displayName}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }

                // 3. Independent Typography Style Controls for Selected Category
                item {
                    CategoryStyleControlsCard(
                        category = selectedCategory,
                        style = activeCategoryStyle,
                        onUpdateWeight = { weight ->
                            TypographyStudioManager.updateCategoryStyle(context, selectedCategory) {
                                it.copy(fontWeight = weight)
                            }
                        },
                        onToggleItalic = { italic ->
                            TypographyStudioManager.updateCategoryStyle(context, selectedCategory) {
                                it.copy(isItalic = italic)
                            }
                        },
                        onUpdateSize = { sizeSp ->
                            TypographyStudioManager.updateCategoryStyle(context, selectedCategory) {
                                it.copy(fontSizeSp = sizeSp)
                            }
                        },
                        onUpdateLetterSpacing = { spacingSp ->
                            TypographyStudioManager.updateCategoryStyle(context, selectedCategory) {
                                it.copy(letterSpacingSp = spacingSp)
                            }
                        },
                        onResetCategory = {
                            TypographyStudioManager.resetCategoryStyle(context, selectedCategory)
                            Toast.makeText(
                                context,
                                "Reset ${selectedCategory.displayName} to Admin Default",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onConfirmSave = {
                            TypographyStudioManager.updateCategoryStyle(context, selectedCategory) { it }
                            Toast.makeText(
                                context,
                                "Saved ${selectedCategory.displayName} typography (${activeCategoryStyle.fontFamily})",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }

                // Compact Status Banner reminding that each category is independent & conflict-free
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FontStudioPalette.SoftTeal.fill,
                        border = BorderStroke(1.dp, FontStudioPalette.SoftTeal.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = FontStudioPalette.SoftTeal.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Syllabus hierarchy names save independently here. MCQ Questions, Options & Explanations typography is customized in Settings → Practice Appearance.",
                                fontSize = 11.5.sp,
                                lineHeight = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = FontStudioPalette.InkPrimary
                            )
                        }
                    }
                }
            } else {
                // Preserved Decorative Unicode Styles Gallery (warm plain pastel surfaces)
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = FontStudioPalette.Lavender.fill),
                        border = BorderStroke(1.2.dp, FontStudioPalette.Lavender.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Decorative Unicode Text Styles",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = FontStudioPalette.InkPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = "Stylize supported English headers using decorative Unicode glyph sets.",
                                fontSize = 11.5.sp,
                                color = FontStudioPalette.InkSecondary
                            )
                        }
                    }
                }

                val allStyles = UnicodeFontConverter.FontStyle.entries.filter {
                    it != UnicodeFontConverter.FontStyle.NORMAL
                }
                itemsIndexed(allStyles) { idx, style ->
                    val isSelected = unicodeConfig.selectedStyleName == style.name
                    val convertedSample = UnicodeFontConverter.convert("APPSC Group-2 Success", style)
                    val cardTone = FontStudioPalette.FontCardPalette14[idx % FontStudioPalette.FontCardPalette14.size]

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) cardTone.selectedFill else cardTone.fill
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) cardTone.accent else cardTone.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = style.displayName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = cardTone.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = convertedSample,
                                    fontSize = 13.5.sp,
                                    color = FontStudioPalette.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    UnicodeFontStudioManager.updateConfig(
                                        context,
                                        unicodeConfig.copy(selectedStyleName = style.name)
                                    )
                                    Toast.makeText(context, "Applied ${style.displayName}", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) cardTone.accent else FontStudioPalette.SoftChipSurface,
                                    contentColor = if (isSelected) Color.White else cardTone.accent
                                ),
                                border = BorderStroke(1.dp, cardTone.accent),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = if (isSelected) "Active" else "Apply",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}
