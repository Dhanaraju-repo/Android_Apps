package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class HeaderLevel { SUBJECT, UNIT, TOPIC, SET, SUBTOPIC }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumSectionHeader(
    title: String = "",
    level: HeaderLevel = HeaderLevel.SUBJECT,
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    headerTheme: PremiumHeaderTheme? = null,
    useOriginalMinimalHeader: Boolean = false,
    rightAction: (@Composable () -> Unit)? = null
) {
    if (useOriginalMinimalHeader) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1260.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .premiumTargetAnimation(
                        target = com.example.model.AnimatableTarget.TOP_APP_BAR_HEADER,
                        index = 0
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("premium_section_back_button")
                            .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                                onBack()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF0F172A),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (onNavigateToHome != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, Color(0xFFDBEAFE)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("premium_section_home_button")
                                .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                                    onNavigateToHome()
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = "Go to Home",
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (rightAction != null) {
                    Box(contentAlignment = Alignment.CenterEnd) {
                        rightAction()
                    }
                }
            }
        }
        return
    }

    val theme = headerTheme ?: when (level) {
        HeaderLevel.SUBJECT -> PremiumHeaderThemes.SubjectUnits
        HeaderLevel.UNIT -> PremiumHeaderThemes.UnitTopics
        HeaderLevel.TOPIC -> PremiumHeaderThemes.TopicSets
        HeaderLevel.SET -> PremiumHeaderThemes.SetSubtopics
        HeaderLevel.SUBTOPIC -> PremiumHeaderThemes.SubtopicDetail
    }
    val levelEyebrow = when (level) {
        HeaderLevel.SUBJECT -> "SUBJECT"
        HeaderLevel.UNIT -> "UNIT"
        HeaderLevel.TOPIC -> "TOPIC"
        HeaderLevel.SET -> "SET"
        HeaderLevel.SUBTOPIC -> "SUBTOPIC"
    }

    PremiumPastelHeaderSurface(
        theme = theme,
        modifier = modifier.testTag("premium_section_header_${level.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .premiumTargetAnimation(
                    target = com.example.model.AnimatableTarget.TOP_APP_BAR_HEADER,
                    index = 0
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: Back & Home navigation pills
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = theme.buttonBgColor,
                    shadowElevation = 1.dp,
                    border = BorderStroke(1.dp, theme.buttonBorderColor),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("premium_section_back_button")
                        .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                            onBack()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = theme.inkColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (onNavigateToHome != null) {
                    Surface(
                        shape = CircleShape,
                        color = theme.buttonBgColor,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, theme.buttonBorderColor),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("premium_section_home_button")
                            .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                                onNavigateToHome()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = "Go to Home",
                                tint = theme.accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Center: Level eyebrow & section title
            if (title.isNotBlank()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = levelEyebrow,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        color = theme.accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = theme.inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            if (rightAction != null) {
                rightAction()
            }
        }
    }
}

/**
 * High-contrast, clearly visible screen-level top-right "100% FREE" badge.
 */
@Composable
fun ScreenFreeBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF15803D),
        border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.92f)),
        shadowElevation = 3.dp,
        modifier = modifier.testTag("screen_top_right_free_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.LockOpen,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "100% FREE",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.5.sp,
                letterSpacing = 0.4.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StatBadge(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .premiumTargetAnimation(
                target = com.example.model.AnimatableTarget.STATISTICS_BADGES_COUNTERS,
                index = 0
            )
            .background(Color(0xFFF8FAFC), RoundedCornerShape(if (isCompact) 8.dp else 12.dp))
            .border(BorderStroke(1.dp, color.copy(alpha = 0.2f)), RoundedCornerShape(if (isCompact) 8.dp else 12.dp))
            .padding(horizontal = if (isCompact) 4.dp else 8.dp, vertical = if (isCompact) 4.dp else 10.dp)
    ) {
        Text(
            text = value,
            style = if (isCompact) MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black) else MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
            color = color
        )
        if (!isCompact) {
            Spacer(modifier = Modifier.height(2.dp))
        }
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = if (isCompact) 9.sp else 11.sp),
            color = Color(0xFF64748B)
        )
    }
}

