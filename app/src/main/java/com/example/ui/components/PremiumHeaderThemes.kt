package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Defines a distinctive, harmonious pastel gradient identity for a screen header.
 * Every applicable screen across Learning Academy uses its own unique combination
 * so navigation feels refined, colourful, and instantly recognizable.
 */
data class PremiumHeaderTheme(
    val startColor: Color,
    val midColor: Color,
    val endColor: Color,
    val borderColor: Color,
    val inkColor: Color,
    val subtitleColor: Color,
    val accentColor: Color,
    val buttonBgColor: Color,
    val buttonBorderColor: Color,
    val emblemBgColor: Color = buttonBgColor,
    val emblemBorderColor: Color = buttonBorderColor
) {
    fun gradientBrush(): Brush = Brush.horizontalGradient(
        colors = listOf(startColor, midColor, endColor)
    )
}

/**
 * Centralized registry of unique pastel gradient header themes for every applicable screen.
 * Intentionally excluded screens (Home, Subscription Plans, Payment Gateway, Login) do not use this.
 */
object PremiumHeaderThemes {

    // ── Syllabus Hierarchy Screens ──────────────────────────────────────────
    /** Subjects / Subject Units Explorer — Sky Breeze */
    val SubjectUnits = PremiumHeaderTheme(
        startColor = Color(0xFFD9EEFF),
        midColor = Color(0xFFE5F6FF),
        endColor = Color(0xFFDFF8F3),
        borderColor = Color(0xFF9ACBEF),
        inkColor = Color(0xFF0C3559),
        subtitleColor = Color(0xFF285B84),
        accentColor = Color(0xFF0369A1),
        buttonBgColor = Color(0xFFEFF8FF),
        buttonBorderColor = Color(0xFF93C5FD)
    )

    /** Unit Topics Explorer — Fresh Mint */
    val UnitTopics = PremiumHeaderTheme(
        startColor = Color(0xFFD6F5E8),
        midColor = Color(0xFFE4FAF2),
        endColor = Color(0xFFDCEFF9),
        borderColor = Color(0xFF8FD7B9),
        inkColor = Color(0xFF0E3F33),
        subtitleColor = Color(0xFF2A6958),
        accentColor = Color(0xFF047857),
        buttonBgColor = Color(0xFFEEFBF5),
        buttonBorderColor = Color(0xFF86EFAC)
    )

    /** Topic Sets Screen — Soft Lavender */
    val TopicSets = PremiumHeaderTheme(
        startColor = Color(0xFFE7DDFF),
        midColor = Color(0xFFF0E8FF),
        endColor = Color(0xFFFBECFA),
        borderColor = Color(0xFFC2AEF4),
        inkColor = Color(0xFF331E63),
        subtitleColor = Color(0xFF5A3F93),
        accentColor = Color(0xFF6D28D9),
        buttonBgColor = Color(0xFFF6F2FF),
        buttonBorderColor = Color(0xFFC4B5FD)
    )

    /** Set Subtopics Screen — Warm Peach */
    val SetSubtopics = PremiumHeaderTheme(
        startColor = Color(0xFFFFE4D1),
        midColor = Color(0xFFFFEFE3),
        endColor = Color(0xFFFFE5EE),
        borderColor = Color(0xFFF4BC96),
        inkColor = Color(0xFF5C2611),
        subtitleColor = Color(0xFF89472B),
        accentColor = Color(0xFFC2410C),
        buttonBgColor = Color(0xFFFFF5EE),
        buttonBorderColor = Color(0xFFFDBA74)
    )

    /** Generic Subtopic / Blocked PDF Notice — Seafoam Aqua */
    val SubtopicDetail = PremiumHeaderTheme(
        startColor = Color(0xFFD2F3F0),
        midColor = Color(0xFFE3F8F6),
        endColor = Color(0xFFE1EDFF),
        borderColor = Color(0xFF88D2CA),
        inkColor = Color(0xFF0E3D3F),
        subtitleColor = Color(0xFF2A6669),
        accentColor = Color(0xFF0F766E),
        buttonBgColor = Color(0xFFEDFBF9),
        buttonBorderColor = Color(0xFF5EEAD4)
    )

