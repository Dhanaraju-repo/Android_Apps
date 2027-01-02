package com.example.ui.components

import android.content.Context
import android.widget.Toast
import java.util.Locale
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.PracticeAppearanceSettings
import com.example.model.PracticeSectionAppearance
import com.example.model.PracticeEffectType
import com.example.model.PracticeSectionType
import com.example.util.FontSettingsManager
import com.example.util.McqAudioHapticsManager
import com.example.util.McqSoundStyle
import com.example.util.McqVibrationIntensity
import com.example.util.PracticeAppearanceManager

data class PracticeThemePresetItem(
    val id: String,
    val name: String,
    val description: String,
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color,
    val settings: PracticeAppearanceSettings
)

object PracticeThemePresets {
    val presets = listOf(
        PracticeThemePresetItem(
            id = "classic",
            name = "Classic",
            description = "Warm yellow question card with sky blue options and mint explanation",
            topColor = Color(0xFFFEF3C7),
            midColor = Color(0xFFBAE6FD),
            bottomColor = Color(0xFF0284C7),
            settings = PracticeAppearanceSettings(
                presetName = "Classic",
                screenBackgroundColor = "#FFF7ED",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#FDE68A",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#FDE68A",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#FFFFFF",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#E2E8F0",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#86EFAC",
                    textColor = "#15803D",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#BBF7D0",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        ),
        PracticeThemePresetItem(
            id = "ocean",
            name = "Ocean",
            description = "Crisp azure blue and cyan tones for refreshing clarity",
            topColor = Color(0xFF38BDF8),
            midColor = Color(0xFFBAE6FD),
            bottomColor = Color(0xFF0369A1),
            settings = PracticeAppearanceSettings(
                presetName = "Ocean",
                screenBackgroundColor = "#F0F9FF",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#E0F2FE",
                    textColor = "#0C4A6E",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#7DD3FC",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#BAE6FD",
                    textColor = "#0369A1",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#38BDF8",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#CCFBF1",
                    textColor = "#0F766E",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#5EEAD4",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        ),
        PracticeThemePresetItem(
            id = "forest",
            name = "Forest",
            description = "Natural calm focus tones with emerald and sage highlights",
            topColor = Color(0xFF22C55E),
            midColor = Color(0xFF86EFAC),
            bottomColor = Color(0xFF15803D),
            settings = PracticeAppearanceSettings(
                presetName = "Forest",
                screenBackgroundColor = "#F0FDF4",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#DCFCE7",
                    textColor = "#14532D",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#86EFAC",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#BBF7D0",
                    textColor = "#166534",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#4ADE80",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#CCFBF1",
                    textColor = "#0D9488",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#99F6E4",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        ),
        PracticeThemePresetItem(
            id = "sunset",
            name = "Sunset",
            description = "Warm coral and amber tones with vibrant highlights",
            topColor = Color(0xFFFB923C),
            midColor = Color(0xFFFED7AA),
            bottomColor = Color(0xFFC2410C),
            settings = PracticeAppearanceSettings(
                presetName = "Sunset",
                screenBackgroundColor = "#FFF7ED",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#FFEDD5",
                    textColor = "#7C2D12",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#FDBA74",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#FED7AA",
                    textColor = "#9A3412",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#FB923C",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#FEF08A",
                    textColor = "#854D0E",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#FDE047",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        ),
        PracticeThemePresetItem(
            id = "royal",
            name = "Royal",
            description = "Prestigious deep violet and lavender aesthetics",
            topColor = Color(0xFF818CF8),
            midColor = Color(0xFFC7D2FE),
            bottomColor = Color(0xFF4338CA),
            settings = PracticeAppearanceSettings(
                presetName = "Royal",
                screenBackgroundColor = "#F5F3FF",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#EDE9FE",
                    textColor = "#4C1D95",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#C4B5FD",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#DDD6FE",
                    textColor = "#5B21B6",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#A78BFA",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#F5D0FE",
                    textColor = "#86198F",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#F0ABFC",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        ),
        PracticeThemePresetItem(
            id = "minimal",
            name = "Minimal",
            description = "Clean grayscale monochrome layout with crisp borders",
            topColor = Color(0xFF64748B),
            midColor = Color(0xFFCBD5E1),
            bottomColor = Color(0xFF1E293B),
            settings = PracticeAppearanceSettings(
                presetName = "Minimal",
                screenBackgroundColor = "#FFFFFF",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#F8FAFC",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#CBD5E1",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#F1F5F9",
                    textColor = "#334155",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#E2E8F0",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#E2E8F0",
                    textColor = "#1E293B",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#CBD5E1",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        ),
        PracticeThemePresetItem(
            id = "dark_pro",
            name = "Dark Pro",
            description = "High-contrast dark mode optimized for night study",
            topColor = Color(0xFF1E293B),
            midColor = Color(0xFF475569),
            bottomColor = Color(0xFF0F172A),
            settings = PracticeAppearanceSettings(
                presetName = "Dark Pro",
                screenBackgroundColor = "#0B1120",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#1E293B",
                    textColor = "#F8FAFC",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#334155",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#0F172A",
                    textColor = "#93C5FD",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#1E3A8A",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#064E3B",
                    textColor = "#A7F3D0",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#059669",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        ),
        PracticeThemePresetItem(
            id = "pastel",
            name = "Pastel",
            description = "Soft pink and lavender gradients with tender pastel tones",
            topColor = Color(0xFFF472B6),
            midColor = Color(0xFFFBCFE8),
            bottomColor = Color(0xFF818CF8),
            settings = PracticeAppearanceSettings(
                presetName = "Pastel",
                screenBackgroundColor = "#FFF1F2",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#FCE7F3",
                    textColor = "#831843",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#FBCFE8",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#EDE9FE",
                    textColor = "#5B21B6",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#DDD6FE",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#E0F2FE",
                    textColor = "#0369A1",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#BAE6FD",
                    borderWidth = 1,
                    cornerRadius = 16
                )
            )
        )
    )
}

val curatedPalette = listOf(
    "#FFFBEB", "#FEF3C7", "#FDE68A", "#FED7AA", "#FFEDD5",
    "#E0F2FE", "#BAE6FD", "#7DD3FC", "#F0F9FF", "#DBEAFE",
    "#DCFCE7", "#BBF7D0", "#86EFAC", "#F0FDF4", "#CCFBF1",
    "#EDE9FE", "#DDD6FE", "#C4B5FD", "#F5F3FF", "#FCE7F3",
    "#F8FAFC", "#F1F5F9", "#E2E8F0", "#CBD5E1", "#FFFFFF",
    "#0F172A", "#1E293B", "#334155", "#0284C7", "#15803D",
    "#D97706", "#EA580C", "#DC2626", "#7C3AED", "#0D9488"
)

fun parseHexColor(hex: String, fallback: Color = Color.White): Color {
    return try {
        val clean = hex.removePrefix("#")
        val colorInt = when (clean.length) {
            6 -> (0xFF000000 or clean.toLong(16)).toInt()
            8 -> clean.toLong(16).toInt()
            else -> return fallback
        }
        Color(colorInt)
    } catch (e: Exception) {
        fallback
    }
}

fun colorToHex(color: Color): String {
    val a = (color.alpha * 255).toInt()
    val r = (color.red * 255).toInt()
    val g = (color.green * 255).toInt()
    val b = (color.blue * 255).toInt()
    return String.format("#%02X%02X%02X", r, g, b)
}

fun resolveFontFamily(name: String): FontFamily {
    return com.example.util.TypographyStudioManager.resolveFontFamily(name)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeAppearancePanel(
    currentSettings: PracticeAppearanceSettings,
    onSave: (PracticeAppearanceSettings) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit = {},
    targetSection: PracticeSectionType = PracticeSectionType.SETS_SUBTOPICS
) {
    val context = LocalContext.current
    var selectedSectionForEffect by remember { mutableStateOf(targetSection) }
    var tempSettings by remember(targetSection, selectedSectionForEffect) {
        mutableStateOf(PracticeAppearanceManager.getSettingsForSection(context, selectedSectionForEffect))
    }
    var selectedTab by remember { mutableStateOf("Appearance") }
    var activeColorDialogTarget by remember { mutableStateOf<String?>(null) }
    var fontDropdownExpanded by remember { mutableStateOf(false) }

    var previewTrigger by remember { mutableIntStateOf(0) }
    var previewEffectName by remember { mutableStateOf("Confetti Pop") }

    val configuration = LocalConfiguration.current
    val isWideScreen = configuration.screenWidthDp >= 680

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF1F5F9))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. TOP APP BAR (Dark Navy Gradient Header)
            TopHeaderBar(
                onBack = onBack
            )

            // Helper lambdas for saving & resetting consistently
            val handleSettingsChanged: (PracticeAppearanceSettings) -> Unit = { updated ->
                tempSettings = updated
                PracticeAppearanceManager.saveSettingsForSection(context, targetSection, updated)
            }

            val handleTriggerBurstPreview: (String) -> Unit = { effectName ->
                if (targetSection != PracticeSectionType.MOCK_TESTS) {
                    previewEffectName = effectName
                    previewTrigger++
                    if (tempSettings.animationIntensity > 0 && !effectName.equals("None", ignoreCase = true)) {
                        com.example.util.PracticeEffectController.triggerEffect(
                            PracticeEffectType.fromNameOrId(effectName)
                        )
                    }
                }
            }

            val handleResetToDefault: () -> Unit = {
                PracticeAppearanceManager.resetSectionToDefault(context, targetSection)
                tempSettings = PracticeAppearanceManager.getSettingsForSection(context, targetSection)
                onReset()
                Toast.makeText(context, "Reset ${targetSection.displayName} to default settings", Toast.LENGTH_SHORT).show()
            }

            val handleApplySettings: () -> Unit = {
                PracticeAppearanceManager.saveSettingsForSection(context, targetSection, tempSettings)
                onSave(tempSettings)
                Toast.makeText(context, "Appearance & effects applied for ${targetSection.displayName}!", Toast.LENGTH_SHORT).show()
            }

            // 2. MAIN BODY (Left Controls + Right Live Preview on Wide Screen, Single Column on Mobile)
            if (isWideScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Left Column (Settings Controls)
                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PracticeSectionSelectorCard(
                            selectedSection = targetSection,
                            onSelectSection = {}
                        )

                        // Persistent Test Mode Toggle Card
                        val testModeEnabledState = remember { mutableStateOf(PracticeAppearanceManager.isTestModeEnabled(context)) }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFD4AF37)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFFEF3C7),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Quiz,
                                                contentDescription = null,
                                                tint = Color(0xFFB45309),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Exam Test Mode",
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A),
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            text = "Hides answers & explanations until final test submission",
                                            color = Color(0xFF64748B),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Switch(
                                    checked = testModeEnabledState.value,
                                    onCheckedChange = { checked ->
                                        testModeEnabledState.value = checked
                                        PracticeAppearanceManager.setTestModeEnabled(context, checked)
                                        Toast.makeText(context, if (checked) "📝 Test Mode ON (Answers hidden until submit)" else "⚡ Practice Mode ON (Instant feedback)", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFFB45309)
                                    )
                                )
                            }
                        }


                        if (targetSection != PracticeSectionType.MOCK_TESTS) {
                            TabSelectorRow(
                                selectedTab = selectedTab,
                                onSelectTab = { selectedTab = it },
                                showEffectsTab = true
                            )
                        }

                        when (selectedTab) {
                            "Appearance" -> {
                                PresetThemesCard(
                                    selectedPresetName = tempSettings.presetName,
                                    onSelectPreset = { preset ->
                                        val updated = preset.settings.copy(
                                            answerAnimationEffect = tempSettings.answerAnimationEffect,
                                            setsEffect = tempSettings.setsEffect,
                                            subtopicsEffect = tempSettings.subtopicsEffect,
                                            currentAffairsEffect = tempSettings.currentAffairsEffect,
                                            offlineEffect = tempSettings.offlineEffect,
                                            animationIntensity = tempSettings.animationIntensity,
                                            soundEnabled = tempSettings.soundEnabled,
                                            soundVolume = tempSettings.soundVolume,
                                            vibrationEnabled = tempSettings.vibrationEnabled,
                                            vibrationIntensity = tempSettings.vibrationIntensity
                                        )
                                        handleSettingsChanged(updated)
                                    }
                                )

                                BackgroundColoursCard(
                                    settings = tempSettings,
                                    onOpenColorPicker = { activeColorDialogTarget = it }
                                )

                                FontSettingsCard(
                                    settings = tempSettings,
                                    fontDropdownExpanded = fontDropdownExpanded,
                                    onToggleFontDropdown = { fontDropdownExpanded = it },
                                    onSelectFont = {
                                        handleSettingsChanged(
                                            tempSettings.copy(
                                                questionCard = tempSettings.questionCard.copy(fontFamily = it),
                                                options = tempSettings.options.copy(fontFamily = it),
                                                explanation = tempSettings.explanation.copy(fontFamily = it)
                                            )
                                        )
                                        fontDropdownExpanded = false
                                    },
                                    onFontSizeChange = { newSize ->
                                        handleSettingsChanged(
                                            tempSettings.copy(
                                                questionCard = tempSettings.questionCard.copy(fontSize = newSize),
                                                options = tempSettings.options.copy(fontSize = (newSize - 1).coerceAtLeast(12)),
                                                explanation = tempSettings.explanation.copy(fontSize = (newSize - 2).coerceAtLeast(12))
                                            )
                                        )
                                    },
                                    onOpenColorPicker = { activeColorDialogTarget = it }
                                )

                                if (targetSection != PracticeSectionType.MOCK_TESTS) {
                                    AnswerFeedbackEffectsSummaryCard(
                                        settings = tempSettings,
                                        targetSection = targetSection,
                                        onNavigateToEffects = { selectedTab = "Effects" }
                                    )
                                }

                                BottomActionButtons(
                                    onReset = handleResetToDefault,
                                    onApply = handleApplySettings
                                )
                            }

                            else -> {
                                if (targetSection != PracticeSectionType.MOCK_TESTS) {
                                    AnimationEffectsCard(
                                        currentSection = targetSection,
                                        settings = tempSettings,
                                        onSettingsChanged = handleSettingsChanged,
                                        onTriggerPreview = handleTriggerBurstPreview
                                    )
                                }
                                AnswerSoundEffectsCard(
                                    settings = tempSettings,
                                    onSettingsChanged = handleSettingsChanged
                                )
                                AnswerVibrationCard(
                                    settings = tempSettings,
                                    onSettingsChanged = handleSettingsChanged
                                )
                                BottomActionButtons(
                                    onReset = handleResetToDefault,
                                    onApply = handleApplySettings
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }

                    // Right Column (Live Interactive Preview Panel)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        InteractivePracticePreviewCard(
                            settings = tempSettings,
                            targetSection = targetSection,
                            externalBurstTrigger = previewTrigger,
                            externalBurstEffect = previewEffectName,
                            onTriggerEffect = handleTriggerBurstPreview
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            } else {
                // Mobile Layout (Clean, Luxurious & Scrollable)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    PracticeSectionSelectorCard(
                        selectedSection = targetSection,
                        onSelectSection = {}
                    )

                    // Persistent Exam Test Mode Toggle Card (Mobile Parity)
                    val mobileTestModeEnabled = remember { mutableStateOf(PracticeAppearanceManager.isTestModeEnabled(context)) }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFD4AF37)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFEF3C7),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Quiz,
                                            contentDescription = null,
                                            tint = Color(0xFFB45309),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Exam Test Mode",
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A),
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "Hides answers & explanations until final test submission",
                                        color = Color(0xFF64748B),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Switch(
                                checked = mobileTestModeEnabled.value,
                                onCheckedChange = { checked ->
                                    mobileTestModeEnabled.value = checked
                                    PracticeAppearanceManager.setTestModeEnabled(context, checked)
                                    Toast.makeText(
                                        context,
                                        if (checked) "📝 Test Mode ON (Answers hidden until submit)" else "⚡ Practice Mode ON (Instant feedback)",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFFB45309)
                                )
                            )
                        }
                    }

                    if (targetSection != PracticeSectionType.MOCK_TESTS) {
                        TabSelectorRow(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            showEffectsTab = true
                        )
                    }

                    when (selectedTab) {
                        "Appearance" -> {
                            PresetThemesCard(
                                selectedPresetName = tempSettings.presetName,
                                onSelectPreset = { preset ->
                                    val updated = preset.settings.copy(
                                        answerAnimationEffect = tempSettings.answerAnimationEffect,
                                        setsEffect = tempSettings.setsEffect,
                                        subtopicsEffect = tempSettings.subtopicsEffect,
                                        currentAffairsEffect = tempSettings.currentAffairsEffect,
                                        offlineEffect = tempSettings.offlineEffect,
                                        animationIntensity = tempSettings.animationIntensity,
                                        soundEnabled = tempSettings.soundEnabled,
                                        soundVolume = tempSettings.soundVolume,
                                        vibrationEnabled = tempSettings.vibrationEnabled,
                                        vibrationIntensity = tempSettings.vibrationIntensity
                                    )
                                    handleSettingsChanged(updated)
                                }
                            )

                            BackgroundColoursCard(
                                settings = tempSettings,
                                onOpenColorPicker = { activeColorDialogTarget = it }
                            )

                            FontSettingsCard(
                                settings = tempSettings,
                                fontDropdownExpanded = fontDropdownExpanded,
                                onToggleFontDropdown = { fontDropdownExpanded = it },
                                onSelectFont = {
                                    handleSettingsChanged(
                                        tempSettings.copy(
                                            questionCard = tempSettings.questionCard.copy(fontFamily = it),
                                            options = tempSettings.options.copy(fontFamily = it),
                                            explanation = tempSettings.explanation.copy(fontFamily = it)
                                        )
                                    )
                                    fontDropdownExpanded = false
                                },
                                onFontSizeChange = { newSize ->
                                    handleSettingsChanged(
                                        tempSettings.copy(
                                            questionCard = tempSettings.questionCard.copy(fontSize = newSize),
                                            options = tempSettings.options.copy(fontSize = (newSize - 1).coerceAtLeast(12)),
                                            explanation = tempSettings.explanation.copy(fontSize = (newSize - 2).coerceAtLeast(12))
                                        )
                                    )
                                },
                                onOpenColorPicker = { activeColorDialogTarget = it }
                            )

                            if (targetSection != PracticeSectionType.MOCK_TESTS) {
                                AnswerFeedbackEffectsSummaryCard(
                                    settings = tempSettings,
                                    targetSection = targetSection,
                                    onNavigateToEffects = { selectedTab = "Effects" }
                                )
                            }

                            InteractivePracticePreviewCard(
                                settings = tempSettings,
                                targetSection = targetSection,
                                externalBurstTrigger = previewTrigger,
                                externalBurstEffect = previewEffectName,
                                onTriggerEffect = handleTriggerBurstPreview
                            )

                            BottomActionButtons(
                                onReset = handleResetToDefault,
                                onApply = handleApplySettings
                            )
                        }

                        else -> {
                            if (targetSection != PracticeSectionType.MOCK_TESTS) {
                                AnimationEffectsCard(
                                    currentSection = targetSection,
                                    settings = tempSettings,
                                    onSettingsChanged = handleSettingsChanged,
                                    onTriggerPreview = handleTriggerBurstPreview
                                )
                            }

                            AnswerSoundEffectsCard(
                                settings = tempSettings,
                                onSettingsChanged = handleSettingsChanged
                            )

                            AnswerVibrationCard(
                                settings = tempSettings,
                                onSettingsChanged = handleSettingsChanged
                            )

                            InteractivePracticePreviewCard(
                                settings = tempSettings,
                                targetSection = targetSection,
                                externalBurstTrigger = previewTrigger,
                                externalBurstEffect = previewEffectName,
                                onTriggerEffect = handleTriggerBurstPreview
                            )

                            BottomActionButtons(
                                onReset = handleResetToDefault,
                                onApply = handleApplySettings
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }

        // Color Picker Dialog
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
                    "q_bg" -> parseHexColor(tempSettings.questionCard.backgroundColor)
                    "o_bg" -> parseHexColor(tempSettings.options.backgroundColor)
                    "e_bg" -> parseHexColor(tempSettings.explanation.backgroundColor)
                    "s_bg" -> parseHexColor(tempSettings.screenBackgroundColor)
                    "q_text" -> parseHexColor(tempSettings.questionCard.textColor)
                    "o_text" -> parseHexColor(tempSettings.options.textColor)
                    "e_text" -> parseHexColor(tempSettings.explanation.textColor)
                    else -> Color.White
                },
                onDismiss = { activeColorDialogTarget = null },
                onColorSelected = { selectedColor ->
                    val hex = colorToHex(selectedColor)
                    tempSettings = when (target) {
                        "q_bg" -> tempSettings.copy(
                            presetName = "Custom",
                            questionCard = tempSettings.questionCard.copy(backgroundColor = hex)
                        )
                        "o_bg" -> tempSettings.copy(
                            presetName = "Custom",
                            options = tempSettings.options.copy(backgroundColor = hex)
                        )
                        "e_bg" -> tempSettings.copy(
                            presetName = "Custom",
                            explanation = tempSettings.explanation.copy(backgroundColor = hex)
                        )
                        "s_bg" -> tempSettings.copy(
                            presetName = "Custom",
                            screenBackgroundColor = hex
                        )
                        "q_text" -> tempSettings.copy(
                            presetName = "Custom",
                            questionCard = tempSettings.questionCard.copy(textColor = hex)
                        )
                        "o_text" -> tempSettings.copy(
                            presetName = "Custom",
                            options = tempSettings.options.copy(textColor = hex)
                        )
                        "e_text" -> tempSettings.copy(
                            presetName = "Custom",
                            explanation = tempSettings.explanation.copy(textColor = hex)
                        )
                        else -> tempSettings
                    }
                    activeColorDialogTarget = null
                }
            )
        }

        // Live overlay for instant tap preview across Practice Appearance Settings
        PracticeEffectOverlay(
            modifier = Modifier.fillMaxSize(),
            intensity = tempSettings.animationIntensity / 50f
        )
    }
}

@Composable
fun TopHeaderBar(
    onBack: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF0C2340),
                            Color(0xFF0F3562),
                            Color(0xFF13427E)
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back Button
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Artist Palette Icon (custom drawn canvas)
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(32.dp)) {
                        // Golden wooden palette
                        drawCircle(
                            color = Color(0xFFF59E0B),
                            radius = size.minDimension / 2.2f,
                            center = Offset(size.width * 0.48f, size.height * 0.5f)
                        )
                        // Paint spots: red, blue, green, orange, purple
                        drawCircle(color = Color(0xFFEF4444), radius = 3.2.dp.toPx(), center = Offset(size.width * 0.32f, size.height * 0.32f))
                        drawCircle(color = Color(0xFF3B82F6), radius = 3.2.dp.toPx(), center = Offset(size.width * 0.60f, size.height * 0.30f))
                        drawCircle(color = Color(0xFF10B981), radius = 3.2.dp.toPx(), center = Offset(size.width * 0.68f, size.height * 0.55f))
                        drawCircle(color = Color(0xFFF97316), radius = 3.2.dp.toPx(), center = Offset(size.width * 0.48f, size.height * 0.72f))
                        drawCircle(color = Color(0xFF8B5CF6), radius = 2.8.dp.toPx(), center = Offset(size.width * 0.30f, size.height * 0.58f))
                        // Thumb hole
                        drawCircle(color = Color(0xFF0C2340), radius = 3.5.dp.toPx(), center = Offset(size.width * 0.72f, size.height * 0.42f))
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Titles
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Practice Appearance Settings",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Customize your MCQ Practice experience",
                        color = Color(0xFF93C5FD),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Far Right Badge: "Make it Yours / Learn in Your Style"
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF0E315D),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Column {
                            Text(
                                text = "Make it Yours",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                            Text(
                                text = "Learn in Your Style",
                                color = Color(0xFF93C5FD),
                                fontSize = 8.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TabSelectorRow(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    showEffectsTab: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val tabs = buildList {
                add(Triple("Appearance", Icons.Default.Palette, "Appearance & Theme"))
                if (showEffectsTab) {
                    add(Triple("Effects", Icons.Default.AutoAwesome, "Effects & Audio"))
                }
            }

            tabs.forEach { (name, icon, label) ->
                val isSelected = selectedTab == name
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) Color(0xFF0052CC) else Color(0xFFF8FAFC),
                    border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clickable { onSelectTab(name) }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) Color.White else Color(0xFF334155),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            color = if (isSelected) Color.White else Color(0xFF1E293B),
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BackgroundColoursCard(
    settings: PracticeAppearanceSettings,
    onOpenColorPicker: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = Color(0xFF0F172A),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Background Colours",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        fontSize = 15.5.sp
                    )
                    Text(
                        text = "Choose colours for each section",
                        color = Color(0xFF64748B),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 1. Question Card
            ColorSettingRow(
                iconColor = Color(0xFFFDE68A),
                label = "Question Card",
                previewHex = settings.questionCard.backgroundColor,
                onClick = { onOpenColorPicker("q_bg") }
            )

            HorizontalDivider(color = Color(0xFFF1F5F9), modifier = Modifier.padding(vertical = 4.dp))

            // 2. Options Cards
            ColorSettingRow(
                iconColor = Color(0xFFBAE6FD),
                label = "Options Cards",
                previewHex = settings.options.backgroundColor,
                onClick = { onOpenColorPicker("o_bg") }
            )

            HorizontalDivider(color = Color(0xFFF1F5F9), modifier = Modifier.padding(vertical = 4.dp))

            // 3. Explanation Card
            ColorSettingRow(
                iconColor = Color(0xFFBBF7D0),
                label = "Explanation Card",
                previewHex = settings.explanation.backgroundColor,
                onClick = { onOpenColorPicker("e_bg") }
            )

            HorizontalDivider(color = Color(0xFFF1F5F9), modifier = Modifier.padding(vertical = 4.dp))

            // 4. Background (Screen)
            ColorSettingRow(
                iconColor = Color(0xFFDDD6FE),
                label = "Background (Screen)",
                previewHex = settings.screenBackgroundColor,
                onClick = { onOpenColorPicker("s_bg") }
            )
        }
    }
}

@Composable
fun ColorSettingRow(
    iconColor: Color,
    label: String,
    previewHex: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Circle Swatch
        Surface(
            shape = CircleShape,
            color = iconColor,
            modifier = Modifier.size(26.dp)
        ) {}

        Spacer(modifier = Modifier.width(12.dp))

        // Label
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1E293B),
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )

