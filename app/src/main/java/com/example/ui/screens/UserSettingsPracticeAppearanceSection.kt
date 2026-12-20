package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PracticeAppearanceSettings
import com.example.model.PracticeEffectType
import com.example.model.PracticeSectionType
import com.example.ui.components.ColorPickerDialog
import com.example.ui.components.EffectItem
import com.example.ui.components.IntensitySlider
import com.example.ui.components.InteractivePracticePreviewCard
import com.example.ui.components.PracticeBurstIntensityCalculator
import com.example.ui.components.PracticeThemePresets
import com.example.ui.components.PremiumAnimationIntensityController
import com.example.ui.components.PresetThemeItem
import com.example.ui.components.colorToHex
import com.example.ui.components.parseHexColor
import com.example.util.McqAudioHapticsManager
import com.example.util.McqSoundStyle
import com.example.util.McqVibrationIntensity
import com.example.util.PracticeAppearanceManager
import com.example.util.PracticeEffectController
import com.example.util.TypographyStudioManager

private data class SettingsPracticeTone(
    val fill: Color,
    val selectedFill: Color,
    val border: Color,
    val accent: Color
)

private object SettingsPracticePalette {
    val InkPrimary = Color(0xFF211C26)
    val InkSecondary = Color(0xFF4F4557)
    val SoftPillBg = Color(0xFFFBF3E7)
    val SoftPillBorder = Color(0xFFD7C2A5)

    val Champagne = SettingsPracticeTone(Color(0xFFF5E6C8), Color(0xFFECD5A6), Color(0xFFC89F4E), Color(0xFF7B520B))
    val BlushPink = SettingsPracticeTone(Color(0xFFFADEE7), Color(0xFFF3C3D3), Color(0xFFCE6A8A), Color(0xFF881B45))
    val Peach = SettingsPracticeTone(Color(0xFFFCE2CE), Color(0xFFF7CCB0), Color(0xFFD68454), Color(0xFF8C3912))
    val Lavender = SettingsPracticeTone(Color(0xFFEAE0F7), Color(0xFFD8C7F1), Color(0xFF967BC8), Color(0xFF4E2A84))
    val Sage = SettingsPracticeTone(Color(0xFFDCEEE3), Color(0xFFC6E3D2), Color(0xFF5A9A77), Color(0xFF15563B))
    val DustyRose = SettingsPracticeTone(Color(0xFFF3D9E0), Color(0xFFE7BECA), Color(0xFFBA6D83), Color(0xFF7C2741))
    val SoftTeal = SettingsPracticeTone(Color(0xFFD6ECEB), Color(0xFFBCE0DE), Color(0xFF509793), Color(0xFF105452))
    val Buttercream = SettingsPracticeTone(Color(0xFFFBF0CC), Color(0xFFF5E1A3), Color(0xFFCFA743), Color(0xFF7D590A))
    val Coral = SettingsPracticeTone(Color(0xFFFADDD6), Color(0xFFF4C3B7), Color(0xFFD57564), Color(0xFF922B21))
}

/**
 * Complete, compact MCQ Practice Appearance Settings embedded directly inside
 * User Side Navigation -> Settings.
 *
 * Preserves every single feature from MCQs -> Practice Appearance Settings:
 * - All 4 independent Practice Sections (Sets & Subtopics, Current Affairs, Mock Tests, Bookmarks)
 * - Persistent Exam Test Mode toggle
 * - 8 Preset Themes (Classic, Ocean, Forest, Sunset, Royal, Minimal, Dark Pro, Pastel)
 * - Background Colours (Question Card, Options Cards, Explanation Card, Screen Background)
 * - MCQ Font Settings (all 14 integrated fonts, font size 12..24sp, Question/Options/Explanation font colours)
 * - Correct Answer Burst Effects (Master switch, 0-100% Intensity controller, 7 effects + None, live burst preview)
 * - Answer Sound Effects (Master switch, Volume %, Sound Tone selector, Preview button)
 * - Answer Vibration & Haptics (Master switch, Intensity %, 4 presets, Test Vibration button)
 * - Live Interactive Practice Preview Card
 * - Reset to Default, Apply to Section, and Apply to All Sections
 */
