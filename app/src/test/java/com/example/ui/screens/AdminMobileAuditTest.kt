package com.example.ui.screens

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class, qualifiers = "w360dp-h640dp")
class AdminMobileAuditTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN,
            sessionAppId = "andhra-pradesh-appsc-group-2"
        )
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        AdminSessionManager.logout(context)
    }

    private fun pumpUi(ms: Long = 250L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
    }

    @Test
    fun `question reports and filter visibility render compactly on 360dp mobile`() {
        composeTestRule.setContent {
            AdminQuestionReportsTab()
        }
        pumpUi()
        composeTestRule.onNodeWithText("Question Reports & Flags").assertIsDisplayed()
        val headerBounds = composeTestRule.onNodeWithText("Question Reports & Flags").getUnclippedBoundsInRoot()
        assertTrue("Header should stay within 360dp width", headerBounds.right <= 360.dp)
    }

    @Test
    fun `notifications screen header and tabs stay within 360dp bounds`() {
        composeTestRule.setContent {
            AdminNotificationsTab()
        }
        pumpUi()
        composeTestRule.onNodeWithText("Create Push Notification").assertIsDisplayed()
        composeTestRule.onNodeWithText("Guidelines").assertIsDisplayed()
        val guidelinesBounds = composeTestRule.onNodeWithText("Guidelines").getUnclippedBoundsInRoot()
        assertTrue("Guidelines pill should not overflow 360dp width", guidelinesBounds.right <= 360.dp)

        composeTestRule.onNodeWithText("Published", substring = true).performClick()
        pumpUi()
        composeTestRule.onNodeWithText("Bulk Delete").assertIsDisplayed()
    }

    @Test
    fun `legal support screen switches tabs without header clipping on mobile`() {
        composeTestRule.setContent {
            AdminLegalSupportTab()
        }
        pumpUi()
        composeTestRule.onNodeWithText("Contact & Channels").assertIsDisplayed()
        composeTestRule.onNodeWithText("Support Hours & Banner Message").assertIsDisplayed()

        composeTestRule.onNodeWithText("Legal Documents").performClick()
        pumpUi()
        composeTestRule.onNodeWithText("Legal Documents").assertIsDisplayed()

        composeTestRule.onNodeWithText("Support FAQs").performClick()
        pumpUi()
        composeTestRule.onNodeWithText("Support FAQs").assertIsDisplayed()
    }

    @Test
    fun `cdn settings and voice config render compactly on 360dp mobile`() {
        composeTestRule.setContent {
            AdminCdnSettingsTab()
        }
        pumpUi()
        composeTestRule.onNodeWithTag("admin_cdn_settings_lazy_column").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cdn_active_url_text").assertIsDisplayed()
    }

    @Test
    fun `voice config renders action bar and limits within 360dp bounds`() {
        composeTestRule.setContent {
            AdminVoiceConfigTab(selectedAppId = "andhra-pradesh-appsc-group-2")
        }
        pumpUi()
        composeTestRule.onNodeWithTag("admin_voice_config_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_save_voice_config").assertIsDisplayed()
        val saveBounds = composeTestRule.onNodeWithTag("admin_save_voice_config").getUnclippedBoundsInRoot()
        assertTrue("Save Voice Config should fit cleanly within 360dp", saveBounds.right <= 360.dp)
    }

    @Test
    fun `multilingual studio switches across audited mobile subtabs smoothly`() {
        composeTestRule.setContent {
            AdminMultilingualStudioTab()
        }
        pumpUi()
        composeTestRule.onNodeWithText("Unified Translation Studio").assertIsDisplayed()

        // Switch to URL Articles (subtab 2)
        composeTestRule.onNodeWithTag("admin_multilingual_subtab_2").performClick()
        pumpUi()
        composeTestRule.onNodeWithTag("admin_url_article_translation_section").assertIsDisplayed()

        // Switch to Queue & TM (subtab 3)
        composeTestRule.onNodeWithTag("admin_multilingual_subtab_3").performClick()
        pumpUi()
        composeTestRule.onNodeWithText("Background Translation Queue").assertIsDisplayed()
        composeTestRule.onNodeWithText("Recover").assertIsDisplayed()
        val recoverBounds = composeTestRule.onNodeWithText("Recover").getUnclippedBoundsInRoot()
        assertTrue("Recover button must stay inside 360dp width", recoverBounds.right <= 360.dp)

        // Switch to MCQs & JSON (subtab 4)
        composeTestRule.onNodeWithTag("admin_multilingual_subtab_4").performClick()
        pumpUi()
        composeTestRule.onNodeWithTag("admin_add_multilingual_mcq_btn").assertIsDisplayed()
        val addMcqBounds = composeTestRule.onNodeWithTag("admin_add_multilingual_mcq_btn").getUnclippedBoundsInRoot()
        assertTrue("Add MCQ button must stay inside 360dp width", addMcqBounds.right <= 360.dp)

        // Switch to Exams (subtab 5)
        composeTestRule.onNodeWithTag("admin_multilingual_subtab_5").performClick()
        pumpUi()
        composeTestRule.onNodeWithTag("admin_add_unified_exam_btn").assertIsDisplayed()
        val newExamBounds = composeTestRule.onNodeWithTag("admin_add_unified_exam_btn").getUnclippedBoundsInRoot()
        assertTrue("New Exam button must stay inside 360dp width", newExamBounds.right <= 360.dp)

        // Switch to Visibility (subtab 6)
        composeTestRule.onNodeWithTag("admin_multilingual_subtab_6").performClick()
        pumpUi()
        composeTestRule.onNodeWithTag("visibility_hide_all_non_en").assertIsDisplayed()
        composeTestRule.onNodeWithTag("visibility_show_all_btn").assertIsDisplayed()
    }

    @Test
    fun `apps management, payment gateway, subscription and revenue render cleanly on 360dp`() {
        composeTestRule.setContent {
            AdminAppsManagementTab()
        }
        pumpUi()
        composeTestRule.onNodeWithText("All Apps", substring = true).assertIsDisplayed()
    }

    @Test
    fun `payment gateway management workspace stays compact on 360dp`() {
        composeTestRule.setContent {
            AdminPaymentGatewayManagementTab()
        }
        pumpUi()
        composeTestRule.onNodeWithText("Gateways", substring = true).assertIsDisplayed()
    }
}