    // ── Side Navigation Screens ─────────────────────────────────────────────
    /** My Profile — Soft Rose Apricot */
    val Profile = PremiumHeaderTheme(
        startColor = Color(0xFFFFDFEB),
        midColor = Color(0xFFFFECF1),
        endColor = Color(0xFFFFE8D6),
        borderColor = Color(0xFFF0B2C7),
        inkColor = Color(0xFF581825),
        subtitleColor = Color(0xFF88394B),
        accentColor = Color(0xFFBE185D),
        buttonBgColor = Color(0xFFFFF3F7),
        buttonBorderColor = Color(0xFFF9A8D4)
    )

    /** Legal Document Viewer inside Profile — Blush Periwinkle */
    val ProfileLegalViewer = PremiumHeaderTheme(
        startColor = Color(0xFFE9E2F8),
        midColor = Color(0xFFF5E9F3),
        endColor = Color(0xFFFFE7EC),
        borderColor = Color(0xFFCDBAE6),
        inkColor = Color(0xFF3E1C47),
        subtitleColor = Color(0xFF6E4378),
        accentColor = Color(0xFF86198F),
        buttonBgColor = Color(0xFFFAF3FC),
        buttonBorderColor = Color(0xFFD8B4FE)
    )

    /** Available Mock Tests — Indigo Sky */
    val AvailableMockTests = PremiumHeaderTheme(
        startColor = Color(0xFFE2DBFF),
        midColor = Color(0xFFE0EDFF),
        endColor = Color(0xFFDDF7F5),
        borderColor = Color(0xFFAEBEF3),
        inkColor = Color(0xFF1E1B4B),
        subtitleColor = Color(0xFF4338CA),
        accentColor = Color(0xFF4F46E5),
        buttonBgColor = Color(0xFFEEF2FF),
        buttonBorderColor = Color(0xFFA5B4FC)
    )

    /** Mock Test Generator — Mint Meadow */
    val MockTestGenerator = PremiumHeaderTheme(
        startColor = Color(0xFFD6F4DF),
        midColor = Color(0xFFE4F8EA),
        endColor = Color(0xFFE9F5D8),
        borderColor = Color(0xFF93D4A7),
        inkColor = Color(0xFF144326),
        subtitleColor = Color(0xFF2D6B44),
        accentColor = Color(0xFF15803D),
        buttonBgColor = Color(0xFFF0FDF4),
        buttonBorderColor = Color(0xFF86EFAC)
    )

    /** Exam Paper Studio (Generator Alternate Header) — Sage Periwinkle */
    val ExamPaperStudio = PremiumHeaderTheme(
        startColor = Color(0xFFDFE8FF),
        midColor = Color(0xFFE3F2FD),
        endColor = Color(0xFFDFF5EB),
        borderColor = Color(0xFFA3BCE8),
        inkColor = Color(0xFF16325C),
        subtitleColor = Color(0xFF355C91),
        accentColor = Color(0xFF1D4ED8),
        buttonBgColor = Color(0xFFEFF6FF),
        buttonBorderColor = Color(0xFF93C5FD)
    )

    /** Current Affairs Hub — Teal Mist */
    val CurrentAffairs = PremiumHeaderTheme(
        startColor = Color(0xFFCDEEEB),
        midColor = Color(0xFFDCF6F3),
        endColor = Color(0xFFDAF0FB),
        borderColor = Color(0xFF81CBC4),
        inkColor = Color(0xFF0B3B3A),
        subtitleColor = Color(0xFF1F6664),
        accentColor = Color(0xFF0F766E),
        buttonBgColor = Color(0xFFECFBFA),
        buttonBorderColor = Color(0xFF7AD2C9)
    )

    /** Performance Board — Emerald Sage */
    val PerformanceBoard = PremiumHeaderTheme(
        startColor = Color(0xFFD4F2E2),
        midColor = Color(0xFFE5F7DC),
        endColor = Color(0xFFD5F0F5),
        borderColor = Color(0xFF8CD1B0),
        inkColor = Color(0xFF103F2E),
        subtitleColor = Color(0xFF2B6B52),
        accentColor = Color(0xFF047857),
        buttonBgColor = Color(0xFFECFBF3),
        buttonBorderColor = Color(0xFF86D9B0),
        emblemBgColor = Color(0xFFDCF7E8),
        emblemBorderColor = Color(0xFF7ECFA6)
    )

