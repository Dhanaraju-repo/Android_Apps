package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.LegalDocType

/**
 * Defines a distinctive, harmonious gradient identity for a screen header.
 * Every applicable side-navigation screen across Learning Academy uses its own unique
 * combination so navigation feels refined, colourful, and instantly recognizable.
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
    fun gradientBrush(): Brush = Brush.linearGradient(
        colors = listOf(startColor, midColor, endColor),
        start = Offset(0f, 0f),
        end = Offset(1200f, 260f)
    )
}

/**
 * Centralized registry of unique gradient header themes for every applicable screen.
 * Intentionally excluded screens (Home, Subjects, Units, Topics, Sets, Subtopics, MCQs,
 * Subscription Plans, Payment Gateway, Login) do not use these side-navigation styles.
 */
object PremiumHeaderThemes {

    // ── Syllabus Hierarchy Themes (retained for PdfViewer / unused legacy refs) ──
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

    // ── Side Navigation Screens (Unique Requested Palette) ───────────────────

    /** Current Affairs — Royal Blue + Sky Blue */
    val CurrentAffairs = PremiumHeaderTheme(
        startColor = Color(0xFFB9D4FF),
        midColor = Color(0xFFCBE6FF),
        endColor = Color(0xFFB3EEFF),
        borderColor = Color(0xFF5C9BF5),
        inkColor = Color(0xFF0F2B6B),
        subtitleColor = Color(0xFF1E4D8C),
        accentColor = Color(0xFF1D4ED8),
        buttonBgColor = Color(0xFFEFF6FF),
        buttonBorderColor = Color(0xFF7FB2FA),
        emblemBgColor = Color(0xFFDBEAFE),
        emblemBorderColor = Color(0xFF6EA6F7)
    )

    /** Mock Tests (Generator) — Purple + Indigo */
    val MockTestGenerator = PremiumHeaderTheme(
        startColor = Color(0xFFD7C2FF),
        midColor = Color(0xFFC8CEFF),
        endColor = Color(0xFFBAC7FF),
        borderColor = Color(0xFF8B7CF6),
        inkColor = Color(0xFF2E1065),
        subtitleColor = Color(0xFF4338CA),
        accentColor = Color(0xFF5B21B6),
        buttonBgColor = Color(0xFFF5F3FF),
        buttonBorderColor = Color(0xFFA78BFA),
        emblemBgColor = Color(0xFFEDE9FE),
        emblemBorderColor = Color(0xFFA78BFA)
    )

    /** Exam Paper Studio (Mock Tests Alternate Header) — Deep Violet + Royal Indigo */
    val ExamPaperStudio = PremiumHeaderTheme(
        startColor = Color(0xFFCFB9FF),
        midColor = Color(0xFFC4CAFF),
        endColor = Color(0xFFB3C8FF),
        borderColor = Color(0xFF7E73EE),
        inkColor = Color(0xFF25135C),
        subtitleColor = Color(0xFF3F368F),
        accentColor = Color(0xFF4F46E5),
        buttonBgColor = Color(0xFFF3F0FF),
        buttonBorderColor = Color(0xFF9D90F5),
        emblemBgColor = Color(0xFFE8E4FF),
        emblemBorderColor = Color(0xFF988DF2)
    )

    /** Available Mock Tests — Teal + Aqua */
    val AvailableMockTests = PremiumHeaderTheme(
        startColor = Color(0xFF9FECE5),
        midColor = Color(0xFFB4F4F0),
        endColor = Color(0xFFA7F3FE),
        borderColor = Color(0xFF38BEB8),
        inkColor = Color(0xFF0B3F42),
        subtitleColor = Color(0xFF0F6A6D),
        accentColor = Color(0xFF0D9488),
        buttonBgColor = Color(0xFFECFEFF),
        buttonBorderColor = Color(0xFF5EEAD4),
        emblemBgColor = Color(0xFFCCFBF1),
        emblemBorderColor = Color(0xFF4FD1C5)
    )

