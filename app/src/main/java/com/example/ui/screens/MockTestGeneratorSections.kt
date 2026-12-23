package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.util.MockTestEngine
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GeneratorTopAppBar(
    initialEditTest: GeneratedMockTest?,
    mainActionBtnColor: Color,
    onNavigateBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    onOpenTemplates: () -> Unit
) {
    val studioTheme = com.example.ui.components.PremiumHeaderThemes.ExamPaperStudio
    com.example.ui.components.PremiumPastelHeaderSurface(
        theme = studioTheme,
        modifier = Modifier.fillMaxWidth()
    ) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Column {
                    Text(
                        text = "Exam Paper Studio",
                        fontWeight = FontWeight.ExtraBold,
                        color = studioTheme.inkColor,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (initialEditTest != null) "Editing v${initialEditTest.paperVersion}" else "Custom Question Paper Builder",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = studioTheme.subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.size(48.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = studioTheme.buttonBgColor,
                            border = BorderStroke(1.dp, studioTheme.buttonBorderColor),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = studioTheme.inkColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    IconButton(onClick = onNavigateToHome, modifier = Modifier.size(48.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = studioTheme.buttonBgColor,
                            border = BorderStroke(1.dp, studioTheme.buttonBorderColor),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = "Home",
                                    tint = studioTheme.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            actions = {
                Surface(
                    onClick = onOpenTemplates,
                    shape = RoundedCornerShape(10.dp),
                    color = studioTheme.buttonBgColor,
                    border = BorderStroke(1.dp, studioTheme.buttonBorderColor),
                    modifier = Modifier.padding(end = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.LibraryBooks,
                            contentDescription = "Templates",
                            modifier = Modifier.size(16.dp),
                            tint = studioTheme.accentColor
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Templates", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = studioTheme.accentColor)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
        )
    }
}

@Composable
internal fun PaperIdentityAndTemplatesCard(
    cardBgColor: Color,
    mainActionBtnColor: Color,
    paperTitleInput: String,
    textFieldColors: TextFieldColors,
    onPaperTitleChange: (String) -> Unit,
    onLoadPattern: () -> Unit,
    onSaveTemplate: () -> Unit
) {
    Spacer(modifier = Modifier.height(8.dp))
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(mainActionBtnColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = mainActionBtnColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Complete Exam Paper Creation Studio",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Build realistic multi-section papers, customize marking & timers, preview answers, and export A4 PDFs.",
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp,
                        color = Color(0xFF334155)
                    )
                }
            }

            OutlinedTextField(
                value = paperTitleInput,
                onValueChange = onPaperTitleChange,
                label = { Text("Examination Paper Name") },
                placeholder = { Text("e.g. APPSC Prelims Grand Paper 01") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = textFieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paper_title_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onLoadPattern,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Icon(Icons.Default.Bookmarks, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load Pattern", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onSaveTemplate,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Icon(Icons.Default.SaveAs, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Template", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun MockTestTypeSelectionCard(
    adminConfig: MockTestGeneratorAdminConfig,
    selectedMockTestMode: MockTestMode,
    cardBgColor: Color,
    onSelectMode: (MockTestMode) -> Unit
) {
    Text(
        text = "1. Select Mock Test Type",
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        color = Color(0xFF0F172A),
        modifier = Modifier.padding(vertical = 4.dp)
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MockTestMode.values().forEachIndexed { index, mode ->
            val secConfig = adminConfig.sections[mode.name] ?: MockTestSectionConfig(mode)
            if (secConfig.isEnabled) {
                val startColor = parseHexColorSafe(secConfig.backgroundGradientStart, Color(0xFF1E3A8A))
                val endColor = parseHexColorSafe(secConfig.backgroundGradientEnd, Color(0xFF3B82F6))
                val isSelected = selectedMockTestMode == mode

                // Subtle staggered fade-in and scale-up entrance animation
                val animProgress = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(index * 45L)
                    animProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
                val animAlpha = animProgress.value.coerceIn(0f, 1f)
                val animScale = 0.95f + (0.05f * animProgress.value)

                Card(
                    onClick = { onSelectMode(mode) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) startColor.copy(alpha = 0.06f) else cardBgColor
                    ),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) startColor else Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = animAlpha
                            scaleX = animScale
                            scaleY = animScale
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.linearGradient(listOf(startColor, endColor))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (mode) {
                                    MockTestMode.FULL_LENGTH -> Icons.Default.Assignment
                                    MockTestMode.SUBJECT_WISE -> Icons.Default.MenuBook
                                    MockTestMode.UNIT_WISE -> Icons.Default.AccountTree
                                    MockTestMode.TOPIC_WISE -> Icons.Default.Psychology
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = secConfig.name,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.5.sp,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = secConfig.description,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                lineHeight = 16.sp,
                                color = Color(0xFF334155)
                            )
                        }

                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectMode(mode) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = startColor,
                                unselectedColor = Color(0xFF475569)
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BasicTestSettingsCard(
    cardBgColor: Color,
    mainActionBtnColor: Color,
    textFieldColors: TextFieldColors,
    activeAppName: String,
    selectedCategoryLabel: String,
    totalTimeMinutes: Int,
    totalMarksInput: String,
    markingSchemeMode: String,
    examPatternPos: Double,
    examPatternNeg: Double,
    selectedPositiveOption: String,
    customPositiveInput: String,
    selectedNegativeOption: String,
    customNegativeInput: String,
    onDurationChange: (Int) -> Unit,
    onTotalMarksChange: (String) -> Unit,
    onMarkingSchemeModeChange: (String) -> Unit,
    onPositiveOptionChange: (String) -> Unit,
    onCustomPositiveChange: (String) -> Unit,
    onNegativeOptionChange: (String) -> Unit,
    onCustomNegativeChange: (String) -> Unit
) {
    Text(
        text = "2. Basic Test Settings",
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        color = Color(0xFF0F172A),
        modifier = Modifier.padding(top = 8.dp)
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Total Duration",
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(30, 60, 90, 120).forEach { mins ->
                    val isSelected = totalTimeMinutes == mins
                    Surface(
                        onClick = { onDurationChange(mins) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) mainActionBtnColor else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (isSelected) mainActionBtnColor else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$mins Mins",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF0F172A)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Slider(
                    value = totalTimeMinutes.toFloat(),
                    onValueChange = { onDurationChange(it.toInt()) },
                    valueRange = 10f..180f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        activeTrackColor = mainActionBtnColor,
                        inactiveTrackColor = Color(0xFFCBD5E1),
                        thumbColor = mainActionBtnColor
                    )
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "$totalTimeMinutes Min",
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    color = Color(0xFF0F172A),
                    modifier = Modifier.width(66.dp),
                    textAlign = TextAlign.End
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFE2E8F0))

            Text(
                text = "Total Marks",
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = totalMarksInput,
                onValueChange = { onTotalMarksChange(it.filter { char -> char.isDigit() }) },
                placeholder = { Text("e.g. 100", fontSize = 13.5.sp, color = Color(0xFF64748B)) },
                textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A)),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = textFieldColors
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFE2E8F0))

            MarkingSchemeSection(
                mainActionBtnColor = mainActionBtnColor,
                textFieldColors = textFieldColors,
                activeAppName = activeAppName,
                selectedCategoryLabel = selectedCategoryLabel,
                markingSchemeMode = markingSchemeMode,
                examPatternPos = examPatternPos,
                examPatternNeg = examPatternNeg,
                selectedPositiveOption = selectedPositiveOption,
                customPositiveInput = customPositiveInput,
                selectedNegativeOption = selectedNegativeOption,
                customNegativeInput = customNegativeInput,
                onMarkingSchemeModeChange = onMarkingSchemeModeChange,
                onPositiveOptionChange = onPositiveOptionChange,
                onCustomPositiveChange = onCustomPositiveChange,
                onNegativeOptionChange = onNegativeOptionChange,
                onCustomNegativeChange = onCustomNegativeChange
            )
        }
    }
}

@Composable
private fun MarkingSchemeSection(
    mainActionBtnColor: Color,
    textFieldColors: TextFieldColors,
    activeAppName: String,
    selectedCategoryLabel: String,
    markingSchemeMode: String,
    examPatternPos: Double,
    examPatternNeg: Double,
    selectedPositiveOption: String,
    customPositiveInput: String,
    selectedNegativeOption: String,
    customNegativeInput: String,
    onMarkingSchemeModeChange: (String) -> Unit,
    onPositiveOptionChange: (String) -> Unit,
    onCustomPositiveChange: (String) -> Unit,
    onNegativeOptionChange: (String) -> Unit,
    onCustomNegativeChange: (String) -> Unit
) {
    Text(
        text = "Marking Scheme",
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        color = Color(0xFF0F172A)
    )
    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val isExamPatternSelected = markingSchemeMode == "EXAM_PATTERN"
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isExamPatternSelected) mainActionBtnColor else Color(0xFFF1F5F9),
            border = BorderStroke(1.dp, if (isExamPatternSelected) mainActionBtnColor else Color(0xFFCBD5E1)),
            modifier = Modifier
                .weight(1f)
                .clickable { onMarkingSchemeModeChange("EXAM_PATTERN") }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = null,
                    tint = if (isExamPatternSelected) Color.White else Color(0xFF334155),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Use Exam Pattern",
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    color = if (isExamPatternSelected) Color.White else Color(0xFF0F172A)
                )
            }
        }

        val isCustomSelected = markingSchemeMode == "CUSTOM"
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isCustomSelected) mainActionBtnColor else Color(0xFFF1F5F9),
            border = BorderStroke(1.dp, if (isCustomSelected) mainActionBtnColor else Color(0xFFCBD5E1)),
            modifier = Modifier
                .weight(1f)
                .clickable { onMarkingSchemeModeChange("CUSTOM") }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = if (isCustomSelected) Color.White else Color(0xFF334155),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Custom Marking",
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    color = if (isCustomSelected) Color.White else Color(0xFF0F172A)
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (markingSchemeMode == "EXAM_PATTERN") {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFEFF6FF),
            border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF2563EB),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$activeAppName ($selectedCategoryLabel) Configured Scheme",
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = Color(0xFF1E3A8A)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "• Correct Answer: +${String.format(Locale.US, "%.2f", examPatternPos)}",
                        fontSize = 12.sp,
                        color = Color(0xFF0F172A),
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "• Incorrect Penalty: -${String.format(Locale.US, "%.2f", examPatternNeg)}",
                        fontSize = 12.sp,
                        color = Color(0xFF991B1B),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(text = "Positive Marks", fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Color(0xFF0F172A))
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("+1.00", "+1.25", "+1.50", "+2.00", "Custom").forEach { opt ->
                        val isSel = selectedPositiveOption.equals(opt, ignoreCase = true)
                        Surface(
                            onClick = { onPositiveOptionChange(opt) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) mainActionBtnColor else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isSel) mainActionBtnColor else Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = opt,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (isSel) Color.White else Color(0xFF0F172A)
                                )
                            }
                        }
                    }
                }

                if (selectedPositiveOption.equals("Custom", ignoreCase = true)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customPositiveInput,
                        onValueChange = onCustomPositiveChange,
                        label = { Text("Custom Positive Marks", fontSize = 12.sp) },
                        placeholder = { Text("e.g. 2.50") },
                        textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A)),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )
                }
            }

            Column {
                Text(text = "Negative Marks", fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Color(0xFF0F172A))
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("0", "-0.25", "-0.33", "-0.50", "Custom").forEach { opt ->
                        val isSel = selectedNegativeOption.equals(opt, ignoreCase = true)
                        Surface(
                            onClick = { onNegativeOptionChange(opt) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) Color(0xFFDC2626) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isSel) Color(0xFFDC2626) else Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = opt,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (isSel) Color.White else Color(0xFF0F172A)
                                )
                            }
                        }
                    }
                }

                if (selectedNegativeOption.equals("Custom", ignoreCase = true)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customNegativeInput,
                        onValueChange = onCustomNegativeChange,
                        label = { Text("Custom Negative Penalty Marks", fontSize = 12.sp) },
                        placeholder = { Text("e.g. 0.20") },
                        textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A)),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = Color(0xFFDC2626),
                            unfocusedBorderColor = Color(0xFF94A3B8),
                            focusedLabelColor = Color(0xFFDC2626),
                            unfocusedLabelColor = Color(0xFF475569),
                            focusedPlaceholderColor = Color(0xFF64748B),
                            unfocusedPlaceholderColor = Color(0xFF64748B),
                            cursorColor = Color(0xFFDC2626)
                        )
                    )
                }
            }
        }
    }
}