    /** Leaderboard — Buttercream Gold */
    val Leaderboard = PremiumHeaderTheme(
        startColor = Color(0xFFFFEAB8),
        midColor = Color(0xFFFFF3D4),
        endColor = Color(0xFFFFE5CA),
        borderColor = Color(0xFFEBC375),
        inkColor = Color(0xFF543308),
        subtitleColor = Color(0xFF855615),
        accentColor = Color(0xFFB45309),
        buttonBgColor = Color(0xFFFFF8E6),
        buttonBorderColor = Color(0xFFF3CE83),
        emblemBgColor = Color(0xFFFFEEC4),
        emblemBorderColor = Color(0xFFE7BC64)
    )

    /** Saved Questions / Revision Hub — Rose Quartz */
    val SavedQuestions = PremiumHeaderTheme(
        startColor = Color(0xFFFFDCE5),
        midColor = Color(0xFFFFEAF0),
        endColor = Color(0xFFF5E2FA),
        borderColor = Color(0xFFEEAFC1),
        inkColor = Color(0xFF5A1D32),
        subtitleColor = Color(0xFF8A3E57),
        accentColor = Color(0xFFBE123C),
        buttonBgColor = Color(0xFFFFF2F6),
        buttonBorderColor = Color(0xFFF5B6C8)
    )

    /** Notifications — Coral Blush */
    val Notifications = PremiumHeaderTheme(
        startColor = Color(0xFFFFDDD2),
        midColor = Color(0xFFFFECE3),
        endColor = Color(0xFFFFDFEC),
        borderColor = Color(0xFFF2AE9C),
        inkColor = Color(0xFF5C2119),
        subtitleColor = Color(0xFF8B443A),
        accentColor = Color(0xFFC2410C),
        buttonBgColor = Color(0xFFFFF4EF),
        buttonBorderColor = Color(0xFFF5BBA9)
    )

    /** Unicode Font Studio — Iris Lavender */
    val FontStudio = PremiumHeaderTheme(
        startColor = Color(0xFFE1DAFF),
        midColor = Color(0xFFECE6FF),
        endColor = Color(0xFFE2EEFF),
        borderColor = Color(0xFFB9ABF0),
        inkColor = Color(0xFF2E1E66),
        subtitleColor = Color(0xFF544196),
        accentColor = Color(0xFF5B21B6),
        buttonBgColor = Color(0xFFF4F1FF),
        buttonBorderColor = Color(0xFFC4B5FD)
    )

    /** Settings & Customization — Slate Sky */
    val Settings = PremiumHeaderTheme(
        startColor = Color(0xFFDCE9F7),
        midColor = Color(0xFFE8F1FA),
        endColor = Color(0xFFE6E4F8),
        borderColor = Color(0xFFA7C1DF),
        inkColor = Color(0xFF1A334D),
        subtitleColor = Color(0xFF3E5C7A),
        accentColor = Color(0xFF1D4ED8),
        buttonBgColor = Color(0xFFF0F6FC),
        buttonBorderColor = Color(0xFFA9C5E3)
    )

    /** Animation Studio — Orchid Champagne */
    val AnimationStudio = PremiumHeaderTheme(
        startColor = Color(0xFFF3DCF7),
        midColor = Color(0xFFFAEBFA),
        endColor = Color(0xFFFFEAD9),
        borderColor = Color(0xFFDAACE3),
        inkColor = Color(0xFF471C52),
        subtitleColor = Color(0xFF743F80),
        accentColor = Color(0xFF86198F),
        buttonBgColor = Color(0xFFFCF2FE),
        buttonBorderColor = Color(0xFFE2B5EB)
    )

    /** Cards & Theme Appearance Studio — Pastel Lilac Mint */
    val CardsAppearanceStudio = PremiumHeaderTheme(
        startColor = Color(0xFFE3DCFA),
        midColor = Color(0xFFE8F2FD),
        endColor = Color(0xFFDCF6EB),
        borderColor = Color(0xFFB4B4E8),
        inkColor = Color(0xFF26265E),
        subtitleColor = Color(0xFF4C4D8C),
        accentColor = Color(0xFF4338CA),
        buttonBgColor = Color(0xFFF3F3FE),
        buttonBorderColor = Color(0xFFC0C0F0)
    )