    /** Full-Length Mock Test — Deep Blue + Cyan */
    val FullLengthMockTest = PremiumHeaderTheme(
        startColor = Color(0xFFA6C8F8),
        midColor = Color(0xFFB4DCF9),
        endColor = Color(0xFFA2EFFB),
        borderColor = Color(0xFF4A90E2),
        inkColor = Color(0xFF0C2A5A),
        subtitleColor = Color(0xFF0E5E7A),
        accentColor = Color(0xFF0369A1),
        buttonBgColor = Color(0xFFEFF8FF),
        buttonBorderColor = Color(0xFF67C6EC),
        emblemBgColor = Color(0xFFDCF2FF),
        emblemBorderColor = Color(0xFF5FBBE6)
    )

    /** Mock Test Results — Emerald + Mint */
    val MockTestResult = PremiumHeaderTheme(
        startColor = Color(0xFFA6F0C9),
        midColor = Color(0xFFB8F6D8),
        endColor = Color(0xFFC9FBE6),
        borderColor = Color(0xFF3CCB8C),
        inkColor = Color(0xFF064E3B),
        subtitleColor = Color(0xFF0E6E52),
        accentColor = Color(0xFF059669),
        buttonBgColor = Color(0xFFECFDF5),
        buttonBorderColor = Color(0xFF6EE7B7),
        emblemBgColor = Color(0xFFD1FAE5),
        emblemBorderColor = Color(0xFF5AD9A2)
    )

    /** Saved Questions / Revision Hub — Lavender + Violet */
    val SavedQuestions = PremiumHeaderTheme(
        startColor = Color(0xFFDFD0FF),
        midColor = Color(0xFFD5BEFF),
        endColor = Color(0xFFC9B2FF),
        borderColor = Color(0xFF9E7AF5),
        inkColor = Color(0xFF3B1370),
        subtitleColor = Color(0xFF5C2BA3),
        accentColor = Color(0xFF7C3AED),
        buttonBgColor = Color(0xFFF5F3FF),
        buttonBorderColor = Color(0xFFB89AF9),
        emblemBgColor = Color(0xFFEDE9FE),
        emblemBorderColor = Color(0xFFA88AF5)
    )

    /** Performance Dashboard — Turquoise + Blue */
    val PerformanceBoard = PremiumHeaderTheme(
        startColor = Color(0xFF9FF0EA),
        midColor = Color(0xFFB2E7FA),
        endColor = Color(0xFFB8D7FF),
        borderColor = Color(0xFF39B6D9),
        inkColor = Color(0xFF0C3B57),
        subtitleColor = Color(0xFF155E7D),
        accentColor = Color(0xFF0284C7),
        buttonBgColor = Color(0xFFECFBFF),
        buttonBorderColor = Color(0xFF67CBE8),
        emblemBgColor = Color(0xFFD5F5FC),
        emblemBorderColor = Color(0xFF5AC2E2)
    )

    /** Profile — Peach + Coral */
    val Profile = PremiumHeaderTheme(
        startColor = Color(0xFFFFD2B8),
        midColor = Color(0xFFFFC5B8),
        endColor = Color(0xFFFFB8B2),
        borderColor = Color(0xFFF58F7B),
        inkColor = Color(0xFF611F16),
        subtitleColor = Color(0xFF9A3B2E),
        accentColor = Color(0xFFE15241),
        buttonBgColor = Color(0xFFFFF4EE),
        buttonBorderColor = Color(0xFFF9A898),
        emblemBgColor = Color(0xFFFFE6DC),
        emblemBorderColor = Color(0xFFF69E8C)
    )

    /** Notifications — Pink + Purple */
    val Notifications = PremiumHeaderTheme(
        startColor = Color(0xFFFFC4E0),
        midColor = Color(0xFFEEBFEF),
        endColor = Color(0xFFD8B8FA),
        borderColor = Color(0xFFDA78BA),
        inkColor = Color(0xFF58124B),
        subtitleColor = Color(0xFF862E75),
        accentColor = Color(0xFFC026D3),
        buttonBgColor = Color(0xFFFDF2FA),
        buttonBorderColor = Color(0xFFE89CD0),
        emblemBgColor = Color(0xFFFCE2F4),
        emblemBorderColor = Color(0xFFE18CC8)
    )