@Composable
internal fun CustomSectionsStudioCard(
    activeAppId: String,
    cardBgColor: Color,
    mainActionBtnColor: Color,
    customSections: List<CustomMockTestSection>,
    allQuestions: List<Question>,
    allSubjects: List<Subject>,
    attemptedIdSet: Set<String>,
    bookmarkedIds: Set<String>,
    onEditSection: (Int, CustomMockTestSection) -> Unit,
    onDuplicateSection: (Int, CustomMockTestSection) -> Unit,
    onMoveSection: (Int, Int) -> Unit,
    onRemoveSection: (Int) -> Unit,
    onAddSection: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "3. Custom Examination Sections",
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.5.sp,
            color = Color(0xFF0F172A)
        )
        Text(
            text = "${customSections.size} / ${MockTestEngine.MAX_SECTIONS_LIMIT} Sections",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = mainActionBtnColor
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (customSections.isEmpty()) {
                Text(
                    text = "Build independent exam sections (e.g. Arithmetic, Reasoning, Polity, Current Affairs) with separate sources, question counts, duration, negative marks, filters & manual/auto question picking.",
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = Color(0xFF475569)
                )
            } else {
                val secTotalQ = customSections.sumOf { it.requestedQuestions }
                val secTotalMins = customSections.sumOf { it.durationMinutes }
                val secMaxMarks = customSections.sumOf { it.maxMarks }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${customSections.size} Sec • $secTotalQ Qs • $secTotalMins Min • ${"%.1f".format(Locale.US, secMaxMarks)} Marks",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF14532D),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            customSections.forEachIndexed { index, section ->
                CustomSectionListItemCard(
                    activeAppId = activeAppId,
                    index = index,
                    totalSectionsCount = customSections.size,
                    section = section,
                    allQuestions = allQuestions,
                    allSubjects = allSubjects,
                    attemptedIdSet = attemptedIdSet,
                    bookmarkedIds = bookmarkedIds,
                    onEdit = { onEditSection(index, section) },
                    onDuplicate = {
                        if (customSections.size < MockTestEngine.MAX_SECTIONS_LIMIT) {
                            onDuplicateSection(
                                index + 1,
                                section.copy(
                                    id = UUID.randomUUID().toString(),
                                    name = "${section.name} Copy",
                                    manuallySelectedQuestionIds = emptyList(),
                                    allocatedQuestionIds = emptyList()
                                )
                            )
                        }
                    },
                    onMoveUp = { if (index > 0) onMoveSection(index, index - 1) },
                    onMoveDown = { if (index < customSections.lastIndex) onMoveSection(index, index + 1) },
                    onRemove = { onRemoveSection(index) }
                )
            }

            OutlinedButton(
                onClick = onAddSection,
                enabled = customSections.size < MockTestEngine.MAX_SECTIONS_LIMIT,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_custom_section_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Custom Section", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CustomSectionListItemCard(
    activeAppId: String,
    index: Int,
    totalSectionsCount: Int,
    section: CustomMockTestSection,
    allQuestions: List<Question>,
    allSubjects: List<Subject>,
    attemptedIdSet: Set<String>,
    bookmarkedIds: Set<String>,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val sectionPoolCount = remember(section, allQuestions, allSubjects, attemptedIdSet, bookmarkedIds) {
        MockTestEngine.getCandidateQuestionsForSection(
            appId = activeAppId,
            section = section,
            allQuestions = allQuestions,
            subjects = allSubjects,
            attemptedQuestionIds = attemptedIdSet,
            bookmarkedQuestionIds = bookmarkedIds
        ).size
    }
    val hasIndependentSources = section.subjectIds.isNotEmpty() ||
        section.entireSubjectIds.isNotEmpty() ||
        section.unitIds.isNotEmpty() ||
        section.topicIds.isNotEmpty() ||
        section.currentAffairsSelectedAll ||
        section.currentAffairsMonths.isNotEmpty()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(
            1.dp,
            if (!hasIndependentSources || sectionPoolCount < section.requestedQuestions) Color(0xFFFCA5A5) else Color(0xFFCBD5E1)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${index + 1}. ${section.name}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "${section.requestedQuestions} Qs • ${section.durationMinutes} min • +${section.positiveMarks} / -${section.negativeMarks} (${section.sourceSelectionMode})",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    Text(
                        text = if (!hasIndependentSources) {
                            "Tap Edit to choose subjects/units/topics"
                        } else {
                            "Eligible Pool: $sectionPoolCount Qs" + if (section.manuallySelectedQuestionIds.isNotEmpty()) " (${section.manuallySelectedQuestionIds.size} manual)" else ""
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (sectionPoolCount >= section.requestedQuestions && hasIndependentSources) Color(0xFF0D5C46) else Color(0xFFDC2626)
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit section", tint = Color(0xFF2563EB))
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate section", tint = Color(0xFF475569))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onMoveUp, enabled = index > 0) {
                    Text("Up", fontSize = 11.5.sp)
                }
                TextButton(onClick = onMoveDown, enabled = index < totalSectionsCount - 1) {
                    Text("Down", fontSize = 11.5.sp)
                }
                TextButton(onClick = onRemove) {
                    Text("Remove", fontSize = 11.5.sp, color = Color(0xFFDC2626))
                }
            }
        }
    }
}