    /** Voice Learning Studio — Soft Orchid Aqua */
    val VoiceLearning = PremiumHeaderTheme(
        startColor = Color(0xFFEAD9FC),
        midColor = Color(0xFFE2ECFF),
        endColor = Color(0xFFD6F4EF),
        borderColor = Color(0xFFBFA8E8),
        inkColor = Color(0xFF321A5E),
        subtitleColor = Color(0xFF563D85),
        accentColor = Color(0xFF6D28D9),
        buttonBgColor = Color(0xFFF5F0FF),
        buttonBorderColor = Color(0xFFC9B6F2)
    )

    /** Privacy & Terms — Ice Periwinkle */
    val PrivacyTerms = PremiumHeaderTheme(
        startColor = Color(0xFFD8E7FB),
        midColor = Color(0xFFE5F0FE),
        endColor = Color(0xFFE1E8FA),
        borderColor = Color(0xFFA0BEEB),
        inkColor = Color(0xFF153159),
        subtitleColor = Color(0xFF385A8A),
        accentColor = Color(0xFF1E40AF),
        buttonBgColor = Color(0xFFEDF4FE),
        buttonBorderColor = Color(0xFFA9C7F2),
        emblemBgColor = Color(0xFFDCEAFE),
        emblemBorderColor = Color(0xFF93B8EB)
    )

    /** Help & Support — Warm Honey Sand */
    val HelpSupport = PremiumHeaderTheme(
        startColor = Color(0xFFFFE9CF),
        midColor = Color(0xFFFFF2DE),
        endColor = Color(0xFFE8F4DC),
        borderColor = Color(0xFFEAC292),
        inkColor = Color(0xFF543011),
        subtitleColor = Color(0xFF7D5029),
        accentColor = Color(0xFFB45309),
        buttonBgColor = Color(0xFFFFF7EC),
        buttonBorderColor = Color(0xFFF2CFA0),
        emblemBgColor = Color(0xFFFFEED6),
        emblemBorderColor = Color(0xFFE6BA82)
    )

    /** Contact Us — Peach Blossom */
    val ContactUs = PremiumHeaderTheme(
        startColor = Color(0xFFFFDFD1),
        midColor = Color(0xFFFFECE2),
        endColor = Color(0xFFFEE5F0),
        borderColor = Color(0xFFF0B49D),
        inkColor = Color(0xFF5C2415),
        subtitleColor = Color(0xFF8A4634),
        accentColor = Color(0xFFEA580C),
        buttonBgColor = Color(0xFFFFF3ED),
        buttonBorderColor = Color(0xFFF3BFA9),
        emblemBgColor = Color(0xFFFFE7DB),
        emblemBorderColor = Color(0xFFEBAC91)
    )

    /** Admin Dashboard — Royal Emerald Mint */
    val AdminDashboard = PremiumHeaderTheme(
        startColor = Color(0xFFD2F0E4),
        midColor = Color(0xFFE2F6EC),
        endColor = Color(0xFFDCECFB),
        borderColor = Color(0xFF87CCB0),
        inkColor = Color(0xFF063A2B),
        subtitleColor = Color(0xFF1F6652),
        accentColor = Color(0xFF047857),
        buttonBgColor = Color(0xFFECFBF4),
        buttonBorderColor = Color(0xFF86D4B4)
    )

    // ── Current Affairs Sub-Screens & Article Readers ───────────────────────
    val CaMagazine = PremiumHeaderTheme(
        startColor = Color(0xFFFFE3CE),
        midColor = Color(0xFFFFF0DD),
        endColor = Color(0xFFFFE8F0),
        borderColor = Color(0xFFF0BD95),
        inkColor = Color(0xFF5A2A10),
        subtitleColor = Color(0xFF8A4E2C),
        accentColor = Color(0xFFC2410C),
        buttonBgColor = Color(0xFFFFF6EE),
        buttonBorderColor = Color(0xFFF2C8A6)
    )

    val CaArticles = PremiumHeaderTheme(
        startColor = Color(0xFFD5ECFF),
        midColor = Color(0xFFE4F4FF),
        endColor = Color(0xFFD8F5EC),
        borderColor = Color(0xFF93C6EE),
        inkColor = Color(0xFF0D365C),
        subtitleColor = Color(0xFF285C8A),
        accentColor = Color(0xFF0284C7),
        buttonBgColor = Color(0xFFEDF7FF),
        buttonBorderColor = Color(0xFF9ACCF2)
    )

