package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.CustomMockTestSection
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.Question
import com.example.model.Subject
import com.example.util.MockTestEngine
import java.util.Locale

internal data class MockGenTone(
    val fill: Color,
    val selectedFill: Color,
    val border: Color,
    val accent: Color,
    val ink: Color = Color(0xFF1F2421)
)

internal object MockGenPalette {
    // Warm luxury plain canvas & top bar (never plain white, never dark)
    val ScreenCanvas = Color(0xFFF6EFE5)
    val TopBarSurface = Color(0xFFEFE3D3)
    val TopBarBorder = Color(0xFFD9C3A5)
    val DialogSurface = Color(0xFFF8F0E5)
    val InputSurface = Color(0xFFFDF7EF)

    // Ink & neutral hierarchy (high contrast on all pastel shades)
    val InkPrimary = Color(0xFF1F2421)
    val InkSecondary = Color(0xFF47504A)
    val InkMuted = Color(0xFF5D665F)

    // Primary rich jewel accents (used for active indicators & primary CTAs)
    val AccentEmerald = Color(0xFF0E624E)
    val AccentTeal = Color(0xFF0F6B6E)
    val AccentPlum = Color(0xFF6B3F8A)
    val AccentRose = Color(0xFF9F2B56)
    val AccentAmber = Color(0xFF9A5B13)
    val AccentCoral = Color(0xFFB54337)

    // Distinct card tones (each section/option card gets a unique premium plain shade)
    val Champagne = MockGenTone(
        fill = Color(0xFFF5E6C8),
        selectedFill = Color(0xFFEDD6A8),
        border = Color(0xFFC9A050),
        accent = Color(0xFF7D540C)
    )
    val Sage = MockGenTone(
        fill = Color(0xFFDCEEE3),
        selectedFill = Color(0xFFC8E4D3),
        border = Color(0xFF5C9C79),
        accent = Color(0xFF15563B)
    )
    val Peach = MockGenTone(
        fill = Color(0xFFFCE2CE),
        selectedFill = Color(0xFFF7CEB0),
        border = Color(0xFFD68454),
        accent = Color(0xFF8C3912)
    )
    val BlushPink = MockGenTone(
        fill = Color(0xFFFADEE7),
        selectedFill = Color(0xFFF4C5D4),
        border = Color(0xFFCE6A8A),
        accent = Color(0xFF881B45)
    )
    val Lavender = MockGenTone(
        fill = Color(0xFFE9E0F7),
        selectedFill = Color(0xFFD8C8F2),
        border = Color(0xFF9A7ECB),
        accent = Color(0xFF4E2A84)
    )
    val MutedTeal = MockGenTone(
        fill = Color(0xFFD6ECEB),
        selectedFill = Color(0xFFBEE0DE),
        border = Color(0xFF549B97),
        accent = Color(0xFF115553)
    )
    val Coral = MockGenTone(
        fill = Color(0xFFFADDD6),
        selectedFill = Color(0xFFF4C5BA),
        border = Color(0xFFD57666),
        accent = Color(0xFF922B21)
    )
    val AlmondCream = MockGenTone(
        fill = Color(0xFFF3E6D6),
        selectedFill = Color(0xFFE9D5BC),
        border = Color(0xFFC7AD8D),
        accent = Color(0xFF6B4E2E)
    )

    val SectionCardCycle = listOf(
        BlushPink,
        Peach,
        MutedTeal,
        Champagne,
        Coral,
        Sage,
        Lavender
    )

    val SubjectCardCycle = listOf(
        Peach,
        Sage,
        Lavender,
        Champagne,
        BlushPink,
        MutedTeal,
        Coral
    )

    val ChipUnselected = Color(0xFFFDF5EA)
    val ChipBorder = Color(0xFFCDB9A0)
}

private enum class CustomSourceTab(val label: String) {
    SUBJECTS("Subjects"),
    UNITS("Units"),
    TOPICS("Topics"),
    CURRENT_AFFAIRS("Current Affairs")
}

private fun CustomMockTestSection.hasAnyConfiguredSource(): Boolean =
    entireSubjectIds.isNotEmpty() ||
        unitIds.isNotEmpty() ||
        topicIds.isNotEmpty() ||
        currentAffairsSelectedAll ||
        currentAffairsMonths.isNotEmpty()

