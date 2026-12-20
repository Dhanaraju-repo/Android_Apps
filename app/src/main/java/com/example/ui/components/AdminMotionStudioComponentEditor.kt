package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.util.AnimationConfigManager
import kotlin.math.roundToInt

private val CoreFlowTargets = listOf(
    AnimatableTarget.UNIT_CARDS to "Subjects -> Units",
    AnimatableTarget.TOPIC_CARDS to "Units -> Topics",
    AnimatableTarget.SETS_CARDS to "Topics -> Sets",
    AnimatableTarget.SUBTOPIC_CARDS to "Sets -> Subtopics",
    AnimatableTarget.MCQ_QUESTION_CARDS to "MCQ Transitions",
    AnimatableTarget.MCQ_OPTION_CARDS to "Answer Options",
    AnimatableTarget.ANSWER_FEEDBACK to "Answer Feedback",
    AnimatableTarget.BUTTONS_CTAS to "Next / Prev & CTAs",
    AnimatableTarget.NAVIGATION_DRAWER to "Side Navigation",
    AnimatableTarget.LOADING_STATES to "Loading States",
    AnimatableTarget.RESULT_SUMMARY_SCORE to "Result Screens",
    AnimatableTarget.ACCORDION_EXPAND_COLLAPSE to "Accordion Expand",
    AnimatableTarget.SCREEN_NAVIGATION to "Screen Transitions",
    AnimatableTarget.SUBJECT_CARDS to "Subject Cards"
)