@Composable
fun ExactCardCountRow(
    unitsCount: Int = 0,
    topicsCount: Int = 0,
    subtopicsCount: Int = 0,
    mcqsCount: Int = 0,
    level: HeaderLevel, // SUBJECT, UNIT, TOPIC
    modifier: Modifier = Modifier,
    setsCount: Int = 0,
    customStats: List<CompactDashboardStat>? = null,
    entityTitle: String? = null
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isNarrow = maxWidth < 310.dp
        val isCompact = maxWidth < 350.dp
        val statCount = customStats?.size ?: when (level) {
            HeaderLevel.SUBJECT -> 4
            HeaderLevel.UNIT -> 3
            HeaderLevel.TOPIC -> 3
            else -> 3
        }
        val itemCount = statCount + if (entityTitle.isNullOrBlank()) 0 else 1
        val rowSpacing = when {
            isNarrow && itemCount >= 4 -> 3.5.dp
            isCompact && itemCount >= 4 -> 4.5.dp
            else -> 6.dp
        }
        val pillHorizontalPad = when {
            isNarrow && itemCount >= 4 -> 3.dp
            isCompact -> 4.dp
            else -> 6.dp
        }
        val iconSize = when {
            isNarrow && itemCount >= 4 -> 10.dp
            isCompact -> 11.dp
            else -> 12.dp
        }
        val valueFontSp = when {
            isNarrow && itemCount >= 4 -> 11.sp
            isCompact -> 11.5.sp
            else -> 12.5.sp
        }
        val labelFontSp = when {
            isNarrow && itemCount >= 4 -> 8.5.sp
            isCompact -> 9.sp
            else -> 9.8.sp
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(rowSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!entityTitle.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, Color(0xFF64748B).copy(alpha = 0.4f)),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .weight(1.25f)
                        .height(28.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = pillHorizontalPad),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = entityTitle,
                            color = Color(0xFF334155),
                            fontWeight = FontWeight.Bold,
                            fontSize = labelFontSp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (!customStats.isNullOrEmpty()) {
                customStats.forEach { stat ->
                    val isMcq = stat.isMcq || stat.label.equals("MCQs", ignoreCase = true)
                    val icon = stat.icon ?: when (stat.label.lowercase()) {
                        "units" -> Icons.Default.MenuBook
                        "topics" -> Icons.Default.Layers
                        "sets" -> Icons.Default.Assignment
                        "subtopics" -> Icons.Default.Category
                        "mcqs" -> Icons.Default.Quiz
                        "pdf", "pdfs", "document" -> Icons.Default.PictureAsPdf
                        "web url", "resource", "link", "links" -> Icons.Default.Link
                        else -> Icons.Default.Category
                    }
                    ExactCardStatBox(
                        icon = icon,
                        label = stat.label,
                        value = stat.value,
                        color = stat.color,
                        iconSizeDp = iconSize,
                        valueFontSize = valueFontSp,
                        labelFontSize = labelFontSp,
                        horizontalPadding = pillHorizontalPad,
                        customIconContent = if (isMcq) {
                            {
                                PremiumMcqSheetIcon(
                                    tint = stat.color,
                                    modifier = Modifier.size(iconSize)
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                if (level == HeaderLevel.SUBJECT) {
                    ExactCardStatBox(
                        icon = Icons.Default.MenuBook,
                        label = "Units",
                        value = "$unitsCount",
                        color = Color(0xFF2563EB), // Blue
                        iconSizeDp = iconSize,
                        valueFontSize = valueFontSp,
                        labelFontSize = labelFontSp,
                        horizontalPadding = pillHorizontalPad,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (level == HeaderLevel.SUBJECT || level == HeaderLevel.UNIT) {
                    ExactCardStatBox(
                        icon = Icons.Default.Layers,
                        label = "Topics",
                        value = "$topicsCount",
                        color = Color(0xFF7C3AED), // Purple
                        iconSizeDp = iconSize,
                        valueFontSize = valueFontSp,
                        labelFontSize = labelFontSp,
                        horizontalPadding = pillHorizontalPad,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (level == HeaderLevel.TOPIC) {
                    ExactCardStatBox(
                        icon = Icons.Default.Assignment,
                        label = "Sets",
                        value = "$setsCount",
                        color = com.example.ui.theme.EntityColorScheme.Tests.border,
                        iconSizeDp = iconSize,
                        valueFontSize = valueFontSp,
                        labelFontSize = labelFontSp,
                        horizontalPadding = pillHorizontalPad,
                        modifier = Modifier.weight(1f)
                    )
                    ExactCardStatBox(
                        icon = Icons.Default.Category,
                        label = "Subtopics",
                        value = "$subtopicsCount",
                        color = Color(0xFF7C3AED),
                        iconSizeDp = iconSize,
                        valueFontSize = valueFontSp,
                        labelFontSize = labelFontSp,
                        horizontalPadding = pillHorizontalPad,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    ExactCardStatBox(
                        icon = Icons.Default.Assignment,
                        label = "Sets",
                        value = "${if (setsCount > 0) setsCount else subtopicsCount}",
                        color = com.example.ui.theme.EntityColorScheme.Tests.border,
                        iconSizeDp = iconSize,
                        valueFontSize = valueFontSp,
                        labelFontSize = labelFontSp,
                        horizontalPadding = pillHorizontalPad,
                        modifier = Modifier.weight(1f)
                    )
                }
                ExactCardStatBox(
                    icon = Icons.Default.Quiz,
                    label = "MCQs",
                    value = "$mcqsCount",
                    color = com.example.ui.theme.EntityColorScheme.Mcqs.border,
                    iconSizeDp = iconSize,
                    valueFontSize = valueFontSp,
                    labelFontSize = labelFontSp,
                    horizontalPadding = pillHorizontalPad,
                    customIconContent = {
                        PremiumMcqSheetIcon(
                            tint = com.example.ui.theme.EntityColorScheme.Mcqs.border,
                            modifier = Modifier.size(iconSize)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun ExactCardStatBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    iconSizeDp: androidx.compose.ui.unit.Dp = 12.dp,
    valueFontSize: androidx.compose.ui.unit.TextUnit = 12.5.sp,
    labelFontSize: androidx.compose.ui.unit.TextUnit = 9.8.sp,
    horizontalPadding: androidx.compose.ui.unit.Dp = 6.dp,
    customIconContent: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
        shadowElevation = 1.dp,
        modifier = modifier.height(28.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding, vertical = 2.dp)
        ) {
            if (customIconContent != null) {
                customIconContent()
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(iconSizeDp)
                )
            }
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = valueFontSize
                ),
                color = color,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = labelFontSize
                ),
                color = color.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