@Composable
internal fun SyllabusCategorySelectorRow(
    selectedCategory: SyllabusCategory,
    mainActionBtnColor: Color,
    onSelectCategory: (SyllabusCategory) -> Unit
) {
    Text(
        text = "3. Basic Test Settings",
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        color = Color(0xFF0F172A),
        modifier = Modifier.padding(top = 8.dp)
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        SyllabusCategory.values().forEach { cat ->
            val isSelected = selectedCategory == cat
            Button(
                onClick = { onSelectCategory(cat) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSelected) mainActionBtnColor else Color(0xFFF1F5F9),
                    contentColor = if (isSelected) Color.White else Color(0xFF0F172A)
                ),
                border = BorderStroke(1.dp, if (isSelected) mainActionBtnColor else Color(0xFFCBD5E1)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Text(text = cat.label, fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
            }
        }
    }
}

@Composable
internal fun CustomSectionSourceEditor(
    appId: String,
    section: CustomMockTestSection,
    mainActionBtnColor: Color,
    eligibleSubjects: List<Subject>,
    currentAffairsMonths: List<MonthlyCurrentAffairsModel>,
    allQuestions: List<Question>,
    availableAfterEarlierSections: Int,
    validationMessage: String?,
    onSectionChange: (CustomMockTestSection) -> Unit
) {
    var expanded by remember(section.id) { mutableStateOf(false) }
    val sectionPoolCount = remember(section, eligibleSubjects, currentAffairsMonths, allQuestions) {
        MockTestEngine.getCandidateQuestionsForCustomSection(
            appId = appId,
            section = section,
            allQuestions = allQuestions,
            monthlyCurrentAffairs = currentAffairsMonths
        ).size
    }

    OutlinedButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.Tune,
            contentDescription = null,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Select Question Sources", fontSize = 12.sp)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            "$availableAfterEarlierSections unique available",
            fontSize = 10.5.sp,
            color = if (availableAfterEarlierSections >= section.requestedQuestions) Color(0xFF15803D) else Color(0xFFB91C1C)
        )
    }

    if (validationMessage != null) {
        Text(
            text = validationMessage,
            color = Color(0xFFB91C1C),
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
    } else {
        Text(
            text = "Eligible source pool: $sectionPoolCount questions",
            color = Color(0xFF475569),
            fontSize = 11.sp
        )
    }

    if (!expanded) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "Subjects",
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = Color(0xFF075985),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFE0F2FE))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
        val subjectColors = listOf(
            Color(0xFFE0F2FE) to Color(0xFF7DD3FC),
            Color(0xFFF3E8FF) to Color(0xFFD8B4FE),
            Color(0xFFFFEDD5) to Color(0xFFFDBA74),
            Color(0xFFDCFCE7) to Color(0xFF86EFAC)
        )
        eligibleSubjects.forEachIndexed { subjectIndex, subject ->
            val childUnitIds = subject.units.map { it.id }.toSet()
            val childTopicIds = subject.units.flatMap { it.topics }.map { it.id }.toSet()
            val isEntireSubject = subject.id in section.entireSubjectIds
            val isSelectiveSubject = subject.id in section.subjectIds && !isEntireSubject
            val (subjectBackground, subjectBorder) = subjectColors[subjectIndex % subjectColors.size]

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = subjectBackground,
                border = BorderStroke(1.dp, subjectBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isEntireSubject,
                        onCheckedChange = { checked ->
                            onSectionChange(
                                if (checked) {
                                    section.copy(
                                        subjectIds = (section.subjectIds + subject.id).distinct(),
                                        entireSubjectIds = (section.entireSubjectIds + subject.id).distinct(),
                                        unitIds = section.unitIds.filterNot { it in childUnitIds },
                                        topicIds = section.topicIds.filterNot { it in childTopicIds }
                                    )
                                } else {
                                    section.copy(
                                        subjectIds = (section.subjectIds + subject.id).distinct(),
                                        entireSubjectIds = section.entireSubjectIds - subject.id,
                                        unitIds = section.unitIds.filterNot { it in childUnitIds },
                                        topicIds = section.topicIds.filterNot { it in childTopicIds }
                                    )
                                }
                            )
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = mainActionBtnColor,
                            uncheckedColor = Color(0xFF475569),
                            checkmarkColor = Color.White
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(subject.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Entire subject",
                            fontSize = 10.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    TextButton(
                        onClick = {
                            onSectionChange(
                                if (isSelectiveSubject) {
                                    section.copy(
                                        subjectIds = section.subjectIds - subject.id,
                                        entireSubjectIds = section.entireSubjectIds - subject.id,
                                        unitIds = section.unitIds.filterNot { it in childUnitIds },
                                        topicIds = section.topicIds.filterNot { it in childTopicIds }
                                    )
                                } else {
                                    section.copy(
                                        subjectIds = (section.subjectIds + subject.id).distinct(),
                                        entireSubjectIds = section.entireSubjectIds - subject.id,
                                        unitIds = section.unitIds.filterNot { it in childUnitIds },
                                        topicIds = section.topicIds.filterNot { it in childTopicIds }
                                    )
                                }
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Text(if (isSelectiveSubject) "Hide details" else "Choose units/topics", fontSize = 10.5.sp)
                    }
                }
            }

            if (isSelectiveSubject) {
                subject.units.forEach { unit ->
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = Color(0xFFECFCCB),
                        border = BorderStroke(1.dp, Color(0xFFBEF264)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = unit.id in section.unitIds,
                                onCheckedChange = { checked ->
                                    onSectionChange(
                                        section.copy(
                                            subjectIds = (section.subjectIds + subject.id).distinct(),
                                            unitIds = if (checked) {
                                                (section.unitIds + unit.id).distinct()
                                            } else {
                                                section.unitIds - unit.id
                                            },
                                            topicIds = if (checked) {
                                                section.topicIds
                                            } else {
                                                section.topicIds.filterNot { topicId ->
                                                    unit.topics.any { it.id == topicId }
                                                }
                                            }
                                        )
                                    )
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = mainActionBtnColor,
                                    uncheckedColor = Color(0xFF475569),
                                    checkmarkColor = Color.White
                                )
                            )
                            Text(unit.name, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        }
                    }
                    unit.topics.forEach { topic ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFCE7F3),
                            border = BorderStroke(1.dp, Color(0xFFF9A8D4)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 34.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = topic.id in section.topicIds,
                                    onCheckedChange = { checked ->
                                        onSectionChange(
                                            section.copy(
                                                subjectIds = (section.subjectIds + subject.id).distinct(),
                                                topicIds = if (checked) {
                                                    (section.topicIds + topic.id).distinct()
                                                } else {
                                                    section.topicIds - topic.id
                                                }
                                            )
                                        )
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = mainActionBtnColor,
                                        uncheckedColor = Color(0xFF475569),
                                        checkmarkColor = Color.White
                                    )
                                )
                                Text(topic.name, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFFFF7ED),
            border = BorderStroke(1.dp, Color(0xFFFDBA74)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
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
                        checkedColor = mainActionBtnColor,
                        uncheckedColor = Color(0xFF475569),
                        checkmarkColor = Color.White
                    )
                )
                Text("Monthly Current Affairs — all months", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!section.currentAffairsSelectedAll) {
            Text(
                "Select individual months",
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = Color(0xFF9D174D),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFCE7F3))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            val monthColors = listOf(
                Color(0xFFEDE9FE) to Color(0xFFC4B5FD),
                Color(0xFFCCFBF1) to Color(0xFF5EEAD4),
                Color(0xFFFFF7ED) to Color(0xFFFDBA74),
                Color(0xFFDBEAFE) to Color(0xFF93C5FD)
            )
            currentAffairsMonths.filter { it.isActive && !it.isArchived }.forEachIndexed { monthIndex, month ->
                val selected = section.currentAffairsMonths.any {
                    it == month.id || it == "ca-month-${month.id}"
                }
                val (monthBackground, monthBorder) = monthColors[monthIndex % monthColors.size]
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = monthBackground,
                    border = BorderStroke(1.dp, monthBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { checked ->
                                val normalized = section.currentAffairsMonths
                                    .map { it.removePrefix("ca-month-") }
                                val updated = if (checked) {
                                    (normalized + month.id).distinct()
                                } else {
                                    normalized - month.id
                                }
                                onSectionChange(
                                    section.copy(
                                        currentAffairsSelectedAll = false,
                                        currentAffairsMonths = updated
                                    )
                                )
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = mainActionBtnColor,
                                uncheckedColor = Color(0xFF475569),
                                checkmarkColor = Color.White
                            )
                        )
                        Text(month.title, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExamFormatAndRandomizationCard(
    cardBgColor: Color,
    mainActionBtnColor: Color,
    isRealExamMode: Boolean,
    questionOrderRandomized: Boolean,
    answerOptionRandomized: Boolean,
    avoidPreviouslyUsed: Boolean,
    hasCustomSections: Boolean,
    sectionTimersEnabled: Boolean,
    lockSectionsOnExpiry: Boolean,
    autoAdvanceSectionsOnExpiry: Boolean,
    onRealExamModeChange: (Boolean) -> Unit,
    onToggleQuestionOrder: () -> Unit,
    onToggleAnswerOptions: () -> Unit,
    onAvoidPreviouslyUsedChange: (Boolean) -> Unit,
    onToggleSectionTimers: () -> Unit,
    onToggleLockSectionsOnExpiry: () -> Unit,
    onToggleAutoAdvance: () -> Unit
) {
    Text(
        text = "3.5. Exam Format & Randomization",
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        color = Color(0xFF0F172A)
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("REAL_EXAM" to "Real Exam", "PRACTICE" to "Practice").forEach { (mode, text) ->
                    val selected = mode == if (isRealExamMode) "REAL_EXAM" else "PRACTICE"
                    Surface(
                        onClick = { onRealExamModeChange(mode == "REAL_EXAM") },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) mainActionBtnColor else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (selected) mainActionBtnColor else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = text,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.5.sp,
                                color = if (selected) Color.White else Color(0xFF0F172A)
                            )
                        }
                    }


                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Question Order" to questionOrderRandomized, "Answer Options" to answerOptionRandomized).forEach { (label, toggleValue) ->
                    Surface(
                        onClick = {
                            if (label == "Question Order") onToggleQuestionOrder()
                            else onToggleAnswerOptions()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (toggleValue) mainActionBtnColor else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (toggleValue) mainActionBtnColor else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$label: ${if (toggleValue) "On" else "Off"}",
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.5.sp,
                                color = if (toggleValue) Color.White else Color(0xFF0F172A)
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = { onAvoidPreviouslyUsedChange(!avoidPreviouslyUsed) },
                shape = RoundedCornerShape(10.dp),
                color = if (avoidPreviouslyUsed) mainActionBtnColor.copy(alpha = 0.1f) else Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, if (avoidPreviouslyUsed) mainActionBtnColor else Color(0xFFCBD5E1)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Avoid Previously Used Questions",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            "Prefer fresh Question Bank items not seen in prior papers",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    Switch(checked = avoidPreviouslyUsed, onCheckedChange = onAvoidPreviouslyUsedChange)
                }
            }

            if (hasCustomSections) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = sectionTimersEnabled,
                        onClick = onToggleSectionTimers,
                        label = { Text("Section Timers", fontSize = 11.5.sp) }
                    )
                    FilterChip(
                        selected = lockSectionsOnExpiry,
                        onClick = onToggleLockSectionsOnExpiry,
                        enabled = sectionTimersEnabled,
                        label = { Text("Lock on Expiry", fontSize = 11.5.sp) }
                    )
                    FilterChip(
                        selected = autoAdvanceSectionsOnExpiry,
                        onClick = onToggleAutoAdvance,
                        enabled = sectionTimersEnabled,
                        label = { Text("Auto-Advance", fontSize = 11.5.sp) }
                    )
                }
            }
        }
    }
}