    /** Help & Support — Sky Blue + Teal */
    val HelpSupport = PremiumHeaderTheme(
        startColor = Color(0xFFB8E6FF),
        midColor = Color(0xFFB3ECF2),
        endColor = Color(0xFFA7EFE3),
        borderColor = Color(0xFF4CBAD4),
        inkColor = Color(0xFF0C3D52),
        subtitleColor = Color(0xFF146373),
        accentColor = Color(0xFF0E7490),
        buttonBgColor = Color(0xFFEEFBFD),
        buttonBorderColor = Color(0xFF75D2DF),
        emblemBgColor = Color(0xFFD4F4F9),
        emblemBorderColor = Color(0xFF60C8D9)
    )

    /** FAQs — Mint Green + Emerald */
    val Faqs = PremiumHeaderTheme(
        startColor = Color(0xFFBFF7DD),
        midColor = Color(0xFFADF1CE),
        endColor = Color(0xFF9CE8BD),
        borderColor = Color(0xFF42C58A),
        inkColor = Color(0xFF094430),
        subtitleColor = Color(0xFF116B4A),
        accentColor = Color(0xFF047857),
        buttonBgColor = Color(0xFFEEFCF5),
        buttonBorderColor = Color(0xFF6ED8A7),
        emblemBgColor = Color(0xFFD3F8E7),
        emblemBorderColor = Color(0xFF5AD09B)
    )

    /** Terms & Conditions — Indigo + Lavender */
    val TermsConditions = PremiumHeaderTheme(
        startColor = Color(0xFFC0C7FF),
        midColor = Color(0xFFD1C9FF),
        endColor = Color(0xFFE2CEFF),
        borderColor = Color(0xFF848DF2),
        inkColor = Color(0xFF1E1B5E),
        subtitleColor = Color(0xFF3F3B99),
        accentColor = Color(0xFF4338CA),
        buttonBgColor = Color(0xFFF1F2FF),
        buttonBorderColor = Color(0xFFA5ACF7),
        emblemBgColor = Color(0xFFE2E5FF),
        emblemBorderColor = Color(0xFF969FF5)
    )

    /** Privacy Policy — Soft Blue + Purple */
    val PrivacyTerms = PremiumHeaderTheme(
        startColor = Color(0xFFBDD9FF),
        midColor = Color(0xFFCFCBFF),
        endColor = Color(0xFFDFC2FF),
        borderColor = Color(0xFF8B9BF0),
        inkColor = Color(0xFF1E2563),
        subtitleColor = Color(0xFF434396),
        accentColor = Color(0xFF5B4BD6),
        buttonBgColor = Color(0xFFF2F5FF),
        buttonBorderColor = Color(0xFFABB4F6),
        emblemBgColor = Color(0xFFE2EAFF),
        emblemBorderColor = Color(0xFF9BA8F2)
    )

    /** Refund & Cancellation Policy — Rose Pink + Peach */
    val RefundPolicy = PremiumHeaderTheme(
        startColor = Color(0xFFFFC4D6),
        midColor = Color(0xFFFFCECB),
        endColor = Color(0xFFFFDCBE),
        borderColor = Color(0xFFF291A3),
        inkColor = Color(0xFF5E1A2D),
        subtitleColor = Color(0xFF8E374B),
        accentColor = Color(0xFFDB2777),
        buttonBgColor = Color(0xFFFFF2F5),
        buttonBorderColor = Color(0xFFF7AFC0),
        emblemBgColor = Color(0xFFFFE2EA),
        emblemBorderColor = Color(0xFFF59EB4)
    )