    val CaArticleReader = PremiumHeaderTheme(
        startColor = Color(0xFFFFDFE8),
        midColor = Color(0xFFFEEEF2),
        endColor = Color(0xFFEFE6FF),
        borderColor = Color(0xFFECAEBE),
        inkColor = Color(0xFF591D34),
        subtitleColor = Color(0xFF883E5B),
        accentColor = Color(0xFFBE185D),
        buttonBgColor = Color(0xFFFFF2F6),
        buttonBorderColor = Color(0xFFF1B8C8)
    )

    val CaFacts = PremiumHeaderTheme(
        startColor = Color(0xFFECF4CB),
        midColor = Color(0xFFF5F8DC),
        endColor = Color(0xFFD9F3E5),
        borderColor = Color(0xFFC1D882),
        inkColor = Color(0xFF2E420D),
        subtitleColor = Color(0xFF526B24),
        accentColor = Color(0xFF4D7C0F),
        buttonBgColor = Color(0xFFF7FAEB),
        buttonBorderColor = Color(0xFFC9DF8D)
    )

    val CaFactDetail = PremiumHeaderTheme(
        startColor = Color(0xFFFFEBBF),
        midColor = Color(0xFFFFF4D8),
        endColor = Color(0xFFE5F4E1),
        borderColor = Color(0xFFE8C87A),
        inkColor = Color(0xFF4E3407),
        subtitleColor = Color(0xFF7A5618),
        accentColor = Color(0xFFA16207),
        buttonBgColor = Color(0xFFFFF9EA),
        buttonBorderColor = Color(0xFFEDD18B)
    )

    val CaPracticeMcqs = PremiumHeaderTheme(
        startColor = Color(0xFFE3D8FF),
        midColor = Color(0xFFEDE6FF),
        endColor = Color(0xFFDCEBFF),
        borderColor = Color(0xFFBCA6F0),
        inkColor = Color(0xFF2F1B63),
        subtitleColor = Color(0xFF583F96),
        accentColor = Color(0xFF6D28D9),
        buttonBgColor = Color(0xFFF5F1FF),
        buttonBorderColor = Color(0xFFC5B4F2)
    )

    val CaQuickStudy = PremiumHeaderTheme(
        startColor = Color(0xFFD1F2F7),
        midColor = Color(0xFFE2F8FB),
        endColor = Color(0xFFE5EEFF),
        borderColor = Color(0xFF83CDD8),
        inkColor = Color(0xFF0C3E4A),
        subtitleColor = Color(0xFF236675),
        accentColor = Color(0xFF0E7490),
        buttonBgColor = Color(0xFFECFAFC),
        buttonBorderColor = Color(0xFF8ED5DF)
    )

    val ExternalArticleReader = PremiumHeaderTheme(
        startColor = Color(0xFFFFE0EC),
        midColor = Color(0xFFFFEDF4),
        endColor = Color(0xFFFFEAD8),
        borderColor = Color(0xFFF0B2C9),
        inkColor = Color(0xFF591B33),
        subtitleColor = Color(0xFF873D59),
        accentColor = Color(0xFFBE185D),
        buttonBgColor = Color(0xFFFFF2F7),
        buttonBorderColor = Color(0xFFF2B9CF)
    )

    val WebUrlArticleReader = PremiumHeaderTheme(
        startColor = Color(0xFFDCE4FF),
        midColor = Color(0xFFE8EEFF),
        endColor = Color(0xFFDDF5F7),
        borderColor = Color(0xFFA2B5F0),
        inkColor = Color(0xFF192B61),
        subtitleColor = Color(0xFF3E528F),
        accentColor = Color(0xFF3730A3),
        buttonBgColor = Color(0xFFF0F4FF),
        buttonBorderColor = Color(0xFFAEBFF2)
    )

    // ── Practice, Mock Test, Results & PDF Viewer ───────────────────────────
    /** Practice Arena — Fresh Cyan Aqua */
    val PracticeArena = PremiumHeaderTheme(
        startColor = Color(0xFFCFF3F8),
        midColor = Color(0xFFE2F7FB),
        endColor = Color(0xFFE6ECFF),
        borderColor = Color(0xFF81CFD9),
        inkColor = Color(0xFF0B3C49),
        subtitleColor = Color(0xFF246575),
        accentColor = Color(0xFF0E7490),
        buttonBgColor = Color(0xFFEDFBFD),
        buttonBorderColor = Color(0xFF8AD6E0)
    )

