package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AnimatableTarget
import com.example.util.AnimationConfigManager

@Composable
fun MotionStudioLivePreviewSandbox(
    selectedTarget: AnimatableTarget,
    modifier: Modifier = Modifier
) {
    val replayCount by AnimationConfigManager.replayTriggerCounter
    val slowMo by AnimationConfigManager.sandboxSlowMoFactor
    val previewSubTab = remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedTarget) {
        previewSubTab.intValue = when (selectedTarget) {
            AnimatableTarget.MCQ_QUESTION_CARDS,
            AnimatableTarget.MCQ_OPTION_CARDS,
            AnimatableTarget.ANSWER_FEEDBACK,
            AnimatableTarget.EXPLANATION_PANEL,
            AnimatableTarget.BUTTONS_CTAS -> 1

            AnimatableTarget.NAVIGATION_DRAWER,
            AnimatableTarget.LOADING_STATES,
            AnimatableTarget.RESULT_SUMMARY_SCORE -> 2

            else -> 0
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF7EFE4), // Warm Champagne Canvas
        border = BorderStroke(1.5.dp, Color(0xFFE5D2B8)),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFD5EFEA), // Pastel Teal badge
                        border = BorderStroke(1.dp, Color(0xFF99D5C9)),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PlayCircleFilled,
                                contentDescription = null,
                                tint = Color(0xFF0F766E),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Live Engine Preview",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            color = Color(0xFF2D232E)
                        )
                        Text(
                            text = "Interactive multi-screen motion stage",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF6D5A68)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1.0f to "1x", 0.5f to "0.5x", 0.25f to "0.25x").forEach { (factor, label) ->
                        val active = kotlin.math.abs(slowMo - factor) < 0.05f
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) Color(0xFF0F766E) else Color(0xFFEDE0D4),
                            border = BorderStroke(1.dp, if (active) Color(0xFF0D9488) else Color(0xFFD6C3B2)),
                            modifier = Modifier
                                .testTag("motion_studio_slowmo_$label")
                                .clickable {
                                    AnimationConfigManager.sandboxSlowMoFactor.value = factor
                                    AnimationConfigManager.triggerReplay()
                                }
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color(0xFFFFFDF9) else Color(0xFF3E303F),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { AnimationConfigManager.triggerReplay() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF9D4E6D), // Dusty Rose Berry accent
                            contentColor = Color(0xFFFFFDF9)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("motion_studio_replay_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay,
                            contentDescription = "Replay preview",
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Replay", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Hierarchy", "Quiz & Nav", "Drawer & Result").forEachIndexed { idx, label ->
                    val selected = previewSubTab.intValue == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Color(0xFF6B4C7B) else Color(0xFFEFE4EC), // Muted Mauve plum vs soft mauve
                        border = BorderStroke(
                            1.dp,
                            if (selected) Color(0xFF533863) else Color(0xFFD8C2D1)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { previewSubTab.intValue = idx }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                color = if (selected) Color(0xFFFFFDF9) else Color(0xFF433044),
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
                            )
                        }
                    }
                }
            }

            key(replayCount) {
                when (previewSubTab.intValue) {
                    0 -> PreviewHierarchyShowcase(replayCount = replayCount)
                    1 -> PreviewQuizAndNavShowcase(replayCount = replayCount)
                    else -> PreviewDrawerLoadingResultShowcase(replayCount = replayCount)
                }
            }
        }
    }
}