@Composable
fun MotionStudioComponentEditorSection(
    workingConfig: AnimationEngineConfig,
    selectedTarget: AnimatableTarget,
    onSelectTarget: (AnimatableTarget) -> Unit,
    onConfigUpdated: (AnimationEngineConfig) -> Unit,
    excludedTargets: Set<AnimatableTarget> = emptySet()
) {
    var showAllTargets by remember { mutableStateOf(false) }
    val allAllowedTargets = remember(excludedTargets) {
        AnimatableTarget.entries.filterNot { it in excludedTargets }
    }
    val effectiveSelectedTarget = if (selectedTarget in excludedTargets) {
        allAllowedTargets.firstOrNull() ?: selectedTarget
    } else {
        selectedTarget
    }
    LaunchedEffect(selectedTarget, excludedTargets) {
        if (selectedTarget in excludedTargets) {
            allAllowedTargets.firstOrNull()?.let { onSelectTarget(it) }
        }
    }
    val activeSpec = workingConfig.componentSpecs[effectiveSelectedTarget.name]
        ?: AnimationPresets.getDefaultSpecForTarget(effectiveSelectedTarget)

    fun updateSpec(transform: (ComponentAnimationSpec) -> ComponentAnimationSpec) {
        val nextSpecs = workingConfig.componentSpecs.toMutableMap()
        nextSpecs[effectiveSelectedTarget.name] = transform(activeSpec)
        onConfigUpdated(
            workingConfig.copy(
                componentSpecs = nextSpecs,
                masterConfig = workingConfig.masterConfig.copy(
                    intensityLevel = AnimationIntensityLevel.CUSTOM
                ),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Component Target (${allAllowedTargets.size} Screens)",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = Color(0xFF2D232E),
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Surface(
                onClick = { showAllTargets = !showAllTargets },
                shape = RoundedCornerShape(8.dp),
                color = if (showAllTargets) Color(0xFF6B4C7B) else Color(0xFFD9F0EC),
                border = BorderStroke(
                    1.dp,
                    if (showAllTargets) Color(0xFF4F355D) else Color(0xFF99D5C9)
                )
            ) {
                Text(
                    text = if (showAllTargets) "Core Screens" else "Check All Screens",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (showAllTargets) Color(0xFFFFFDF9) else Color(0xFF0F766E),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        val visibleTargets = if (showAllTargets) {
            allAllowedTargets.map { it to it.displayName }
        } else {
            CoreFlowTargets.filterNot { (target, _) -> target in excludedTargets }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            visibleTargets.forEachIndexed { idx, (target, shortLabel) ->
                val isSelected = target == selectedTarget
                val unselectedChipBg = when (idx % 5) {
                    0 -> Color(0xFFF6E3E8) // Dusty Rose
                    1 -> Color(0xFFFBE6D4) // Soft Peach
                    2 -> Color(0xFFEDE2EE) // Muted Mauve
                    3 -> Color(0xFFD9F0EC) // Pastel Teal
                    else -> Color(0xFFE2EDE5) // Elegant Sage
                }
                val unselectedChipBorder = when (idx % 5) {
                    0 -> Color(0xFFE2B8C6)
                    1 -> Color(0xFFEEC5A3)
                    2 -> Color(0xFFCDB5D0)
                    3 -> Color(0xFFA7D8CF)
                    else -> Color(0xFFB7D1BE)
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectTarget(target) },
                    label = {
                        Text(
                            text = shortLabel,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = unselectedChipBg,
                        labelColor = Color(0xFF2D232E),
                        selectedContainerColor = Color(0xFF6B4C7B), // Rich Muted Mauve Plum
                        selectedLabelColor = Color(0xFFFFFDF9)
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = unselectedChipBorder,
                        selectedBorderColor = Color(0xFF4F355D),
                        borderWidth = 1.dp,
                        selectedBorderWidth = 1.4.dp
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("motion_target_chip_${target.name}")
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFF3EBF4), // Muted Mauve Silk surface
            border = BorderStroke(1.2.dp, Color(0xFFD9C3DC)),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8E8EE), // Dusty Rose header card inside editor
                    border = BorderStroke(1.dp, Color(0xFFE5BFD0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = selectedTarget.displayName,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF3A1D2E),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (activeSpec.enabled) Color(0xFFD9F0EC) else Color(0xFFEDE2EE),
                                    border = BorderStroke(
                                        1.dp,
                                        if (activeSpec.enabled) Color(0xFF99D5C9) else Color(0xFFCDB5D0)
                                    )
                                ) {
                                    Text(
                                        text = if (activeSpec.enabled) "Active" else "Off",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (activeSpec.enabled) Color(0xFF0F766E) else Color(0xFF5A3E5C),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = selectedTarget.description,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF634154),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFD9F0EC), // Pastel Teal reset button pill
                                border = BorderStroke(1.dp, Color(0xFF99D5C9)),
                                modifier = Modifier.size(34.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        onConfigUpdated(
                                            AnimationConfigManager.resetComponentToDefault(workingConfig, selectedTarget)
                                        )
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Reset target to default",
                                        tint = Color(0xFF0F766E),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Switch(
                                checked = activeSpec.enabled,
                                onCheckedChange = { enabled -> updateSpec { it.copy(enabled = enabled) } },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFFFFFDF9),
                                    checkedTrackColor = Color(0xFF0F766E),
                                    uncheckedThumbColor = Color(0xFF6D5A68),
                                    uncheckedTrackColor = Color(0xFFE5D4E0),
                                    uncheckedBorderColor = Color(0xFFBFA6B8)
                                )
                            )
                        }
                    }
                }

                // Style Dropdowns (2 columns)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioEnumDropdown(
                        label = "Entrance Style",
                        selectedLabel = activeSpec.entranceType.displayName,
                        options = EntranceAnimationType.entries,
                        optionLabel = { it.displayName },
                        onSelected = { type -> updateSpec { it.copy(entranceType = type) } },
                        containerColor = Color(0xFFF9EFE4), // Warm Champagne
                        borderColor = Color(0xFFE2C9AE),
                        modifier = Modifier.weight(1f)
                    )
                    StudioEnumDropdown(
                        label = "Exit Style",
                        selectedLabel = activeSpec.exitType.displayName,
                        options = ExitAnimationType.entries,
                        optionLabel = { it.displayName },
                        onSelected = { type -> updateSpec { it.copy(exitType = type) } },
                        containerColor = Color(0xFFFBE8DC), // Soft Peach
                        borderColor = Color(0xFFE9C2AA),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioEnumDropdown(
                        label = "Interaction",
                        selectedLabel = activeSpec.interactionType.displayName,
                        options = CardInteractionAnimationType.entries,
                        optionLabel = { it.displayName },
                        onSelected = { type -> updateSpec { it.copy(interactionType = type) } },
                        containerColor = Color(0xFFE4EFE7), // Elegant Sage
                        borderColor = Color(0xFFBAD3C1),
                        modifier = Modifier.weight(1f)
                    )
                    StudioEnumDropdown(
                        label = "Hierarchy Motion",
                        selectedLabel = activeSpec.hierarchyType.displayName,
                        options = HierarchyDrillDownAnimationType.entries,
                        optionLabel = { it.displayName },
                        onSelected = { type -> updateSpec { it.copy(hierarchyType = type) } },
                        containerColor = Color(0xFFDDF1ED), // Pastel Teal
                        borderColor = Color(0xFFA6D8CE),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioEnumDropdown(
                        label = "Easing Curve",
                        selectedLabel = activeSpec.easingCurve.displayName,
                        options = AnimationEasingCurve.entries,
                        optionLabel = { it.displayName },
                        onSelected = { curve -> updateSpec { it.copy(easingCurve = curve) } },
                        containerColor = Color(0xFFF7E5EC), // Dusty Rose
                        borderColor = Color(0xFFE2BAC9),
                        modifier = Modifier.weight(1f)
                    )
                    StudioEnumDropdown(
                        label = "Direction",
                        selectedLabel = activeSpec.direction.displayName,
                        options = AnimationDirection.entries,
                        optionLabel = { it.displayName },
                        onSelected = { dir -> updateSpec { it.copy(direction = dir) } },
                        containerColor = Color(0xFFEEE3F0), // Muted Mauve
                        borderColor = Color(0xFFD1B9D6),
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = Color(0xFFD9C3DC), thickness = 1.dp)

                // Timing & Physics Sliders inside a compact Warm Champagne sub-panel
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8F1E7), // Warm Ivory-Champagne blend
                    border = BorderStroke(1.dp, Color(0xFFE4D3BC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Timing, Physics & Spatial Motion",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = Color(0xFF4A354B),
                            maxLines = 1
                        )
                        StudioMetricSlider(
                            label = "Duration",
                            valueText = "${activeSpec.durationMs} ms",
                            value = activeSpec.durationMs.toFloat(),
                            valueRange = 50f..1500f,
                            onValueChange = { v -> updateSpec { it.copy(durationMs = v.roundToInt()) } }
                        )
                        StudioMetricSlider(
                            label = "Exit Duration",
                            valueText = "${activeSpec.exitDurationMs} ms",
                            value = activeSpec.exitDurationMs.toFloat(),
                            valueRange = 50f..1000f,
                            onValueChange = { v -> updateSpec { it.copy(exitDurationMs = v.roundToInt()) } }
                        )
                        StudioMetricSlider(
                            label = "Start Delay",
                            valueText = "${activeSpec.startDelayMs} ms",
                            value = activeSpec.startDelayMs.toFloat(),
                            valueRange = 0f..500f,
                            onValueChange = { v -> updateSpec { it.copy(startDelayMs = v.roundToInt()) } }
                        )
                        StudioMetricSlider(
                            label = "Stagger Timing",
                            valueText = "${activeSpec.staggerDelayMs} ms (${activeSpec.maxStaggerItems} items)",
                            value = activeSpec.staggerDelayMs.toFloat(),
                            valueRange = 0f..250f,
                            onValueChange = { v -> updateSpec { it.copy(staggerDelayMs = v.roundToInt()) } }
                        )
                        StudioMetricSlider(
                            label = "Max Stagger Items",
                            valueText = "${activeSpec.maxStaggerItems} items",
                            value = activeSpec.maxStaggerItems.toFloat(),
                            valueRange = 1f..20f,
                            onValueChange = { v -> updateSpec { it.copy(maxStaggerItems = v.roundToInt().coerceIn(1, 24)) } }
                        )
                        StudioMetricSlider(
                            label = "Spring Stiffness",
                            valueText = "${activeSpec.stiffness.roundToInt()}",
                            value = activeSpec.stiffness,
                            valueRange = 80f..2000f,
                            onValueChange = { v -> updateSpec { it.copy(stiffness = v) } }
                        )
                        StudioMetricSlider(
                            label = "Spring Damping Ratio",
                            valueText = String.format("%.2f", activeSpec.dampingRatio),
                            value = activeSpec.dampingRatio,
                            valueRange = 0.25f..1.0f,
                            onValueChange = { v -> updateSpec { it.copy(dampingRatio = v) } }
                        )
                        StudioMetricSlider(
                            label = "Entrance Scale",
                            valueText = String.format("%.2fx", activeSpec.initialScale),
                            value = activeSpec.initialScale,
                            valueRange = 0.65f..1.15f,
                            onValueChange = { v -> updateSpec { it.copy(initialScale = v) } }
                        )
                        StudioMetricSlider(
                            label = "Press Scale",
                            valueText = String.format("%.2fx", activeSpec.pressScale),
                            value = activeSpec.pressScale,
                            valueRange = 0.85f..1.05f,
                            onValueChange = { v -> updateSpec { it.copy(pressScale = v) } }
                        )
                        StudioMetricSlider(
                            label = "Translation Distance",
                            valueText = "${activeSpec.translationDistanceDp.roundToInt()} dp",
                            value = activeSpec.translationDistanceDp,
                            valueRange = 0f..72f,
                            onValueChange = { v -> updateSpec { it.copy(translationDistanceDp = v) } }
                        )
                        StudioMetricSlider(
                            label = "Rotation Angle",
                            valueText = "${activeSpec.rotationDegrees.roundToInt()}°",
                            value = activeSpec.rotationDegrees,
                            valueRange = 0f..90f,
                            onValueChange = { v -> updateSpec { it.copy(rotationDegrees = v) } }
                        )
                        StudioMetricSlider(
                            label = "Initial Opacity",
                            valueText = "${(activeSpec.initialAlpha * 100).roundToInt()}%",
                            value = activeSpec.initialAlpha,
                            valueRange = 0f..1f,
                            onValueChange = { v -> updateSpec { it.copy(initialAlpha = v) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudioMetricSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF2D232E),
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFFD9F0EC), // Pastel Teal pill badge
                border = BorderStroke(1.dp, Color(0xFFA6D8CE))
            ) {
                Text(
                    text = valueText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F766E),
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
            modifier = Modifier.height(32.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF6B4C7B),
                activeTrackColor = Color(0xFF8E5B7D),
                inactiveTrackColor = Color(0xFFE2D3C5)
            )
        )
    }
}

@Composable
fun <T> StudioEnumDropdown(
    label: String,
    selectedLabel: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color(0xFFF6ECE0), // Warm Champagne default
    borderColor: Color = Color(0xFFDCC6AE)
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 0.5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF6A5564),
                        maxLines = 1,
                        softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedLabel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF261C28),
                        maxLines = 1,
                        softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = label,
                    tint = Color(0xFF5A3E5C),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color(0xFFF6EFE6) // Warm Champagne menu background
        ) {
            options.forEach { item ->
                val isCurrent = optionLabel(item) == selectedLabel
                DropdownMenuItem(
                    text = {
                        Text(
                            text = optionLabel(item),
                            fontSize = 12.sp,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isCurrent) Color(0xFF6B4C7B) else Color(0xFF2D232E),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    onClick = {
                        onSelected(item)
                        expanded = false
                    }
                )
            }
        }
    }
}
