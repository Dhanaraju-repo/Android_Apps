package com.example.model

import androidx.compose.ui.graphics.Color

data class LiveDashboardMetricCardConfig(
    val title: String,
    val badgeText: String = "",
    val bgGradientStart: String,
    val bgGradientEnd: String,
    val borderColor: String,
    val accentGlowColor: String,
    val textColor: String = "#FFFFFF",
    val badgeBgColor: String = "#FFFFFF",
    val badgeTextColor: String,
    val overrideValue: Int? = null // Optional manual override for count
)

data class LiveDashboardConfig(
    val headerTitlePrefix: String = "LIVE CONTENT",
    val headerTitleSuffix: String = "DASHBOARD",
    val headerSubtitle: String = "Real-time question bank & syllabus metrics",
    val headerTitleColorHex: String = "#8A3B12",
    val headerSubtitleColorHex: String = "#7C4A2D",
    val liveIndicatorColor: String = "#10B981", // Vibrant emerald beacon
    val liveBankButtonText: String = "Live Bank",
    val liveBankButtonColor: String = "#FFFFFF",
    val containerBgStart: String = "#FFF4E6",
    val containerBgEnd: String = "#FFE2C2",
    val containerBorderColor: String = "#E8A15B",
    val containerBorderThicknessDp: Float = 1.5f,
    val containerCornerRadiusDp: Float = 16f,
    val targetAppIds: List<String> = listOf("ALL"),

    // 5 Individual Metric Cards (Subjects=Orange, Units=Blue, Topics=Purple, Tests=Green, MCQs=Pink)
    val subjectsCard: LiveDashboardMetricCardConfig = LiveDashboardMetricCardConfig(
        title = "Subjects",
        badgeText = "",
        bgGradientStart = "#FFF7ED",
        bgGradientEnd = "#FFF7ED",
        borderColor = "#F97316",
        accentGlowColor = "#F97316",
        textColor = "#9A3412",
        badgeBgColor = "#EA580C",
        badgeTextColor = "#FFFFFF"
    ),
    val unitsCard: LiveDashboardMetricCardConfig = LiveDashboardMetricCardConfig(
        title = "Units",
        badgeText = "",
        bgGradientStart = "#EFF6FF",
        bgGradientEnd = "#EFF6FF",
        borderColor = "#2563EB",
        accentGlowColor = "#2563EB",
        textColor = "#1E40AF",
        badgeBgColor = "#2563EB",
        badgeTextColor = "#FFFFFF"
    ),
    val topicsCard: LiveDashboardMetricCardConfig = LiveDashboardMetricCardConfig(
        title = "Topics",
        badgeText = "",
        bgGradientStart = "#F5F3FF",
        bgGradientEnd = "#F5F3FF",
        borderColor = "#7C3AED",
        accentGlowColor = "#7C3AED",
        textColor = "#5B21B6",
        badgeBgColor = "#7C3AED",
        badgeTextColor = "#FFFFFF"
    ),
    val practiceSetsCard: LiveDashboardMetricCardConfig = LiveDashboardMetricCardConfig(
        title = "Practice Sets",
        badgeText = "",
        bgGradientStart = "#F0FDF4",
        bgGradientEnd = "#F0FDF4",
        borderColor = "#16A34A",
        accentGlowColor = "#16A34A",
        textColor = "#166534",
        badgeBgColor = "#16A34A",
        badgeTextColor = "#FFFFFF"
    ),
    val totalMcqsCard: LiveDashboardMetricCardConfig = LiveDashboardMetricCardConfig(
        title = "Total MCQs",
        badgeText = "",
        bgGradientStart = "#FDF2F8",
        bgGradientEnd = "#FDF2F8",
        borderColor = "#EC4899",
        accentGlowColor = "#EC4899",
        textColor = "#9D174D",
        badgeBgColor = "#DB2777",
        badgeTextColor = "#FFFFFF"
    )
)

fun parseHexColor(hexString: String?, defaultColor: Color): Color {
    if (hexString.isNullOrBlank()) return defaultColor
    return try {
        val clean = hexString.trim()
        val formatted = if (clean.startsWith("#")) clean else "#$clean"
        Color(android.graphics.Color.parseColor(formatted))
    } catch (_: Exception) {
        defaultColor
    }
}