@Composable
internal fun SettingsPracticeAppearanceContent(
    selectedSection: PracticeSectionType,
    onSelectSection: (PracticeSectionType) -> Unit,
    settings: PracticeAppearanceSettings,
    onSettingsChanged: (PracticeAppearanceSettings) -> Unit,
    testModeEnabled: Boolean,
    onToggleTestMode: (Boolean) -> Unit,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    previewTrigger: Int,
    previewEffectName: String,
    onTriggerBurstPreview: (String) -> Unit,
    onResetSection: () -> Unit,
    onApplySection: () -> Unit,
    onApplyAllSections: () -> Unit
) {
    val context = LocalContext.current
    var activeColorDialogTarget by remember { mutableStateOf<String?>(null) }
    var fontDropdownExpanded by remember { mutableStateOf(false) }

    val isMockTests = selectedSection == PracticeSectionType.MOCK_TESTS

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Section Header + 4 Practice Section Switcher + Exam Test Mode + Tab Bar
        PracticeSectionAndModeCard(
            selectedSection = selectedSection,
            onSelectSection = onSelectSection,
            testModeEnabled = testModeEnabled,
            onToggleTestMode = onToggleTestMode,
            selectedTab = selectedTab,
            onSelectTab = onSelectTab,
            showBurstEffects = !isMockTests
        )

        if (selectedTab == "Appearance") {
            // 2. Preset Themes (8 Themes in 2 compact rows of 4)
            CompactPresetThemesCard(
                selectedPresetName = settings.presetName,
                onSelectPreset = { preset ->
                    val updated = preset.settings.copy(
                        answerAnimationEffect = settings.answerAnimationEffect,
                        setsEffect = settings.setsEffect,
                        subtopicsEffect = settings.subtopicsEffect,
                        currentAffairsEffect = settings.currentAffairsEffect,
                        offlineEffect = settings.offlineEffect,
                        animationIntensity = settings.animationIntensity,
                        soundEnabled = settings.soundEnabled,
                        soundVolume = settings.soundVolume,
                        vibrationEnabled = settings.vibrationEnabled,
                        vibrationIntensity = settings.vibrationIntensity
                    )
                    onSettingsChanged(updated)
                }
            )

            // 3. Background Colours (Compact 2x2 grid for Question, Options, Explanation, Screen)
            CompactBackgroundColoursCard(
                settings = settings,
                onOpenColorPicker = { activeColorDialogTarget = it }
            )

            // 4. MCQ Typography & Font Colours (Primary home for Questions, Options & Explanations typography)
            CompactMcqFontSettingsCard(
                settings = settings,
                fontDropdownExpanded = fontDropdownExpanded,
                onToggleFontDropdown = { fontDropdownExpanded = it },
                onSelectFont = { chosenFont ->
                    onSettingsChanged(
                        settings.copy(
                            questionCard = settings.questionCard.copy(fontFamily = chosenFont),
                            options = settings.options.copy(fontFamily = chosenFont),
                            explanation = settings.explanation.copy(fontFamily = chosenFont)
                        )
                    )
                    fontDropdownExpanded = false
                },
                onFontSizeChange = { newSize ->
                    onSettingsChanged(
                        settings.copy(
                            questionCard = settings.questionCard.copy(fontSize = newSize),
                            options = settings.options.copy(fontSize = (newSize - 1).coerceAtLeast(12)),
                            explanation = settings.explanation.copy(fontSize = (newSize - 2).coerceAtLeast(12))
                        )
                    )
                },
                onOpenColorPicker = { activeColorDialogTarget = it }
            )

            // 5. Compact Answer Feedback Summary Bar linking straight to Effects, Audio & Haptics tab
            CompactFeedbackSummaryCard(
                settings = settings,
                section = selectedSection,
                isMockTests = isMockTests,
                onOpenEffectsTab = { onSelectTab("Effects") }
            )
        } else {
            // Effects, Audio & Haptics Tab
            if (!isMockTests) {
                CompactBurstEffectsCard(
                    currentSection = selectedSection,
                    settings = settings,
                    onSettingsChanged = onSettingsChanged,
                    onTriggerPreview = onTriggerBurstPreview
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SettingsPracticePalette.SoftTeal.fill,
                    border = BorderStroke(1.dp, SettingsPracticePalette.SoftTeal.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Assignment,
                            contentDescription = null,
                            tint = SettingsPracticePalette.SoftTeal.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Celebration bursts stay off during Mock Tests to preserve exam realism. Sound & haptics can still be configured below.",
                            fontSize = 11.sp,
                            lineHeight = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = SettingsPracticePalette.InkPrimary
                        )
                    }
                }
            }

            CompactSoundEffectsCard(
                settings = settings,
                onSettingsChanged = onSettingsChanged
            )

            CompactVibrationCard(
                settings = settings,
                onSettingsChanged = onSettingsChanged
            )
        }

        // 6. Live Interactive Practice Preview Card (reusing the real interactive MCQ preview!)
        InteractivePracticePreviewCard(
            settings = settings,
            targetSection = selectedSection,
            externalBurstTrigger = previewTrigger,
            externalBurstEffect = previewEffectName,
            onTriggerEffect = onTriggerBurstPreview
        )

        // 7. Compact Action Buttons (Reset, Apply Section, Apply All 4 Sections)
        CompactPracticeActionBar(
            sectionLabel = selectedSection.tabLabel,
            onReset = onResetSection,
            onApplySection = onApplySection,
            onApplyAll = onApplyAllSections
        )
    }

    // Color Picker Dialog (reuses exact ColorPickerDialog from PracticeAppearancePanel)
    activeColorDialogTarget?.let { target ->
        ColorPickerDialog(
            title = when (target) {
                "q_bg" -> "Question Card Background"
                "o_bg" -> "Options Cards Background"
                "e_bg" -> "Explanation Card Background"
                "s_bg" -> "Screen Background"
                "q_text" -> "Question Text Color"
                "o_text" -> "Options Text Color"
                "e_text" -> "Explanation Text Color"
                else -> "Choose Color"
            },
            initialColor = when (target) {
                "q_bg" -> parseHexColor(settings.questionCard.backgroundColor)
                "o_bg" -> parseHexColor(settings.options.backgroundColor)
                "e_bg" -> parseHexColor(settings.explanation.backgroundColor)
                "s_bg" -> parseHexColor(settings.screenBackgroundColor)
                "q_text" -> parseHexColor(settings.questionCard.textColor)
                "o_text" -> parseHexColor(settings.options.textColor)
                "e_text" -> parseHexColor(settings.explanation.textColor)
                else -> Color.White
            },
            onDismiss = { activeColorDialogTarget = null },
            onColorSelected = { selectedColor ->
                val hex = colorToHex(selectedColor)
                val updated = when (target) {
                    "q_bg" -> settings.copy(
                        presetName = "Custom",
                        questionCard = settings.questionCard.copy(backgroundColor = hex)
                    )
                    "o_bg" -> settings.copy(
                        presetName = "Custom",
                        options = settings.options.copy(backgroundColor = hex)
                    )
                    "e_bg" -> settings.copy(
                        presetName = "Custom",
                        explanation = settings.explanation.copy(backgroundColor = hex)
                    )
                    "s_bg" -> settings.copy(
                        presetName = "Custom",
                        screenBackgroundColor = hex
                    )
                    "q_text" -> settings.copy(
                        presetName = "Custom",
                        questionCard = settings.questionCard.copy(textColor = hex)
                    )
                    "o_text" -> settings.copy(
                        presetName = "Custom",
                        options = settings.options.copy(textColor = hex)
                    )
                    "e_text" -> settings.copy(
                        presetName = "Custom",
                        explanation = settings.explanation.copy(textColor = hex)
                    )
                    else -> settings
                }
                onSettingsChanged(updated)
                activeColorDialogTarget = null
            }
        )
    }
}