    /** About Us — Oceanic Blue + Sage */
    val AboutUs = PremiumHeaderTheme(
        startColor = Color(0xFFBCE3F7),
        midColor = Color(0xFFCAEBF0),
        endColor = Color(0xFFC6EEDB),
        borderColor = Color(0xFF5FB6C7),
        inkColor = Color(0xFF0E3E4F),
        subtitleColor = Color(0xFF1E6373),
        accentColor = Color(0xFF0284C7),
        buttonBgColor = Color(0xFFEFF9FC),
        buttonBorderColor = Color(0xFF82CBE0),
        emblemBgColor = Color(0xFFD9F1F6),
        emblemBorderColor = Color(0xFF72C0D4)
    )

    /** Legal Document Viewer inside Profile — Soft Blue + Violet Blush */
    val ProfileLegalViewer = PremiumHeaderTheme(
        startColor = Color(0xFFC6D6FF),
        midColor = Color(0xFFD7CEFF),
        endColor = Color(0xFFEFCBE6),
        borderColor = Color(0xFF9E9BE8),
        inkColor = Color(0xFF2E1A5C),
        subtitleColor = Color(0xFF563F87),
        accentColor = Color(0xFF6D28D9),
        buttonBgColor = Color(0xFFF5F2FF),
        buttonBorderColor = Color(0xFFBCB5F2),
        emblemBgColor = Color(0xFFE8E2FF),
        emblemBorderColor = Color(0xFFB0A8EE)
    )

    /** Animation Studio — Electric Orchid + Sunset Amber */
    val AnimationStudio = PremiumHeaderTheme(
        startColor = Color(0xFFF0B8FF),
        midColor = Color(0xFFFBC5E2),
        endColor = Color(0xFFFFD7B5),
        borderColor = Color(0xFFD77CE0),
        inkColor = Color(0xFF4D1454),
        subtitleColor = Color(0xFF7C337E),
        accentColor = Color(0xFFA21CAF),
        buttonBgColor = Color(0xFFFDF2FE),
        buttonBorderColor = Color(0xFFE59FED),
        emblemBgColor = Color(0xFFF8E0FC),
        emblemBorderColor = Color(0xFFDC90E5)
    )

    /** Cards & Theme Appearance Studio — Periwinkle Cobalt + Seafoam Mint */
    val CardsAppearanceStudio = PremiumHeaderTheme(
        startColor = Color(0xFFC3C8FF),
        midColor = Color(0xFFBBE3FF),
        endColor = Color(0xFFB3F5DF),
        borderColor = Color(0xFF6FA8EB),
        inkColor = Color(0xFF172B5E),
        subtitleColor = Color(0xFF2E5291),
        accentColor = Color(0xFF3B49DF),
        buttonBgColor = Color(0xFFEFF5FF),
        buttonBorderColor = Color(0xFF96C0F3),
        emblemBgColor = Color(0xFFDEE9FF),
        emblemBorderColor = Color(0xFF83B4EE)
    )

    /** Leaderboard — Golden Amber + Honey Sun */
    val Leaderboard = PremiumHeaderTheme(
        startColor = Color(0xFFFFE296),
        midColor = Color(0xFFFFECAE),
        endColor = Color(0xFFFFD4A0),
        borderColor = Color(0xFFE5A94C),
        inkColor = Color(0xFF542F06),
        subtitleColor = Color(0xFF854E10),
        accentColor = Color(0xFFB45309),
        buttonBgColor = Color(0xFFFFF8E6),
        buttonBorderColor = Color(0xFFF0C26C),
        emblemBgColor = Color(0xFFFFEBB8),
        emblemBorderColor = Color(0xFFE8B458)
    )

