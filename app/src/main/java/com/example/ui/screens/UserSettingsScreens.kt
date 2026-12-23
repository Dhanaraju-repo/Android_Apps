package com.example.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.model.AnimatableTarget
import com.example.model.AnimationDirection
import com.example.model.AnimationEasingCurve
import com.example.model.AnimationEngineConfig
import com.example.model.AnimationIntensityLevel
import com.example.model.AnimationPresetId
import com.example.model.CardTypeAppearanceConfig
import com.example.model.ComponentAnimationSpec
import com.example.model.DynamicThemeColorField
import com.example.model.DynamicThemeConfigModel
import com.example.model.EntranceAnimationType
import com.example.model.ExitAnimationType
import com.example.model.GlobalAnimationMasterConfig
import com.example.ui.components.UnifiedTopLeftNavButtons
import com.example.ui.components.isDark
import com.example.util.AnimationConfigManager
import com.example.util.UserPersonalSettingsManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun EnsureVisibleStatusBar() {
    val context = LocalContext.current
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                show(WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = true
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToAnimationStudio: () -> Unit,
    onNavigateToCardDesignStudio: () -> Unit
) {
    EnsureVisibleStatusBar()
    BackHandler { onBack() }

    val context = LocalContext.current
    val overrideRevision by UserPersonalSettingsManager.overrideRevision
    val practiceVersion by com.example.util.PracticeAppearanceManager.appearanceVersionState

    val animationStudioOverrideState = remember(overrideRevision) {
        UserPersonalSettingsManager.getAnimationOverallOverrideState()
    }
    val cardDesignOverrideState = remember(overrideRevision) {
        UserPersonalSettingsManager.getAnyCardDesignOverrideState(context)
    }

    var selectedPracticeSection by remember {
        mutableStateOf(com.example.model.PracticeSectionType.SETS_SUBTOPICS)
    }
    var practiceSettings by remember(selectedPracticeSection, practiceVersion) {
        mutableStateOf(
            com.example.util.PracticeAppearanceManager.getSettingsForSection(context, selectedPracticeSection)
        )
    }
    val selectedPracticeOverrideState = remember(selectedPracticeSection, practiceVersion, overrideRevision) {
        com.example.util.PracticeAppearanceManager.getSectionOverrideState(context, selectedPracticeSection)
    }
    var testModeEnabled by remember {
        mutableStateOf(com.example.util.PracticeAppearanceManager.isTestModeEnabled(context))
    }
    var selectedPracticeTab by remember { mutableStateOf("Appearance") }
    var previewTrigger by remember { mutableIntStateOf(0) }
    var previewEffectName by remember { mutableStateOf("Confetti Pop") }

    val handlePracticeSettingsChanged: (com.example.model.PracticeAppearanceSettings) -> Unit = { updated ->
        practiceSettings = updated
        com.example.util.PracticeAppearanceManager.saveSettingsForSection(
            context,
            selectedPracticeSection,
            updated
        )
    }

    val handleTriggerBurstPreview: (String) -> Unit = { effectName ->
        if (selectedPracticeSection != com.example.model.PracticeSectionType.MOCK_TESTS) {
            previewEffectName = effectName
            previewTrigger++
            if (practiceSettings.animationIntensity > 0 && !effectName.equals("None", ignoreCase = true)) {
                com.example.util.PracticeEffectController.triggerEffect(
                    com.example.model.PracticeEffectType.fromNameOrId(effectName)
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                val settingsTheme = com.example.ui.components.PremiumHeaderThemes.Settings
                com.example.ui.components.PremiumPastelHeaderSurface(
                    theme = settingsTheme,
                    modifier = Modifier.testTag("settings_top_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UnifiedTopLeftNavButtons(
                            onBack = onBack,
                            onNavigateToHome = onNavigateToHome,
                            backBgColor = settingsTheme.buttonBgColor,
                            backBorderColor = settingsTheme.buttonBorderColor,
                            backTintColor = settingsTheme.inkColor,
                            homeBgColor = settingsTheme.buttonBgColor,
                            homeBorderColor = settingsTheme.buttonBorderColor,
                            homeTintColor = settingsTheme.accentColor
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Settings & Customization",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.5.sp,
                                color = settingsTheme.inkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Studios & MCQ Practice Appearance",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = settingsTheme.subtitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            containerColor = Color(0xFFF6EFE5)
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                // Section 1: Compact Studio Launchers (Unique non-MCQ customization studios)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = "Customization Studios",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF211C26),
                            maxLines = 1
                        )
                        SettingsCard(
                            title = "Animation Studio",
                            description = "Screen transitions, syllabus cards, drawer & UI motion choreography.",
                            icon = Icons.Default.Animation,
                            color = Color(0xFFEAE0F7),
                            borderColor = Color(0xFF967BC8),
                            iconBgColor = Color(0xFF4E2A84),
                            overrideState = animationStudioOverrideState,
                            testTagName = "settings_animation_studio_card",
                            onClick = onNavigateToAnimationStudio
                        )
                        SettingsCard(
                            title = "Cards & Theme Appearance",
                            description = "Sets & Subtopics cards + theme colours.",
                            icon = Icons.Default.DashboardCustomize,
                            color = Color(0xFFD6ECEB),
                            borderColor = Color(0xFF509793),
                            iconBgColor = Color(0xFF105452),
                            overrideState = cardDesignOverrideState,
                            testTagName = "settings_card_design_studio_card",
                            onClick = onNavigateToCardDesignStudio
                        )
                    }
                }

                // Section 1b: Active Practice Section Override Status Bar
                item {
                    com.example.ui.components.PreferenceOverrideStatusBar(
                        categoryLabel = "Practice • ${selectedPracticeSection.displayName}",
                        state = selectedPracticeOverrideState,
                        onResetToAdminDefault = {
                            com.example.util.PracticeAppearanceManager.resetSectionToDefault(
                                context,
                                selectedPracticeSection
                            )
                            practiceSettings = com.example.util.PracticeAppearanceManager.getSettingsForSection(
                                context,
                                selectedPracticeSection
                            )
                            Toast.makeText(
                                context,
                                "Reset ${selectedPracticeSection.displayName} to Admin Default",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        resetTestTag = "practice_reset_admin_default_btn"
                    )
                }

                // Section 2: Full Integrated MCQ Practice Appearance Settings
                item {
                    SettingsPracticeAppearanceContent(
                        selectedSection = selectedPracticeSection,
                        onSelectSection = { nextSection ->
                            selectedPracticeSection = nextSection
                            practiceSettings = com.example.util.PracticeAppearanceManager.getSettingsForSection(
                                context,
                                nextSection
                            )
                        },
                        settings = practiceSettings,
                        onSettingsChanged = handlePracticeSettingsChanged,
                        testModeEnabled = testModeEnabled,
                        onToggleTestMode = { checked ->
                            testModeEnabled = checked
                            com.example.util.PracticeAppearanceManager.setTestModeEnabled(context, checked)
                            Toast.makeText(
                                context,
                                if (checked) "Exam Test Mode ON (Answers hidden until submit)"
                                else "Practice Mode ON (Instant feedback)",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        selectedTab = selectedPracticeTab,
                        onSelectTab = { selectedPracticeTab = it },
                        previewTrigger = previewTrigger,
                        previewEffectName = previewEffectName,
                        onTriggerBurstPreview = handleTriggerBurstPreview,
                        onResetSection = {
                            com.example.util.PracticeAppearanceManager.resetSectionToDefault(
                                context,
                                selectedPracticeSection
                            )
                            practiceSettings = com.example.util.PracticeAppearanceManager.getSettingsForSection(
                                context,
                                selectedPracticeSection
                            )
                            Toast.makeText(
                                context,
                                "Reset ${selectedPracticeSection.displayName} to defaults",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onApplySection = {
                            com.example.util.PracticeAppearanceManager.saveSettingsForSection(
                                context,
                                selectedPracticeSection,
                                practiceSettings
                            )
                            Toast.makeText(
                                context,
                                "Applied Practice Appearance for ${selectedPracticeSection.displayName}!",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onApplyAllSections = {
                            val activeEffect = practiceSettings.getEffectForSection(selectedPracticeSection)
                            com.example.model.PracticeSectionType.entries.forEach { sec ->
                                val synced = practiceSettings.withEffectForSection(sec, activeEffect)
                                com.example.util.PracticeAppearanceManager.saveSettingsForSection(
                                    context,
                                    sec,
                                    synced
                                )
                            }
                            Toast.makeText(
                                context,
                                "Applied style across all 4 practice sections!",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        // Live burst overlay for instant tap preview directly inside Settings
        com.example.ui.components.PracticeEffectOverlay(
            modifier = Modifier.fillMaxSize(),
            intensity = practiceSettings.animationIntensity / 50f
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    borderColor: Color,
    iconBgColor: Color,
    overrideState: com.example.util.PreferenceOverrideState = com.example.util.PreferenceOverrideState.ADMIN_DEFAULT,
    testTagName: String = "",
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTagName.isNotEmpty()) Modifier.testTag(testTagName) else Modifier)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = color,
        border = BorderStroke(1.1.dp, borderColor),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = RoundedCornerShape(10.dp),
                color = iconBgColor,
                shadowElevation = 1.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        color = Color(0xFF211C26),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    com.example.ui.components.PreferenceSourceBadge(
                        state = overrideState,
                        compact = true
                    )
                }
                Text(
                    text = description,
                    fontSize = 11.sp,
                    color = Color(0xFF4F4557),
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = iconBgColor,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

private fun Modifier.fillWithPadding(): Modifier = this.padding(horizontal = 16.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimationStudioScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {}
) {
    EnsureVisibleStatusBar()
    BackHandler { onBack() }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var selectedTarget by remember { mutableStateOf(AnimatableTarget.UNIT_CARDS) }
    val locallyEditedSpecs = remember { mutableStateMapOf<String, ComponentAnimationSpec>() }
    var isMasterEdited by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var previewExit by remember { mutableStateOf(false) }
    var showAppliedPreview by remember { mutableStateOf(false) }
    var replayKey by remember { mutableIntStateOf(0) }
    var workingConfig by remember { mutableStateOf(AnimationConfigManager.getActiveEngineConfig()) }
    var selectedPreset by remember { mutableStateOf(workingConfig.masterConfig.activePresetId) }
    val configRevision by AnimationConfigManager.configRevisionCounter
    val overrideRevision by UserPersonalSettingsManager.overrideRevision
    val masterOverrideState = remember(overrideRevision, configRevision) {
        UserPersonalSettingsManager.getAnimationMasterOverrideState()
    }
    val selectedTargetOverrideState = remember(selectedTarget, overrideRevision, configRevision) {
        UserPersonalSettingsManager.getAnimationTargetOverrideState(
            targetName = selectedTarget.name,
            screenKey = targetScreenKey(selectedTarget)
        )
    }
    val activeSpec = workingConfig.componentSpecs[selectedTarget.name]
        ?: AnimationConfigManager.resolveSpec(selectedTarget, targetScreenKey(selectedTarget))

    fun triggerPreview(exitMotion: Boolean = false, scrollToTop: Boolean = false) {
        previewExit = exitMotion
        playing = true
        replayKey++
        if (scrollToTop) {
            coroutineScope.launch {
                listState.animateScrollToItem(0)
            }
        }
    }

    fun applyCurrentAnimationSettings(applyAllPresetComponents: Boolean = false) {
        if (applyAllPresetComponents) {
            UserPersonalSettingsManager.setPersonalComponentSpecs(
                context,
                workingConfig.componentSpecs.filterKeys { targetName ->
                    AnimatableTarget.entries.any { it.name == targetName }
                }
            )
            UserPersonalSettingsManager.setPersonalMasterConfig(context, workingConfig.masterConfig)
        } else {
            val spec = workingConfig.componentSpecs[selectedTarget.name] ?: activeSpec
            UserPersonalSettingsManager.setPersonalComponentSpec(context, selectedTarget.name, spec)
            UserPersonalSettingsManager.setAnimationOverride(
                context,
                targetScreenKey(selectedTarget),
                selectedTarget.name,
                spec.entranceType.name
            )
            locallyEditedSpecs.forEach { (targetName, editedSpec) ->
                UserPersonalSettingsManager.setPersonalComponentSpec(context, targetName, editedSpec)
            }
            // Only lock Master Motion Config to USER_CUSTOM if user explicitly edited master controls
            if (isMasterEdited) {
                UserPersonalSettingsManager.setPersonalMasterConfig(context, workingConfig.masterConfig)
            }
        }
        locallyEditedSpecs.clear()
        isMasterEdited = false
        AnimationConfigManager.configRevisionCounter.intValue++
        previewExit = false
        playing = true
        replayKey++
        Toast.makeText(
            context,
            if (applyAllPresetComponents) "Applied ${selectedPreset.displayName} preset (My Custom Settings)!"
            else "Applied ${selectedTarget.displayName} animation (My Custom Settings)!",
            Toast.LENGTH_SHORT
        ).show()
    }

    LaunchedEffect(Unit) {
        UserPersonalSettingsManager.initialize(context)
    }
    LaunchedEffect(selectedTarget, configRevision, overrideRevision) {
        val personalSpec = UserPersonalSettingsManager.getPersonalComponentSpec(selectedTarget.name)
        val current = AnimationConfigManager.getActiveEngineConfig()
        val specs = current.componentSpecs.toMutableMap()
        locallyEditedSpecs.forEach { (targetName, spec) -> specs[targetName] = spec }
        val effectiveSpec = locallyEditedSpecs[selectedTarget.name]
            ?: personalSpec
            ?: AnimationConfigManager.resolveSpec(selectedTarget, targetScreenKey(selectedTarget))
        specs[selectedTarget.name] = effectiveSpec
        workingConfig = current.copy(
            masterConfig = if (isMasterEdited) workingConfig.masterConfig
            else UserPersonalSettingsManager.getPersonalMasterConfig() ?: current.masterConfig,
            componentSpecs = specs
        )
        selectedPreset = workingConfig.masterConfig.activePresetId
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            val animTheme = com.example.ui.components.PremiumHeaderThemes.AnimationStudio
            com.example.ui.components.PremiumPastelHeaderSurface(
                theme = animTheme,
                modifier = Modifier.testTag("animation_studio_top_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        UnifiedTopLeftNavButtons(
                            onBack = onBack,
                            onNavigateToHome = onNavigateToHome,
                            backBgColor = animTheme.buttonBgColor,
                            backBorderColor = animTheme.buttonBorderColor,
                            backTintColor = animTheme.inkColor,
                            homeBgColor = animTheme.buttonBgColor,
                            homeBorderColor = animTheme.buttonBorderColor,
                            homeTintColor = animTheme.accentColor
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Animation Studio",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.5.sp,
                                color = animTheme.inkColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Luxury Motion & Choreography Suite",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = animTheme.subtitleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFD9F0EC),
                        border = BorderStroke(1.dp, Color(0xFF9AD4C9))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF0F766E),
                                modifier = Modifier.size(6.dp)
                            ) {}
                            Text(
                                text = if (workingConfig.masterConfig.masterEnabled) "Active" else "Paused",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF134E4A),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color(0xFFF3E7D8), // Warm Champagne docked action bar
                border = BorderStroke(1.dp, Color(0xFFE0CBB6)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { triggerPreview(exitMotion = false, scrollToTop = true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0F766E), // Deep Pastel Teal
                            contentColor = Color(0xFFFFF9F2)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("animation_studio_bottom_preview_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Preview",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = { applyCurrentAnimationSettings(applyAllPresetComponents = false) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF8C4665), // Dusty Rose Berry
                            contentColor = Color(0xFFFFF9F2)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("animation_studio_bottom_apply_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Apply",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Surface(
                        onClick = {
                            UserPersonalSettingsManager.resetPersonalAnimationSettings(context)
                            locallyEditedSpecs.clear()
                            isMasterEdited = false
                            workingConfig = AnimationConfigManager.getActiveEngineConfig()
                            selectedPreset = workingConfig.masterConfig.activePresetId
                            AnimationConfigManager.configRevisionCounter.intValue++
                            replayKey++
                            Toast.makeText(context, "Reset animations to default", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFE4EFE7), // Elegant Sage reset pill
                        border = BorderStroke(1.dp, Color(0xFFB4CEBC)),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = "Reset",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                color = Color(0xFF214A32),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        },
        containerColor = Color(0xFFF5ECE0) // Warm Ivory & Champagne Canvas (no white, no black)
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Top Live Motion Preview Stage + Side-by-Side Preview & Apply Bar (Accessible Immediately)
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF6EBE0), // Warm Champagne stage wrapper
                    border = BorderStroke(1.2.dp, Color(0xFFE0CBB6)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LightAnimationPreview(
                            replayKey = replayKey,
                            playing = playing,
                            spec = activeSpec,
                            master = workingConfig.masterConfig,
                            previewExit = previewExit,
                            screenName = selectedTarget.displayName
                        )

                        // Side-by-side Preview & Apply buttons right under the stage
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { triggerPreview(exitMotion = false, scrollToTop = false) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0F766E), // Deep Pastel Teal
                                    contentColor = Color(0xFFFFF9F2)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("animation_studio_top_preview_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Preview",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = { applyCurrentAnimationSettings(applyAllPresetComponents = false) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF8C4665), // Dusty Rose Berry
                                    contentColor = Color(0xFFFFF9F2)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("animation_studio_top_apply_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Apply",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Compact secondary playback & sandbox strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { triggerPreview(exitMotion = true, scrollToTop = false) },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF6E3E8), // Dusty Rose
                                border = BorderStroke(1.dp, Color(0xFFDDAEC0)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(
                                        text = "Preview Exit",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = Color(0xFF692340),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Surface(
                                onClick = { playing = false },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFBE6D4), // Soft Peach
                                border = BorderStroke(1.dp, Color(0xFFE7BF9E)),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(
                                        text = "Stop",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = Color(0xFF5C2D12),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Surface(
                                onClick = { showAppliedPreview = !showAppliedPreview },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFD9F0EC), // Pastel Teal
                                border = BorderStroke(1.dp, Color(0xFF9AD4C9)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(
                                        text = if (showAppliedPreview) "Hide Sandbox" else "Full Preview",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = Color(0xFF134E4A),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        if (showAppliedPreview) {
                            com.example.ui.components.MotionStudioLivePreviewSandbox(
                                selectedTarget = selectedTarget
                            )
                        }
                    }
                }
            }

            // 2. Compact Motion Presets Card (Muted Mauve & Dusty Rose) with Side-by-Side Preview & Apply
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEFE4F1), // Muted Mauve Card
                    border = BorderStroke(1.2.dp, Color(0xFFD5BED9)),
                    shadowElevation = 1.dp,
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
                            Text(
                                text = "Motion Presets",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                color = Color(0xFF331F3A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF6E3E8),
                                border = BorderStroke(1.dp, Color(0xFFE0B4C5))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF0F766E),
                                        modifier = Modifier.size(6.dp)
                                    ) {}
                                    Text(
                                        text = "${selectedPreset.displayName} • Active",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF7D2E52),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(AnimationPresetId.entries) { preset ->
                                val isSelected = selectedPreset == preset
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedPreset = preset
                                        workingConfig = AnimationConfigManager.applyPreset(workingConfig, preset)
                                        locallyEditedSpecs.clear()
                                        workingConfig.componentSpecs.forEach { (targetName, spec) ->
                                            locallyEditedSpecs[targetName] = spec
                                        }
                                        isMasterEdited = true
                                        previewExit = false
                                        playing = true
                                        replayKey++
                                    },
                                    label = {
                                        Text(
                                            text = preset.displayName,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = Color(0xFFF8F0E5), // Warm Champagne chip
                                        labelColor = Color(0xFF332334),
                                        selectedContainerColor = Color(0xFF6B4C7B), // Deep Mauve Plum
                                        selectedLabelColor = Color(0xFFFFF9F2)
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = Color(0xFFDDC8B0),
                                        selectedBorderColor = Color(0xFF4C3359),
                                        borderWidth = 1.dp,
                                        selectedBorderWidth = 1.4.dp
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(34.dp)
                                )
                            }
                        }

                        // Side-by-side Preview & Apply Preset Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = { triggerPreview(exitMotion = false, scrollToTop = true) },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF8F0E5), // Warm Champagne
                                border = BorderStroke(1.dp, Color(0xFFCBB2CE)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = Color(0xFF48294D),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Preview Preset",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF48294D),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Button(
                                onClick = { applyCurrentAnimationSettings(applyAllPresetComponents = true) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF6B4C7B), // Rich Muted Mauve
                                    contentColor = Color(0xFFFFF9F2)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Apply Preset",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. Master Motion Engine & System Scale Controls (Soft Peach & Elegant Sage)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.example.ui.components.PreferenceOverrideStatusBar(
                        categoryLabel = "Master Motion Engine",
                        state = masterOverrideState,
                        onResetToAdminDefault = {
                            UserPersonalSettingsManager.resetPersonalMasterConfig(context)
                            isMasterEdited = false
                            val adminCfg = AnimationConfigManager.getActiveEngineConfig()
                            workingConfig = workingConfig.copy(masterConfig = adminCfg.masterConfig)
                            selectedPreset = adminCfg.masterConfig.activePresetId
                            replayKey++
                            Toast.makeText(context, "Master Motion reset to Admin Default", Toast.LENGTH_SHORT).show()
                        },
                        resetTestTag = "anim_reset_master_admin_default"
                    )

                    com.example.ui.components.MotionStudioMasterControlsCard(
                        master = workingConfig.masterConfig,
                        onUpdateMaster = { updated ->
                            workingConfig = workingConfig.copy(masterConfig = updated)
                            isMasterEdited = true
                            replayKey++
                        }
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFE4EFE7), // Elegant Sage card
                        border = BorderStroke(1.2.dp, Color(0xFFBBD3C1)),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.ui.components.StudioEnumDropdown(
                                label = "Animation Intensity",
                                selectedLabel = workingConfig.masterConfig.intensityLevel.displayName,
                                options = AnimationIntensityLevel.entries.toList(),
                                optionLabel = { it.displayName },
                                onSelected = { intensity ->
                                    workingConfig = workingConfig.copy(
                                        masterConfig = workingConfig.masterConfig.copy(intensityLevel = intensity)
                                    )
                                    isMasterEdited = true
                                },
                                containerColor = Color(0xFFF6EFE6), // Warm Champagne dropdown inside Sage card
                                borderColor = Color(0xFFD9C6B0)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                ) {
                                    Text(
                                        text = "Respect system animation scale",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = Color(0xFF1E3A2B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Sync timing with Android animator scale",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF456653),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = workingConfig.masterConfig.respectSystemAnimatorScale,
                                    onCheckedChange = { enabled ->
                                        workingConfig = workingConfig.copy(
                                            masterConfig = workingConfig.masterConfig.copy(
                                                respectSystemAnimatorScale = enabled
                                            )
                                        )
                                        isMasterEdited = true
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFFFFFDF9),
                                        checkedTrackColor = Color(0xFF2F6B4E),
                                        uncheckedThumbColor = Color(0xFF5D7567),
                                        uncheckedTrackColor = Color(0xFFD2E2D7),
                                        uncheckedBorderColor = Color(0xFFA8C2B0)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 4. Per-Component Animation Editor Section (excludes ANSWER_FEEDBACK which lives in Practice Appearance Settings)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.example.ui.components.PreferenceOverrideStatusBar(
                        categoryLabel = selectedTarget.displayName,
                        state = selectedTargetOverrideState,
                        onResetToAdminDefault = {
                            UserPersonalSettingsManager.resetPersonalComponentSpec(context, selectedTarget.name)
                            UserPersonalSettingsManager.resetAnimationOverride(
                                context,
                                targetScreenKey(selectedTarget),
                                selectedTarget.name
                            )
                            locallyEditedSpecs.remove(selectedTarget.name)
                            val adminSpec = AnimationConfigManager.resolveSpec(selectedTarget, targetScreenKey(selectedTarget))
                            workingConfig = workingConfig.copy(
                                componentSpecs = workingConfig.componentSpecs + (selectedTarget.name to adminSpec)
                            )
                            replayKey++
                            Toast.makeText(
                                context,
                                "${selectedTarget.displayName} reset to Admin Default",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        resetTestTag = "anim_reset_target_admin_default"
                    )

                    com.example.ui.components.MotionStudioComponentEditorSection(
                        workingConfig = workingConfig,
                        selectedTarget = selectedTarget,
                        onSelectTarget = { selectedTarget = it },
                        onConfigUpdated = { next ->
                            workingConfig = next
                            next.componentSpecs[selectedTarget.name]?.let {
                                locallyEditedSpecs[selectedTarget.name] = it
                            }
                            replayKey++
                        },
                        excludedTargets = setOf(AnimatableTarget.ANSWER_FEEDBACK)
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFD6ECEB),
                        border = BorderStroke(1.dp, Color(0xFF8CC5C2)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF105452),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "MCQ Answer Burst Effects, Sound & Vibration are managed in Settings → Practice Appearance.",
                                fontSize = 11.sp,
                                lineHeight = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF134E4A)
                            )
                        }
                    }
                }
            }

            // 5. Compact Component Reset & Action Suite
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF6EBE0), // Warm Champagne Action Suite container
                    border = BorderStroke(1.2.dp, Color(0xFFE0CBB6)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { triggerPreview(exitMotion = false, scrollToTop = true) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0F766E), // Deep Pastel Teal
                                    contentColor = Color(0xFFFFF9F2)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Preview Screen", fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = { applyCurrentAnimationSettings(applyAllPresetComponents = false) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF8C4665), // Dusty Rose Berry CTA
                                    contentColor = Color(0xFFFFF9F2)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Apply to Screen", fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                onClick = {
                                    UserPersonalSettingsManager.resetPersonalComponentSpec(context, selectedTarget.name)
                                    locallyEditedSpecs.remove(selectedTarget.name)
                                    UserPersonalSettingsManager.resetAnimationOverride(
                                        context,
                                        targetScreenKey(selectedTarget),
                                        selectedTarget.name
                                    )
                                    val adminSpec = AnimationConfigManager.resolveSpec(selectedTarget, targetScreenKey(selectedTarget))
                                    workingConfig = workingConfig.copy(
                                        componentSpecs = workingConfig.componentSpecs + (selectedTarget.name to adminSpec)
                                    )
                                    AnimationConfigManager.configRevisionCounter.intValue++
                                    replayKey++
                                    Toast.makeText(context, "${selectedTarget.displayName} reset to Admin Default", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFE2EDE5), // Elegant Sage secondary button
                                border = BorderStroke(1.dp, Color(0xFFB4CEBC)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("anim_bottom_reset_target_admin_default")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(
                                        text = "Reset Target Default",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = Color(0xFF214A32),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    UserPersonalSettingsManager.resetPersonalAnimationSettings(context)
                                    locallyEditedSpecs.clear()
                                    isMasterEdited = false
                                    workingConfig = AnimationConfigManager.getActiveEngineConfig()
                                    selectedPreset = workingConfig.masterConfig.activePresetId
                                    AnimationConfigManager.configRevisionCounter.intValue++
                                    replayKey++
                                    Toast.makeText(context, "All animations reset to Admin Default", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFEDE2EE), // Muted Mauve secondary button
                                border = BorderStroke(1.dp, Color(0xFFCBB2CE)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("anim_bottom_reset_all_admin_default")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(
                                        text = "Reset All to Admin",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = Color(0xFF48294D),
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
    }
}

private fun targetScreenKey(target: AnimatableTarget): String = when (target) {
    AnimatableTarget.APP_LAUNCH_HOME_ENTRANCE -> "Home Screen"
    AnimatableTarget.SUBJECT_CARDS -> "Syllabus Explorer"
    AnimatableTarget.UNIT_CARDS -> "Unit Topics Screen"
    AnimatableTarget.TOPIC_CARDS, AnimatableTarget.SETS_CARDS, AnimatableTarget.SUBTOPIC_CARDS -> "Topic Sets"
    AnimatableTarget.MCQ_QUESTION_CARDS -> "Practice Arena Screen"
    AnimatableTarget.RESULT_SUMMARY_SCORE -> "Result Screen"
    else -> target.displayName
}

@Composable
private fun LightAnimationPreview(
    replayKey: Int,
    playing: Boolean,
    spec: ComponentAnimationSpec,
    master: GlobalAnimationMasterConfig,
    previewExit: Boolean,
    screenName: String
) {
    val previewSpec = when {
        !master.masterEnabled || master.activePresetId == AnimationPresetId.NO_ANIMATION_INSTANT ->
            spec.copy(enabled = false)
        master.reducedMotionMode -> spec.copy(
            entranceType = if (spec.entranceType == EntranceAnimationType.NONE) {
                EntranceAnimationType.NONE
            } else {
                EntranceAnimationType.FADE_IN
            },
            exitType = ExitAnimationType.FADE_OUT,
            durationMs = 150,
            exitDurationMs = 120,
            staggerDelayMs = 15,
            translationDistanceDp = 0f,
            rotationDegrees = 0f,
            initialScale = 1f
        )
        else -> {
            val speedFactor = master.speedMultiplier.coerceIn(0.25f, 3f)
            val durationScale = (1f / speedFactor).coerceIn(0.2f, 4f)
            val intensity = master.intensityLevel
            val duration = (spec.durationMs * durationScale).toInt().coerceIn(50, 2500)
            spec.copy(
                durationMs = if (master.lowEndPerformanceMode) (duration * 0.75f).toInt().coerceAtLeast(60) else duration,
                exitDurationMs = (spec.exitDurationMs * durationScale).toInt().coerceIn(45, 1800),
                translationDistanceDp = (spec.translationDistanceDp * intensity.distanceMultiplier)
                    .coerceIn(0f, 120f) * if (master.lowEndPerformanceMode) 0.75f else 1f,
                initialScale = (1f - (1f - spec.initialScale) * intensity.scaleDeltaMultiplier)
                    .coerceIn(0.55f, 1.35f),
                stiffness = (spec.stiffness * speedFactor).coerceIn(50f, 3000f)
            )
        }
    }
    val progress = remember { Animatable(if (previewExit) 0f else 1f) }
    LaunchedEffect(replayKey, playing, previewSpec, previewExit) {
        if (playing && previewSpec.enabled) {
            progress.snapTo(0f)
            delay(previewSpec.startDelayMs.coerceAtLeast(0).toLong())
            if (previewSpec.easingCurve == AnimationEasingCurve.SPRING) {
                progress.animateTo(
                    1f,
                    animationSpec = spring(
                        dampingRatio = previewSpec.dampingRatio,
                        stiffness = previewSpec.stiffness
                    )
                )
            } else {
                progress.animateTo(
                    1f,
                    animationSpec = tween(
                        durationMillis = (
                            if (previewExit) previewSpec.exitDurationMs else previewSpec.durationMs
                        ).coerceAtLeast(1),
                        easing = previewEasing(previewSpec.easingCurve)
                    )
                )
            }
        } else {
            progress.snapTo(if (previewExit && previewSpec.enabled) 0f else 1f)
        }
    }
    val fraction = progress.value.coerceIn(0f, 1f)
    val entrance = previewSpec.entranceType
    val exit = previewSpec.exitType
    val shouldFade = previewSpec.enabled && if (previewExit) {
        exit in setOf(
            ExitAnimationType.FADE_OUT,
            ExitAnimationType.EXPAND_AND_FADE,
            ExitAnimationType.COLLAPSE_AND_FADE,
            ExitAnimationType.SCALE_AND_FADE,
            ExitAnimationType.SMOOTH_DISMISS,
            ExitAnimationType.DIALOG_SHEET_DISMISS
        )
    } else {
        entrance in setOf(
            EntranceAnimationType.FADE_IN,
            EntranceAnimationType.FADE_IN_SCALE,
            EntranceAnimationType.BLUR_TO_CLEAR,
            EntranceAnimationType.SHRINK_IN,
            EntranceAnimationType.REVEAL_WITH_CLIP
        )
    }
    val shouldScale = previewSpec.enabled && if (previewExit) {
        exit in setOf(
            ExitAnimationType.SHRINK_OUT,
            ExitAnimationType.ZOOM_OUT,
            ExitAnimationType.COLLAPSE_AND_FADE,
            ExitAnimationType.SCALE_AND_FADE
        )
    } else {
        entrance in setOf(
            EntranceAnimationType.FADE_IN_SCALE,
            EntranceAnimationType.ZOOM_IN,
            EntranceAnimationType.ZOOM_OUT_TO_NORMAL,
            EntranceAnimationType.EXPAND_IN,
            EntranceAnimationType.SHRINK_IN,
            EntranceAnimationType.POP_IN,
            EntranceAnimationType.BOUNCE_IN,
            EntranceAnimationType.SPRING_SCALE,
            EntranceAnimationType.ELASTIC_ENTRANCE,
            EntranceAnimationType.OVERSHOOT_ENTRANCE,
            EntranceAnimationType.PERSPECTIVE_ZOOM,
            EntranceAnimationType.DEPTH_BASED_ENTRANCE
        )
    }
    val shouldTranslate = previewSpec.enabled && if (previewExit) {
        exit in setOf(
            ExitAnimationType.SLIDE_UP_OUT,
            ExitAnimationType.SLIDE_DOWN_OUT,
            ExitAnimationType.SLIDE_LEFT_OUT,
            ExitAnimationType.SLIDE_RIGHT_OUT,
            ExitAnimationType.DIRECTIONAL_WIPE_OUT,
            ExitAnimationType.DIALOG_SHEET_DISMISS
        )
    } else {
        entrance in setOf(
            EntranceAnimationType.SLIDE_UP,
            EntranceAnimationType.SLIDE_DOWN,
            EntranceAnimationType.SLIDE_LEFT,
            EntranceAnimationType.SLIDE_RIGHT,
            EntranceAnimationType.DIAGONAL_SLIDE,
            EntranceAnimationType.CASCADE_ENTRANCE,
            EntranceAnimationType.STAGGERED_ENTRANCE,
            EntranceAnimationType.SEQUENTIAL_REVEAL
        )
    }
    val shouldRotate = previewSpec.enabled && if (previewExit) {
        exit == ExitAnimationType.FLIP_OUT || exit == ExitAnimationType.ROTATE_3D_OUT
    } else {
        entrance == EntranceAnimationType.FLIP_IN ||
            entrance == EntranceAnimationType.FLIP_3D_X ||
            entrance == EntranceAnimationType.FLIP_3D_Y
    }
    val offscreenFraction = if (previewExit) fraction else 1f - fraction
    val initialScale = previewSpec.initialScale.coerceIn(0.1f, 2f)
    val scale = if (shouldScale) 1f + (initialScale - 1f) * offscreenFraction else 1f
    val alpha = if (shouldFade) {
        if (previewExit) 1f - fraction else previewSpec.initialAlpha.coerceIn(0f, 1f) +
            (1f - previewSpec.initialAlpha.coerceIn(0f, 1f)) * fraction
    } else 1f
    val directionX = when (previewSpec.direction) {
        AnimationDirection.LEFT -> -1f
        AnimationDirection.RIGHT -> 1f
        AnimationDirection.DIAGONAL -> 0.7f
        else -> 0f
    }
    val directionY = when (previewSpec.direction) {
        AnimationDirection.TOP -> -1f
        AnimationDirection.BOTTOM -> 1f
        AnimationDirection.DIAGONAL -> 0.7f
        else -> 0f
    }
    val translationDistance = previewSpec.translationDistanceDp.coerceIn(0f, 120f)
    val rotation = if (shouldRotate) {
        val fullRotation = if (
            entrance == EntranceAnimationType.FLIP_3D_X ||
            entrance == EntranceAnimationType.FLIP_3D_Y ||
            exit == ExitAnimationType.FLIP_OUT ||
            exit == ExitAnimationType.ROTATE_3D_OUT
        ) 180f else previewSpec.rotationDegrees
        fullRotation * if (previewExit) fraction else -offscreenFraction
    } else 0f
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(185.dp)
            .testTag("animation_light_preview"),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFDCEEEB), // Premium Pastel Teal Stage Canvas
        border = BorderStroke(1.dp, Color(0xFFA2D2C9)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF6EFE6), // Warm Champagne pill
                    border = BorderStroke(1.dp, Color(0xFFDDC8B0))
                ) {
                    Text(
                        text = if (previewExit) "STAGE • EXIT MOTION" else "STAGE • ENTRANCE MOTION",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF134E4A),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "${if (previewExit) previewSpec.exitDurationMs else previewSpec.durationMs} ms • ${previewSpec.easingCurve.displayName}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF155E59),
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .size(width = 236.dp, height = 114.dp)
                        .graphicsLayer {
                            this.alpha = alpha
                            scaleX = scale
                            scaleY = scale
                            rotationX = if (entrance == EntranceAnimationType.FLIP_3D_X || exit == ExitAnimationType.ROTATE_3D_OUT) rotation else 0f
                            rotationY = if (entrance == EntranceAnimationType.FLIP_3D_Y || exit == ExitAnimationType.FLIP_OUT) rotation else 0f
                            translationX = if (shouldTranslate) directionX * translationDistance * offscreenFraction * density else 0f
                            translationY = if (shouldTranslate) directionY * translationDistance * offscreenFraction * density else 0f
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF9EFE3), // Warm Champagne & Ivory Showcase Card
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, Color(0xFFDDA77B))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFF6E3E8), // Dusty Rose icon circle
                                border = BorderStroke(1.dp, Color(0xFFE0B4C5)),
                                modifier = Modifier.size(24.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color(0xFF8C3B5E),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = screenName,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = Color(0xFF2D202A),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFEDE2EE), // Muted Mauve typography preview pill
                            border = BorderStroke(1.dp, Color(0xFFD0B8D4))
                        ) {
                            Text(
                                text = if (previewExit) exit.displayName else entrance.displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF4A2552),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }

                        Text(
                            text = "Aa Bb • Smooth Motion & Typography Preview",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF6B5344),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private fun previewEasing(curve: AnimationEasingCurve): Easing = when (curve) {
    AnimationEasingCurve.STANDARD,
    AnimationEasingCurve.FAST_OUT_SLOW_IN -> FastOutSlowInEasing
    AnimationEasingCurve.LINEAR_OUT_SLOW_IN -> LinearOutSlowInEasing
    AnimationEasingCurve.EASE_OUT_CUBIC -> Easing { fraction ->
        1f - (1f - fraction) * (1f - fraction) * (1f - fraction)
    }
    AnimationEasingCurve.EASE_OUT_BACK -> Easing { fraction ->
        val overshoot = 1.70158f
        val shifted = fraction - 1f
        1f + (overshoot + 1f) * shifted * shifted * shifted + overshoot * shifted * shifted
    }
    AnimationEasingCurve.BOUNCE -> Easing { fraction ->
        val value = fraction.coerceIn(0f, 1f)
        when {
            value < 1f / 2.75f -> 7.5625f * value * value
            value < 2f / 2.75f -> {
                val shifted = value - 1.5f / 2.75f
                7.5625f * shifted * shifted + 0.75f
            }
            value < 2.5f / 2.75f -> {
                val shifted = value - 2.25f / 2.75f
                7.5625f * shifted * shifted + 0.9375f
            }
            else -> {
                val shifted = value - 2.625f / 2.75f
                7.5625f * shifted * shifted + 0.984375f
            }
        }
    }
    AnimationEasingCurve.OVERSHOOT -> Easing { fraction ->
        val shifted = fraction - 1f
        1f + 2.70158f * shifted * shifted * shifted + 1.70158f * shifted * shifted
    }
    AnimationEasingCurve.SPRING -> FastOutSlowInEasing
}

private data class LuxuryColorSwatch(
    val name: String,
    val hex: String,
    val color: Color
)

private val LUXURY_SURFACE_SWATCHES = listOf(
    LuxuryColorSwatch("Blush Pink", "#FCE7F3", Color(0xFFFCE7F3)),
    LuxuryColorSwatch("Soft Peach", "#FFEDD5", Color(0xFFFFEDD5)),
    LuxuryColorSwatch("Royal Lavender", "#EDE9FE", Color(0xFFEDE9FE)),
    LuxuryColorSwatch("Fresh Mint", "#D1FAE5", Color(0xFFD1FAE5)),
    LuxuryColorSwatch("Soft Teal", "#CCFBF1", Color(0xFFCCFBF1)),
    LuxuryColorSwatch("Champagne", "#FEF3C7", Color(0xFFFEF3C7)),
    LuxuryColorSwatch("Warm Coral", "#FFE4E6", Color(0xFFFFE4E6)),
    LuxuryColorSwatch("Warm Ivory", "#FFFDF7", Color(0xFFFFFDF7)),
    LuxuryColorSwatch("Sky Mist", "#E0F2FE", Color(0xFFE0F2FE)),
    LuxuryColorSwatch("Periwinkle", "#E0E7FF", Color(0xFFE0E7FF)),
    LuxuryColorSwatch("Rose Quartz", "#FBCFE8", Color(0xFFFBCFE8)),
    LuxuryColorSwatch("Pistachio", "#ECFCCB", Color(0xFFECFCCB)),
    LuxuryColorSwatch("Buttercream", "#FEF9C3", Color(0xFFFEF9C3)),
    LuxuryColorSwatch("Apricot Silk", "#FDE68A", Color(0xFFFDE68A)),
    LuxuryColorSwatch("Lilac Mist", "#F3E8FF", Color(0xFFF3E8FF)),
    LuxuryColorSwatch("Aqua Breeze", "#CFFAFE", Color(0xFFCFFAFE))
)

private val LUXURY_ACCENT_AND_TEXT_SWATCHES = listOf(
    LuxuryColorSwatch("Deep Coral", "#E11D48", Color(0xFFE11D48)),
    LuxuryColorSwatch("Blush Rose", "#DB2777", Color(0xFFDB2777)),
    LuxuryColorSwatch("Sunset Peach", "#EA580C", Color(0xFFEA580C)),
    LuxuryColorSwatch("Champagne Gold", "#D97706", Color(0xFFD97706)),
    LuxuryColorSwatch("Emerald Mint", "#059669", Color(0xFF059669)),
    LuxuryColorSwatch("Ocean Teal", "#0D9488", Color(0xFF0D9488)),
    LuxuryColorSwatch("Royal Cyan", "#0284C7", Color(0xFF0284C7)),
    LuxuryColorSwatch("Sapphire", "#2563EB", Color(0xFF2563EB)),
    LuxuryColorSwatch("Amethyst", "#7C3AED", Color(0xFF7C3AED)),
    LuxuryColorSwatch("Plum Velvet", "#9333EA", Color(0xFF9333EA)),
    LuxuryColorSwatch("Crimson Berry", "#BE123C", Color(0xFFBE123C)),
    LuxuryColorSwatch("Bronze Amber", "#B45309", Color(0xFFB45309)),
    LuxuryColorSwatch("Deep Forest", "#065F46", Color(0xFF065F46)),
    LuxuryColorSwatch("Midnight Navy", "#1E3A8A", Color(0xFF1E3A8A)),
    LuxuryColorSwatch("Royal Slate", "#334155", Color(0xFF334155)),
    LuxuryColorSwatch("Deep Espresso", "#1E293B", Color(0xFF1E293B))
)

private val LUXURY_ALL_SWATCHES: List<LuxuryColorSwatch> =
    LUXURY_SURFACE_SWATCHES + LUXURY_ACCENT_AND_TEXT_SWATCHES

@Composable
private fun PremiumPlainColorSwatchGrid(
    swatches: List<LuxuryColorSwatch>,
    selectedHex: String,
    onColorSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalizedSelected = selectedHex.trim().uppercase()
    val columns = 2
    val rows = remember(swatches) { swatches.chunked(columns) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        rows.forEach { rowSwatches ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowSwatches.forEach { swatch ->
                    val isSelected = normalizedSelected == swatch.hex.uppercase() ||
                        normalizedSelected.endsWith(swatch.hex.removePrefix("#").uppercase())
                    val isDarkSwatch = swatch.color.isDark()
                    Surface(
                        onClick = { onColorSelected(swatch.hex) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) Color(0xFFF3E8FF) else Color(0xFFFFFDF9),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color(0xFF7C3AED) else Color(0xFFE2E8F0)
                        ),
                        shadowElevation = if (isSelected) 3.dp else 0.5.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("color_swatch_${swatch.hex.removePrefix("#")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(swatch.color)
                                    .border(
                                        width = if (isSelected) 1.8.dp else 1.dp,
                                        color = if (isSelected) {
                                            if (isDarkSwatch) Color.White else Color(0xFF4C1D95)
                                        } else {
                                            Color(0xFF0F172A).copy(alpha = 0.16f)
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isDarkSwatch) Color.White.copy(alpha = 0.92f) else Color(0xFF4C1D95),
                                        modifier = Modifier.size(18.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected ${swatch.name}",
                                                tint = if (isDarkSwatch) Color(0xFF4C1D95) else Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = swatch.name,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) Color(0xFF4C1D95) else Color(0xFF1E293B),
                                    maxLines = 1
                                )
                                Text(
                                    text = swatch.hex.uppercase(),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSelected) Color(0xFF6D28D9) else Color(0xFF64748B),
                                    maxLines = 1
                                )
                            }
                            if (isSelected) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF7C3AED),
                                    modifier = Modifier.size(8.dp)
                                ) {}
                            }
                        }
                    }
                }
                if (rowSwatches.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SetsSubtopicsThemeColorGridSection(
    activeCategory: String,
    config: DynamicThemeConfigModel,
    onConfigChanged: (DynamicThemeConfigModel) -> Unit,
    onPreviewClicked: () -> Unit,
    onApplyClicked: () -> Unit,
    onResetClicked: () -> Unit
) {
    var showBothCategories by remember { mutableStateOf(false) }
    val targetGroupName = if (activeCategory == "sets") "Sets Cards" else "Subtopics Cards"

    val setsAndSubtopicsFields = remember(activeCategory, showBothCategories) {
        DynamicThemeColorField.entries.filter {
            if (showBothCategories) {
                it.group == "Sets Cards" || it.group == "Subtopics Cards"
            } else {
                it.group == targetGroupName
            }
        }
    }
    val groupedFields = remember(setsAndSubtopicsFields) {
        setsAndSubtopicsFields.groupBy { it.group }
    }
    var selectedField by remember(activeCategory) {
        mutableStateOf(
            DynamicThemeColorField.entries.first { it.group == targetGroupName }
        )
    }

    val groupContainerStyles = listOf(
        Triple(Color(0xFFFFF5F7), Color(0xFFFBCFE8), Color(0xFF9D174D)), // Blush Pink
        Triple(Color(0xFFF5F3FF), Color(0xFFDDD6FE), Color(0xFF5B21B6))  // Royal Lavender
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        groupedFields.entries.forEachIndexed { groupIndex, (groupTitle, fields) ->
            val styleIdx = if (groupTitle == "Sets Cards") 0 else 1
            val (containerBg, borderCol, titleAccent) = groupContainerStyles[styleIdx % groupContainerStyles.size]
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = containerBg),
                border = BorderStroke(1.2.dp, borderCol)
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
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = "$groupTitle • Theme Elements",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tap an element below, then pick a colour from the 2-column grid",
                                fontSize = 10.5.sp,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            onClick = { showBothCategories = !showBothCategories },
                            shape = RoundedCornerShape(8.dp),
                            color = titleAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, titleAccent.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = if (showBothCategories) "Active Tab Only" else "Show Both",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = titleAccent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Compact 2-column grid of element selector tiles
                    val fieldRows = remember(fields) { fields.chunked(2) }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        fieldRows.forEach { rowFields ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowFields.forEach { field ->
                                    val hexVal = field.read(config)
                                    val parsedColor = com.example.model.parseHexColor(hexVal, Color(0xFF475569))
                                    val isCurrentTarget = selectedField == field
                                    Surface(
                                        onClick = { selectedField = field },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrentTarget) Color(0xFFEDE9FE) else Color(0xFFFFFDF9),
                                        border = BorderStroke(
                                            width = if (isCurrentTarget) 1.8.dp else 1.dp,
                                            color = if (isCurrentTarget) Color(0xFF7C3AED) else Color(0xFFE2E8F0)
                                        ),
                                        shadowElevation = if (isCurrentTarget) 2.dp else 0.5.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(parsedColor)
                                                    .border(
                                                        1.dp,
                                                        Color(0xFF0F172A).copy(alpha = 0.15f),
                                                        RoundedCornerShape(7.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isCurrentTarget) {
                                                    Icon(
                                                        imageVector = Icons.Default.Edit,
                                                        contentDescription = null,
                                                        tint = if (parsedColor.isDark()) Color.White else Color(0xFF0F172A),
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = field.label,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isCurrentTarget) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (isCurrentTarget) Color(0xFF4C1D95) else Color(0xFF0F172A),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = hexVal.uppercase(),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xFF64748B),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                if (rowFields.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Show the Compact 2-Column Colour Grid inside the active group
                    if (selectedField in fields) {
                        val activeHex = selectedField.read(config)
                        val activeColor = com.example.model.parseHexColor(activeHex, Color(0xFF475569))
                        val isSurfaceTarget = selectedField.label.contains("Background", ignoreCase = true) ||
                            selectedField.label.contains("track", ignoreCase = true)
                        val orderedSwatches = remember(isSurfaceTarget) {
                            if (isSurfaceTarget) {
                                LUXURY_SURFACE_SWATCHES + LUXURY_ACCENT_AND_TEXT_SWATCHES
                            } else {
                                LUXURY_ACCENT_AND_TEXT_SWATCHES + LUXURY_SURFACE_SWATCHES
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFFDF9),
                            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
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
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(activeColor)
                                                .border(1.dp, Color(0xFF0F172A).copy(alpha = 0.2f), CircleShape)
                                        )
                                        Text(
                                            text = "${selectedField.group} → ${selectedField.label}",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFEDE9FE)
                                    ) {
                                        Text(
                                            text = activeHex.uppercase(),
                                            fontSize = 10.sp,
                                            color = Color(0xFF5B21B6),
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                PremiumPlainColorSwatchGrid(
                                    swatches = orderedSwatches,
                                    selectedHex = activeHex,
                                    onColorSelected = { chosenHex ->
                                        onConfigChanged(selectedField.write(config, chosenHex))
                                    }
                                )
                            }
                        }
                    }

                    // Side-by-side Preview & Apply row right inside the Theme Elements card
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onPreviewClicked,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, Color(0xFF7C3AED)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFFFFFDF9),
                                contentColor = Color(0xFF5B21B6)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onApplyClicked,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF7C3AED),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Apply", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                        Surface(
                            onClick = onResetClicked,
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFFDF9),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(
                                    text = "Reset",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class CardColorTarget(
    val title: String,
    val subtitle: String,
    val isSurfacePalettePrimary: Boolean
) {
    BACKGROUND("Card Background", "Plain luxury card surface shade", true),
    BORDER("Card Border", "Crisp card frame & outline shade", false),
    FONT("Card Typography", "High-contrast title & text colour", false),
    TITLE_BG("Title Badge Fill", "Plain badge background behind title", true)
}

private fun cardCategoryDisplayName(category: String): String = when (category.lowercase()) {
    "subject" -> "Subjects"
    "unit" -> "Units"
    "topic" -> "Topics"
    "sets" -> "Sets"
    "subtopics" -> "Subtopics"
    else -> category.replaceFirstChar { it.uppercase() }
}

@Composable
private fun SetsSubtopicsCardAppearanceGridEditor(
    categoryLabel: String,
    appearance: CardTypeAppearanceConfig,
    allowShadows: Boolean = false,
    onAppearanceChanged: (CardTypeAppearanceConfig) -> Unit
) {
    var activeTarget by remember { mutableStateOf(CardColorTarget.BACKGROUND) }

    val availableTargets = remember(appearance.titleBackgroundEnabled) {
        buildList {
            add(CardColorTarget.BACKGROUND)
            add(CardColorTarget.BORDER)
            add(CardColorTarget.FONT)
            if (appearance.titleBackgroundEnabled) add(CardColorTarget.TITLE_BG)
        }
    }
    LaunchedEffect(availableTargets) {
        if (activeTarget !in availableTargets) {
            activeTarget = CardColorTarget.BACKGROUND
        }
    }

    fun applyShadowPolicy(updated: CardTypeAppearanceConfig): CardTypeAppearanceConfig =
        if (allowShadows) updated else updated.copy(shadowEnabled = false, titleBackgroundShadowEnabled = false)

    fun readTargetHex(target: CardColorTarget): String = when (target) {
        CardColorTarget.BACKGROUND -> appearance.cardBackgroundColorHex
        CardColorTarget.BORDER -> appearance.borderColorHex
        CardColorTarget.FONT -> appearance.fontColorHex
        CardColorTarget.TITLE_BG -> appearance.titleBackgroundColorHex
    }

    fun writeTargetHex(target: CardColorTarget, hex: String): CardTypeAppearanceConfig = applyShadowPolicy(
        when (target) {
            CardColorTarget.BACKGROUND -> appearance.copy(cardBackgroundColorHex = hex, useCardGradient = false)
            CardColorTarget.BORDER -> appearance.copy(borderColorHex = hex)
            CardColorTarget.FONT -> appearance.copy(fontColorHex = hex)
            CardColorTarget.TITLE_BG -> appearance.copy(titleBackgroundColorHex = hex)
        }
    )

    val activeHex = readTargetHex(activeTarget)
    val orderedSwatches = remember(activeTarget) {
        if (activeTarget.isSurfacePalettePrimary) {
            LUXURY_SURFACE_SWATCHES + LUXURY_ACCENT_AND_TEXT_SWATCHES
        } else {
            LUXURY_ACCENT_AND_TEXT_SWATCHES + LUXURY_SURFACE_SWATCHES
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Compact 2-Column Grid Colour Picker Card for Card Background, Border, Font & Title Badge
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF9F3)),
            border = BorderStroke(1.2.dp, Color(0xFFFDE68A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "$categoryLabel Card • 2-Column Colour Picker",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Select a card part below, then choose a colour from the compact 2-column grid",
                        fontSize = 10.5.sp,
                        color = Color(0xFF475569)
                    )
                }

                // Compact 2-column grid of target selectors (Card Background, Border, Font, etc.)
                val targetRows = remember(availableTargets) { availableTargets.chunked(2) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    targetRows.forEach { rowTargets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowTargets.forEach { target ->
                                val isSelected = activeTarget == target
                                val targetHex = readTargetHex(target)
                                val targetColor = com.example.ui.components.parseAppearanceColor(targetHex, Color(0xFFFEF3C7))
                                Surface(
                                    onClick = { activeTarget = target },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) Color(0xFFEDE9FE) else Color(0xFFFFFDF9),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.8.dp else 1.dp,
                                        color = if (isSelected) Color(0xFF7C3AED) else Color(0xFFE2E8F0)
                                    ),
                                    shadowElevation = if (isSelected) 2.dp else 0.5.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(targetColor)
                                                .border(1.dp, Color(0xFF0F172A).copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = target.title,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (isSelected) Color(0xFF4C1D95) else Color(0xFF0F172A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = targetHex.uppercase(),
                                                fontSize = 9.sp,
                                                color = Color(0xFF64748B),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowTargets.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFFDE68A))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "${activeTarget.title} Swatches",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            color = Color(0xFF0F172A),
                            maxLines = 1
                        )
                        Text(
                            text = activeTarget.subtitle,
                            fontSize = 10.sp,
                            color = Color(0xFF475569),
                            maxLines = 1
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEDE9FE),
                        border = BorderStroke(1.dp, Color(0xFFC4B5FD))
                    ) {
                        Text(
                            text = activeHex.uppercase(),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.5.sp,
                            color = Color(0xFF4C1D95),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                PremiumPlainColorSwatchGrid(
                    swatches = orderedSwatches,
                    selectedHex = activeHex,
                    onColorSelected = { chosenHex ->
                        onAppearanceChanged(writeTargetHex(activeTarget, chosenHex))
                    }
                )
            }
        }

        // 2. Compact Card Dimensions, Borders & Elevation Card
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDFA)), // Soft Mint/Teal
            border = BorderStroke(1.2.dp, Color(0xFF99F6E4)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Card Borders, Corners & Elevation",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    color = Color(0xFF0F172A)
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Border Thickness", color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                        Text("${"%.1f".format(appearance.borderThicknessDp)} dp", color = Color(0xFF0F766E), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                    }
                    Slider(
                        value = appearance.borderThicknessDp,
                        onValueChange = { onAppearanceChanged(applyShadowPolicy(appearance.copy(borderThicknessDp = it))) },
                        valueRange = 0f..8f,
                        modifier = Modifier.height(30.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Card Corner Radius", color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                        Text("${appearance.cardCornerRadiusDp} dp", color = Color(0xFF0F766E), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                    }
                    Slider(
                        value = appearance.cardCornerRadiusDp.toFloat(),
                        onValueChange = { onAppearanceChanged(applyShadowPolicy(appearance.copy(cardCornerRadiusDp = it.toInt()))) },
                        valueRange = 0f..32f,
                        modifier = Modifier.height(30.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Card Elevation", color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                        Text("${appearance.cardElevationDp} dp", color = Color(0xFF0F766E), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                    }
                    Slider(
                        value = appearance.cardElevationDp.toFloat(),
                        onValueChange = { onAppearanceChanged(applyShadowPolicy(appearance.copy(cardElevationDp = it.toInt()))) },
                        valueRange = 0f..16f,
                        modifier = Modifier.height(30.dp)
                    )
                }
            }
        }

        // 3. Compact Typography & Text Styling Card
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F3FF)), // Soft Lavender
            border = BorderStroke(1.2.dp, Color(0xFFDDD6FE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Typography & Text Styling",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    color = Color(0xFF0F172A)
                )

                Text("Font Family", color = Color(0xFF1E293B), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                val fontFamilies = listOf("Cinzel", "Roboto", "Serif", "SansSerif", "Monospace")
                val familyRows = remember { fontFamilies.chunked(3) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    familyRows.forEach { rowFamilies ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowFamilies.forEach { family ->
                                val selected = appearance.fontFamily.equals(family, ignoreCase = true)
                                Surface(
                                    onClick = { onAppearanceChanged(applyShadowPolicy(appearance.copy(fontFamily = family))) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Color(0xFF7C3AED) else Color(0xFFFFFDF9),
                                    border = BorderStroke(1.dp, if (selected) Color(0xFF5B21B6) else Color(0xFFCBD5E1)),
                                    modifier = Modifier.weight(1f).height(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = family,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (selected) Color.White else Color(0xFF1E293B),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowFamilies.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Font Size", color = Color(0xFF1E293B), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        Text("${appearance.fontSizeSp.toInt()} sp", color = Color(0xFF5B21B6), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                    }
                    Slider(
                        value = appearance.fontSizeSp,
                        onValueChange = { onAppearanceChanged(applyShadowPolicy(appearance.copy(fontSizeSp = it))) },
                        valueRange = 10f..24f,
                        modifier = Modifier.height(30.dp)
                    )
                }

                Text("Font Weight", color = Color(0xFF1E293B), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("NORMAL", "MEDIUM", "BOLD", "BLACK").forEach { weight ->
                        val selected = appearance.fontWeight.equals(weight, ignoreCase = true)
                        Surface(
                            onClick = {
                                onAppearanceChanged(
                                    applyShadowPolicy(
                                        appearance.copy(
                                            fontWeight = weight,
                                            isBold = weight == "BOLD" || weight == "BLACK"
                                        )
                                    )
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) Color(0xFF0D9488) else Color(0xFFFFFDF9),
                            border = BorderStroke(1.dp, if (selected) Color(0xFF0F766E) else Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = weight.lowercase().replaceFirstChar { it.uppercase() },
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (selected) Color.White else Color(0xFF1E293B),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text("Bold", color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = appearance.isBold, onCheckedChange = {
                            onAppearanceChanged(applyShadowPolicy(appearance.copy(isBold = it, fontWeight = if (it) "BOLD" else "NORMAL")))
                        })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text("Italic", color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = appearance.isItalic, onCheckedChange = {
                            onAppearanceChanged(applyShadowPolicy(appearance.copy(isItalic = it)))
                        })
                    }
                }

                Text("Text Alignment", color = Color(0xFF1E293B), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("START", "CENTER", "END").forEach { alignment ->
                        val selected = appearance.textAlignment.equals(alignment, ignoreCase = true)
                        Surface(
                            onClick = { onAppearanceChanged(applyShadowPolicy(appearance.copy(textAlignment = alignment, titlePosition = alignment))) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) Color(0xFFD97706) else Color(0xFFFFFDF9),
                            border = BorderStroke(1.dp, if (selected) Color(0xFFB45309) else Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = alignment.lowercase().replaceFirstChar { it.uppercase() },
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (selected) Color.White else Color(0xFF1E293B),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Letter Spacing", color = Color(0xFF1E293B), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        Text("${"%.1f".format(appearance.letterSpacingSp)} sp", color = Color(0xFF5B21B6), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                    }
                    Slider(
                        value = appearance.letterSpacingSp,
                        onValueChange = { onAppearanceChanged(applyShadowPolicy(appearance.copy(letterSpacingSp = it))) },
                        valueRange = 0f..3f,
                        modifier = Modifier.height(30.dp)
                    )
                }

                HorizontalDivider(color = Color(0xFFDDD6FE))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Enable Title Badge Background", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        Text("Pick badge fill shade in the Colour Grid above", color = Color(0xFF64748B), fontSize = 10.5.sp, maxLines = 1)
                    }
                    Switch(
                        checked = appearance.titleBackgroundEnabled,
                        onCheckedChange = {
                            onAppearanceChanged(applyShadowPolicy(appearance.copy(titleBackgroundEnabled = it)))
                            if (it) activeTarget = CardColorTarget.TITLE_BG
                        }
                    )
                }

                if (appearance.titleBackgroundEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Badge Opacity: ${(appearance.titleBackgroundOpacity * 100).toInt()}%", color = Color(0xFF1E293B), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = appearance.titleBackgroundOpacity,
                            onValueChange = { onAppearanceChanged(applyShadowPolicy(appearance.copy(titleBackgroundOpacity = it))) },
                            valueRange = 0f..1f,
                            modifier = Modifier.height(30.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Badge Corner Radius: ${appearance.titleCornerRadiusDp} dp", color = Color(0xFF1E293B), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = appearance.titleCornerRadiusDp.toFloat(),
                            onValueChange = { onAppearanceChanged(applyShadowPolicy(appearance.copy(titleCornerRadiusDp = it.toInt()))) },
                            valueRange = 0f..24f,
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
        }

        // 4. Optional Shadow Styling Card — STRICTLY for Subjects, Units & Topics (NEVER Sets or Subtopics)
        if (allowShadows) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF5F5)), // Soft Blush/Peach
                border = BorderStroke(1.2.dp, Color(0xFFFECDD3)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "$categoryLabel Title & Backdrop Shadow",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        color = Color(0xFF0F172A)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Enable Text Shadow", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            Text("Subtle depth behind $categoryLabel title text", color = Color(0xFF64748B), fontSize = 10.5.sp, maxLines = 1)
                        }
                        Switch(
                            checked = appearance.shadowEnabled,
                            onCheckedChange = { onAppearanceChanged(appearance.copy(shadowEnabled = it)) },
                            modifier = Modifier.testTag("card_studio_text_shadow_switch")
                        )
                    }

                    if (appearance.shadowEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Text Shadow Opacity", color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                Text("${(appearance.shadowOpacity * 100).toInt()}%", color = Color(0xFFBE123C), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                            }
                            Slider(
                                value = appearance.shadowOpacity,
                                onValueChange = { onAppearanceChanged(appearance.copy(shadowOpacity = it)) },
                                valueRange = 0f..1f,
                                modifier = Modifier.height(30.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Text Shadow Blur", color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                Text("${appearance.shadowBlurDp} dp", color = Color(0xFFBE123C), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                            }
                            Slider(
                                value = appearance.shadowBlurDp.toFloat(),
                                onValueChange = { onAppearanceChanged(appearance.copy(shadowBlurDp = it.toInt())) },
                                valueRange = 0f..16f,
                                modifier = Modifier.height(30.dp)
                            )
                        }
                    }

                    if (appearance.titleBackgroundEnabled) {
                        HorizontalDivider(color = Color(0xFFFECDD3))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Title Backdrop Shadow", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                Text("Soft elevation glow behind title badge", color = Color(0xFF64748B), fontSize = 10.5.sp, maxLines = 1)
                            }
                            Switch(
                                checked = appearance.titleBackgroundShadowEnabled,
                                onCheckedChange = { onAppearanceChanged(appearance.copy(titleBackgroundShadowEnabled = it)) },
                                modifier = Modifier.testTag("card_studio_backdrop_shadow_switch")
                            )
                        }

                        if (appearance.titleBackgroundShadowEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Backdrop Shadow Intensity", color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                    Text("${(appearance.titleBackgroundShadowIntensity * 100).toInt()}%", color = Color(0xFFBE123C), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                                }
                                Slider(
                                    value = appearance.titleBackgroundShadowIntensity,
                                    onValueChange = { onAppearanceChanged(appearance.copy(titleBackgroundShadowIntensity = it)) },
                                    valueRange = 0f..1f,
                                    modifier = Modifier.height(30.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Backdrop Shadow Blur", color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                    Text("${appearance.titleBackgroundShadowBlurDp} dp", color = Color(0xFFBE123C), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                                }
                                Slider(
                                    value = appearance.titleBackgroundShadowBlurDp.toFloat(),
                                    onValueChange = { onAppearanceChanged(appearance.copy(titleBackgroundShadowBlurDp = it.toInt())) },
                                    valueRange = 0f..16f,
                                    modifier = Modifier.height(30.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDesignStudioScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {}
) {
    EnsureVisibleStatusBar()
    BackHandler { onBack() }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val categories = remember { listOf("sets", "subtopics") }
    var category by remember { mutableStateOf("sets") }
    var isPreviewHighlighted by remember { mutableStateOf(false) }

    val adminTheme = com.example.data.SampleData.getDynamicThemeConfigForApp(includePersonalOverrides = false)
    val effectiveTheme = com.example.data.SampleData.getDynamicThemeConfigForApp(includePersonalOverrides = true)
    val adminBorders = com.example.data.SampleData.getCardBorderConfigForApp()
    val themeRevision by UserPersonalSettingsManager.themeRevision
    val overrideRevision by UserPersonalSettingsManager.overrideRevision
    val effectiveThemeColors = DynamicThemeColorField.entries.map { it.read(effectiveTheme) }
    var themeConfig by remember {
        mutableStateOf(com.example.data.SampleData.getDynamicThemeConfigForApp(includePersonalOverrides = true))
    }
    var editedThemeFields by remember { mutableStateOf(emptySet<DynamicThemeColorField>()) }

    LaunchedEffect(effectiveThemeColors, themeRevision, overrideRevision) {
        if (editedThemeFields.isEmpty()) {
            themeConfig = com.example.data.SampleData.getDynamicThemeConfigForApp(includePersonalOverrides = true)
        }
    }

    val activeCategoryOverrideState = remember(category, overrideRevision, themeRevision) {
        val cardState = UserPersonalSettingsManager.getCardDesignOverrideState(context, category)
        val themeGroupState = when (category) {
            "sets" -> UserPersonalSettingsManager.getThemeColorGroupOverrideState(context, "Sets Cards")
            else -> UserPersonalSettingsManager.getThemeColorGroupOverrideState(context, "Subtopics Cards")
        }
        if (cardState.isUserCustom || themeGroupState.isUserCustom) {
            com.example.util.PreferenceOverrideState.USER_CUSTOM
        } else {
            com.example.util.PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun adminDesign(forCategory: String): CardTypeAppearanceConfig = when (forCategory) {
        "sets" -> CardTypeAppearanceConfig(
            cardBackgroundColorHex = adminTheme.setsBgColorHex,
            borderColorHex = adminTheme.setsBorderColorHex,
            borderThicknessDp = adminBorders.otherBorderWidthDp.toFloat(),
            cardCornerRadiusDp = adminBorders.cornerRadiusDp,
            fontColorHex = adminTheme.setsTextColorHex,
            useCardGradient = false,
            shadowEnabled = false,
            titleBackgroundShadowEnabled = false
        )
        else -> CardTypeAppearanceConfig(
            cardBackgroundColorHex = adminTheme.subtopicsBgColorHex,
            borderColorHex = adminTheme.subtopicsBorderColorHex,
            borderThicknessDp = adminBorders.otherBorderWidthDp.toFloat(),
            cardCornerRadiusDp = adminBorders.cornerRadiusDp,
            fontColorHex = adminTheme.subtopicsTitleColorHex,
            useCardGradient = false,
            shadowEnabled = false,
            titleBackgroundShadowEnabled = false
        )
    }

    var design by remember(category) {
        mutableStateOf(
            UserPersonalSettingsManager.getCardDesign(context, category)
                ?: adminDesign(category)
        )
    }

    LaunchedEffect(category, adminTheme, adminBorders, overrideRevision) {
        design = UserPersonalSettingsManager.getCardDesign(context, category)
            ?: adminDesign(category)
    }

    fun triggerCardPreview(scrollToTop: Boolean = true) {
        isPreviewHighlighted = true
        if (scrollToTop) {
            coroutineScope.launch {
                listState.animateScrollToItem(0)
            }
        }
        Toast.makeText(
            context,
            "Previewing ${cardCategoryDisplayName(category)} Card design — tap Apply to save!",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun applyAllCardAndThemeChanges() {
        val categoryLabel = cardCategoryDisplayName(category)
        val activeGroup = if (category == "sets") "Sets Cards" else "Subtopics Cards"
        val activeGroupFields = DynamicThemeColorField.entries.filter { it.group == activeGroup }
        val editedActiveGroup = editedThemeFields.filter { it.group == activeGroup }.toSet()
        val fieldsToPersist = if (editedActiveGroup.isNotEmpty()) editedActiveGroup else activeGroupFields.toSet()
        UserPersonalSettingsManager.setPersonalThemeColors(
            context,
            fieldsToPersist.associateWith { it.read(themeConfig) }
        )
        editedThemeFields = editedThemeFields - fieldsToPersist
        UserPersonalSettingsManager.saveCardDesign(
            context,
            category,
            design.copy(shadowEnabled = false, titleBackgroundShadowEnabled = false)
        )
        isPreviewHighlighted = false
        Toast.makeText(
            context,
            "Saved My Custom Settings for $categoryLabel!",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun resetCardAndThemeToDefaults() {
        val categoryLabel = cardCategoryDisplayName(category)
        when (category) {
            "sets" -> {
                UserPersonalSettingsManager.resetPersonalThemeColorsForGroup(context, "Sets Cards")
                UserPersonalSettingsManager.resetCardDesign(context, "sets")
                editedThemeFields = editedThemeFields.filterNot { it.group == "Sets Cards" }.toSet()
            }
            else -> {
                UserPersonalSettingsManager.resetPersonalThemeColorsForGroup(context, "Subtopics Cards")
                UserPersonalSettingsManager.resetCardDesign(context, "subtopics")
                editedThemeFields = editedThemeFields.filterNot { it.group == "Subtopics Cards" }.toSet()
            }
        }
        themeConfig = com.example.data.SampleData.getDynamicThemeConfigForApp(includePersonalOverrides = true)
        design = adminDesign(category)
        isPreviewHighlighted = false
        Toast.makeText(
            context,
            "Reset $categoryLabel to Admin Default",
            Toast.LENGTH_SHORT
        ).show()
    }

    val categoryDisplay = cardCategoryDisplayName(category)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            val cardsTheme = com.example.ui.components.PremiumHeaderThemes.CardsAppearanceStudio
            com.example.ui.components.PremiumPastelHeaderSurface(
                theme = cardsTheme,
                modifier = Modifier.testTag("cards_appearance_top_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        UnifiedTopLeftNavButtons(
                            onBack = onBack,
                            onNavigateToHome = onNavigateToHome,
                            backBgColor = cardsTheme.buttonBgColor,
                            backBorderColor = cardsTheme.buttonBorderColor,
                            backTintColor = cardsTheme.inkColor,
                            homeBgColor = cardsTheme.buttonBgColor,
                            homeBorderColor = cardsTheme.buttonBorderColor,
                            homeTintColor = cardsTheme.accentColor
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cards & Theme Appearance",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.5.sp,
                                color = cardsTheme.inkColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Sets & Subtopics Card Studio",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = cardsTheme.subtitleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEDE9FE),
                        border = BorderStroke(1.dp, Color(0xFFC4B5FD))
                    ) {
                        Text(
                            text = categoryDisplay,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF5B21B6),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color(0xFFFFFBF7),
                border = BorderStroke(1.dp, Color(0xFFE8DFD2)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { triggerCardPreview(scrollToTop = true) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.4.dp, Color(0xFF7C3AED)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFF5F3FF),
                            contentColor = Color(0xFF5B21B6)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("card_studio_bottom_preview_btn")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Preview",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = { applyAllCardAndThemeChanges() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0D9488),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("card_studio_bottom_apply_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Apply",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Surface(
                        onClick = { resetCardAndThemeToDefaults() },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("card_studio_bottom_reset_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = "Reset",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                color = Color(0xFF334155),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        },
        containerColor = Color(0xFFFBF8F3)
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Top Compact Category Switcher + Override Status + Live Preview Stage + Preview & Apply Bar
            item {
                val badgeBgHex = when (category) {
                    "sets" -> themeConfig.setsBadgeBgColorHex
                    "subtopics" -> themeConfig.subtopicsStatusBadgeColorHex
                    else -> design.borderColorHex
                }
                val progressTrackHex = themeConfig.subtopicsProgressBarTrackColorHex
                val progressFillHex = themeConfig.subtopicsProgressBarFillColorHex
                val previewTypographyCategory = if (category == "sets") {
                    com.example.util.FontCustomizationCategory.SETS
                } else {
                    com.example.util.FontCustomizationCategory.SUBTOPICS
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFF8EE),
                    border = BorderStroke(
                        width = if (isPreviewHighlighted) 1.8.dp else 1.2.dp,
                        color = if (isPreviewHighlighted) Color(0xFF7C3AED) else Color(0xFFFDE68A)
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Compact 2-column category switcher for Sets & Subtopics Cards only
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            categories.forEach { type ->
                                val isSelected = category == type
                                val isTypeCustom = remember(type, overrideRevision, themeRevision) {
                                    val cCustom = UserPersonalSettingsManager.getCardDesignOverrideState(context, type).isUserCustom
                                    val tCustom = when (type) {
                                        "sets" -> UserPersonalSettingsManager.getThemeColorGroupOverrideState(context, "Sets Cards").isUserCustom
                                        else -> UserPersonalSettingsManager.getThemeColorGroupOverrideState(context, "Subtopics Cards").isUserCustom
                                    }
                                    cCustom || tCustom
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) Color(0xFF7C3AED) else Color(0xFFEDE9FE),
                                    border = BorderStroke(1.2.dp, if (isSelected) Color(0xFF5B21B6) else Color(0xFFDDD6FE)),
                                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .testTag("card_studio_cat_$type")
                                        .clickable { category = type }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (isTypeCustom) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color(0xFFFDE68A) else Color(0xFFD97706))
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = "${cardCategoryDisplayName(type)} Cards",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.5.sp,
                                            color = if (isSelected) Color.White else Color(0xFF334155),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        // Explicit Override Status & Reset to Admin Default bar for active category
                        com.example.ui.components.PreferenceOverrideStatusBar(
                            categoryLabel = "$categoryDisplay Card",
                            state = activeCategoryOverrideState,
                            onResetToAdminDefault = { resetCardAndThemeToDefaults() },
                            resetTestTag = "card_studio_reset_admin_default_btn"
                        )

                        // Compact Live Preview Card Surface
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 110.dp),
                            shape = RoundedCornerShape(design.cardCornerRadiusDp.dp),
                            color = com.example.ui.components.parseAppearanceColor(design.cardBackgroundColorHex, Color(0xFFFEF3C7)),
                            border = BorderStroke(
                                design.borderThicknessDp.dp,
                                com.example.ui.components.parseAppearanceColor(design.borderColorHex, Color(0xFFF59E0B))
                            ),
                            shadowElevation = design.cardElevationDp.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = com.example.model.parseHexColor(badgeBgHex, Color(0xFFF59E0B))
                                    ) {
                                        Text(
                                            text = "LIVE PREVIEW • ${categoryDisplay.uppercase()} CARD",
                                            color = if (com.example.model.parseHexColor(badgeBgHex, Color(0xFFF59E0B)).isDark()) Color.White else Color(0xFF0F172A),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = design.cardBackgroundColorHex.uppercase(),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = com.example.ui.components.parseAppearanceColor(design.fontColorHex, Color(0xFF0F172A)).copy(alpha = 0.8f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                com.example.ui.components.CardTitleBadge(
                                    text = "$categoryDisplay Card Live Preview",
                                    subtitle = "Plain colour grid & crisp shadow-free typography preview",
                                    appearance = design.copy(shadowEnabled = false, titleBackgroundShadowEnabled = false),
                                    typographyCategory = previewTypographyCategory,
                                    allowTextShadow = false
                                )

                                // Compact progress track & fill preview bar
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(com.example.model.parseHexColor(progressTrackHex, Color(0xFFFFFDF5)))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.68f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(com.example.model.parseHexColor(progressFillHex, Color(0xFF2E7D32)))
                                    )
                                }
                            }
                        }

                        // Side-by-Side Preview & Apply Buttons directly under Live Preview
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { triggerCardPreview(scrollToTop = false) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.3.dp, Color(0xFF7C3AED)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0xFFF5F3FF),
                                    contentColor = Color(0xFF5B21B6)
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("card_studio_top_preview_btn")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Preview",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = { applyAllCardAndThemeChanges() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0D9488),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("card_studio_top_apply_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Apply",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 2. Compact 2-Column Theme Elements Colour Grid Section (Sets & Subtopics only)
            item {
                SetsSubtopicsThemeColorGridSection(
                    activeCategory = category,
                    config = themeConfig,
                    onConfigChanged = { updated ->
                        val changedFields = DynamicThemeColorField.entries.filter {
                            it.read(themeConfig) != it.read(updated)
                        }
                        editedThemeFields = editedThemeFields + changedFields
                        themeConfig = updated
                        // Sync live preview card design with theme element edits for immediate visual feedback
                        changedFields.forEach { field ->
                            val newHex = field.read(updated)
                            if (category == "sets") {
                                when (field) {
                                    DynamicThemeColorField.SETS_BACKGROUND -> design = design.copy(cardBackgroundColorHex = newHex, useCardGradient = false)
                                    DynamicThemeColorField.SETS_BORDER -> design = design.copy(borderColorHex = newHex)
                                    DynamicThemeColorField.SETS_TEXT -> design = design.copy(fontColorHex = newHex)
                                    else -> {}
                                }
                            } else {
                                when (field) {
                                    DynamicThemeColorField.SUBTOPICS_BACKGROUND -> design = design.copy(cardBackgroundColorHex = newHex, useCardGradient = false)
                                    DynamicThemeColorField.SUBTOPICS_BORDER -> design = design.copy(borderColorHex = newHex)
                                    DynamicThemeColorField.SUBTOPICS_TITLE -> design = design.copy(fontColorHex = newHex)
                                    else -> {}
                                }
                            }
                        }
                    },
                    onPreviewClicked = { triggerCardPreview(scrollToTop = true) },
                    onApplyClicked = { applyAllCardAndThemeChanges() },
                    onResetClicked = { resetCardAndThemeToDefaults() }
                )
            }

            // 3. Compact Card Part Colour Picker, Borders, Corners, Elevation & Typography Editor (Shadow-Free)
            item {
                SetsSubtopicsCardAppearanceGridEditor(
                    categoryLabel = categoryDisplay,
                    appearance = design,
                    allowShadows = false,
                    onAppearanceChanged = { updatedDesign ->
                        val sanitized = updatedDesign.copy(shadowEnabled = false, titleBackgroundShadowEnabled = false)
                        design = sanitized
                        // Keep themeConfig synchronized strictly for Sets / Subtopics
                        if (category == "sets") {
                            themeConfig = themeConfig.copy(
                                setsBgColorHex = sanitized.cardBackgroundColorHex,
                                setsBorderColorHex = sanitized.borderColorHex,
                                setsTextColorHex = sanitized.fontColorHex
                            )
                            editedThemeFields = editedThemeFields + setOf(
                                DynamicThemeColorField.SETS_BACKGROUND,
                                DynamicThemeColorField.SETS_BORDER,
                                DynamicThemeColorField.SETS_TEXT
                            )
                        } else {
                            themeConfig = themeConfig.copy(
                                subtopicsBgColorHex = sanitized.cardBackgroundColorHex,
                                subtopicsBorderColorHex = sanitized.borderColorHex,
                                subtopicsTitleColorHex = sanitized.fontColorHex
                            )
                            editedThemeFields = editedThemeFields + setOf(
                                DynamicThemeColorField.SUBTOPICS_BACKGROUND,
                                DynamicThemeColorField.SUBTOPICS_BORDER,
                                DynamicThemeColorField.SUBTOPICS_TITLE
                            )
                        }
                    }
                )
            }

            // 4. Bottom Compact Preview & Apply Action Card
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFF8EE),
                    border = BorderStroke(1.2.dp, Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { triggerCardPreview(scrollToTop = true) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.3.dp, Color(0xFF7C3AED)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0xFFF5F3FF),
                                    contentColor = Color(0xFF5B21B6)
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Preview $categoryDisplay",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = { applyAllCardAndThemeChanges() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0D9488),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Apply $categoryDisplay",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { resetCardAndThemeToDefaults() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .testTag("card_studio_full_reset_admin_btn")
                        ) {
                            Text(
                                text = "Reset $categoryDisplay Card to Admin Default",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