@Composable
private fun PracticeSectionAndModeCard(
    selectedSection: PracticeSectionType,
    onSelectSection: (PracticeSectionType) -> Unit,
    testModeEnabled: Boolean,
    onToggleTestMode: (Boolean) -> Unit,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    showBurstEffects: Boolean
) {
    val tone = SettingsPracticePalette.Champagne
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_section_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tone.accent,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Practice Appearance Settings",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = SettingsPracticePalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Customize themes, MCQ fonts, colours, bursts, sound & haptics",
                            fontSize = 10.5.sp,
                            color = SettingsPracticePalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 4 Independent Practice Sections in a compact 2x2 horizontal grid
            val sectionItems = listOf(
                Triple(PracticeSectionType.SETS_SUBTOPICS, Icons.Default.MenuBook, SettingsPracticePalette.BlushPink),
                Triple(PracticeSectionType.CURRENT_AFFAIRS, Icons.Default.Newspaper, SettingsPracticePalette.SoftTeal),
                Triple(PracticeSectionType.MOCK_TESTS, Icons.Default.Assignment, SettingsPracticePalette.Lavender),
                Triple(PracticeSectionType.BOOKMARKS, Icons.Default.Bookmark, SettingsPracticePalette.Peach)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sectionItems.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEach { (section, icon, secTone) ->
                            val isSelected = selectedSection == section
                            Surface(
                                onClick = { onSelectSection(section) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) secTone.accent else secTone.fill,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) secTone.accent else secTone.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("practice_section_chip_${section.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else secTone.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = section.tabLabel,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                        color = if (isSelected) Color.White else SettingsPracticePalette.InkPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Exam Test Mode Toggle Row (compact horizontal card)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SettingsPracticePalette.Buttercream.fill,
                border = BorderStroke(1.dp, SettingsPracticePalette.Buttercream.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Quiz,
                            contentDescription = null,
                            tint = SettingsPracticePalette.Buttercream.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Exam Test Mode",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = SettingsPracticePalette.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (testModeEnabled) "Answers hidden until submission" else "Instant feedback while practicing",
                                fontSize = 10.5.sp,
                                color = SettingsPracticePalette.InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Switch(
                        checked = testModeEnabled,
                        onCheckedChange = onToggleTestMode,
                        modifier = Modifier.testTag("settings_exam_test_mode_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SettingsPracticePalette.Buttercream.accent
                        )
                    )
                }
            }

            // Compact 2-Tab Switcher: Appearance & Theme | Effects & Audio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf(
                    Triple("Appearance", Icons.Default.ColorLens, "Appearance & Fonts"),
                    Triple("Effects", Icons.Default.AutoAwesome, if (showBurstEffects) "Effects & Audio" else "Audio & Haptics")
                )
                tabs.forEach { (tabId, icon, label) ->
                    val isSelected = selectedTab == tabId
                    val tabTone = if (tabId == "Appearance") SettingsPracticePalette.BlushPink else SettingsPracticePalette.Sage
                    Surface(
                        onClick = { onSelectTab(tabId) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) tabTone.accent else SettingsPracticePalette.SoftPillBg,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) tabTone.accent else SettingsPracticePalette.SoftPillBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("practice_settings_tab_${tabId.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else tabTone.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isSelected) Color.White else SettingsPracticePalette.InkPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPresetThemesCard(
    selectedPresetName: String,
    onSelectPreset: (com.example.ui.components.PracticeThemePresetItem) -> Unit
) {
    val tone = SettingsPracticePalette.BlushPink
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_presets_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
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
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = tone.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Preset Themes",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        color = SettingsPracticePalette.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SettingsPracticePalette.SoftPillBg,
                    border = BorderStroke(1.dp, tone.border)
                ) {
                    Text(
                        text = selectedPresetName.ifBlank { "Custom" },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = tone.accent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            val presets = PracticeThemePresets.presets
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                presets.chunked(4).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            PresetThemeItem(
                                preset = preset,
                                isSelected = selectedPresetName.equals(preset.name, ignoreCase = true),
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectPreset(preset) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBackgroundColoursCard(
    settings: PracticeAppearanceSettings,
    onOpenColorPicker: (String) -> Unit
) {
    val tone = SettingsPracticePalette.Peach
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_bg_colors_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FormatColorFill,
                    contentDescription = null,
                    tint = tone.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "MCQ Background Colours",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    color = SettingsPracticePalette.InkPrimary,
                    maxLines = 1
                )
            }

            val targets = listOf(
                Triple("q_bg", "Question Card", settings.questionCard.backgroundColor),
                Triple("o_bg", "Options Cards", settings.options.backgroundColor),
                Triple("e_bg", "Explanation", settings.explanation.backgroundColor),
                Triple("s_bg", "Screen Bg", settings.screenBackgroundColor)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                targets.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { (key, label, hex) ->
                            Surface(
                                onClick = { onOpenColorPicker(key) },
                                shape = RoundedCornerShape(10.dp),
                                color = SettingsPracticePalette.SoftPillBg,
                                border = BorderStroke(1.dp, tone.border.copy(alpha = 0.8f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("practice_color_btn_$key")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = SettingsPracticePalette.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = parseHexColor(hex),
                                        border = BorderStroke(1.dp, SettingsPracticePalette.InkSecondary.copy(alpha = 0.35f)),
                                        modifier = Modifier.size(width = 28.dp, height = 22.dp)
                                    ) {}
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
private fun CompactMcqFontSettingsCard(
    settings: PracticeAppearanceSettings,
    fontDropdownExpanded: Boolean,
    onToggleFontDropdown: (Boolean) -> Unit,
    onSelectFont: (String) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onOpenColorPicker: (String) -> Unit
) {
    val tone = SettingsPracticePalette.Lavender
    val allIntegratedFontNames = remember {
        TypographyStudioManager.availableFonts.map { it.displayName }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_font_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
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
                        imageVector = Icons.Default.TextFields,
                        contentDescription = null,
                        tint = tone.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Questions, Options & Explanations Font",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = SettingsPracticePalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "14 integrated fonts, text size & ink colours",
                            fontSize = 10.5.sp,
                            color = SettingsPracticePalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Font Family Dropdown Row (all 14 integrated fonts)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Font Family",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = SettingsPracticePalette.InkPrimary
                )
                Box {
                    Surface(
                        onClick = { onToggleFontDropdown(true) },
                        shape = RoundedCornerShape(9.dp),
                        color = SettingsPracticePalette.SoftPillBg,
                        border = BorderStroke(1.dp, tone.border),
                        modifier = Modifier
                            .widthIn(min = 148.dp)
                            .height(36.dp)
                            .testTag("practice_font_family_dropdown")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = settings.questionCard.fontFamily,
                                fontFamily = TypographyStudioManager.resolveFontFamily(settings.questionCard.fontFamily),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = SettingsPracticePalette.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Select Font",
                                tint = tone.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = fontDropdownExpanded,
                        onDismissRequest = { onToggleFontDropdown(false) },
                        modifier = Modifier.background(SettingsPracticePalette.SoftPillBg)
                    ) {
                        allIntegratedFontNames.forEach { fontName ->
                            val isSelected = settings.questionCard.fontFamily.equals(fontName, ignoreCase = true)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = fontName,
                                        fontFamily = TypographyStudioManager.resolveFontFamily(fontName),
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (isSelected) tone.accent else SettingsPracticePalette.InkPrimary
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = tone.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = { onSelectFont(fontName) }
                            )
                        }
                    }
                }
            }

            // Font Size Slider Row (12..24 sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Text Size",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = SettingsPracticePalette.InkPrimary,
                    modifier = Modifier.width(68.dp)
                )
                Slider(
                    value = settings.questionCard.fontSize.toFloat().coerceIn(12f, 24f),
                    onValueChange = { onFontSizeChange(it.toInt()) },
                    valueRange = 12f..24f,
                    steps = 11,
                    colors = SliderDefaults.colors(
                        thumbColor = tone.accent,
                        activeTrackColor = tone.accent,
                        inactiveTrackColor = tone.border.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .padding(horizontal = 4.dp)
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = SettingsPracticePalette.SoftPillBg,
                    border = BorderStroke(1.dp, tone.border)
                ) {
                    Text(
                        text = "${settings.questionCard.fontSize}sp",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.5.sp,
                        color = tone.accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            // Font Ink Colours (3 horizontal compact tiles)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple("q_text", "Question", settings.questionCard.textColor),
                    Triple("o_text", "Options", settings.options.textColor),
                    Triple("e_text", "Explain", settings.explanation.textColor)
                ).forEach { (key, label, hex) ->
                    Surface(
                        onClick = { onOpenColorPicker(key) },
                        shape = RoundedCornerShape(9.dp),
                        color = SettingsPracticePalette.SoftPillBg,
                        border = BorderStroke(1.dp, tone.border.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("practice_color_btn_$key")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = SettingsPracticePalette.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = parseHexColor(hex),
                                border = BorderStroke(1.dp, SettingsPracticePalette.InkSecondary.copy(alpha = 0.4f)),
                                modifier = Modifier.size(18.dp)
                            ) {}
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactFeedbackSummaryCard(
    settings: PracticeAppearanceSettings,
    section: PracticeSectionType,
    isMockTests: Boolean,
    onOpenEffectsTab: () -> Unit
) {
    val tone = SettingsPracticePalette.Sage
    val activeEffect = settings.getEffectForSection(section)
    val summaryText = buildString {
        if (!isMockTests) {
            append("Burst: ")
            append(if (settings.animationIntensity <= 0 || activeEffect.equals("None", ignoreCase = true)) "Off" else "$activeEffect (${settings.animationIntensity}%)")
            append("  •  ")
        }
        append("Sound: ")
        append(if (settings.soundEnabled) "${settings.soundVolume}%" else "Off")
        append("  •  Haptics: ")
        append(if (settings.vibrationEnabled) "${settings.vibrationIntensity}%" else "Off")
    }

    Surface(
        onClick = onOpenEffectsTab,
        shape = RoundedCornerShape(12.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_feedback_summary")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = tone.accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isMockTests) "Audio & Haptic Feedback" else "Answer Burst, Sound & Haptics",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                        color = SettingsPracticePalette.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summaryText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tone.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open Effects",
                tint = tone.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CompactBurstEffectsCard(
    currentSection: PracticeSectionType,
    settings: PracticeAppearanceSettings,
    onSettingsChanged: (PracticeAppearanceSettings) -> Unit,
    onTriggerPreview: (String) -> Unit
) {
    val tone = SettingsPracticePalette.Sage
    val selectedEffect = settings.getEffectForSection(currentSection)
    val animationsEnabled = !selectedEffect.equals("None", ignoreCase = true) && settings.animationIntensity > 0

    var lastSelectedEffectName by remember {
        mutableStateOf(
            selectedEffect.takeIf { !it.equals("None", ignoreCase = true) } ?: "Confetti Pop"
        )
    }
    LaunchedEffect(selectedEffect) {
        if (!selectedEffect.equals("None", ignoreCase = true)) {
            lastSelectedEffectName = selectedEffect
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_burst_effects_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tone.accent,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Correct Answer Burst Effects",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            color = SettingsPracticePalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (animationsEnabled) "$selectedEffect • ${settings.animationIntensity}% intensity" else "Burst animations turned off",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tone.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = animationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            val restoredEffect = lastSelectedEffectName.takeIf { !it.equals("None", ignoreCase = true) } ?: "Confetti Pop"
                            val restoredIntensity = if (settings.animationIntensity <= 0) 50 else settings.animationIntensity
                            onSettingsChanged(
                                settings
                                    .withEffectForSection(currentSection, restoredEffect)
                                    .copy(answerAnimationEffect = restoredEffect, animationIntensity = restoredIntensity)
                            )
                            onTriggerPreview(restoredEffect)
                        } else {
                            onSettingsChanged(
                                settings
                                    .withEffectForSection(currentSection, "None")
                                    .copy(answerAnimationEffect = "None")
                            )
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = tone.accent
                    )
                )
            }

            PremiumAnimationIntensityController(
                intensity = settings.animationIntensity.coerceIn(0, 100),
                accentColor = tone.accent,
                accentBgColor = tone.selectedFill,
                onIntensityChanged = { newIntensity ->
                    val snapped = PracticeBurstIntensityCalculator.snapToStep(newIntensity)
                    if (snapped <= 0) {
                        onSettingsChanged(
                            settings
                                .withEffectForSection(currentSection, "None")
                                .copy(answerAnimationEffect = "None", animationIntensity = 0)
                        )
                    } else {
                        val effectToUse = if (selectedEffect.equals("None", ignoreCase = true)) lastSelectedEffectName else selectedEffect
                        onSettingsChanged(
                            settings
                                .withEffectForSection(currentSection, effectToUse)
                                .copy(answerAnimationEffect = effectToUse, animationIntensity = snapped)
                        )
                    }
                },
                onPreviewRequested = {
                    val effectToUse = if (selectedEffect.equals("None", ignoreCase = true)) lastSelectedEffectName else selectedEffect
                    if (settings.animationIntensity > 0) onTriggerPreview(effectToUse)
                },
                onResetToDefault = {
                    val effectToUse = if (selectedEffect.equals("None", ignoreCase = true)) lastSelectedEffectName else selectedEffect
                    onSettingsChanged(
                        settings
                            .withEffectForSection(currentSection, effectToUse)
                            .copy(answerAnimationEffect = effectToUse, animationIntensity = 50)
                    )
                    onTriggerPreview(effectToUse)
                }
            )

            // Live Preview Effect CTA
            Surface(
                onClick = {
                    val effectToPreview = if (selectedEffect.equals("None", ignoreCase = true)) lastSelectedEffectName else selectedEffect
                    if (!animationsEnabled) {
                        val restoredIntensity = if (settings.animationIntensity <= 0) 50 else settings.animationIntensity
                        onSettingsChanged(
                            settings
                                .withEffectForSection(currentSection, effectToPreview)
                                .copy(answerAnimationEffect = effectToPreview, animationIntensity = restoredIntensity)
                        )
                    }
                    onTriggerPreview(effectToPreview)
                },
                shape = RoundedCornerShape(10.dp),
                color = tone.accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Live Preview (${if (animationsEnabled) selectedEffect else lastSelectedEffectName})",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // All 7 Success Animation Effects + None in a compact 2-column grid
            val allEffects = remember { PracticeEffectType.practiceEffects + PracticeEffectType.NONE }
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                allEffects.chunked(2).forEach { rowEffects ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        rowEffects.forEach { effect ->
                            val isSelected = if (effect == PracticeEffectType.NONE) {
                                !animationsEnabled
                            } else {
                                animationsEnabled && (
                                    selectedEffect.equals(effect.displayName, ignoreCase = true) ||
                                        selectedEffect.equals(effect.effectId, ignoreCase = true)
                                    )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                EffectItem(
                                    effect = effect,
                                    isSelected = isSelected,
                                    onClick = {
                                        if (effect == PracticeEffectType.NONE) {
                                            onSettingsChanged(
                                                settings
                                                    .withEffectForSection(currentSection, "None")
                                                    .copy(answerAnimationEffect = "None")
                                            )
                                        } else {
                                            lastSelectedEffectName = effect.displayName
                                            val nextIntensity = if (settings.animationIntensity <= 0) 50 else settings.animationIntensity
                                            onSettingsChanged(
                                                settings
                                                    .withEffectForSection(currentSection, effect.displayName)
                                                    .copy(
                                                        answerAnimationEffect = effect.displayName,
                                                        animationIntensity = nextIntensity
                                                    )
                                            )
                                            onTriggerPreview(effect.displayName)
                                        }
                                    }
                                )
                            }
                        }
                        if (rowEffects.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSoundEffectsCard(
    settings: PracticeAppearanceSettings,
    onSettingsChanged: (PracticeAppearanceSettings) -> Unit
) {
    val context = LocalContext.current
    val tone = SettingsPracticePalette.DustyRose
    var selectedSoundStyle by remember {
        mutableStateOf(
            McqAudioHapticsManager.getSoundStyle(context).let {
                if (it == McqSoundStyle.NONE) McqSoundStyle.ELEGANT_SUCCESS else it
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_sound_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tone.accent,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Answer Sound Effects",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            color = SettingsPracticePalette.InkPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Audio tone when selecting a correct answer",
                            fontSize = 10.5.sp,
                            color = SettingsPracticePalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = settings.soundEnabled,
                    onCheckedChange = { isChecked ->
                        val nextVol = if (isChecked && settings.soundVolume == 0) 80 else settings.soundVolume
                        McqAudioHapticsManager.setSoundEnabled(context, isChecked)
                        McqAudioHapticsManager.setSoundVolume(context, nextVol / 100f)
                        if (isChecked) {
                            McqAudioHapticsManager.setSoundStyle(context, selectedSoundStyle)
                        }
                        onSettingsChanged(settings.copy(soundEnabled = isChecked, soundVolume = nextVol))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = tone.accent
                    )
                )
            }

            if (settings.soundEnabled) {
                IntensitySlider(
                    label = "Sound Volume (%)",
                    value = settings.soundVolume,
                    accentColor = tone.accent,
                    accentBgColor = tone.selectedFill,
                    onValueChange = { newVolume ->
                        val enabled = newVolume > 0
                        McqAudioHapticsManager.setSoundEnabled(context, enabled)
                        McqAudioHapticsManager.setSoundVolume(context, newVolume / 100f)
                        onSettingsChanged(settings.copy(soundVolume = newVolume, soundEnabled = enabled))
                    }
                )

                val availableStyles = remember {
                    McqSoundStyle.entries.filter { it != McqSoundStyle.NONE }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableStyles.chunked(2).forEach { rowStyles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowStyles.forEach { style ->
                                val isChosen = selectedSoundStyle == style
                                Surface(
                                    onClick = {
                                        selectedSoundStyle = style
                                        McqAudioHapticsManager.setSoundStyle(context, style)
                                        val vol = (settings.soundVolume.coerceAtLeast(25)) / 100f
                                        McqAudioHapticsManager.previewSound(style, vol)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChosen) tone.selectedFill else SettingsPracticePalette.SoftPillBg,
                                    border = BorderStroke(
                                        width = if (isChosen) 1.6.dp else 1.dp,
                                        color = if (isChosen) tone.accent else tone.border
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = style.displayName,
                                                fontSize = 11.5.sp,
                                                fontWeight = if (isChosen) FontWeight.ExtraBold else FontWeight.Bold,
                                                color = if (isChosen) tone.accent else SettingsPracticePalette.InkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = style.description,
                                                fontSize = 9.5.sp,
                                                color = SettingsPracticePalette.InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isChosen) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = tone.accent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowStyles.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                Surface(
                    onClick = {
                        val vol = (settings.soundVolume.coerceIn(10, 100)) / 100f
                        McqAudioHapticsManager.previewSound(selectedSoundStyle, vol)
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = tone.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Preview Sound (${selectedSoundStyle.displayName})",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.5.sp,
                            color = Color.White,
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
private fun CompactVibrationCard(
    settings: PracticeAppearanceSettings,
    onSettingsChanged: (PracticeAppearanceSettings) -> Unit
) {
    val context = LocalContext.current
    val tone = SettingsPracticePalette.Buttercream

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tone.fill,
        border = BorderStroke(1.2.dp, tone.border),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_practice_vibration_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tone.accent,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Vibration,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Answer Vibration & Haptics",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            color = SettingsPracticePalette.InkPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Tactile feedback when selecting MCQ options",
                            fontSize = 10.5.sp,
                            color = SettingsPracticePalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = settings.vibrationEnabled,
                    onCheckedChange = { isChecked ->
                        val nextIntensity = if (isChecked && settings.vibrationIntensity == 0) 70 else settings.vibrationIntensity
                        McqAudioHapticsManager.setVibrationEnabled(context, isChecked)
                        if (isChecked) {
                            McqAudioHapticsManager.setVibrationIntensityPercent(context, nextIntensity)
                            McqAudioHapticsManager.previewVibrationPercent(context, nextIntensity)
                        }
                        onSettingsChanged(
                            settings.copy(
                                vibrationEnabled = isChecked,
                                vibrationIntensity = nextIntensity
                            )
                        )
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = tone.accent
                    )
                )
            }

            if (settings.vibrationEnabled) {
                IntensitySlider(
                    label = "Vibration Intensity (%)",
                    value = settings.vibrationIntensity,
                    accentColor = tone.accent,
                    accentBgColor = tone.selectedFill,
                    showQuickPresets = false,
                    onValueChange = { newIntensity ->
                        val enabled = newIntensity > 0
                        McqAudioHapticsManager.setVibrationEnabled(context, enabled)
                        McqAudioHapticsManager.setVibrationIntensityPercent(context, newIntensity)
                        onSettingsChanged(
                            settings.copy(
                                vibrationIntensity = newIntensity,
                                vibrationEnabled = enabled
                            )
                        )
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        Triple("None", 0, McqVibrationIntensity.NONE),
                        Triple("Light", 35, McqVibrationIntensity.LIGHT),
                        Triple("Medium", 70, McqVibrationIntensity.MEDIUM),
                        Triple("Strong", 100, McqVibrationIntensity.STRONG)
                    )
                    presets.forEach { (name, pct, presetEnum) ->
                        val isSelected = when (name) {
                            "None" -> !settings.vibrationEnabled || settings.vibrationIntensity == 0
                            "Light" -> settings.vibrationEnabled && settings.vibrationIntensity in 1..45
                            "Medium" -> settings.vibrationEnabled && settings.vibrationIntensity in 46..80
                            else -> settings.vibrationEnabled && settings.vibrationIntensity > 80
                        }
                        Surface(
                            onClick = {
                                if (presetEnum == McqVibrationIntensity.NONE) {
                                    McqAudioHapticsManager.setVibrationEnabled(context, false)
                                    McqAudioHapticsManager.setVibrationIntensity(context, McqVibrationIntensity.NONE)
                                    onSettingsChanged(settings.copy(vibrationEnabled = false, vibrationIntensity = 0))
                                } else {
                                    McqAudioHapticsManager.setVibrationEnabled(context, true)
                                    McqAudioHapticsManager.setVibrationIntensity(context, presetEnum)
                                    McqAudioHapticsManager.testVibrationPercent(context, pct)
                                    onSettingsChanged(settings.copy(vibrationEnabled = true, vibrationIntensity = pct))
                                }
                            },
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelected) tone.accent else SettingsPracticePalette.SoftPillBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) tone.accent else tone.border
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = name,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSelected) Color.White else SettingsPracticePalette.InkPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "$pct%",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) Color.White.copy(alpha = 0.9f) else SettingsPracticePalette.InkSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = {
                        if (!settings.vibrationEnabled || settings.vibrationIntensity <= 0) {
                            Toast.makeText(context, "Vibration is disabled (0%). Pick Light, Medium, or Strong.", Toast.LENGTH_SHORT).show()
                        } else {
                            McqAudioHapticsManager.testVibrationPercent(context, settings.vibrationIntensity)
                            Toast.makeText(context, "Testing Vibration (${settings.vibrationIntensity}%)", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = tone.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Vibration,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (!settings.vibrationEnabled || settings.vibrationIntensity <= 0)
                                "Test Vibration (Off)"
                            else
                                "Test Vibration (${settings.vibrationIntensity}%)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.5.sp,
                            color = Color.White,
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
private fun CompactPracticeActionBar(
    sectionLabel: String,
    onReset: () -> Unit,
    onApplySection: () -> Unit,
    onApplyAll: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onReset,
                shape = RoundedCornerShape(11.dp),
                color = SettingsPracticePalette.Coral.fill,
                border = BorderStroke(1.2.dp, SettingsPracticePalette.Coral.border),
                modifier = Modifier
                    .weight(0.9f)
                    .height(42.dp)
                    .testTag("settings_practice_reset_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = SettingsPracticePalette.Coral.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Reset Default",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SettingsPracticePalette.Coral.accent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Surface(
                onClick = onApplySection,
                shape = RoundedCornerShape(11.dp),
                color = SettingsPracticePalette.SoftTeal.accent,
                modifier = Modifier
                    .weight(1.1f)
                    .height(42.dp)
                    .testTag("settings_practice_apply_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Apply ($sectionLabel)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Surface(
            onClick = onApplyAll,
            shape = RoundedCornerShape(10.dp),
            color = SettingsPracticePalette.SoftTeal.fill,
            border = BorderStroke(1.dp, SettingsPracticePalette.SoftTeal.border),
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .testTag("settings_practice_apply_all_btn")
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DoneAll,
                    contentDescription = null,
                    tint = SettingsPracticePalette.SoftTeal.accent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Apply This Style to All 4 Practice Sections",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SettingsPracticePalette.SoftTeal.accent,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