    /** Unicode Font Studio — Amethyst Violet + Iris Blue */
    val FontStudio = PremiumHeaderTheme(
        startColor = Color(0xFFD6C4FF),
        midColor = Color(0xFFCFD3FF),
        endColor = Color(0xFFC0E2FF),
        borderColor = Color(0xFF8F8CEB),
        inkColor = Color(0xFF2A1966),
        subtitleColor = Color(0xFF49389A),
        accentColor = Color(0xFF6D28D9),
        buttonBgColor = Color(0xFFF4F1FF),
        buttonBorderColor = Color(0xFFAFA9F4),
        emblemBgColor = Color(0xFFE7E2FF),
        emblemBorderColor = Color(0xFF9E9AEF)
    )

    /** Settings & Customization — Cool Slate Blue + Ice Sky */
    val Settings = PremiumHeaderTheme(
        startColor = Color(0xFFC4DCF7),
        midColor = Color(0xFFD0E6FA),
        endColor = Color(0xFFD7D9FA),
        borderColor = Color(0xFF7FA9DE),
        inkColor = Color(0xFF142C4A),
        subtitleColor = Color(0xFF31547A),
        accentColor = Color(0xFF1D4ED8),
        buttonBgColor = Color(0xFFEFF5FC),
        buttonBorderColor = Color(0xFF9BC0EA),
        emblemBgColor = Color(0xFFDCEBFB),
        emblemBorderColor = Color(0xFF8CB5E3)
    )

    /** Voice Learning Studio — Berry Orchid + Turquoise Aqua */
    val VoiceLearning = PremiumHeaderTheme(
        startColor = Color(0xFFE2C0FF),
        midColor = Color(0xFFC4DAFF),
        endColor = Color(0xFFAEEFEB),
        borderColor = Color(0xFF8E9BE6),
        inkColor = Color(0xFF2C195C),
        subtitleColor = Color(0xFF463A8A),
        accentColor = Color(0xFF6D28D9),
        buttonBgColor = Color(0xFFF5F1FF),
        buttonBorderColor = Color(0xFFACAFF2),
        emblemBgColor = Color(0xFFE4E5FF),
        emblemBorderColor = Color(0xFF9AA3EC)
    )

    /** Contact Us — Warm Coral + Apricot Rose */
    val ContactUs = PremiumHeaderTheme(
        startColor = Color(0xFFFFCBB5),
        midColor = Color(0xFFFFD3C4),
        endColor = Color(0xFFFFC6DE),
        borderColor = Color(0xFFEC9282),
        inkColor = Color(0xFF5E1D15),
        subtitleColor = Color(0xFF8C3B31),
        accentColor = Color(0xFFDC4B35),
        buttonBgColor = Color(0xFFFFF3EE),
        buttonBorderColor = Color(0xFFF4AFA1),
        emblemBgColor = Color(0xFFFFE0D6),
        emblemBorderColor = Color(0xFFF0A090)
    )

    /** Admin Dashboard — Royal Emerald Mint */
    val AdminDashboard = PremiumHeaderTheme(
        startColor = Color(0xFFAEE8CF),
        midColor = Color(0xFFC2F0DE),
        endColor = Color(0xFFBEE3F9),
        borderColor = Color(0xFF5BB89A),
        inkColor = Color(0xFF063A2B),
        subtitleColor = Color(0xFF1F6652),
        accentColor = Color(0xFF047857),
        buttonBgColor = Color(0xFFECFBF4),
        buttonBorderColor = Color(0xFF77CCB0),
        emblemBgColor = Color(0xFFD0F3E5),
        emblemBorderColor = Color(0xFF6AC2A5)
    )

    // ── Current Affairs Sub-Screens & Article Readers ───────────────────────
    val CaMagazine = PremiumHeaderTheme(
        startColor = Color(0xFFFFD4B3),
        midColor = Color(0xFFFFE3C4),
        endColor = Color(0xFFFFCEE0),
        borderColor = Color(0xFFEC9F70),
        inkColor = Color(0xFF5A2A10),
        subtitleColor = Color(0xFF8A4E2C),
        accentColor = Color(0xFFC2410C),
        buttonBgColor = Color(0xFFFFF6EE),
        buttonBorderColor = Color(0xFFF2B88D)
    )