@Composable
private fun PreviewHierarchyShowcase(replayCount: Int) {
    var expanded by remember(replayCount) { mutableStateOf(true) }
    val chevronDeg by animateAccordionChevronRotation(isExpanded = expanded)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFF6E3E8), // Dusty Rose card
            border = BorderStroke(1.5.dp, Color(0xFFE2B8C6)),
            modifier = Modifier
                .fillMaxWidth()
                .premiumTargetAnimation(
                    target = AnimatableTarget.SUBJECT_CARDS,
                    index = 0,
                    triggerKey = replayCount
                )
                .premiumCardInteraction(
                    target = AnimatableTarget.SUBJECT_CARDS,
                    onClick = { expanded = !expanded }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Subject: Indian Polity (Tap to toggle accordion)",
                    color = Color(0xFF4A1D33),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = "Toggle accordion",
                    tint = Color(0xFF832D52),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        PremiumHeroExpandContainer(
            visible = expanded,
            target = AnimatableTarget.ACCORDION_EXPAND_COLLAPSE
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Unit 1: Constitutional Framework", "Unit 2: Fundamental Rights").forEachIndexed { idx, unitName ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFBE6D4), // Soft Peach card
                        border = BorderStroke(1.dp, Color(0xFFEEC5A3)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .cascadeDropItem(
                                index = idx,
                                target = AnimatableTarget.UNIT_CARDS,
                                triggerKey = replayCount
                            )
                            .premiumCardInteraction(target = AnimatableTarget.UNIT_CARDS)
                    ) {
                        Text(
                            text = "$unitName (${chevronDeg.toInt()}°)",
                            color = Color(0xFF5C2D12),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Topic: Preamble", "Set 1 (25 Qs)", "Subtopic: Liberty").forEachIndexed { i, title ->
                        val target = when (i) {
                            0 -> AnimatableTarget.TOPIC_CARDS
                            1 -> AnimatableTarget.SETS_CARDS
                            else -> AnimatableTarget.SUBTOPIC_CARDS
                        }
                        val (chipBg, chipBorder, chipText) = when (i) {
                            0 -> Triple(Color(0xFFE2EDE5), Color(0xFFB7D1BE), Color(0xFF234B33)) // Elegant Sage
                            1 -> Triple(Color(0xFFD9F0EC), Color(0xFFA7D8CF), Color(0xFF134E4A)) // Pastel Teal
                            else -> Triple(Color(0xFFEDE2EE), Color(0xFFCDB5D0), Color(0xFF4A2552)) // Muted Mauve
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = chipBg,
                            border = BorderStroke(1.dp, chipBorder),
                            modifier = Modifier
                                .weight(1f)
                                .cascadeDropItem(
                                    index = i,
                                    target = target,
                                    triggerKey = replayCount
                                )
                                .premiumCardInteraction(target = target)
                        ) {
                            Text(
                                text = title,
                                color = chipText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewQuizAndNavShowcase(replayCount: Int) {
    var questionIdx by remember(replayCount) { mutableIntStateOf(0) }
    var isForward by remember(replayCount) { mutableStateOf(true) }
    var selectedOption by remember(replayCount, questionIdx) { mutableStateOf<String?>(null) }
    val questionSpec = AnimationConfigManager.resolveSpec(AnimatableTarget.MCQ_QUESTION_CARDS)
    val slowMo by AnimationConfigManager.sandboxSlowMoFactor

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedContent(
            targetState = questionIdx,
            transitionSpec = {
                PremiumAnimationEngine.buildQuizQuestionTransition(
                    spec = questionSpec,
                    isForward = isForward,
                    slowMoFactor = slowMo
                )
            },
            label = "MotionStudioQuestionPreview"
        ) { qIdx ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF6EBD8), // Warm Champagne question card
                    border = BorderStroke(1.5.dp, Color(0xFFE2C799)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Q${qIdx + 1}. Which Article guarantees Equality before Law?",
                        color = Color(0xFF3B2816),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("A" to "Article 12 (Tap: Wrong)", "B" to "Article 14 (Tap: Correct)").forEachIndexed { oIdx, (key, label) ->
                        val isCorrect = key == "B"
                        val isSel = selectedOption == key
                        val (optBg, optBorder, optText) = when {
                            isSel && isCorrect -> Triple(Color(0xFFD7EFE2), Color(0xFF74B995), Color(0xFF14532D))
                            isSel && !isCorrect -> Triple(Color(0xFFF8DCE2), Color(0xFFE097A8), Color(0xFF7F1D1D))
                            else -> Triple(Color(0xFFF4EAE1), Color(0xFFD9C3B0), Color(0xFF3E2F23))
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = optBg,
                            border = BorderStroke(1.2.dp, optBorder),
                            modifier = Modifier
                                .weight(1f)
                                .premiumTargetAnimation(
                                    target = AnimatableTarget.MCQ_OPTION_CARDS,
                                    index = oIdx,
                                    triggerKey = "${replayCount}_$qIdx"
                                )
                                .premiumAnswerFeedback(
                                    isSelected = isSel,
                                    isCorrect = if (isSel) isCorrect else null,
                                    triggerKey = "${qIdx}_$selectedOption"
                                )
                                .premiumCardInteraction(
                                    target = AnimatableTarget.MCQ_OPTION_CARDS,
                                    onClick = { selectedOption = key }
                                )
                        ) {
                            Text(
                                text = label,
                                color = optText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    isForward = false
                    questionIdx = (questionIdx - 1).coerceAtLeast(0)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFEDE2EE),
                    contentColor = Color(0xFF4A2552)
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .buttonBounce(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Prev", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    isForward = true
                    questionIdx = (questionIdx + 1) % 3
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0F766E),
                    contentColor = Color(0xFFFFFDF9)
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .buttonBounce(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) {
                Text("Next Q", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun PreviewDrawerLoadingResultShowcase(replayCount: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Home", "Mock Tests", "Bookmarks").forEachIndexed { idx, navLabel ->
                val (bg, border, fg) = when (idx) {
                    0 -> Triple(Color(0xFFF6E3E8), Color(0xFFE2B8C6), Color(0xFF4A1D33))
                    1 -> Triple(Color(0xFFFBE6D4), Color(0xFFEEC5A3), Color(0xFF5C2D12))
                    else -> Triple(Color(0xFFE2EDE5), Color(0xFFB7D1BE), Color(0xFF234B33))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bg,
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier
                        .weight(1f)
                        .premiumTargetAnimation(
                            target = AnimatableTarget.NAVIGATION_DRAWER,
                            index = idx,
                            triggerKey = replayCount
                        )
                        .premiumCardInteraction(target = AnimatableTarget.NAVIGATION_DRAWER)
                ) {
                    Text(
                        text = navLabel,
                        color = fg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                FhdImageShimmer(modifier = Modifier.fillMaxSize())
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFD5EFEA), // Pastel Teal result card
                border = BorderStroke(1.5.dp, Color(0xFF8CCAC0)),
                modifier = Modifier
                    .weight(1f)
                    .premiumHeroExpand(
                        target = AnimatableTarget.RESULT_SUMMARY_SCORE,
                        isExpanded = true,
                        index = 0
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Score", color = Color(0xFF134E4A), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    AnimatedScoreCounter(
                        targetValue = 92,
                        suffix = "%",
                        fontSize = 18.sp,
                        color = Color(0xFF0F766E)
                    )
                }
            }
        }
    }
}