        // Right Color Preview Box
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = parseHexColor(previewHex),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
            modifier = Modifier.size(width = 54.dp, height = 28.dp)
        ) {}

        Spacer(modifier = Modifier.width(8.dp))

        // Right Chevron
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun FontSettingsCard(
    settings: PracticeAppearanceSettings,
    fontDropdownExpanded: Boolean,
    onToggleFontDropdown: (Boolean) -> Unit,
    onSelectFont: (String) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onOpenColorPicker: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aa",
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A),
                    fontSize = 22.sp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Font Settings",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        fontSize = 15.5.sp
                    )
                    Text(
                        text = "Choose font style, size and colour",
                        color = Color(0xFF64748B),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Row 1: Font Style Dropdown
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Font Style",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B),
                    fontSize = 14.sp
                )

                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .widthIn(min = 130.dp)
                            .clickable { onToggleFontDropdown(true) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = settings.questionCard.fontFamily,
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color(0xFF0F172A),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = fontDropdownExpanded,
                        onDismissRequest = { onToggleFontDropdown(false) },
                        modifier = Modifier.background(Color.White)
                    ) {
                        com.example.util.TypographyStudioManager.availableFonts.map { it.displayName }.forEach { font ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = font,
                                        fontFamily = com.example.util.TypographyStudioManager.resolveFontFamily(font),
                                        fontWeight = if (settings.questionCard.fontFamily == font) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = { onSelectFont(font) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFF1F5F9), modifier = Modifier.padding(vertical = 4.dp))

            // Row 2: Font Size Slider
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Font Size",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B),
                    fontSize = 14.sp,
                    modifier = Modifier.width(100.dp)
                )

                Slider(
                    value = settings.questionCard.fontSize.toFloat(),
                    onValueChange = { onFontSizeChange(it.toInt()) },
                    valueRange = 12f..24f,
                    steps = 11,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF0052CC),
                        activeTrackColor = Color(0xFF0052CC),
                        inactiveTrackColor = Color(0xFFE2E8F0)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )

                Text(
                    text = "${settings.questionCard.fontSize}",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    fontSize = 14.5.sp,
                    modifier = Modifier.width(28.dp),
                    textAlign = TextAlign.End
                )
            }

            HorizontalDivider(color = Color(0xFFF1F5F9), modifier = Modifier.padding(vertical = 4.dp))

            // Row 3: Font Colour (Question)
            FontColorRow(
                label = "Font Colour (Question)",
                colorHex = settings.questionCard.textColor,
                onClick = { onOpenColorPicker("q_text") }
            )

            HorizontalDivider(color = Color(0xFFF1F5F9), modifier = Modifier.padding(vertical = 4.dp))

            // Row 4: Font Colour (Options)
            FontColorRow(
                label = "Font Colour (Options)",
                colorHex = settings.options.textColor,
                onClick = { onOpenColorPicker("o_text") }
            )

            HorizontalDivider(color = Color(0xFFF1F5F9), modifier = Modifier.padding(vertical = 4.dp))

            // Row 5: Font Colour (Explanation)
            FontColorRow(
                label = "Font Colour (Explanation)",
                colorHex = settings.explanation.textColor,
                onClick = { onOpenColorPicker("e_text") }
            )
        }
    }
}