    /** Full-Length Mock Test — Azure Frost */
    val FullLengthMockTest = PremiumHeaderTheme(
        startColor = Color(0xFFD6E6FF),
        midColor = Color(0xFFE4EEFF),
        endColor = Color(0xFFEFE3FF),
        borderColor = Color(0xFF98B9F0),
        inkColor = Color(0xFF132D5E),
        subtitleColor = Color(0xFF36568F),
        accentColor = Color(0xFF1D4ED8),
        buttonBgColor = Color(0xFFEEF4FF),
        buttonBorderColor = Color(0xFFA3C2F2)
    )

    /** Mock Test Result — Pistachio Mint */
    val MockTestResult = PremiumHeaderTheme(
        startColor = Color(0xFFD7F3DE),
        midColor = Color(0xFFE7F8E4),
        endColor = Color(0xFFFAF3D4),
        borderColor = Color(0xFF95D4A5),
        inkColor = Color(0xFF144225),
        subtitleColor = Color(0xFF326B46),
        accentColor = Color(0xFF15803D),
        buttonBgColor = Color(0xFFF0FCF2),
        buttonBorderColor = Color(0xFF98DBA9)
    )

    /** Practice Result Screen — Champagne Peach */
    val PracticeResult = PremiumHeaderTheme(
        startColor = Color(0xFFFFE5CF),
        midColor = Color(0xFFFFF1E1),
        endColor = Color(0xFFFFEBD6),
        borderColor = Color(0xFFEDBC90),
        inkColor = Color(0xFF572B0E),
        subtitleColor = Color(0xFF854F27),
        accentColor = Color(0xFFB45309),
        buttonBgColor = Color(0xFFFFF6ED),
        buttonBorderColor = Color(0xFFF0C79E)
    )

    /** PDF Document Viewer — Cool Periwinkle Slate */
    val PdfViewer = PremiumHeaderTheme(
        startColor = Color(0xFFDAE4FA),
        midColor = Color(0xFFE6ECFD),
        endColor = Color(0xFFDFEFFA),
        borderColor = Color(0xFF9EB4E8),
        inkColor = Color(0xFF172C5C),
        subtitleColor = Color(0xFF3A528A),
        accentColor = Color(0xFF2563EB),
        buttonBgColor = Color(0xFFEDF2FD),
        buttonBorderColor = Color(0xFFA8BCEB)
    )
}

/**
 * Full-bleed pastel gradient header surface that:
 * 1. Extends the gradient background seamlessly behind the Android status bar and cutouts.
 * 2. Pads only its inner content by status bar & horizontal display cutout insets so nothing ever overlaps.
 * 3. Renders a refined bottom border and subtle shadow depth.
 * 4. Keeps Android status bar icons/clock dark and readable over light pastel headers.
 */
@Composable
fun PremiumPastelHeaderSurface(
    theme: PremiumHeaderTheme,
    modifier: Modifier = Modifier,
    shadowElevation: Dp = 3.dp,
    bottomBorderThickness: Dp = 1.2.dp,
    content: @Composable BoxScope.() -> Unit
) {
    LightStatusBarIcons()
    Surface(
        color = Color.Transparent,
        shadowElevation = shadowElevation,
        modifier = modifier
            .fillMaxWidth()
            .background(theme.gradientBrush())
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.statusBars.union(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                        )
                    ),
                content = content
            )
            HorizontalDivider(
                thickness = bottomBorderThickness,
                color = theme.borderColor
            )
        }
    }
}

/**
 * Floating rounded pastel header pill surface (used where a card-style top bar is preferred).
 * Still places a subtle status-bar backdrop strip behind the status bar so icons stay legible.
 */
@Composable
fun PremiumFloatingPastelHeader(
    theme: PremiumHeaderTheme,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    shadowElevation: Dp = 3.dp,
    borderWidth: Dp = 1.2.dp,
    content: @Composable BoxScope.() -> Unit
) {
    LightStatusBarIcons()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars.union(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                )
            )
    ) {
        Surface(
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(borderWidth, theme.borderColor),
            shadowElevation = shadowElevation,
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.gradientBrush(), shape)
        ) {
            Box(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}