    val CaArticles = PremiumHeaderTheme(
        startColor = Color(0xFFBBE0FF),
        midColor = Color(0xFFCDEEFF),
        endColor = Color(0xFFBDF2E4),
        borderColor = Color(0xFF6DB2E6),
        inkColor = Color(0xFF0D365C),
        subtitleColor = Color(0xFF285C8A),
        accentColor = Color(0xFF0284C7),
        buttonBgColor = Color(0xFFEDF7FF),
        buttonBorderColor = Color(0xFF83C0EE)
    )

    val CaArticleReader = PremiumHeaderTheme(
        startColor = Color(0xFFFFC9DA),
        midColor = Color(0xFFFCD9EC),
        endColor = Color(0xFFE4D0FF),
        borderColor = Color(0xFFE092B2),
        inkColor = Color(0xFF591D34),
        subtitleColor = Color(0xFF883E5B),
        accentColor = Color(0xFFBE185D),
        buttonBgColor = Color(0xFFFFF2F6),
        buttonBorderColor = Color(0xFFECA5C1)
    )

    val CaFacts = PremiumHeaderTheme(
        startColor = Color(0xFFDCEF9F),
        midColor = Color(0xFFE5F4B8),
        endColor = Color(0xFFBAECD4),
        borderColor = Color(0xFFA0C95A),
        inkColor = Color(0xFF2E420D),
        subtitleColor = Color(0xFF526B24),
        accentColor = Color(0xFF4D7C0F),
        buttonBgColor = Color(0xFFF7FAEB),
        buttonBorderColor = Color(0xFFB5D674)
    )

    val CaFactDetail = PremiumHeaderTheme(
        startColor = Color(0xFFFFDF94),
        midColor = Color(0xFFFFEAB5),
        endColor = Color(0xFFCBEBC7),
        borderColor = Color(0xFFDDB256),
        inkColor = Color(0xFF4E3407),
        subtitleColor = Color(0xFF7A5618),
        accentColor = Color(0xFFA16207),
        buttonBgColor = Color(0xFFFFF9EA),
        buttonBorderColor = Color(0xFFE7C26E)
    )

    val CaPracticeMcqs = PremiumHeaderTheme(
        startColor = Color(0xFFD2C0FF),
        midColor = Color(0xFFDFCEFF),
        endColor = Color(0xFFC4DAFF),
        borderColor = Color(0xFF9F84E8),
        inkColor = Color(0xFF2F1B63),
        subtitleColor = Color(0xFF583F96),
        accentColor = Color(0xFF6D28D9),
        buttonBgColor = Color(0xFFF5F1FF),
        buttonBorderColor = Color(0xFFB29DF0)
    )

    val CaQuickStudy = PremiumHeaderTheme(
        startColor = Color(0xFFB1EAF2),
        midColor = Color(0xFFC5F2F7),
        endColor = Color(0xFFC9DEFF),
        borderColor = Color(0xFF5FBBD0),
        inkColor = Color(0xFF0C3E4A),
        subtitleColor = Color(0xFF236675),
        accentColor = Color(0xFF0E7490),
        buttonBgColor = Color(0xFFECFAFC),
        buttonBorderColor = Color(0xFF78C9DA)
    )

    val ExternalArticleReader = PremiumHeaderTheme(
        startColor = Color(0xFFFFC9DD),
        midColor = Color(0xFFFFD8E8),
        endColor = Color(0xFFFFD6BA),
        borderColor = Color(0xFFEA93B5),
        inkColor = Color(0xFF591B33),
        subtitleColor = Color(0xFF873D59),
        accentColor = Color(0xFFBE185D),
        buttonBgColor = Color(0xFFFFF2F7),
        buttonBorderColor = Color(0xFFEDA3C0)
    )