@Composable
fun FontColorRow(
    label: String,
    colorHex: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1E293B),
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )

        Surface(
            shape = RoundedCornerShape(6.dp),
            color = parseHexColor(colorHex),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
            modifier = Modifier.size(width = 36.dp, height = 24.dp)
        ) {}

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun PresetThemesCard(
    selectedPresetName: String,
    onSelectPreset: (PracticeThemePresetItem) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = Color(0xFF0F172A),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Preset Themes",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        fontSize = 15.5.sp
                    )
                    Text(
                        text = "Quickly apply a beautiful theme",
                        color = Color(0xFF64748B),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 8 Presets in 2 rows of 4
            val presets = PracticeThemePresets.presets
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Row 1 (Classic, Ocean, Forest, Sunset)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.take(4).forEach { preset ->
                        PresetThemeItem(
                            preset = preset,
                            isSelected = selectedPresetName.equals(preset.name, ignoreCase = true),
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectPreset(preset) }
                        )
                    }
                }

                // Row 2 (Royal, Minimal, Dark Pro, Pastel)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.drop(4).take(4).forEach { preset ->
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

@Composable
fun PresetThemeItem(
    preset: PracticeThemePresetItem,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable { onClick() }
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            border = BorderStroke(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) Color(0xFF0052CC) else Color(0xFFE2E8F0)
            ),
            shadowElevation = if (isSelected) 3.dp else 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            ) {
                // Mini preview cards layout
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Question Bar
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = preset.topColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                    ) {}

                    // Middle Option Bar
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = preset.midColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {}

                    // Bottom Bar
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = preset.bottomColor,
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(8.dp)
                    ) {}
                }

                // Selection checkmark badge
                if (isSelected) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0052CC),
                        modifier = Modifier
                            .size(16.dp)
                            .align(Alignment.TopEnd)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = preset.name,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (isSelected) Color(0xFF0052CC) else Color(0xFF1E293B),
            fontSize = 11.5.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BottomActionButtons(
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Reset to Default Button
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFE2E8F0),
            modifier = Modifier
                .weight(1f)
                .clickable { onReset() }
        ) {
            Row(
                modifier = Modifier.padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    tint = Color(0xFF0F172A),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Reset to Default",
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )
            }
        }

        // Apply Settings Button
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0052CC),
            modifier = Modifier
                .weight(1f)
                .clickable { onApply() }
        ) {
            Row(
                modifier = Modifier.padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Apply Settings",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )
            }
        }
    }
}

