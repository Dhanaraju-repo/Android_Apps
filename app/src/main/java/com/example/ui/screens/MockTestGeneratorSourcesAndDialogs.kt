package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.SampleData
import com.example.model.*
import com.example.ui.components.AppMotionSystem
import com.example.ui.components.cascadeDropItem
import com.example.util.MockTestEngine
import java.util.Locale

@Composable
internal fun SubjectSourceDrillDownCard(
    subject: Subject,
    cardBgColor: Color,
    mainActionBtnColor: Color,
    isSubjectSelected: Boolean,
    isEntireSelected: Boolean,
    isExpanded: Boolean,
    selectedUnitIds: Set<String>,
    selectedTopicIds: Set<String>,
    expandedUnits: Map<String, Boolean>,
    allQuestions: List<Question>,
    onToggleExpandSubject: () -> Unit,
    onToggleSubjectChecked: (Boolean) -> Unit,
    onSelectEntireSubject: () -> Unit,
    onSelectSelectiveUnits: () -> Unit,
    onToggleExpandUnit: (String) -> Unit,
    onToggleUnitChecked: (UnitModel, Boolean) -> Unit,
    onToggleTopicChecked: (UnitModel, TopicModel, Boolean) -> Unit
) {
    val totalAvailableInSub = remember(allQuestions, subject.id) {
        allQuestions.count { it.subjectId == subject.id && it.isActive }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(
            width = if (isSubjectSelected) 1.5.dp else 1.dp,
            color = if (isSubjectSelected) mainActionBtnColor else Color(0xFFCBD5E1)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpandSubject)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(mainActionBtnColor.copy(alpha = 0.10f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Book,
                        contentDescription = null,
                        tint = mainActionBtnColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subject.name,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Available MCQs: $totalAvailableInSub",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF334155)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isSubjectSelected,
                        onCheckedChange = onToggleSubjectChecked,
                        colors = CheckboxDefaults.colors(
                            checkedColor = mainActionBtnColor,
                            uncheckedColor = Color(0xFF475569),
                            checkmarkColor = Color.White
                        )
                    )
                    val subjChevronRotation = AppMotionSystem.animateAccordionChevronRotation(
                        isExpanded = isExpanded,
                        label = "MockGenSubjectChevron_${subject.id}"
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = "Expand",
                        tint = Color(0xFF334155),
                        modifier = Modifier.rotate(subjChevronRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = AppMotionSystem.cascadeContainerEnterTransition(),
                exit = AppMotionSystem.cascadeContainerExitTransition()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSelectEntireSubject,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isEntireSelected) mainActionBtnColor else Color.White,
                                contentColor = if (isEntireSelected) Color.White else Color(0xFF0F172A)
                            ),
                            border = BorderStroke(1.dp, if (isEntireSelected) mainActionBtnColor else Color(0xFFCBD5E1)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)
                        ) {
                            Text("Option A: Entire Subject", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }

                        Button(
                            onClick = onSelectSelectiveUnits,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSubjectSelected && !isEntireSelected) mainActionBtnColor else Color.White,
                                contentColor = if (isSubjectSelected && !isEntireSelected) Color.White else Color(0xFF0F172A)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isSubjectSelected && !isEntireSelected) mainActionBtnColor else Color(0xFFCBD5E1)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)
                        ) {
                            Text("Option B: Selective Units", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (isSubjectSelected && !isEntireSelected) {
                        Text(
                            text = "Units under ${subject.name}",
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.padding(top = 4.dp)
                        )

                        subject.units.forEachIndexed { unitIdx, unit ->
                            SubjectUnitDrillDownRow(
                                subjectId = subject.id,
                                unit = unit,
                                unitIdx = unitIdx,
                                isParentExpanded = isExpanded,
                                isUnitSelected = unit.id in selectedUnitIds,
                                isUnitExpanded = expandedUnits[unit.id] == true,
                                selectedTopicIds = selectedTopicIds,
                                allQuestions = allQuestions,
                                mainActionBtnColor = mainActionBtnColor,
                                onToggleExpandUnit = { onToggleExpandUnit(unit.id) },
                                onToggleUnitChecked = { checked -> onToggleUnitChecked(unit, checked) },
                                onToggleTopicChecked = { topic, checked -> onToggleTopicChecked(unit, topic, checked) }
                            )
                        }
                    } else if (!isSubjectSelected) {
                        Text(
                            text = "Please check this Subject's header box to enable selections.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color(0xFF334155)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectUnitDrillDownRow(
    subjectId: String,
    unit: UnitModel,
    unitIdx: Int,
    isParentExpanded: Boolean,
    isUnitSelected: Boolean,
    isUnitExpanded: Boolean,
    selectedTopicIds: Set<String>,
    allQuestions: List<Question>,
    mainActionBtnColor: Color,
    onToggleExpandUnit: () -> Unit,
    onToggleUnitChecked: (Boolean) -> Unit,
    onToggleTopicChecked: (TopicModel, Boolean) -> Unit
) {
    val totalInUnit = remember(allQuestions, subjectId, unit.id) {
        allQuestions.count { it.subjectId == subjectId && it.unitId == unit.id && it.isActive }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cascadeDropItem(visible = isParentExpanded, index = unitIdx)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpandUnit)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = unit.name, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Color(0xFF0F172A))
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Available Qs: $totalInUnit",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF334155)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = isUnitSelected,
                    onCheckedChange = onToggleUnitChecked,
                    colors = CheckboxDefaults.colors(
                        checkedColor = mainActionBtnColor,
                        uncheckedColor = Color(0xFF475569),
                        checkmarkColor = Color.White
                    )
                )
                val unitChevronRotation = AppMotionSystem.animateAccordionChevronRotation(
                    isExpanded = isUnitExpanded,
                    label = "MockGenUnitChevron_${unit.id}"
                )
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = "Expand Unit",
                    tint = Color(0xFF334155),
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(unitChevronRotation)
                )
            }
        }

        AnimatedVisibility(
            visible = isUnitExpanded,
            enter = AppMotionSystem.cascadeContainerEnterTransition(),
            exit = AppMotionSystem.cascadeContainerExitTransition()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF8FAFC))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Topics under ${unit.name}",
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = Color(0xFF0F172A)
                )

                unit.topics.forEachIndexed { topicIdx, topic ->
                    val isTopicSelected = topic.id in selectedTopicIds
                    val totalInTopic = remember(allQuestions, subjectId, unit.id, topic.id) {
                        allQuestions.count {
                            it.subjectId == subjectId && it.unitId == unit.id && it.topicId == topic.id && it.isActive
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .cascadeDropItem(visible = isUnitExpanded, index = topicIdx)
                            .padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = topic.name, fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Color(0xFF0F172A))
                            Text(text = "Available Qs: $totalInTopic", fontSize = 11.sp, fontWeight = FontWeight.Normal, color = Color(0xFF475569))
                        }

                        Checkbox(
                            checked = isTopicSelected,
                            onCheckedChange = { checked -> onToggleTopicChecked(topic, checked) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = mainActionBtnColor,
                                uncheckedColor = Color(0xFF475569),
                                checkmarkColor = Color.White
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CurrentAffairsSourceCard(
    cardBgColor: Color,
    mainActionBtnColor: Color,
    selectedEntireCurrentAffairs: Boolean,
    selectedCAContractMonths: Set<String>,
    allQuestions: List<Question>,
    getQuestionsForMonth: (MonthlyCurrentAffairsModel, List<Question>) -> List<Question>,
    onToggleAllCurrentAffairs: (Boolean) -> Unit,
    onSelectMonthMode: () -> Unit,
    onToggleMonth: (String, Boolean) -> Unit
) {
    Text(
        text = "Current Affairs Selection",
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        color = Color(0xFF0F172A),
        modifier = Modifier.padding(top = 8.dp)
    )

    val caMonths = remember { SampleData.getMonthlyCurrentAffairs() }
    val totalCaQuestionsCount = remember(allQuestions) {
        allQuestions.count { it.subjectId == "subj-current-affairs" && it.isActive }
    }
    var isCaExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(
            width = if (selectedEntireCurrentAffairs || selectedCAContractMonths.isNotEmpty()) 1.5.dp else 1.dp,
            color = if (selectedEntireCurrentAffairs || selectedCAContractMonths.isNotEmpty()) mainActionBtnColor else Color(0xFFCBD5E1)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isCaExpanded = !isCaExpanded }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(mainActionBtnColor.copy(alpha = 0.10f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Newspaper,
                        contentDescription = null,
                        tint = mainActionBtnColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Current Affairs", fontWeight = FontWeight.Medium, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "Available Qs: $totalCaQuestionsCount", fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Color(0xFF334155))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = selectedEntireCurrentAffairs,
                        onCheckedChange = onToggleAllCurrentAffairs,
                        colors = CheckboxDefaults.colors(
                            checkedColor = mainActionBtnColor,
                            uncheckedColor = Color(0xFF475569),
                            checkmarkColor = Color.White
                        )
                    )
                    Icon(
                        imageVector = if (isCaExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expand CA",
                        tint = Color(0xFF334155)
                    )
                }
            }

            AnimatedVisibility(visible = isCaExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onToggleAllCurrentAffairs(true) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedEntireCurrentAffairs) mainActionBtnColor else Color.White,
                                contentColor = if (selectedEntireCurrentAffairs) Color.White else Color(0xFF0F172A)
                            ),
                            border = BorderStroke(1.dp, if (selectedEntireCurrentAffairs) mainActionBtnColor else Color(0xFFCBD5E1)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)
                        ) {
                            Text("Option A: All Months", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }

                        Button(
                            onClick = onSelectMonthMode,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (!selectedEntireCurrentAffairs) mainActionBtnColor else Color.White,
                                contentColor = if (!selectedEntireCurrentAffairs) Color.White else Color(0xFF0F172A)
                            ),
                            border = BorderStroke(1.dp, if (!selectedEntireCurrentAffairs) mainActionBtnColor else Color(0xFFCBD5E1)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)
                        ) {
                            Text("Option B: Select Months", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (!selectedEntireCurrentAffairs) {
                        Text(
                            text = "Select Months",
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.padding(top = 4.dp)
                        )

                        caMonths.forEach { month ->
                            val monthId = "ca-month-${month.id}"
                            val isMonthSelected = monthId in selectedCAContractMonths
                            val monthQuestionsCount = remember(allQuestions, month.id) {
                                getQuestionsForMonth(month, allQuestions).size
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(text = month.title, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Color(0xFF0F172A))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Available Qs: $monthQuestionsCount",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = Color(0xFF334155)
                                    )
                                }

                                Checkbox(
                                    checked = isMonthSelected,
                                    onCheckedChange = { checked -> onToggleMonth(monthId, checked) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = mainActionBtnColor,
                                        uncheckedColor = Color(0xFF475569),
                                        checkmarkColor = Color.White
                                    )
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
internal fun QuestionCountAndAllocationCard(
    cardBgColor: Color,
    mainActionBtnColor: Color,
    textFieldColors: TextFieldColors,
    eligiblePool: List<Question>,
    requestedQuestionsCount: Int,
    customTotalInput: String,
    selectedSubjectIds: Set<String>,
    selectedEntireCurrentAffairs: Boolean,
    selectedCAContractMonths: Set<String>,
    subjectManualAllocations: Map<String, Int>,
    caManualAllocation: Int,
    onSelectPresetCount: (Int) -> Unit,
    onCustomTotalInputChange: (String) -> Unit,
    onAutoDistribute: (Int) -> Unit,
    onSubjectAllocationChange: (String, Int) -> Unit,
    onCaAllocationChange: (Int) -> Unit,
    onBalanceEvenly: () -> Unit,
    onMatchTotalToAllocated: (Int) -> Unit
) {
    val context = LocalContext.current
    Text(
        text = "5. Question Count & Pattern Allocation",
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        color = Color(0xFF0F172A),
        modifier = Modifier.padding(top = 8.dp)
    )

    val availablePoolCount = eligiblePool.size
    val isInsufficient = availablePoolCount < requestedQuestionsCount
    val hasCa = selectedEntireCurrentAffairs || selectedCAContractMonths.isNotEmpty()
    val noSelection = !hasCa && selectedSubjectIds.isEmpty()
    val totalAllocated = selectedSubjectIds.sumOf { subjectManualAllocations[it] ?: 0 } + (if (hasCa) caManualAllocation else 0)
    val isAllocationMatched = (totalAllocated == requestedQuestionsCount) && (totalAllocated > 0)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(
            width = 1.dp,
            color = if (isInsufficient || (!isAllocationMatched && !noSelection)) Color(0xFFF59E0B) else Color(0xFFCBD5E1)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Total Question Pool Available:",
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    color = Color(0xFF0F172A)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isInsufficient) Color(0xFFDC2626) else Color(0xFF0D5C46))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "$availablePoolCount Unique Qs",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Set Total Number of Questions:",
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(50, 100, 150, 200).forEach { amount ->
                    val isSelected = requestedQuestionsCount == amount
                    Surface(
                        onClick = { onSelectPresetCount(amount) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) mainActionBtnColor else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (isSelected) mainActionBtnColor else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (amount == 150) "150 Std" else "$amount Qs",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF0F172A),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = customTotalInput,
                    onValueChange = onCustomTotalInputChange,
                    label = { Text("Custom Total Questions", fontSize = 12.sp) },
                    placeholder = { Text("e.g. 150, 200") },
                    textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A)),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    colors = textFieldColors,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Button(
                    onClick = {
                        val parsed = customTotalInput.toIntOrNull() ?: requestedQuestionsCount
                        onAutoDistribute(parsed)
                        Toast.makeText(context, "Evenly distributed across selections", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB), contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Auto-Distribute", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Manual Subject-wise Question Allocation:",
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Specify exact questions per subject and current affairs to match your exam pattern.",
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                color = Color(0xFF334155)
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (selectedSubjectIds.isEmpty() && !hasCa) {
                Text(
                    text = "Select at least one Subject or Current Affairs above to allocate questions.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF475569),
                    fontStyle = FontStyle.Italic
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectedSubjectIds.forEach { subId ->
                        val subj = SampleData.subjectsState.find { it.id == subId }
                        val count = subjectManualAllocations[subId] ?: 0
                        val subPoolSize = eligiblePool.count { it.subjectId == subId }
                        AllocationStepperRow(
                            title = subj?.name ?: "Subject",
                            poolSize = subPoolSize,
                            count = count,
                            containerColor = Color(0xFFF8FAFC),
                            borderColor = Color(0xFFCBD5E1),
                            titleColor = Color(0xFF0F172A),
                            inputBorderColor = Color(0xFF94A3B8),
                            accentColor = mainActionBtnColor,
                            onValueChange = { onSubjectAllocationChange(subId, it) }
                        )
                    }

                    if (hasCa) {
                        val caPoolSize = eligiblePool.count { it.subjectId == "subj-current-affairs" }
                        AllocationStepperRow(
                            title = "Current Affairs",
                            poolSize = caPoolSize,
                            count = caManualAllocation,
                            containerColor = Color(0xFFFFFBEB),
                            borderColor = Color(0xFFFCD34D),
                            titleColor = Color(0xFF78350F),
                            inputBorderColor = Color(0xFFD97706),
                            accentColor = Color(0xFFB45309),
                            onValueChange = onCaAllocationChange
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            AllocationValidationBanner(
                noSelection = noSelection,
                isAllocationMatched = isAllocationMatched,
                totalAllocated = totalAllocated,
                requestedQuestionsCount = requestedQuestionsCount,
                mainActionBtnColor = mainActionBtnColor,
                onBalanceEvenly = onBalanceEvenly,
                onMatchTotalToAllocated = { onMatchTotalToAllocated(totalAllocated) }
            )

            if (isInsufficient) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color(0xFFFEF2F2),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Error, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Available pool has only $availablePoolCount questions. Select additional units/topics or lower the question target.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color(0xFF991B1B)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllocationStepperRow(
    title: String,
    poolSize: Int,
    count: Int,
    containerColor: Color,
    borderColor: Color,
    titleColor: Color,
    inputBorderColor: Color,
    accentColor: Color,
    onValueChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = titleColor)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Pool Available: $poolSize Qs",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = if (count > poolSize) Color(0xFFDC2626) else Color(0xFF334155)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { if (count > 0) onValueChange(count - 5.coerceAtMost(count)) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease", tint = Color(0xFF334155))
                }

                var textVal by remember(count) { mutableStateOf(count.toString()) }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.2.dp, inputBorderColor),
                    modifier = Modifier
                        .width(66.dp)
                        .height(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        BasicTextField(
                            value = textVal,
                            onValueChange = { nv ->
                                val filtered = nv.filter { it.isDigit() }
                                textVal = filtered
                                onValueChange(filtered.toIntOrNull() ?: 0)
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            cursorBrush = SolidColor(accentColor),
                            textStyle = TextStyle(
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = Color(0xFF0F172A)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                IconButton(onClick = { onValueChange(count + 5) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase", tint = accentColor)
                }
            }
        }
    }
}

@Composable
private fun AllocationValidationBanner(
    noSelection: Boolean,
    isAllocationMatched: Boolean,
    totalAllocated: Int,
    requestedQuestionsCount: Int,
    mainActionBtnColor: Color,
    onBalanceEvenly: () -> Unit,
    onMatchTotalToAllocated: () -> Unit
) {
    if (noSelection) {
        Surface(
            color = Color(0xFFFEF3C7),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFFFCD34D)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Please select at least one subject or current affairs to configure test.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF78350F)
                )
            }
        }
    } else if (isAllocationMatched) {
        Surface(
            color = Color(0xFFF0FDF4),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFF86EFAC)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "✓ Perfect Match: $totalAllocated / $requestedQuestionsCount Questions",
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = Color(0xFF14532D)
                    )
                    Text(
                        text = "Subject-wise & Current Affairs quantities match the total test pattern 100%.",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF166534)
                    )
                }
            }
        }
    } else {
        Surface(
            color = if (totalAllocated < requestedQuestionsCount) Color(0xFFFFFBEB) else Color(0xFFFEF2F2),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (totalAllocated < requestedQuestionsCount) Color(0xFFFCD34D) else Color(0xFFFCA5A5)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (totalAllocated < requestedQuestionsCount) Icons.Default.Info else Icons.Default.Error,
                        contentDescription = null,
                        tint = if (totalAllocated < requestedQuestionsCount) Color(0xFFB45309) else Color(0xFFDC2626),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (totalAllocated < requestedQuestionsCount) {
                            "Under-allocated: $totalAllocated / $requestedQuestionsCount Qs (Need ${requestedQuestionsCount - totalAllocated} more)"
                        } else {
                            "Over-allocated: $totalAllocated / $requestedQuestionsCount Qs (Reduce by ${totalAllocated - requestedQuestionsCount})"
                        },
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = if (totalAllocated < requestedQuestionsCount) Color(0xFF78350F) else Color(0xFF991B1B)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onBalanceEvenly,
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF0F172A)),
                        border = BorderStroke(1.dp, Color(0xFF94A3B8)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Text("Balance Evenly", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                    }

                    Button(
                        onClick = onMatchTotalToAllocated,
                        colors = ButtonDefaults.buttonColors(containerColor = mainActionBtnColor, contentColor = Color.White),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Text("Set Total to $totalAllocated Qs", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReviewAndFinalizePaperCard(
    cardBgColor: Color,
    mainActionBtnColor: Color,
    generateButtonText: String,
    paperTitleInput: String,
    selectedMockTestMode: MockTestMode,
    selectedCategory: SyllabusCategory,
    customSections: List<CustomMockTestSection>,
    hasIndependentSectionalMode: Boolean,
    sectionValidation: MockTestEngine.EngineValidationResult?,
    effectiveQuestions: Int,
    effectiveDuration: Int,
    effectiveMarks: Double,
    isRealExamMode: Boolean,
    isAllocationMatched: Boolean,
    isInsufficient: Boolean,
    totalAllocated: Int,
    requestedQuestionsCount: Int,
    isGenerationEnabled: Boolean,
    onSaveDraftClick: () -> Unit,
    onReviewAndEditClick: () -> Unit,
    onGenerateClick: () -> Unit
) {
    Text(
        text = "6. Review & Finalize Exam Paper",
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
            Text(text = "Exam Paper Blueprint Summary", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color(0xFF0F172A))
            Spacer(modifier = Modifier.height(10.dp))

            listOf(
                "Paper Title" to paperTitleInput.ifBlank { "${selectedCategory.label} Custom Paper" },
                "Test Type" to selectedMockTestMode.displayName,
                "Category" to selectedCategory.label,
                "Custom Sections" to if (hasIndependentSectionalMode) "${customSections.size} Independent Sections" else "${customSections.size} Sections",
                "Total Questions" to "$effectiveQuestions Qs",
                "Total Duration" to "$effectiveDuration Minutes",
                "Maximum Marks" to "${"%.1f".format(Locale.US, effectiveMarks)} Marks",
                "Mode" to if (isRealExamMode) "Real Exam CBT" else "Practice Mode",
                "Validation Status" to when {
                    hasIndependentSectionalMode && sectionValidation?.isValid == true -> "✓ All Sections Ready"
                    hasIndependentSectionalMode -> sectionValidation?.issues?.firstOrNull()?.detailMessage ?: "Check Section Settings"
                    isAllocationMatched && !isInsufficient -> "✓ Pool Verified ($totalAllocated/$requestedQuestionsCount)"
                    else -> "Configure Sources Above"
                }
            ).forEach { (label, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = label, fontSize = 12.5.sp, color = Color(0xFF334155))
                    Text(
                        text = value,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 200.dp),
                        textAlign = TextAlign.End
                    )
                }
            }

            if (hasIndependentSectionalMode && sectionValidation != null && sectionValidation.issues.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color(0xFFFEF2F2),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sectionValidation.issues.take(4).forEach { issue ->
                            Text(
                                text = "• ${issue.detailMessage.ifBlank { "${issue.sourceName}: ${issue.available}/${issue.requested}" }}",
                                fontSize = 12.sp,
                                color = Color(0xFF991B1B)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onSaveDraftClick,
                    enabled = isGenerationEnabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_draft_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Draft", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = onReviewAndEditClick,
                    enabled = isGenerationEnabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("preview_edit_paper_button")
                ) {
                    Icon(Icons.Default.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Review & Edit", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onGenerateClick,
                enabled = isGenerationEnabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = mainActionBtnColor,
                    contentColor = Color.White,
                    disabledContainerColor = Color(0xFFE2E8F0),
                    disabledContentColor = Color(0xFF475569)
                ),
                shape = RoundedCornerShape(12.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("generate_exam_paper_button")
            ) {
                Icon(
                    imageVector = Icons.Default.FlashOn,
                    contentDescription = null,
                    tint = if (isGenerationEnabled) Color.White else Color(0xFF475569)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = generateButtonText.ifBlank { "Generate Exam Paper" },
                    fontWeight = FontWeight.SemiBold,
                    color = if (isGenerationEnabled) Color.White else Color(0xFF475569),
                    fontSize = 14.5.sp
                )
            }
        }
    }
}

@Composable
internal fun TemplatePickerDialog(
    activeAppId: String,
    activeAppName: String,
    savedTemplates: List<ExamTemplate>,
    onDismiss: () -> Unit,
    onSelectTemplate: (ExamTemplate) -> Unit
) {
    val builtIn = remember(activeAppId, activeAppName) {
        MockTestEngine.builtInExamTemplates(activeAppId, activeAppName)
    }
    val combinedTemplates = remember(builtIn, savedTemplates) {
        savedTemplates + builtIn
    }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Exam Pattern Templates", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close Templates")
                    }
                }
                combinedTemplates.forEach { tpl ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTemplate(tpl) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(tpl.templateName, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                            Text(
                                text = tpl.description.ifBlank { "${tpl.totalQuestions} Qs • ${tpl.durationMinutes}m • +${tpl.positiveMarks}/-${tpl.negativeMarks}" },
                                fontSize = 11.5.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SaveTemplateDialog(
    templateNameInput: String,
    templateDescInput: String,
    mainActionBtnColor: Color,
    onTemplateNameChange: (String) -> Unit,
    onTemplateDescChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Reusable Pattern Template", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = templateNameInput,
                    onValueChange = onTemplateNameChange,
                    label = { Text("Template Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = templateDescInput,
                    onValueChange = onTemplateDescChange,
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSave,
                colors = ButtonDefaults.buttonColors(containerColor = mainActionBtnColor)
            ) {
                Text("Save Template", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun PaperGeneratedSuccessDialog(
    test: GeneratedMockTest,
    mainActionBtnColor: Color,
    accentThemeColor: Color,
    onDismiss: () -> Unit,
    onStartTest: () -> Unit,
    onReviewAndEdit: () -> Unit,
    onOpenPdfExport: () -> Unit,
    onOpenSavedLibrary: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(accentThemeColor.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Exam Paper Ready!",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "${test.title} (v${test.paperVersion}) • ${test.totalQuestions} Questions • ${test.durationMinutes} mins is saved and ready.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onStartTest,
                    colors = ButtonDefaults.buttonColors(containerColor = mainActionBtnColor, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Start Examination Now", fontWeight = FontWeight.Medium, color = Color.White, fontSize = 13.5.sp)
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onReviewAndEdit,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Review & Edit Questions", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onOpenPdfExport,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A), contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(imageVector = Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PDF Export Studio (4 PDFs)", fontWeight = FontWeight.Medium, color = Color.White, fontSize = 13.5.sp)
                }

                Spacer(modifier = Modifier.height(10.dp))

                TextButton(onClick = onOpenSavedLibrary, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Saved Papers Library", fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                }
            }
        }
    }
}
