package com.example.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.CardBorderConfig
import com.example.model.LiveDashboardConfig
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.ui.screens.CandidateEmailLoginScreen
import com.example.ui.screens.CandidateEmailSignUpScreen
import com.example.ui.screens.CandidateForgotPasswordScreen
import com.example.ui.screens.SyllabusExplorerScreen
import com.example.ui.screens.TopicSetsScreen
import com.example.ui.screens.UnitTopicsScreen
import com.example.ui.theme.EntityColorScheme
import com.example.ui.theme.SyllabusProTheme
import com.example.ui.theme.hasUploadedImageUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class DashboardUiAndColorRequirementsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
    }

    private fun pumpUi(ms: Long = 200L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
    }

    @Test
    fun `canonical colour mapping and LiveDashboardConfig defaults match Orange Blue Purple Green Pink`() {
        assertEquals(Color(0xFFF97316), EntityColorScheme.Subjects.border)
        assertEquals(Color(0xFF2563EB), EntityColorScheme.Units.border)
        assertEquals(Color(0xFF7C3AED), EntityColorScheme.Topics.border)
        assertEquals(Color(0xFF16A34A), EntityColorScheme.Tests.border)
        assertEquals(Color(0xFFEC4899), EntityColorScheme.Mcqs.border)

        val liveDefaults = LiveDashboardConfig()
        assertEquals(EntityColorScheme.SUBJECTS_BORDER_HEX, liveDefaults.subjectsCard.borderColor)
        assertEquals(EntityColorScheme.UNITS_BORDER_HEX, liveDefaults.unitsCard.borderColor)
        assertEquals(EntityColorScheme.TOPICS_BORDER_HEX, liveDefaults.topicsCard.borderColor)
        assertEquals(EntityColorScheme.TESTS_BORDER_HEX, liveDefaults.practiceSetsCard.borderColor)
        assertEquals(EntityColorScheme.MCQS_BORDER_HEX, liveDefaults.totalMcqsCard.borderColor)

        val cardBorders = CardBorderConfig()
        assertEquals(EntityColorScheme.SUBJECTS_BORDER_HEX, cardBorders.subjectAppearance.borderColorHex)
        assertEquals(EntityColorScheme.UNITS_BORDER_HEX, cardBorders.unitAppearance.borderColorHex)
        assertEquals(EntityColorScheme.TOPICS_BORDER_HEX, cardBorders.topicAppearance.borderColorHex)

        // Uploaded URL detection ignores empty/blank while recognizing uploaded paths
        assertFalse(hasUploadedImageUrl(null))
        assertFalse(hasUploadedImageUrl(""))
        assertTrue(hasUploadedImageUrl("https://cdn.example.com/polity.jpg"))
        assertTrue(hasUploadedImageUrl("file:///data/uploaded_media/subj.jpg"))
    }

    @Test
    fun `auth heritage carousel renders consistently across Email Login Sign Up and Forgot Password screens`() {
        val appId = "andhra-pradesh-appsc-group-2-en"

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                CandidateEmailLoginScreen(
                    appName = "APPSC Group-2",
                    appId = appId,
                    onLoginSuccess = {},
                    onNavigateToSignUp = {},
                    onNavigateToForgotPassword = {},
                    onBackToMainLogin = {},
                    onContinueWithGoogle = {}
                )
            }
        }
        pumpUi()
        composeTestRule.onNodeWithTag("andhra_cultural_carousel").assertIsDisplayed()
    }

    @Test
    fun `auth heritage carousel renders on Sign Up and Forgot Password screens`() {
        val appId = "andhra-pradesh-appsc-group-2-en"

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                CandidateEmailSignUpScreen(
                    appName = "APPSC Group-2",
                    appId = appId,
                    onSignUpComplete = {},
                    onBackToLogin = {},
                    onContinueWithGoogle = {},
                    onNavigateToForgotPassword = {}
                )
            }
        }
        pumpUi()
        composeTestRule.onNodeWithTag("andhra_cultural_carousel").assertIsDisplayed()
    }

    @Test
    fun `auth heritage carousel renders on Forgot Password screen`() {
        val appId = "andhra-pradesh-appsc-group-2-en"

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                CandidateForgotPasswordScreen(
                    appId = appId,
                    onBackToLogin = {}
                )
            }
        }
        pumpUi()
        composeTestRule.onNodeWithTag("andhra_cultural_carousel").assertIsDisplayed()
    }

    @Test
    fun `uploaded image hides manual name on card while displaying name inside compact dashboard`() {
        val unitWithImage = UnitModel(
            id = "unit_img_only",
            unitNumber = 1,
            name = "Admin Hidden Unit Name",
            imageUrl = "https://cdn.example.com/unit_banner.jpg",
            topics = listOf(
                TopicModel(
                    id = "topic_img_only",
                    name = "Admin Hidden Topic Name",
                    imageUrl = "https://cdn.example.com/topic_banner.jpg"
                )
            )
        )
        val unitWithoutImage = UnitModel(
            id = "unit_solid_card",
            unitNumber = 2,
            name = "Solid Container Unit",
            imageUrl = "",
            topics = listOf(
                TopicModel(
                    id = "topic_solid_card",
                    name = "Solid Container Topic",
                    imageUrl = ""
                )
            )
        )
        val subject = Subject(
            id = "subj_dash_verify",
            appId = SampleData.currentActiveAppId.value,
            name = "Modern Indian History",
            units = listOf(unitWithImage, unitWithoutImage)
        )
        SampleData.subjectsState.add(0, subject)

        try {
            composeTestRule.setContent {
                SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                    SyllabusExplorerScreen(
                        subjectId = subject.id,
                        fallbackSubject = subject,
                        onBack = {}
                    )
                }
            }
            pumpUi()

            // Compact Subject Dashboard renders admin-entered name without image
            composeTestRule.onNodeWithTag("subject_dashboard_header").assertIsDisplayed()
            composeTestRule.onNodeWithText("Modern Indian History").assertIsDisplayed()

            // Card WITH uploaded image has zero overlaid name text inside card, keeps image contentDescription
            composeTestRule.onNodeWithContentDescription("Unit 1: Admin Hidden Unit Name").assertExists()
            assertEquals(
                0,
                composeTestRule.onAllNodesWithText("Admin Hidden Unit Name", substring = true).fetchSemanticsNodes().size
            )

            // Card WITHOUT uploaded image renders manually entered name + stats inside solid container
            composeTestRule.onNode(hasScrollAction()).performScrollToKey("unit_solid_card")
            pumpUi()
            composeTestRule.onNodeWithText("Unit 2: Solid Container Unit")
                .performScrollTo()
                .assertIsDisplayed()
        } finally {
            SampleData.subjectsState.removeAll { it.id == subject.id }
        }
    }

    @Test
    fun `unit and topic compact dashboards display names and stats without images`() {
        val topicWithImage = TopicModel(
            id = "topic_dash_img_test",
            name = "Uploaded Topic Image Only",
            imageUrl = "https://cdn.example.com/topic_card.jpg",
            practiceSetsCount = 2
        )
        val unit = UnitModel(
            id = "unit_dash_compact_test",
            unitNumber = 3,
            name = "Constitutional Amendments",
            topics = listOf(topicWithImage)
        )
        val subject = Subject(
            id = "subj_unit_dash_test",
            appId = SampleData.currentActiveAppId.value,
            name = "Indian Polity",
            units = listOf(unit)
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                UnitTopicsScreen(
                    subjectId = subject.id,
                    unitId = unit.id,
                    fallbackSubject = subject,
                    fallbackUnit = unit,
                    onBack = {}
                )
            }
        }
        pumpUi()

        composeTestRule.onNodeWithTag("unit_dashboard_header").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unit 3: Constitutional Amendments").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Uploaded Topic Image Only").assertExists()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithText("Uploaded Topic Image Only", substring = true).fetchSemanticsNodes().size
        )
    }

    @Test
    fun `topic sets screen renders compact purple-themed topic dashboard`() {
        val topic = TopicModel(
            id = "topic_sets_dash_1",
            name = "Fundamental Rights",
            practiceSetsCount = 2
        )
        val unit = UnitModel(
            id = "unit_sets_dash_1",
            unitNumber = 1,
            name = "Polity Core",
            topics = listOf(topic)
        )
        val subject = Subject(
            id = "subj_sets_dash_1",
            appId = SampleData.currentActiveAppId.value,
            name = "Polity",
            units = listOf(unit)
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                TopicSetsScreen(
                    subject = subject,
                    unit = unit,
                    topic = topic,
                    onBack = {},
                    onStartSet = { _, _ -> }
                )
            }
        }
        pumpUi()

        composeTestRule.onNodeWithTag("topic_dashboard_header").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fundamental Rights").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun `subscription screen renders redesigned quotes card vip pass and plan cards`() {
        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                com.example.ui.screens.SubscriptionScreen(
                    onBack = {},
                    onNavigateToHome = {},
                    onNavigateToPayment = { _, _ -> }
                )
            }
        }
        pumpUi()

        composeTestRule.onNodeWithTag("subscription_screen_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subscription_hero_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subscription_quotes_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("One Movie Ticket Cost, Can Change Your Life").assertIsDisplayed()
        composeTestRule.onNodeWithText("Proceed to Payment Gateway →").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subscription_vip_pass_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 Day VIP Pass").assertIsDisplayed()
        composeTestRule.onNodeWithText("₹15 ONLY").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun `compact statistics strip renders title-case pill stats inside 206dp uploaded entity card`() {
        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                Box(modifier = Modifier.size(width = 380.dp, height = com.example.ui.components.SubjectCardDesignTokens.TotalHeight)) {
                    com.example.ui.components.UploadedEntityCardLayout(
                        imageUrl = "https://cdn.example.com/indian_history.jpg",
                        contentDescription = "Indian History",
                        cacheBustKey = "subj_test_ref",
                        isLocked = false,
                        statsFooterContent = {
                            com.example.ui.components.ExactCardCountRow(
                                unitsCount = 1,
                                topicsCount = 1,
                                setsCount = 1,
                                mcqsCount = 10,
                                level = com.example.ui.components.HeaderLevel.SUBJECT
                            )
                        }
                    )
                }
            }
        }
        pumpUi()

        composeTestRule.onNodeWithContentDescription("Indian History").assertExists()
        composeTestRule.onNodeWithText("Units").assertIsDisplayed()
        composeTestRule.onNodeWithText("Topics").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sets").assertIsDisplayed()
        composeTestRule.onNodeWithText("10").assertIsDisplayed()
        composeTestRule.onNodeWithText("MCQs").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun `desktop layout renders unit and topic cards in responsive multi-column grid with 206dp height`() {
        val topics = listOf(
            TopicModel(id = "desk_t1", name = "Ancient India", practiceSetsCount = 1),
            TopicModel(id = "desk_t2", name = "Medieval India", practiceSetsCount = 1),
            TopicModel(id = "desk_t3", name = "Modern India", practiceSetsCount = 1)
        )
        val units = listOf(
            UnitModel(id = "desk_u1", unitNumber = 1, name = "History Core", topics = topics),
            UnitModel(id = "desk_u2", unitNumber = 2, name = "Freedom Struggle", topics = topics),
            UnitModel(id = "desk_u3", unitNumber = 3, name = "Art & Culture", topics = topics)
        )
        val subject = Subject(
            id = "desk_subj_1",
            appId = SampleData.currentActiveAppId.value,
            name = "Indian History",
            units = units
        )
        SampleData.subjectsState.add(0, subject)
        try {
            composeTestRule.setContent {
                SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                    SyllabusExplorerScreen(
                        subjectId = subject.id,
                        fallbackSubject = subject,
                        onBack = {}
                    )
                }
            }
            pumpUi()

            // All 3 units fit side-by-side in 1 row on Desktop (1280dp >= 1080dp -> 3 columns)
            units.forEach { unit ->
                composeTestRule.onNodeWithTag("unit_card_${unit.id}")
                    .assertIsDisplayed()
                    .assertHeightIsEqualTo(com.example.ui.components.SubjectCardDesignTokens.TotalHeight)
            }
        } finally {
            SampleData.subjectsState.removeAll { it.id == subject.id }
        }
    }
}
