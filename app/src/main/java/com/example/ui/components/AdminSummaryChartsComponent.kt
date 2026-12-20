package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.AppTenantModel

/**
 * High-Level Summary Dashboard & Category Analytics Visualizer for 632 Exam Apps
 */
data class CategorySummaryData(
    val categoryName: String,
    val appCount: Int,
    val percentage: Float,
    val activeUserCount: Long,
    val color: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.School
)

data class RegionSummaryData(
    val regionName: String,
    val appCount: Int,
    val percentage: Float,
    val color: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSummaryDashboardCharts(
    modifier: Modifier = Modifier,
    onNavigateToAppsManagement: () -> Unit = {}
) {
    val allApps = SampleData.appsListState
    val totalAppsCount = remember(allApps.size) { allApps.size }

    // Palette of distinct colors for exam categories
    val categoryColors = remember {
        listOf(
            Color(0xFF2563EB), // APPSC - Vivid Blue
            Color(0xFF059669), // TSPSC - Emerald Green
            Color(0xFFD97706), // SSC - Amber Gold
            Color(0xFF7C3AED), // Banking - Royal Purple
            Color(0xFFDC2626), // UPSC - Crimson Red
            Color(0xFF0284C7), // Railways - Sky Blue
            Color(0xFFE11D48), // Teaching - Rose Red
            Color(0xFF0D9488), // Police & Defence - Teal
            Color(0xFF4F46E5), // Engineering - Indigo
            Color(0xFF854D0E), // Agriculture - Olive
            Color(0xFF6B21A8), // Law & Judicial - Deep Purple
            Color(0xFF374151)  // General & Other - Slate Gray
        )
    }

    // Category aggregation
    val categorySummaries = remember(allApps.size) {
        val grouped = allApps.groupBy { app ->
            val cat = app.category.trim()
            if (cat.isNotBlank()) cat else "Competitive Exams"
        }

        val total = totalAppsCount.coerceAtLeast(1)
        grouped.entries.mapIndexed { index, entry ->
            val count = entry.value.size
            val pct = (count.toFloat() / total.toFloat()) * 100f
            // Base user formula for realistic visualization based on app active users
            val totalUsers = entry.value.sumOf { app ->
                if (app.activeUsers > 0) app.activeUsers.toLong() else (1200..45000).random().toLong()
            }
            val color = categoryColors.getOrElse(index % categoryColors.size) { Color(0xFF2563EB) }
            val icon = when {
                entry.key.contains("APPSC", ignoreCase = true) || entry.key.contains("TSPSC", ignoreCase = true) -> Icons.Default.AccountBalance
                entry.key.contains("SSC", ignoreCase = true) -> Icons.Default.Work
                entry.key.contains("Banking", ignoreCase = true) -> Icons.Default.Payments
                entry.key.contains("UPSC", ignoreCase = true) -> Icons.Default.Shield
                entry.key.contains("Railway", ignoreCase = true) -> Icons.Default.Train
                entry.key.contains("Teach", ignoreCase = true) -> Icons.Default.MenuBook
                entry.key.contains("Police", ignoreCase = true) || entry.key.contains("Defence", ignoreCase = true) -> Icons.Default.MilitaryTech
                entry.key.contains("Engg", ignoreCase = true) || entry.key.contains("Tech", ignoreCase = true) -> Icons.Default.Engineering
                else -> Icons.Default.School
            }
            CategorySummaryData(
                categoryName = entry.key,
                appCount = count,
                percentage = pct,
                activeUserCount = totalUsers,
                color = color,
                icon = icon
            )
        }.sortedByDescending { it.appCount }
    }

    // Region aggregation
    val regionSummaries = remember(allApps.size) {
        val regionGrouped = allApps.groupBy { app ->
            val r = app.region.trim()
            if (r.isNotBlank()) r else "Pan-India"
        }
        val total = totalAppsCount.coerceAtLeast(1)
        regionGrouped.entries.mapIndexed { index, entry ->
            val count = entry.value.size
            val pct = (count.toFloat() / total.toFloat()) * 100f
            val color = categoryColors.getOrElse((index + 3) % categoryColors.size) { Color(0xFF059669) }
            RegionSummaryData(
                regionName = entry.key,
                appCount = count,
                percentage = pct,
                color = color
            )
        }.sortedByDescending { it.appCount }
    }

    val totalActiveUsers = remember(categorySummaries) {
        categorySummaries.sumOf { it.activeUserCount }
    }

    var selectedCategoryIndex by remember { mutableIntStateOf(-1) }
    var selectedChartTab by remember { mutableIntStateOf(0) } // 0: Category Donut, 1: User Distribution, 2: State Density

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFDF5)),
        border = BorderStroke(1.2.dp, Color(0xFFE2D8C3)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Dashboard Title Banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF065F46), Color(0xFF059669))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Analytics,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Platform Analytics Hub",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF062C22),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                color = Color(0xFF047857),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "$totalAppsCount APPS",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Live multi-app distribution across categories & states",
                            fontSize = 11.sp,
                            color = Color(0xFF059669),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onNavigateToAppsManagement,
                    modifier = Modifier
                        .size(34.dp)
                        .background(Color(0xFFE8F3EE), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowForward,
                        contentDescription = "Manage Apps",
                        tint = Color(0xFF047857),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Top Quick Stat Metric Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatPill(
                    label = "Total Apps",
                    value = "$totalAppsCount",
                    subtext = "Full Catalog",
                    icon = Icons.Default.Apps,
                    color = Color(0xFF2563EB),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatPill(
                    label = "Categories",
                    value = "${categorySummaries.size}",
                    subtext = "Exam Boards",
                    icon = Icons.Default.Category,
                    color = Color(0xFF059669),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatPill(
                    label = "Active Users",
                    value = formatCompactNumber(totalActiveUsers),
                    subtext = "Estimated Total",
                    icon = Icons.Default.Group,
                    color = Color(0xFFD97706),
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive View Selector Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF4EFE6), RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val chartTabs = listOf(
                    "Apps" to Icons.Default.PieChart,
                    "Users" to Icons.Default.BarChart,
                    "States" to Icons.Default.Map
                )
                chartTabs.forEachIndexed { index, (label, icon) ->
                    val isSelected = selectedChartTab == index
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedChartTab = index },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) Color.White else Color.Transparent,
                        shadowElevation = if (isSelected) 1.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) Color(0xFF047857) else Color(0xFF6B7280),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color(0xFF062C22) else Color(0xFF4B5563),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Tab Content Switcher
            when (selectedChartTab) {
                0 -> {
                    // Category Donut Chart Visualizer
                    CategoryDonutChartSection(
                        totalApps = totalAppsCount,
                        categorySummaries = categorySummaries,
                        selectedIndex = selectedCategoryIndex,
                        onSelectCategory = { selectedCategoryIndex = it }
                    )
                }
                1 -> {
                    // User Distribution Progress Bars
                    UserDistributionSection(
                        totalUsers = totalActiveUsers,
                        categorySummaries = categorySummaries
                    )
                }
                2 -> {
                    // State & Regional Density Bar Chart
                    StateDensityChartSection(
                        regionSummaries = regionSummaries,
                        totalApps = totalAppsCount
                    )
                }
            }

            // Detailed Selected Category Insight Card (if clicked)
            if (selectedCategoryIndex in categorySummaries.indices) {
                val selectedCat = categorySummaries[selectedCategoryIndex]
                Surface(
                    color = selectedCat.color.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, selectedCat.color.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(selectedCat.color),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = selectedCat.icon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = selectedCat.categoryName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF062C22)
                                )
                                Text(
                                    text = "${selectedCat.appCount} Apps (${String.format("%.1f", selectedCat.percentage)}% of total catalog)",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF374151)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatCompactNumber(selectedCat.activeUserCount),
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = selectedCat.color
                            )
                            Text(
                                text = "Active Users",
                                fontSize = 10.sp,
                                color = Color(0xFF6B7280)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom Compose Canvas Donut Chart Component
 */
@Composable
private fun CategoryDonutChartSection(
    totalApps: Int,
    categorySummaries: List<CategorySummaryData>,
    selectedIndex: Int,
    onSelectCategory: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "App Category Share Breakdown",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "Tap any category ring segment or legend to inspect count",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val donutSize = if (maxWidth < 360.dp) 134.dp else 160.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Interactive Donut Chart Canvas
                Box(
                    modifier = Modifier
                        .size(donutSize)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(categorySummaries) {
                            detectTapGestures { offset ->
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val dx = offset.x - center.x
                                val dy = offset.y - center.y
                                var angle = Math.toDegrees(Math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                if (angle < 0) angle += 360f

                                // Adjust angle offset (since drawing starts at -90deg)
                                var adjustedAngle = (angle + 90f) % 360f
                                var currentSweep = 0f

                                categorySummaries.forEachIndexed { idx, cat ->
                                    val sweep = (cat.appCount.toFloat() / totalApps.toFloat()) * 360f
                                    if (adjustedAngle >= currentSweep && adjustedAngle <= currentSweep + sweep) {
                                        onSelectCategory(idx)
                                        return@detectTapGestures
                                    }
                                    currentSweep += sweep
                                }
                            }
                        }
                ) {
                    val canvasWidth = size.width
                    val canvasHeight = size.height
                    val strokeWidth = 26.dp.toPx()
                    val radius = (minOf(canvasWidth, canvasHeight) - strokeWidth) / 2f
                    val center = Offset(canvasWidth / 2f, canvasHeight / 2f)

                    var startAngle = -90f

                    categorySummaries.forEachIndexed { index, cat ->
                        val sweepAngle = (cat.appCount.toFloat() / totalApps.toFloat()) * 360f
                        val isSelected = index == selectedIndex
                        val stroke = Stroke(
                            width = if (isSelected) strokeWidth + 6.dp.toPx() else strokeWidth,
                            cap = StrokeCap.Butt
                        )

                        drawArc(
                            color = if (selectedIndex >= 0 && !isSelected) cat.color.copy(alpha = 0.35f) else cat.color,
                            startAngle = startAngle,
                            sweepAngle = sweepAngle - 1.5f, // slight gap between slices
                            useCenter = false,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2, radius * 2),
                            style = stroke
                        )
                        startAngle += sweepAngle
                    }
                }

                // Center Ring Label
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "$totalApps",
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = Color(0xFF062C22)
                    )
                    Text(
                        text = "TOTAL APPS",
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = Color(0xFF047857),
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Scrollable Legend / Category List
            Column(
                modifier = Modifier
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                categorySummaries.take(5).forEachIndexed { index, cat ->
                    val isSelected = index == selectedIndex
                    Surface(
                        onClick = { onSelectCategory(if (isSelected) -1 else index) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) cat.color.copy(alpha = 0.12f) else Color(0xFFF9F6F0),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) cat.color else Color(0xFFE2D8C3)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(cat.color)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = cat.categoryName,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${cat.appCount} (${String.format("%.0f", cat.percentage)}%)",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = cat.color,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                if (categorySummaries.size > 5) {
                    Text(
                        text = "+ ${categorySummaries.size - 5} more exam categories",
                        fontSize = 10.sp,
                        color = Color(0xFF6B7280),
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }
        }
    }
}

/**
 * User Distribution Category Progress Breakdown
 */
@Composable
private fun UserDistributionSection(
    totalUsers: Long,
    categorySummaries: List<CategorySummaryData>
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Aspirant Distribution by Category",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "Estimated active student distribution across top exam boards",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categorySummaries.take(5).forEach { cat ->
                val userRatio = if (totalUsers > 0) cat.activeUserCount.toFloat() / totalUsers.toFloat() else 0f
                val animatedProgress by animateFloatAsState(
                    targetValue = userRatio.coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 600),
                    label = "UserProgress"
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF9F6F0),
                    border = BorderStroke(1.dp, Color(0xFFE2D8C3)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            ) {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    tint = cat.color,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = cat.categoryName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF062C22),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "(${cat.appCount})",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF6B7280),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                text = formatCompactNumber(cat.activeUserCount) + " Users",
                                fontWeight = FontWeight.Black,
                                fontSize = 11.5.sp,
                                color = cat.color,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Progress bar canvas
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE2E8F0))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedProgress)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(cat.color.copy(alpha = 0.8f), cat.color)
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * State & Regional App Density Canvas Bar Chart
 */