@Composable
fun LivePreviewCard(
    settings: PracticeAppearanceSettings
) {
    val qBg = parseHexColor(settings.questionCard.backgroundColor)
    val qText = parseHexColor(settings.questionCard.textColor)
    val qFont = resolveFontFamily(settings.questionCard.fontFamily)
    val qSize = settings.questionCard.fontSize.sp

    val oBg = parseHexColor(settings.options.backgroundColor)
    val oText = parseHexColor(settings.options.textColor)
    val oFont = resolveFontFamily(settings.options.fontFamily)
    val oSize = settings.options.fontSize.sp

    val eBg = parseHexColor(settings.explanation.backgroundColor)
    val eText = parseHexColor(settings.explanation.textColor)
    val eFont = resolveFontFamily(settings.explanation.fontFamily)
    val eSize = settings.explanation.fontSize.sp

    val screenBg = parseHexColor(settings.screenBackgroundColor, Color(0xFFF1F5F9))

    Column(modifier = Modifier.fillMaxWidth()) {
        // Live Preview Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = Color(0xFF0F172A),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Live Preview",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        fontSize = 15.5.sp
                    )
                    Text(
                        text = "See changes instantly",
                        color = Color(0xFF64748B),
                        fontSize = 12.sp
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFDCFCE7)
            ) {
                Text(
                    text = "Live Preview",
                    color = Color(0xFF16A34A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Mock Device Container
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = screenBg),
            border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top Navy Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F2C59))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Practice MCQs",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "1/10",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Practice Content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Question Card
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = qBg),
                        border = BorderStroke(1.dp, parseHexColor(settings.questionCard.borderColor, Color(0xFFFDE68A))),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFF59E0B),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Q",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Text(
                                text = "Which of the following rivers does NOT belong to the Indus river system?",
                                color = qText,
                                fontFamily = qFont,
                                fontSize = qSize,
                                fontWeight = FontWeight.Bold,
                                lineHeight = (qSize.value + 5).sp
                            )
                        }
                    }

                    // Options A, B, C, D
                    val options = listOf(
                        Triple("A", "Jhelum", false),
                        Triple("B", "Chenab", false),
                        Triple("C", "Mahanadi", true),
                        Triple("D", "Ravi", false)
                    )

                    options.forEach { (label, text, isSelected) ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) Color(0xFFDCFCE7) else oBg
                            ),
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) Color(0xFF16A34A) else parseHexColor(settings.options.borderColor, Color(0xFFBAE6FD))
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) Color(0xFF16A34A) else Color(0xFF0284C7),
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Text(
                                    text = text,
                                    color = oText,
                                    fontFamily = oFont,
                                    fontSize = oSize,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )

                                // Radio indicator
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(
                                        if (isSelected) 2.dp else 1.5.dp,
                                        if (isSelected) Color(0xFF16A34A) else Color(0xFF94A3B8)
                                    ),
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    if (isSelected) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFF16A34A),
                                                modifier = Modifier.size(8.dp)
                                            ) {}
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Explanation Box
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = eBg),
                        border = BorderStroke(1.dp, parseHexColor(settings.explanation.borderColor, Color(0xFFBBF7D0))),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Lightbulb,
                                    contentDescription = null,
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Explanation",
                                    color = Color(0xFF15803D),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "Mahanadi is a peninsular river and does not belong to the Indus river system. Jhelum, Chenab and Ravi are tributaries of the Indus river system.",
                                color = eText,
                                fontFamily = eFont,
                                fontSize = eSize,
                                lineHeight = (eSize.value + 4).sp
                            )
                        }
                    }

                    // Previous / Next Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFFDBEAFE),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = null,
                                    tint = Color(0xFF1D4ED8),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Previous",
                                    color = Color(0xFF1D4ED8),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF0052CC),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Next",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Motivational Artwork & APPSC Group-2 Banner
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                        border = BorderStroke(1.dp, Color(0xFFFED7AA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFFFFFBEB),
                                            Color(0xFFFEF3C7),
                                            Color(0xFFFED7AA)
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "“",
                                        color = Color(0xFFF59E0B),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    )
                                    Text(
                                        text = "Small Steps Today",
                                        color = Color(0xFF0F172A),
                                        fontWeight = FontWeight.Bold,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 13.sp
                                    )
                                }
                                Text(
                                    text = "Lead to Big Success Tomorrow”",
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 13.sp
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = com.example.data.SampleData.getActiveApp().name.ifBlank { "Exam Prep Pro" }.uppercase(),
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.2.sp,
                                    fontSize = 14.sp
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(
                                    text = "DREAM  •  PREPARE  •  ACHIEVE",
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.5.sp,
                                    fontSize = 10.sp
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = "— • —",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class PracticePreviewSectionData(
    val section: PracticeSectionType,
    val title: String,
    val tabLabel: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

val practicePreviewSections = listOf(
    PracticePreviewSectionData(
        section = PracticeSectionType.SETS_SUBTOPICS,
        title = "Sets & Subtopics Practice",
        tabLabel = "Sets & Subtopics",
        question = "Which article of the Indian Constitution pertains to Equality before Law?",
        options = listOf("Article 12", "Article 14", "Article 19", "Article 21"),
        correctIndex = 1,
        explanation = "Article 14 of the Constitution guarantees Equality before Law and Equal Protection of the Laws."
    ),
    PracticePreviewSectionData(
        section = PracticeSectionType.CURRENT_AFFAIRS,
        title = "Current Affairs Practice",
        tabLabel = "Current Affairs",
        question = "Where is the headquarters of ISRO located?",
        options = listOf("Hyderabad", "Bengaluru", "Chennai", "Thiruvananthapuram"),
        correctIndex = 1,
        explanation = "ISRO headquarters is located in Bengaluru, Karnataka."
    ),
    PracticePreviewSectionData(
        section = PracticeSectionType.MOCK_TESTS,
        title = "Mock Tests",
        tabLabel = "Mock Tests",
        question = "When did the Constitution of India come into force?",
        options = listOf("1947", "1950", "1952", "1935"),
        correctIndex = 1,
        explanation = "The Constitution of India came into force on January 26, 1950."
    ),
    PracticePreviewSectionData(
        section = PracticeSectionType.BOOKMARKS,
        title = "Bookmarks Practice",
        tabLabel = "Bookmarks",
        question = "What is the capital city of Andhra Pradesh?",
        options = listOf("Vijayawada", "Amaravati", "Visakhapatnam", "Kurnool"),
        correctIndex = 1,
        explanation = "Amaravati is the capital city of Andhra Pradesh."
    )
)

@Composable
fun InteractivePracticePreviewCard(
    settings: PracticeAppearanceSettings,
    targetSection: PracticeSectionType = PracticeSectionType.SETS_SUBTOPICS,
    externalBurstTrigger: Int = 0,
    externalBurstEffect: String? = null,
    onTriggerEffect: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedOptionIndex by remember { mutableStateOf<Int?>(null) }

    val currentData = practicePreviewSections.find { it.section == targetSection } ?: practicePreviewSections.first()
    val sectionEffect = settings.getEffectForSection(currentData.section)

    val qBg = parseHexColor(settings.questionCard.backgroundColor)
    val qText = parseHexColor(settings.questionCard.textColor)
    val qFont = resolveFontFamily(settings.questionCard.fontFamily)
    val qSize = settings.questionCard.fontSize.sp

    val oBg = parseHexColor(settings.options.backgroundColor)
    val oText = parseHexColor(settings.options.textColor)
    val oFont = resolveFontFamily(settings.options.fontFamily)
    val oSize = settings.options.fontSize.sp

    val eBg = parseHexColor(settings.explanation.backgroundColor)
    val eText = parseHexColor(settings.explanation.textColor)
    val eFont = resolveFontFamily(settings.explanation.fontFamily)
    val eSize = settings.explanation.fontSize.sp

    val screenBg = parseHexColor(settings.screenBackgroundColor, Color(0xFFF1F5F9))

    Column(modifier = Modifier.fillMaxWidth()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = Color(0xFF0F172A),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Live Interactive Preview",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    fontSize = 15.sp
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFDCFCE7)
            ) {
                Text(
                    text = "Tap Option B to Test",
                    color = Color(0xFF16A34A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Preview Screen Card Container with localized burst effect
        var cardBurstTrigger by remember { mutableIntStateOf(0) }
        var cardBurstEffect by remember { mutableStateOf(sectionEffect) }

        Box(modifier = Modifier.fillMaxWidth()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = screenBg),
                border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top Mini Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F2C59))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Question 1 of 10",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                            IconButton(
                                onClick = { selectedOptionIndex = null },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reset question", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Question Card
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = qBg),
                            border = BorderStroke(1.dp, parseHexColor(settings.questionCard.borderColor, Color(0xFFFDE68A))),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFF59E0B),
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("Q", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = currentData.question,
                                    color = qText,
                                    fontFamily = qFont,
                                    fontSize = qSize,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Options A, B, C, D
                        val optionLabels = listOf("A", "B", "C", "D")
                        currentData.options.forEachIndexed { optIdx, optText ->
                            val isChosen = selectedOptionIndex == optIdx
                            val isCorrect = optIdx == currentData.correctIndex
                            val hasAnswered = selectedOptionIndex != null

                            val optCardBg = when {
                                !hasAnswered -> oBg
                                isCorrect && (hasAnswered && (selectedOptionIndex == currentData.correctIndex || isChosen)) -> Color(0xFFDCFCE7)
                                isChosen && !isCorrect -> Color(0xFFFEE2E2)
                                else -> oBg
                            }

                            val optBorderColor = when {
                                !hasAnswered -> parseHexColor(settings.options.borderColor, Color(0xFFBAE6FD))
                                isCorrect && (hasAnswered && (selectedOptionIndex == currentData.correctIndex || isChosen)) -> Color(0xFF16A34A)
                                isChosen && !isCorrect -> Color(0xFFDC2626)
                                else -> parseHexColor(settings.options.borderColor, Color(0xFFBAE6FD))
                            }

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = optCardBg),
                                border = BorderStroke(1.5.dp, optBorderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        enabled = selectedOptionIndex == null,
                                        interactionSource = remember(optIdx) { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = ripple()
                                    ) {
                                        if (selectedOptionIndex == null) {
                                            selectedOptionIndex = optIdx
                                            if (settings.vibrationEnabled && settings.vibrationIntensity > 0) {
                                                McqAudioHapticsManager.previewVibrationPercent(context, settings.vibrationIntensity)
                                            }
                                            if (isCorrect) {
                                                if (settings.soundEnabled && settings.soundVolume > 0) {
                                                    McqAudioHapticsManager.previewSound(
                                                        McqAudioHapticsManager.getSoundStyle(context),
                                                        (settings.soundVolume / 100f).coerceIn(0f, 1f)
                                                    )
                                                }
                                                cardBurstEffect = sectionEffect
                                                cardBurstTrigger++
                                                onTriggerEffect(sectionEffect)
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = when {
                                            !hasAnswered -> Color(0xFF0284C7)
                                            isCorrect && (selectedOptionIndex == currentData.correctIndex || isChosen) -> Color(0xFF16A34A)
                                            isChosen && !isCorrect -> Color(0xFFDC2626)
                                            else -> Color(0xFF0284C7)
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(optionLabels[optIdx], color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Text(
                                        text = optText,
                                        color = oText,
                                        fontFamily = oFont,
                                        fontSize = oSize,
                                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )

                                    if (hasAnswered && isCorrect) {
                                        Icon(Icons.Default.Check, contentDescription = "Correct", tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                                    } else if (isChosen && !isCorrect) {
                                        Icon(Icons.Default.Close, contentDescription = "Wrong", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        // Explanation Box
                        if (selectedOptionIndex != null) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = eBg),
                                border = BorderStroke(1.dp, parseHexColor(settings.explanation.borderColor, Color(0xFFBBF7D0))),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("వివరణ (Explanation)", color = Color(0xFF15803D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = currentData.explanation,
                                        color = eText,
                                        fontFamily = eFont,
                                        fontSize = eSize,
                                        lineHeight = (eSize.value + 4).sp
                                    )
                                }
                            }
                        }

                        // Bottom info bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val effectLabel = if (sectionEffect.equals("None", ignoreCase = true) || settings.animationIntensity == 0) {
                                "Burst: Off"
                            } else {
                                "Burst: $sectionEffect (${settings.animationIntensity}%)"
                            }
                            Text(
                                text = effectLabel,
                                fontSize = 11.5.sp,
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    selectedOptionIndex = currentData.correctIndex
                                    if (settings.vibrationEnabled && settings.vibrationIntensity > 0) {
                                        McqAudioHapticsManager.previewVibrationPercent(context, settings.vibrationIntensity)
                                    }
                                    if (settings.soundEnabled && settings.soundVolume > 0) {
                                        McqAudioHapticsManager.previewSound(
                                            McqAudioHapticsManager.getSoundStyle(context),
                                            (settings.soundVolume / 100f).coerceIn(0f, 1f)
                                        )
                                    }
                                    cardBurstEffect = sectionEffect
                                    cardBurstTrigger++
                                    onTriggerEffect(sectionEffect)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF0052CC))
                                    Text("↻ Replay Preview", fontSize = 11.5.sp, color = Color(0xFF0052CC), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Localized Canvas Overlay directly over preview card
            val cardAnimProgress = remember { androidx.compose.animation.core.Animatable(0f) }
            var activeCardEffect by remember { mutableStateOf<PracticeEffectType?>(null) }

            LaunchedEffect(cardBurstTrigger, externalBurstTrigger) {
                if (cardBurstTrigger > 0 || externalBurstTrigger > 0) {
                    val chosenName = if (externalBurstTrigger > 0 && !externalBurstEffect.isNullOrBlank()) {
                        externalBurstEffect
                    } else {
                        cardBurstEffect
                    }
                    val resolved = PracticeEffectType.fromNameOrId(chosenName)
                    if (resolved != PracticeEffectType.NONE && settings.animationIntensity > 0) {
                        activeCardEffect = resolved
                        cardAnimProgress.snapTo(0f)
                        cardAnimProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 950, easing = androidx.compose.animation.core.LinearEasing)
                        )
                        activeCardEffect = null
                    }
                }
            }

            if (activeCardEffect != null && activeCardEffect != PracticeEffectType.NONE && settings.animationIntensity > 0) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    PracticeEffectRenderer.drawEffect(
                        scope = this,
                        effectType = activeCardEffect!!,
                        time = cardAnimProgress.value,
                        intensity = (settings.animationIntensity.coerceIn(0, 100) / 50f)
                    )
                }
            }
        }
    }
}

@Composable
fun AnswerFeedbackEffectsSummaryCard(
    settings: PracticeAppearanceSettings,
    targetSection: PracticeSectionType = PracticeSectionType.SETS_SUBTOPICS,
    onNavigateToEffects: () -> Unit
) {
    val effectName = settings.getEffectForSection(targetSection)
    val isBurstOn = !effectName.equals("None", ignoreCase = true) && settings.animationIntensity > 0

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Burst Effects, Sound & Vibration",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Customize animations, volume & haptics",
                            color = Color(0xFF64748B),
                            fontSize = 11.5.sp
                        )
                    }
                }

                Button(
                    onClick = onNavigateToEffects,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0052CC)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Configure", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Burst Effect Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBurstOn) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, if (isBurstOn) Color(0xFFBBF7D0) else Color(0xFFE2E8F0)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text("Burst Effect", fontSize = 10.5.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
                        Text(
                            text = if (isBurstOn) "$effectName (${settings.animationIntensity}%)" else "Off",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isBurstOn) Color(0xFF15803D) else Color(0xFF475569),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Sound Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (settings.soundEnabled) Color(0xFFF5F3FF) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, if (settings.soundEnabled) Color(0xFFDDD6FE) else Color(0xFFE2E8F0)),
                    modifier = Modifier.weight(0.75f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text("Sound", fontSize = 10.5.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
                        Text(
                            text = if (settings.soundEnabled) "On (${settings.soundVolume}%)" else "Off",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (settings.soundEnabled) Color(0xFF6D28D9) else Color(0xFF475569),
                            maxLines = 1
                        )
                    }
                }

                // Vibration Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (settings.vibrationEnabled) Color(0xFFFFF7ED) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, if (settings.vibrationEnabled) Color(0xFFFED7AA) else Color(0xFFE2E8F0)),
                    modifier = Modifier.weight(0.75f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text("Vibration", fontSize = 10.5.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
                        Text(
                            text = if (settings.vibrationEnabled) "On (${settings.vibrationIntensity}%)" else "Off",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (settings.vibrationEnabled) Color(0xFFC2410C) else Color(0xFF475569),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ColorPickerDialog(
    title: String,
    initialColor: Color,
    onDismiss: () -> Unit,
    onColorSelected: (Color) -> Unit
) {
    var selectedColor by remember { mutableStateOf(initialColor) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    fontSize = 16.5.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Current Selected Preview Box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = selectedColor,
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = colorToHex(selectedColor),
                            color = if (selectedColor.luminance() > 0.5f) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Color Swatches Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier.height(200.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(curatedPalette) { hex ->
                        val color = parseHexColor(hex)
                        val isPicked = color == selectedColor
                        Surface(
                            shape = CircleShape,
                            color = color,
                            border = BorderStroke(
                                if (isPicked) 2.5.dp else 1.dp,
                                if (isPicked) Color(0xFF0052CC) else Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { selectedColor = color }
                        ) {
                            if (isPicked) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onColorSelected(selectedColor) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0052CC)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Select Color", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun Color.luminance(): Float {
    return 0.299f * red + 0.587f * green + 0.114f * blue
}

@Composable
fun PracticeSectionSelectorCard(
    selectedSection: PracticeSectionType,
    onSelectSection: (PracticeSectionType) -> Unit
) {
    val icon = when (selectedSection) {
        PracticeSectionType.SETS_SUBTOPICS -> Icons.Default.MenuBook
        PracticeSectionType.CURRENT_AFFAIRS -> Icons.Default.Newspaper
        PracticeSectionType.MOCK_TESTS -> Icons.Default.Assignment
        PracticeSectionType.BOOKMARKS -> Icons.Default.Bookmark
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF4F46E5),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = selectedSection.displayName,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A),
                        fontSize = 14.5.sp
                    )
                    Text(
                        text = "Dedicated appearance settings for this section only",
                        color = Color(0xFF64748B),
                        fontSize = 11.sp
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFEEF2FF),
                border = BorderStroke(1.dp, Color(0xFFC7D2FE))
            ) {
                Text(
                    text = "Isolated",
                    color = Color(0xFF4F46E5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun IntensitySlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    accentColor: Color = Color(0xFF7C3AED),
    accentBgColor: Color = Color(0xFFEDE9FE),
    showQuickPresets: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B),
                fontSize = 13.5.sp
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accentBgColor
            ) {
                Text(
                    text = "${value.coerceIn(0, 100)}%",
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(0, 100).toFloat(),
            onValueChange = { onValueChange(it.toInt().coerceIn(0, 100)) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = accentColor.copy(alpha = 0.18f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (showQuickPresets) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(25, 50, 75, 100).forEach { pct ->
                    val isPicked = value == pct
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isPicked) accentColor else Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, if (isPicked) accentColor else Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onValueChange(pct) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            Text(
                                text = "$pct%",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPicked) Color.White else Color(0xFF475569)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnswerSoundEffectsCard(
    settings: PracticeAppearanceSettings,
    onSettingsChanged: (PracticeAppearanceSettings) -> Unit
) {
    val context = LocalContext.current
    var selectedSoundStyle by remember {
        mutableStateOf(
            McqAudioHapticsManager.getSoundStyle(context).let {
                if (it == McqSoundStyle.NONE) McqSoundStyle.ELEGANT_SUCCESS else it
            }
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEDE9FE),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Answer Sound Effects",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            fontSize = 15.5.sp
                        )
                        Text(
                            text = "Play audio tone when you select a correct answer",
                            color = Color(0xFF64748B),
                            fontSize = 11.5.sp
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
                        checkedTrackColor = Color(0xFF7C3AED)
                    )
                )
            }

            if (settings.soundEnabled) {
                HorizontalDivider(color = Color(0xFFF1F5F9))

                IntensitySlider(
                    label = "Sound Volume (%)",
                    value = settings.soundVolume,
                    accentColor = Color(0xFF7C3AED),
                    accentBgColor = Color(0xFFEDE9FE),
                    onValueChange = { newVolume ->
                        val enabled = newVolume > 0
                        McqAudioHapticsManager.setSoundEnabled(context, enabled)
                        McqAudioHapticsManager.setSoundVolume(context, newVolume / 100f)
                        onSettingsChanged(settings.copy(soundVolume = newVolume, soundEnabled = enabled))
                    }
                )

                // Sound Tone Style Grid
                Text(
                    text = "Select Sound Tone",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B),
                    fontSize = 13.sp
                )

                val availableStyles = remember {
                    McqSoundStyle.values().filter { it != McqSoundStyle.NONE }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableStyles.chunked(2).forEach { rowStyles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isChosen) Color(0xFFF5F3FF) else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        width = if (isChosen) 1.5.dp else 1.dp,
                                        color = if (isChosen) Color(0xFF7C3AED) else Color(0xFFE2E8F0)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = style.displayName,
                                                fontSize = 12.5.sp,
                                                fontWeight = if (isChosen) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (isChosen) Color(0xFF5B21B6) else Color(0xFF0F172A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = style.description,
                                                fontSize = 10.sp,
                                                color = if (isChosen) Color(0xFF6D28D9) else Color(0xFF64748B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isChosen) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = Color(0xFF7C3AED),
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowStyles.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Preview Sound Button
                Button(
                    onClick = {
                        val vol = (settings.soundVolume.coerceIn(10, 100)) / 100f
                        McqAudioHapticsManager.previewSound(selectedSoundStyle, vol)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5F3FF)),
                    border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF7C3AED),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Preview Sound (${selectedSoundStyle.displayName})",
                        color = Color(0xFF5B21B6),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AnswerVibrationCard(
    settings: PracticeAppearanceSettings,
    onSettingsChanged: (PracticeAppearanceSettings) -> Unit
) {
    val context = LocalContext.current

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFEDD5),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Vibration,
                                contentDescription = null,
                                tint = Color(0xFFEA580C),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Answer Vibration & Haptics",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            fontSize = 15.5.sp
                        )
                        Text(
                            text = "Tactile haptic feedback when selecting options",
                            color = Color(0xFF64748B),
                            fontSize = 11.5.sp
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
                        checkedTrackColor = Color(0xFFEA580C)
                    )
                )
            }

            if (settings.vibrationEnabled) {
                HorizontalDivider(color = Color(0xFFF1F5F9))

                IntensitySlider(
                    label = "Vibration Intensity (%)",
                    value = settings.vibrationIntensity,
                    accentColor = Color(0xFFEA580C),
                    accentBgColor = Color(0xFFFFEDD5),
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

                // Preset Chips: None (0%), Light (35%), Medium (70%), Strong (100%)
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
                                    onSettingsChanged(
                                        settings.copy(
                                            vibrationEnabled = false,
                                            vibrationIntensity = 0
                                        )
                                    )
                                } else {
                                    McqAudioHapticsManager.setVibrationEnabled(context, true)
                                    McqAudioHapticsManager.setVibrationIntensity(context, presetEnum)
                                    McqAudioHapticsManager.testVibrationPercent(context, pct)
                                    onSettingsChanged(
                                        settings.copy(
                                            vibrationEnabled = true,
                                            vibrationIntensity = pct
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) Color(0xFFFFF7ED) else Color(0xFFF8FAFC),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFFEA580C) else Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = name,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) Color(0xFFC2410C) else Color(0xFF334155)
                                )
                                Text(
                                    text = "$pct%",
                                    fontSize = 10.sp,
                                    color = if (isSelected) Color(0xFFEA580C) else Color(0xFF64748B)
                                )
                            }
                        }
                    }
                }

                // Test Vibration Button with guaranteed tactile feedback
                Button(
                    onClick = {
                        if (!settings.vibrationEnabled || settings.vibrationIntensity <= 0) {
                            Toast.makeText(context, "Vibration is disabled (None / 0%). Choose Light, Medium, or Strong to test.", Toast.LENGTH_SHORT).show()
                        } else {
                            McqAudioHapticsManager.testVibrationPercent(
                                context,
                                settings.vibrationIntensity
                            )
                            Toast.makeText(context, "Testing Vibration: ${settings.vibrationIntensity}% intensity", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFF7ED)),
                    border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Vibration,
                        contentDescription = null,
                        tint = Color(0xFFEA580C),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (!settings.vibrationEnabled || settings.vibrationIntensity <= 0)
                            "Test Vibration (Disabled)"
                        else
                            "Test Vibration (${settings.vibrationIntensity}%)",
                        color = Color(0xFF9A3412),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AnimationEffectsCard(
    currentSection: PracticeSectionType,
    settings: PracticeAppearanceSettings = PracticeAppearanceSettings(),
    onSettingsChanged: (PracticeAppearanceSettings) -> Unit = {},
    onTriggerPreview: (String) -> Unit = {}
) {
    val selectedEffect = settings.getEffectForSection(currentSection)
    val animationsEnabled = !selectedEffect.equals("None", ignoreCase = true) && settings.animationIntensity > 0

    // Remember the last non-"None" effect so toggling the master switch back ON restores the user's choice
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Master Enable Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Correct Answer Burst Effects",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            fontSize = 15.5.sp
                        )
                        Text(
                            text = if (animationsEnabled) {
                                "Active: $selectedEffect • ${settings.animationIntensity}% intensity"
                            } else {
                                "Burst animations are currently turned off"
                            },
                            color = if (animationsEnabled) Color(0xFF15803D) else Color(0xFF64748B),
                            fontWeight = if (animationsEnabled) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 11.5.sp
                        )
                    }
                }

                Switch(
                    checked = animationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            val restoredEffect = lastSelectedEffectName.takeIf { !it.equals("None", ignoreCase = true) } ?: "Confetti Pop"
                            val restoredIntensity = if (settings.animationIntensity <= 0) 50 else settings.animationIntensity
                            val updated = settings
                                .withEffectForSection(currentSection, restoredEffect)
                                .copy(answerAnimationEffect = restoredEffect, animationIntensity = restoredIntensity)
                            onSettingsChanged(updated)
                            onTriggerPreview(restoredEffect)
                        } else {
                            val updated = settings
                                .withEffectForSection(currentSection, "None")
                                .copy(answerAnimationEffect = "None")
                            onSettingsChanged(updated)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF16A34A)
                    )
                )
            }

            HorizontalDivider(color = Color(0xFFF1F5F9))

            // Premium Animation Intensity Controller (0% to 100%, 50% baseline, step 5%)
            PremiumAnimationIntensityController(
                intensity = settings.animationIntensity.coerceIn(0, 100),
                accentColor = Color(0xFF16A34A),
                accentBgColor = Color(0xFFDCFCE7),
                onIntensityChanged = { newIntensity ->
                    val snapped = PracticeBurstIntensityCalculator.snapToStep(newIntensity)
                    if (snapped <= 0) {
                        val updated = settings
                            .withEffectForSection(currentSection, "None")
                            .copy(answerAnimationEffect = "None", animationIntensity = 0)
                        onSettingsChanged(updated)
                    } else {
                        val effectToUse = if (selectedEffect.equals("None", ignoreCase = true)) {
                            lastSelectedEffectName
                        } else {
                            selectedEffect
                        }
                        val updated = settings
                            .withEffectForSection(currentSection, effectToUse)
                            .copy(answerAnimationEffect = effectToUse, animationIntensity = snapped)
                        onSettingsChanged(updated)
                    }
                },
                onPreviewRequested = {
                    val effectToUse = if (selectedEffect.equals("None", ignoreCase = true)) {
                        lastSelectedEffectName
                    } else {
                        selectedEffect
                    }
                    if (settings.animationIntensity > 0) {
                        onTriggerPreview(effectToUse)
                    }
                },
                onResetToDefault = {
                    val effectToUse = if (selectedEffect.equals("None", ignoreCase = true)) {
                        lastSelectedEffectName
                    } else {
                        selectedEffect
                    }
                    val updated = settings
                        .withEffectForSection(currentSection, effectToUse)
                        .copy(answerAnimationEffect = effectToUse, animationIntensity = 50)
                    onSettingsChanged(updated)
                    onTriggerPreview(effectToUse)
                }
            )

            // Live Preview Button
            Button(
                onClick = {
                    val effectToPreview = if (selectedEffect.equals("None", ignoreCase = true)) {
                        lastSelectedEffectName
                    } else {
                        selectedEffect
                    }
                    if (!animationsEnabled) {
                        val restoredIntensity = if (settings.animationIntensity <= 0) 50 else settings.animationIntensity
                        val updated = settings
                            .withEffectForSection(currentSection, effectToPreview)
                            .copy(answerAnimationEffect = effectToPreview, animationIntensity = restoredIntensity)
                        onSettingsChanged(updated)
                    }
                    onTriggerPreview(effectToPreview)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF0FDF4)),
                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color(0xFF16A34A),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Live Preview Effect (${if (animationsEnabled) selectedEffect else lastSelectedEffectName})",
                    color = Color(0xFF14532D),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            HorizontalDivider(color = Color(0xFFF1F5F9))

            Text(
                text = "Tap any Burst Effect to Select & Preview",
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B),
                fontSize = 13.sp
            )

            // All 7 Success Animation Effects + None (Off) in a 2-column grid
            val allEffects = remember {
                PracticeEffectType.practiceEffects + PracticeEffectType.NONE
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                allEffects.chunked(2).forEach { rowEffects ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                            val updated = settings
                                                .withEffectForSection(currentSection, "None")
                                                .copy(answerAnimationEffect = "None")
                                            onSettingsChanged(updated)
                                        } else {
                                            lastSelectedEffectName = effect.displayName
                                            val nextIntensity = if (settings.animationIntensity <= 0) 50 else settings.animationIntensity
                                            val updated = settings
                                                .withEffectForSection(currentSection, effect.displayName)
                                                .copy(
                                                    answerAnimationEffect = effect.displayName,
                                                    animationIntensity = nextIntensity
                                                )
                                            onSettingsChanged(updated)
                                            onTriggerPreview(effect.displayName)
                                        }
                                    }
                                )
                            }
                        }
                        if (rowEffects.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PremiumAnimationIntensityController(
    intensity: Int, // 0 to 100
    onIntensityChanged: (Int) -> Unit,
    onResetToDefault: () -> Unit,
    onPreviewRequested: () -> Unit = {},
    accentColor: Color = Color(0xFF16A34A),
    accentBgColor: Color = Color(0xFFDCFCE7)
) {
    val snappedIntensity = PracticeBurstIntensityCalculator.snapToStep(intensity)
    val multiplier = PracticeBurstIntensityCalculator.multiplierForPercentage(snappedIntensity)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Visual Intensity (%)",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    fontSize = 14.sp
                )
                Text(
                    text = "Baseline 50% (1.0×) • Current: $snappedIntensity% (${String.format(Locale.US, "%.2f", multiplier)}×)",
                    color = Color(0xFF64748B),
                    fontSize = 11.5.sp
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentBgColor
                ) {
                    Text(
                        text = "$snappedIntensity%",
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                OutlinedButton(
                    onClick = onResetToDefault,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Reset 50%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = {
                    val next = (snappedIntensity - 5).coerceIn(0, 100)
                    onIntensityChanged(next)
                    if (next > 0) onPreviewRequested()
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp))
                    .testTag("intensity_minus_button")
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease intensity", tint = Color(0xFF475569), modifier = Modifier.size(18.dp))
            }

            Slider(
                value = snappedIntensity.toFloat(),
                onValueChange = { rawValue ->
                    val stepped = PracticeBurstIntensityCalculator.snapToStep(kotlin.math.round(rawValue).toInt())
                    if (stepped != snappedIntensity) {
                        onIntensityChanged(stepped)
                    }
                },
                onValueChangeFinished = {
                    if (snappedIntensity > 0) {
                        onPreviewRequested()
                    }
                },
                valueRange = 0f..100f,
                steps = 19, // (100 - 0) / 5 - 1 = 19 steps for exact 5% increments
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = accentColor.copy(alpha = 0.2f)
                ),
                modifier = Modifier.weight(1f).testTag("intensity_slider")
            )

            IconButton(
                onClick = {
                    val next = (snappedIntensity + 5).coerceIn(0, 100)
                    onIntensityChanged(next)
                    if (next > 0) onPreviewRequested()
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp))
                    .testTag("intensity_plus_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase intensity", tint = Color(0xFF475569), modifier = Modifier.size(18.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0% (Off)", fontSize = 10.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Medium)
            Text("50% (Baseline 1.0×)", fontSize = 10.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
            Text("100% (2.0×)", fontSize = 10.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Medium)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0, 25, 50, 75, 100).forEach { pct ->
                val isPicked = snappedIntensity == pct
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isPicked) accentColor else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, if (isPicked) accentColor else Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            onIntensityChanged(pct)
                            if (pct > 0) onPreviewRequested()
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 5.dp)
                    ) {
                        Text(
                            text = if (pct == 0) "Off" else "$pct%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPicked) Color.White else Color(0xFF475569)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EffectItem(
    effect: PracticeEffectType,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isNoneOption = effect == PracticeEffectType.NONE
    val activeBorderColor = if (isNoneOption) Color(0xFF64748B) else Color(0xFF16A34A)
    val activeBgColor = if (isNoneOption) Color(0xFFF1F5F9) else Color(0xFFDCFCE7)
    val activeTitleColor = if (isNoneOption) Color(0xFF0F172A) else Color(0xFF14532D)
    val activeSubColor = if (isNoneOption) Color(0xFF475569) else Color(0xFF15803D)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) activeBgColor else Color(0xFFF8FAFC),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) activeBorderColor else Color(0xFFE2E8F0)
        ),
        shadowElevation = if (isSelected) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(text = effect.emoji, fontSize = 22.sp)
                Spacer(modifier = Modifier.width(9.dp))
                Column {
                    Text(
                        text = if (isNoneOption) "None (Off)" else effect.displayName,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (isSelected) activeTitleColor else Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = effect.description,
                        fontSize = 10.5.sp,
                        color = if (isSelected) activeSubColor else Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = activeBorderColor,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