    val WebUrlArticleReader = PremiumHeaderTheme(
        startColor = Color(0xFFC2CEFF),
        midColor = Color(0xFFD1DCFF),
        endColor = Color(0xFFBEEDF2),
        borderColor = Color(0xFF7E97E8),
        inkColor = Color(0xFF192B61),
        subtitleColor = Color(0xFF3E528F),
        accentColor = Color(0xFF3730A3),
        buttonBgColor = Color(0xFFF0F4FF),
        buttonBorderColor = Color(0xFF97ADF0)
    )

    // ── Practice, Results & PDF Viewer ───────────────────────────────────────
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

    val PracticeResult = PremiumHeaderTheme(
        startColor = Color(0xFFFFD7B5),
        midColor = Color(0xFFFFE5CC),
        endColor = Color(0xFFFFECC0),
        borderColor = Color(0xFFE8A46B),
        inkColor = Color(0xFF572B0E),
        subtitleColor = Color(0xFF854F27),
        accentColor = Color(0xFFB45309),
        buttonBgColor = Color(0xFFFFF6ED),
        buttonBorderColor = Color(0xFFEDB686)
    )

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

    /** Resolves a unique header theme for every Legal & Support document section. */
    fun forLegalSection(type: LegalDocType?, fallback: PremiumHeaderTheme = PrivacyTerms): PremiumHeaderTheme =
        when (type) {
            LegalDocType.FAQ -> Faqs
            LegalDocType.TERMS_CONDITIONS -> TermsConditions
            LegalDocType.PRIVACY_POLICY -> PrivacyTerms
            LegalDocType.REFUND_CANCELLATION -> RefundPolicy
            LegalDocType.HELP_CENTER -> HelpSupport
            LegalDocType.CONTACT_US -> ContactUs
            LegalDocType.ABOUT_US -> AboutUs
            LegalDocType.SUBSCRIPTION_TERMS -> TermsConditions
            LegalDocType.DISCLAIMER -> ProfileLegalViewer
            LegalDocType.COPYRIGHT_POLICY -> FontStudio
            LegalDocType.REPORTING_POLICY -> HelpSupport
            LegalDocType.SHIPPING_DELIVERY -> AboutUs
            null -> HelpSupport
            else -> fallback
        }
}

/**
 * Single rounded rectangular gradient header surface with:
 * 1. Proper Android status bar & horizontal display cutout safe-area spacing.
 * 2. ONE crisp rounded rectangular border (never double-bordered or stacked with extra dividers).
 * 3. Subtle restrained radial highlight glow + soft shadow tinted to the header theme.
 * 4. High-contrast readable dark status bar icons.
 */
@Composable
fun PremiumPastelHeaderSurface(
    theme: PremiumHeaderTheme,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    shadowElevation: Dp = 4.dp,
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
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (shadowElevation > 0.dp) {
                        Modifier.shadow(
                            elevation = shadowElevation,
                            shape = shape,
                            clip = false,
                            ambientColor = theme.borderColor.copy(alpha = 0.50f),
                            spotColor = theme.accentColor.copy(alpha = 0.24f)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(shape)
                .drawWithCache {
                    val gradient = Brush.linearGradient(
                        colors = listOf(
                            theme.startColor.copy(alpha = 1f),
                            theme.midColor.copy(alpha = 1f),
                            theme.endColor.copy(alpha = 1f)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height * 0.35f)
                    )
                    onDrawBehind {
                        drawRect(brush = gradient)
                    }
                }
                .border(borderWidth, theme.borderColor, shape)
        ) {
            CompositionLocalProvider(LocalContentColor provides theme.inkColor) {
                content()
            }
        }
    }
}

/**
 * Floating rounded gradient header card alias sharing the exact single-border design language.
 */
@Composable
fun PremiumFloatingPastelHeader(
    theme: PremiumHeaderTheme,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    shadowElevation: Dp = 4.dp,
    borderWidth: Dp = 1.2.dp,
    content: @Composable BoxScope.() -> Unit
) {
    PremiumPastelHeaderSurface(
        theme = theme,
        modifier = modifier,
        shape = shape,
        shadowElevation = shadowElevation,
        borderWidth = borderWidth,
        content = content
    )
}