private fun CustomMockTestSection.withSyncedSubjectIds(allSubjects: List<Subject>): CustomMockTestSection {
    val subjectsFromUnits = allSubjects.filter { subj ->
        subj.units.any { it.id in unitIds }
    }.map { it.id }
    val subjectsFromTopics = allSubjects.filter { subj ->
        subj.units.any { u -> u.topics.any { it.id in topicIds } }
    }.map { it.id }
    val mergedSubjects = (entireSubjectIds + subjectsFromUnits + subjectsFromTopics).distinct()
    return copy(subjectIds = mergedSubjects)
}

@Composable
internal fun CustomSectionsStudioPanel(
    stepNumber: Int,
    appId: String,
    customSectionsEnabled: Boolean,
    customSections: List<CustomMockTestSection>,
    eligibleSubjects: List<Subject>,
    currentAffairsMonths: List<MonthlyCurrentAffairsModel>,
    allQuestions: List<Question>,
    validationResult: MockTestEngine.CustomSectionsValidationResult,
    onToggleCustomSections: (Boolean) -> Unit,
    onOpenAddDialog: (presetName: String) -> Unit,
    onOpenEditDialog: (index: Int, section: CustomMockTestSection) -> Unit,
    onUpdateSection: (index: Int, updated: CustomMockTestSection) -> Unit,
    onMoveSection: (fromIndex: Int, toIndex: Int) -> Unit,
    onDeleteSection: (index: Int) -> Unit
) {
    val tone = MockGenPalette.Lavender
    val totalQuestions = customSections.sumOf { it.requestedQuestions.coerceAtLeast(0) }
    val totalDuration = customSections.sumOf { it.durationMinutes.coerceAtLeast(0) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$stepNumber. Custom Sections Creation",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MockGenPalette.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (customSectionsEnabled) tone.accent else MockGenPalette.ChipUnselected,
                border = BorderStroke(1.dp, if (customSectionsEnabled) tone.accent else tone.border)
            ) {
                Text(
                    text = if (customSectionsEnabled) {
                        "${customSections.size} / ${MockTestEngine.MAX_SECTIONS_LIMIT} Active"
                    } else {
                        "Optional"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (customSectionsEnabled) Color.White else tone.accent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = tone.fill),
            border = BorderStroke(
                width = if (customSectionsEnabled) 1.5.dp else 1.dp,
                color = if (customSectionsEnabled) tone.accent else tone.border
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .testTag("custom_sections_studio_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { onToggleCustomSections(!customSectionsEnabled) },
                    shape = RoundedCornerShape(11.dp),
                    color = if (customSectionsEnabled) tone.selectedFill else MockGenPalette.ChipUnselected,
                    border = BorderStroke(1.dp, if (customSectionsEnabled) tone.accent else tone.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_sections_mode_toggle_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(tone.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DashboardCustomize,
                                contentDescription = null,
                                tint = tone.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable Custom Sections Mode",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = MockGenPalette.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (customSectionsEnabled) {
                                    "Pick Subjects, Units, Topics & Current Affairs inside each section below."
                                } else {
                                    "Create independent sections (Arithmetic, Reasoning, etc.) with own sources."
                                },
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = MockGenPalette.InkSecondary
                            )
                        }
                        Switch(
                            checked = customSectionsEnabled,
                            onCheckedChange = onToggleCustomSections,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = tone.accent,
                                uncheckedThumbColor = tone.accent,
                                uncheckedTrackColor = tone.fill,
                                uncheckedBorderColor = tone.border
                            ),
                            modifier = Modifier.testTag("custom_sections_mode_switch")
                        )
                    }
                }

                AnimatedVisibility(visible = customSectionsEnabled) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (customSections.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MockGenPalette.Sage.fill,
                                border = BorderStroke(1.dp, MockGenPalette.Sage.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${customSections.size} Sections • $totalQuestions Qs • $totalDuration Min",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MockGenPalette.Sage.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (validationResult.isValid) MockGenPalette.AccentEmerald else MockGenPalette.AccentAmber
                                    ) {
                                        Text(
                                            text = "${validationResult.totalAvailable} Pool Qs",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Quick-Add Popular Sections:",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tone.accent
                                )
                                val presets = listOf(
                                    "Arithmetic" to MockGenPalette.Peach,
                                    "Reasoning" to MockGenPalette.BlushPink,
                                    "General Studies" to MockGenPalette.MutedTeal,
                                    "Current Affairs" to MockGenPalette.Champagne
                                )
                                presets.chunked(2).forEach { rowPresets ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowPresets.forEach { (presetName, chipTone) ->
                                            Surface(
                                                onClick = { onOpenAddDialog(presetName) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = chipTone.fill,
                                                border = BorderStroke(1.dp, chipTone.border),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.AddCircleOutline,
                                                        contentDescription = null,
                                                        tint = chipTone.accent,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = presetName,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MockGenPalette.InkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        customSections.forEachIndexed { index, section ->
                            val sectionTone = MockGenPalette.SectionCardCycle[index % MockGenPalette.SectionCardCycle.size]
                            val availableUnique = validationResult.allocations.getOrNull(index)?.available ?: 0
                            val sectionIssue = validationResult.issues.firstOrNull { it.sectionId == section.id }?.detailMessage

                            CustomSectionCardWithSources(
                                index = index,
                                totalCount = customSections.size,
                                appId = appId,
                                section = section,
                                tone = sectionTone,
                                eligibleSubjects = eligibleSubjects,
                                currentAffairsMonths = currentAffairsMonths,
                                allQuestions = allQuestions,
                                availableUnique = availableUnique,
                                validationMessage = sectionIssue,
                                onEditMeta = { onOpenEditDialog(index, section) },
                                onMoveUp = { if (index > 0) onMoveSection(index, index - 1) },
                                onMoveDown = { if (index < customSections.lastIndex) onMoveSection(index, index + 1) },
                                onDelete = { onDeleteSection(index) },
                                onSectionChange = { updated -> onUpdateSection(index, updated) }
                            )
                        }

                        Button(
                            onClick = { onOpenAddDialog("") },
                            enabled = customSections.size < MockTestEngine.MAX_SECTIONS_LIMIT,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tone.accent,
                                contentColor = Color.White,
                                disabledContainerColor = tone.border.copy(alpha = 0.45f),
                                disabledContentColor = MockGenPalette.InkSecondary
                            ),
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("add_custom_section_cta")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (customSections.isEmpty()) "Create Custom Section" else "Add Another Custom Section",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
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
private fun CustomSectionCardWithSources(
    index: Int,
    totalCount: Int,
    appId: String,
    section: CustomMockTestSection,
    tone: MockGenTone,
    eligibleSubjects: List<Subject>,
    currentAffairsMonths: List<MonthlyCurrentAffairsModel>,
    allQuestions: List<Question>,
    availableUnique: Int,
    validationMessage: String?,
    onEditMeta: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onSectionChange: (CustomMockTestSection) -> Unit
) {
    var sourcesExpanded by remember(section.id) { mutableStateOf(!section.hasAnyConfiguredSource()) }
    var activeSourceTab by remember(section.id) { mutableStateOf(CustomSourceTab.SUBJECTS) }

    val sectionPoolCount = remember(section, eligibleSubjects, currentAffairsMonths, allQuestions) {
        MockTestEngine.getCandidateQuestionsForCustomSection(
            appId = appId,
            section = section,
            allQuestions = allQuestions,
            monthlyCurrentAffairs = currentAffairsMonths
        ).size
    }

    val subjectsSelectedCount = section.entireSubjectIds.size
    val unitsSelectedCount = section.unitIds.size
    val topicsSelectedCount = section.topicIds.size
    val caSelectedCount = if (section.currentAffairsSelectedAll) {
        currentAffairsMonths.size.coerceAtLeast(1)
    } else {
        section.currentAffairsMonths.size
    }
    val isReady = validationMessage == null && availableUnique >= section.requestedQuestions && section.hasAnyConfiguredSource()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tone.fill,
        border = BorderStroke(
            width = if (isReady) 1.5.dp else 1.2.dp,
            color = if (isReady) tone.accent else MockGenPalette.AccentCoral
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("custom_section_card_$index")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(tone.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = section.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MockGenPalette.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${section.requestedQuestions} Qs • ${section.durationMinutes} min • Pool: $availableUnique unique",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isReady) tone.accent else MockGenPalette.AccentCoral,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onEditMeta,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit section details",
                            tint = tone.accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    if (totalCount > 1) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = index > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Move section up",
                                tint = if (index > 0) MockGenPalette.InkPrimary else MockGenPalette.InkMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onMoveDown,
                            enabled = index < totalCount - 1,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Move section down",
                                tint = if (index < totalCount - 1) MockGenPalette.InkPrimary else MockGenPalette.InkMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete section",
                            tint = MockGenPalette.AccentCoral,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            val summaryParts = buildList {
                if (subjectsSelectedCount > 0) add("$subjectsSelectedCount Subj")
                if (unitsSelectedCount > 0) add("$unitsSelectedCount Unit${if (unitsSelectedCount > 1) "s" else ""}")
                if (topicsSelectedCount > 0) add("$topicsSelectedCount Topic${if (topicsSelectedCount > 1) "s" else ""}")
                if (section.currentAffairsSelectedAll) add("All CA")
                else if (section.currentAffairsMonths.isNotEmpty()) add("${section.currentAffairsMonths.size} CA Mo")
            }
            val summaryLabel = if (summaryParts.isEmpty()) {
                "No question sources selected yet"
            } else {
                summaryParts.joinToString(" • ")
            }

            Surface(
                onClick = { sourcesExpanded = !sourcesExpanded },
                shape = RoundedCornerShape(9.dp),
                color = tone.selectedFill,
                border = BorderStroke(1.dp, tone.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("section_sources_toggle_$index")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = tone.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Question Sources",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MockGenPalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = summaryLabel,
                            fontSize = 11.sp,
                            color = if (summaryParts.isEmpty()) MockGenPalette.AccentCoral else MockGenPalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (sourcesExpanded) "Hide" else "Select",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tone.accent,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = if (sourcesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (sourcesExpanded) "Collapse sources" else "Expand sources",
                        tint = tone.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (validationMessage != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MockGenPalette.Coral.fill,
                    border = BorderStroke(1.dp, MockGenPalette.Coral.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MockGenPalette.Coral.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = validationMessage,
                            fontSize = 11.sp,
                            lineHeight = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MockGenPalette.Coral.accent
                        )
                    }
                }
            }

            AnimatedVisibility(visible = sourcesExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MockGenPalette.ScreenCanvas)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabItems = listOf(
                        Triple(CustomSourceTab.SUBJECTS, subjectsSelectedCount, MockGenPalette.Peach),
                        Triple(CustomSourceTab.UNITS, unitsSelectedCount, MockGenPalette.Sage),
                        Triple(CustomSourceTab.TOPICS, topicsSelectedCount, MockGenPalette.BlushPink),
                        Triple(CustomSourceTab.CURRENT_AFFAIRS, caSelectedCount, MockGenPalette.MutedTeal)
                    )
                    tabItems.chunked(2).forEach { rowTabs ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowTabs.forEach { (tab, count, tabTone) ->
                                val isActive = activeSourceTab == tab
                                Surface(
                                    onClick = { activeSourceTab = tab },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isActive) tabTone.accent else tabTone.fill,
                                    border = BorderStroke(
                                        width = if (isActive) 1.5.dp else 1.dp,
                                        color = if (isActive) tabTone.accent else tabTone.border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .testTag("section_${index}_tab_${tab.name.lowercase(Locale.ROOT)}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = tab.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActive) Color.White else MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (count > 0) {
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isActive) Color.White.copy(alpha = 0.24f) else tabTone.accent
                                            ) {
                                                Text(
                                                    text = "$count",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    when (activeSourceTab) {
                        CustomSourceTab.SUBJECTS -> {
                            CustomSectionSubjectsPicker(
                                section = section,
                                eligibleSubjects = eligibleSubjects,
                                allQuestions = allQuestions,
                                onSectionChange = onSectionChange
                            )
                        }
                        CustomSourceTab.UNITS -> {
                            CustomSectionUnitsPicker(
                                section = section,
                                eligibleSubjects = eligibleSubjects,
                                allQuestions = allQuestions,
                                onSectionChange = onSectionChange
                            )
                        }
                        CustomSourceTab.TOPICS -> {
                            CustomSectionTopicsPicker(
                                section = section,
                                eligibleSubjects = eligibleSubjects,
                                allQuestions = allQuestions,
                                onSectionChange = onSectionChange
                            )
                        }
                        CustomSourceTab.CURRENT_AFFAIRS -> {
                            CustomSectionCurrentAffairsPicker(
                                section = section,
                                currentAffairsMonths = currentAffairsMonths,
                                allQuestions = allQuestions,
                                onSectionChange = onSectionChange
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Section Pool: $sectionPoolCount Qs ($availableUnique unique)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MockGenPalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (section.hasAnyConfiguredSource()) {
                            TextButton(
                                onClick = {
                                    onSectionChange(
                                        section.copy(
                                            subjectIds = emptyList(),
                                            entireSubjectIds = emptyList(),
                                            unitIds = emptyList(),
                                            topicIds = emptyList(),
                                            currentAffairsSelectedAll = false,
                                            currentAffairsMonths = emptyList()
                                        )
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    text = "Clear Sources",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MockGenPalette.AccentCoral,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomSectionSubjectsPicker(
    section: CustomMockTestSection,
    eligibleSubjects: List<Subject>,
    allQuestions: List<Question>,
    onSectionChange: (CustomMockTestSection) -> Unit
) {
    if (eligibleSubjects.isEmpty()) {
        EmptySourceHint("No subjects available for the current category.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        eligibleSubjects.forEachIndexed { idx, subject ->
            val cardTone = MockGenPalette.SubjectCardCycle[idx % MockGenPalette.SubjectCardCycle.size]
            val isEntireSelected = subject.id in section.entireSubjectIds
            val childUnitIds = remember(subject) { subject.units.map { it.id }.toSet() }
            val childTopicIds = remember(subject) { subject.units.flatMap { it.topics }.map { it.id }.toSet() }
            val selectedChildUnits = section.unitIds.count { it in childUnitIds }
            val selectedChildTopics = section.topicIds.count { it in childTopicIds }
            val questionCount = remember(allQuestions, subject.id) {
                allQuestions.count { it.subjectId == subject.id && it.isActive }
            }

            val toggleEntire: (Boolean) -> Unit = { checked ->
                val updated = if (checked) {
                    section.copy(
                        entireSubjectIds = (section.entireSubjectIds + subject.id).distinct(),
                        unitIds = section.unitIds.filterNot { it in childUnitIds },
                        topicIds = section.topicIds.filterNot { it in childTopicIds }
                    )
                } else {
                    section.copy(
                        entireSubjectIds = section.entireSubjectIds - subject.id
                    )
                }.withSyncedSubjectIds(eligibleSubjects)
                onSectionChange(updated)
            }

            Surface(
                onClick = { toggleEntire(!isEntireSelected) },
                shape = RoundedCornerShape(10.dp),
                color = if (isEntireSelected) cardTone.selectedFill else cardTone.fill,
                border = BorderStroke(
                    width = if (isEntireSelected) 1.6.dp else 1.dp,
                    color = if (isEntireSelected) cardTone.accent else cardTone.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = isEntireSelected,
                        onCheckedChange = toggleEntire,
                        colors = CheckboxDefaults.colors(
                            checkedColor = cardTone.accent,
                            uncheckedColor = cardTone.accent.copy(alpha = 0.7f),
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = subject.name,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MockGenPalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val detail = when {
                            isEntireSelected -> "Entire subject included • $questionCount Qs"
                            selectedChildUnits > 0 || selectedChildTopics > 0 ->
                                "Partial ($selectedChildUnits units, $selectedChildTopics topics) • $questionCount Qs"
                            else -> "$questionCount MCQs available"
                        }
                        Text(
                            text = detail,
                            fontSize = 10.5.sp,
                            color = MockGenPalette.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isEntireSelected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Selected",
                            tint = cardTone.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomSectionUnitsPicker(
    section: CustomMockTestSection,
    eligibleSubjects: List<Subject>,
    allQuestions: List<Question>,
    onSectionChange: (CustomMockTestSection) -> Unit
) {
    val allUnitsWithSubject = remember(eligibleSubjects) {
        eligibleSubjects.flatMap { subject ->
            subject.units.map { unit -> subject to unit }
        }
    }
    if (allUnitsWithSubject.isEmpty()) {
        EmptySourceHint("No syllabus units available in the selected category.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        allUnitsWithSubject.forEachIndexed { idx, (subject, unit) ->
            val cardTone = MockGenPalette.SubjectCardCycle[(idx + 1) % MockGenPalette.SubjectCardCycle.size]
            val parentEntire = subject.id in section.entireSubjectIds
            val isUnitSelected = unit.id in section.unitIds || parentEntire
            val unitTopicIds = remember(unit) { unit.topics.map { it.id }.toSet() }
            val unitQuestionCount = remember(allQuestions, subject.id, unit.id) {
                allQuestions.count { it.subjectId == subject.id && it.unitId == unit.id && it.isActive }
            }

            val toggleUnit: (Boolean) -> Unit = { checked ->
                val updated = if (parentEntire) {
                    val siblingUnits = subject.units.map { it.id }.filterNot { it == unit.id }
                    section.copy(
                        entireSubjectIds = section.entireSubjectIds - subject.id,
                        unitIds = (section.unitIds + siblingUnits).distinct()
                    )
                } else if (checked) {
                    section.copy(
                        unitIds = (section.unitIds + unit.id).distinct(),
                        topicIds = section.topicIds.filterNot { it in unitTopicIds }
                    )
                } else {
                    section.copy(
                        unitIds = section.unitIds - unit.id,
                        topicIds = section.topicIds.filterNot { it in unitTopicIds }
                    )
                }.withSyncedSubjectIds(eligibleSubjects)
                onSectionChange(updated)
            }

            Surface(
                onClick = { toggleUnit(!isUnitSelected) },
                shape = RoundedCornerShape(10.dp),
                color = if (isUnitSelected) cardTone.selectedFill else cardTone.fill,
                border = BorderStroke(
                    width = if (isUnitSelected) 1.6.dp else 1.dp,
                    color = if (isUnitSelected) cardTone.accent else cardTone.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = isUnitSelected,
                        onCheckedChange = toggleUnit,
                        colors = CheckboxDefaults.colors(
                            checkedColor = cardTone.accent,
                            uncheckedColor = cardTone.accent.copy(alpha = 0.7f),
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = unit.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MockGenPalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${subject.name} • $unitQuestionCount Qs" + if (parentEntire) " (via Subject)" else "",
                            fontSize = 10.5.sp,
                            color = MockGenPalette.InkSecondary,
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
private fun CustomSectionTopicsPicker(
    section: CustomMockTestSection,
    eligibleSubjects: List<Subject>,
    allQuestions: List<Question>,
    onSectionChange: (CustomMockTestSection) -> Unit
) {
    val allTopicsWithParent = remember(eligibleSubjects) {
        eligibleSubjects.flatMap { subject ->
            subject.units.flatMap { unit ->
                unit.topics.map { topic -> Triple(subject, unit, topic) }
            }
        }
    }
    if (allTopicsWithParent.isEmpty()) {
        EmptySourceHint("No syllabus topics available in the selected category.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        allTopicsWithParent.forEachIndexed { idx, (subject, unit, topic) ->
            val cardTone = MockGenPalette.SubjectCardCycle[(idx + 2) % MockGenPalette.SubjectCardCycle.size]
            val parentEntire = subject.id in section.entireSubjectIds
            val parentUnitSelected = unit.id in section.unitIds
            val isTopicSelected = topic.id in section.topicIds || parentUnitSelected || parentEntire
            val topicQuestionCount = remember(allQuestions, subject.id, unit.id, topic.id) {
                allQuestions.count {
                    it.subjectId == subject.id && it.unitId == unit.id && it.topicId == topic.id && it.isActive
                }
            }

            val toggleTopic: (Boolean) -> Unit = { checked ->
                val updated = when {
                    parentEntire -> {
                        val otherUnits = subject.units.map { it.id }.filterNot { it == unit.id }
                        val siblingTopics = unit.topics.map { it.id }.filterNot { it == topic.id }
                        section.copy(
                            entireSubjectIds = section.entireSubjectIds - subject.id,
                            unitIds = (section.unitIds + otherUnits).distinct(),
                            topicIds = (section.topicIds + siblingTopics).distinct()
                        )
                    }
                    parentUnitSelected -> {
                        val siblingTopics = unit.topics.map { it.id }.filterNot { it == topic.id }
                        section.copy(
                            unitIds = section.unitIds - unit.id,
                            topicIds = (section.topicIds + siblingTopics).distinct()
                        )
                    }
                    checked -> {
                        section.copy(
                            topicIds = (section.topicIds + topic.id).distinct()
                        )
                    }
                    else -> {
                        section.copy(
                            topicIds = section.topicIds - topic.id
                        )
                    }
                }.withSyncedSubjectIds(eligibleSubjects)
                onSectionChange(updated)
            }

            Surface(
                onClick = { toggleTopic(!isTopicSelected) },
                shape = RoundedCornerShape(10.dp),
                color = if (isTopicSelected) cardTone.selectedFill else cardTone.fill,
                border = BorderStroke(
                    width = if (isTopicSelected) 1.6.dp else 1.dp,
                    color = if (isTopicSelected) cardTone.accent else cardTone.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = isTopicSelected,
                        onCheckedChange = toggleTopic,
                        colors = CheckboxDefaults.colors(
                            checkedColor = cardTone.accent,
                            uncheckedColor = cardTone.accent.copy(alpha = 0.7f),
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topic.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MockGenPalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val viaSuffix = when {
                            parentEntire -> " (via Subject)"
                            parentUnitSelected -> " (via Unit)"
                            else -> ""
                        }
                        Text(
                            text = "${subject.name} › ${unit.name} • $topicQuestionCount Qs$viaSuffix",
                            fontSize = 10.5.sp,
                            color = MockGenPalette.InkSecondary,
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
private fun CustomSectionCurrentAffairsPicker(
    section: CustomMockTestSection,
    currentAffairsMonths: List<MonthlyCurrentAffairsModel>,
    allQuestions: List<Question>,
    onSectionChange: (CustomMockTestSection) -> Unit
) {
    val activeMonths = remember(currentAffairsMonths) {
        currentAffairsMonths.filter { it.isActive && !it.isArchived }
    }
    val totalCaCount = remember(allQuestions, activeMonths) {
        val fromPool = allQuestions.filter { it.subjectId == "subj-current-affairs" && it.isActive }
        val fromMonths = activeMonths.flatMap { m -> m.questions + m.sets.flatMap { it.questions } }
            .filter { it.isActive }
        (fromPool + fromMonths).distinctBy { it.id }.size
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val allTone = MockGenPalette.MutedTeal
        Surface(
            onClick = {
                val nextAll = !section.currentAffairsSelectedAll
                onSectionChange(
                    section.copy(
                        currentAffairsSelectedAll = nextAll,
                        currentAffairsMonths = if (nextAll) emptyList() else section.currentAffairsMonths
                    )
                )
            },
            shape = RoundedCornerShape(10.dp),
            color = if (section.currentAffairsSelectedAll) allTone.selectedFill else allTone.fill,
            border = BorderStroke(
                width = if (section.currentAffairsSelectedAll) 1.6.dp else 1.dp,
                color = if (section.currentAffairsSelectedAll) allTone.accent else allTone.border
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = section.currentAffairsSelectedAll,
                    onCheckedChange = { checked ->
                        onSectionChange(
                            section.copy(
                                currentAffairsSelectedAll = checked,
                                currentAffairsMonths = if (checked) emptyList() else section.currentAffairsMonths
                            )
                        )
                    },
                    colors = CheckboxDefaults.colors(
                        checkedColor = allTone.accent,
                        uncheckedColor = allTone.accent.copy(alpha = 0.7f),
                        checkmarkColor = Color.White
                    ),
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "All Current Affairs Months",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MockGenPalette.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$totalCaCount total Current Affairs MCQs",
                        fontSize = 10.5.sp,
                        color = MockGenPalette.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!section.currentAffairsSelectedAll) {
            if (activeMonths.isEmpty()) {
                EmptySourceHint("No individual Current Affairs months published yet.")
            } else {
                activeMonths.forEachIndexed { idx, month ->
                    val monthTone = MockGenPalette.SubjectCardCycle[(idx + 3) % MockGenPalette.SubjectCardCycle.size]
                    val isSelected = section.currentAffairsMonths.any {
                        it == month.id || it == "ca-month-${month.id}"
                    }
                    val monthQCount = remember(month, allQuestions) {
                        val fromModel = month.questions + month.sets.flatMap { it.questions }
                        val fromPool = allQuestions.filter { q ->
                            q.subjectId == "subj-current-affairs" && q.isActive && (
                                q.unitId == month.id ||
                                    (q.id.contains(month.month.take(3), ignoreCase = true) && q.id.contains(month.year)) ||
                                    (q.subtopic.contains(month.month, ignoreCase = true) && q.subtopic.contains(month.year))
                                )
                        }
                        (fromModel + fromPool).distinctBy { it.id }.size
                    }

                    val toggleMonth: (Boolean) -> Unit = { checked ->
                        val normalized = section.currentAffairsMonths.map { it.removePrefix("ca-month-") }
                        val updated = if (checked) (normalized + month.id).distinct() else normalized - month.id
                        onSectionChange(
                            section.copy(
                                currentAffairsSelectedAll = false,
                                currentAffairsMonths = updated
                            )
                        )
                    }

                    Surface(
                        onClick = { toggleMonth(!isSelected) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) monthTone.selectedFill else monthTone.fill,
                        border = BorderStroke(
                            width = if (isSelected) 1.6.dp else 1.dp,
                            color = if (isSelected) monthTone.accent else monthTone.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = toggleMonth,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = monthTone.accent,
                                    uncheckedColor = monthTone.accent.copy(alpha = 0.7f),
                                    checkmarkColor = Color.White
                                ),
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = month.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MockGenPalette.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$monthQCount MCQs available",
                                    fontSize = 10.5.sp,
                                    color = MockGenPalette.InkSecondary,
                                    maxLines = 1,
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

@Composable
private fun EmptySourceHint(message: String) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = MockGenPalette.AlmondCream.fill,
        border = BorderStroke(1.dp, MockGenPalette.AlmondCream.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            fontSize = 11.5.sp,
            color = MockGenPalette.InkSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
internal fun CustomSectionEditorDialog(
    isEditing: Boolean,
    initialName: String,
    initialQuestions: String,
    initialMinutes: String,
    textFieldColors: TextFieldColors,
    onDismiss: () -> Unit,
    onConfirm: (name: String, questions: Int, minutes: Int) -> Unit,
    onInvalidInput: () -> Unit
) {
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
    var questionsInput by remember(initialQuestions) { mutableStateOf(initialQuestions) }
    var minutesInput by remember(initialMinutes) { mutableStateOf(initialMinutes) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MockGenPalette.DialogSurface),
            border = BorderStroke(1.5.dp, MockGenPalette.Lavender.border),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MockGenPalette.Lavender.fill),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Default.Edit else Icons.Default.PlaylistAdd,
                            contentDescription = null,
                            tint = MockGenPalette.Lavender.accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEditing) "Edit Custom Section" else "Add Custom Section",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MockGenPalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Choose sources directly inside the section card after adding.",
                            fontSize = 11.sp,
                            color = MockGenPalette.InkSecondary
                        )
                    }
                }

                if (!isEditing) {
                    val quickNames = listOf(
                        "Arithmetic" to MockGenPalette.Peach,
                        "Reasoning" to MockGenPalette.BlushPink,
                        "General Studies" to MockGenPalette.Sage,
                        "Current Affairs" to MockGenPalette.MutedTeal
                    )
                    quickNames.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { (preset, chipTone) ->
                                val selected = nameInput.equals(preset, ignoreCase = true)
                                Surface(
                                    onClick = { nameInput = preset },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) chipTone.accent else chipTone.fill,
                                    border = BorderStroke(1.dp, if (selected) chipTone.accent else chipTone.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = preset,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) Color.White else MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Section Name", fontSize = 12.sp) },
                    placeholder = { Text("e.g. Arithmetic, Reasoning, Polity") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = textFieldColors,
                    textStyle = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = MockGenPalette.InkPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_section_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = questionsInput,
                        onValueChange = { questionsInput = it.filter(Char::isDigit) },
                        label = { Text("Questions", fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = textFieldColors,
                        textStyle = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = MockGenPalette.InkPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_section_questions_input")
                    )
                    OutlinedTextField(
                        value = minutesInput,
                        onValueChange = { minutesInput = it.filter(Char::isDigit) },
                        label = { Text("Duration (Min)", fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = textFieldColors,
                        textStyle = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = MockGenPalette.InkPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_section_minutes_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MockGenPalette.ChipBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MockGenPalette.ChipUnselected,
                            contentColor = MockGenPalette.InkPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Text("Cancel", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val trimmedName = nameInput.trim()
                            val parsedQ = questionsInput.toIntOrNull() ?: 0
                            val parsedMin = minutesInput.toIntOrNull() ?: 0
                            if (trimmedName.isNotEmpty() && parsedQ > 0 && parsedMin > 0) {
                                onConfirm(trimmedName, parsedQ, parsedMin)
                            } else {
                                onInvalidInput()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MockGenPalette.Lavender.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("custom_section_confirm_button")
                    ) {
                        Text(
                            text = if (isEditing) "Save" else "Add Section",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