@Composable
private fun StateDensityChartSection(
    regionSummaries: List<RegionSummaryData>,
    totalApps: Int
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "State & Regional App Density",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "Number of tailored exam apps created per Indian state/region",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }
        }

        // Custom Canvas Bar Chart for regional density
        val topRegions = remember(regionSummaries) { regionSummaries.take(7) }
        val maxCount = remember(topRegions) { (topRegions.maxOfOrNull { it.appCount } ?: 1).coerceAtLeast(1) }

        Surface(
            color = Color(0xFFF9F6F0),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFE2D8C3)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    val canvasWidth = size.width
                    val canvasHeight = size.height
                    val barCount = topRegions.size
                    if (barCount == 0) return@Canvas

                    val availableWidth = canvasWidth
                    val barWidth = (availableWidth / barCount) * 0.55f
                    val spacing = (availableWidth - (barWidth * barCount)) / (barCount + 1)

                    topRegions.forEachIndexed { index, reg ->
                        val barHeight = (reg.appCount.toFloat() / maxCount.toFloat()) * (canvasHeight - 24.dp.toPx())
                        val x = spacing + index * (barWidth + spacing)
                        val y = canvasHeight - barHeight - 16.dp.toPx()

                        // Draw Bar Gradient
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(reg.color, reg.color.copy(alpha = 0.65f))
                            ),
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barHeight),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }

                // X-Axis Labels
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    topRegions.forEach { reg ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.widthIn(max = 45.dp)
                        ) {
                            Text(
                                text = reg.regionName.take(6),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${reg.appCount}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = reg.color
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Stat Pill
 */
@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    subtext: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(color),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.5.sp,
                    color = Color(0xFF062C22),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = Color(0xFF374151),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Format numbers compactly (e.g. 1.2M, 350K)
 */
private fun formatCompactNumber(number: Long): String {
    return when {
        number >= 1_000_000 -> String.format("%.2fM", number / 1_000_000.0)
        number >= 1_000 -> String.format("%.1fK", number / 1_000.0)
        else -> "$number"
    }
}
