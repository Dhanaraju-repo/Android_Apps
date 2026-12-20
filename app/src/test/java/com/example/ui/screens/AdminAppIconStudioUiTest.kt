package com.example.ui.screens

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import com.example.util.AppIconManager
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
class AdminAppIconStudioUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        AppIconManager.resetForTesting(context)
        AppIconManager.initialize(context)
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
        AdminSessionManager.logout(context)
    }

    @Test
    fun `studio scrolls smoothly all the way to bottom footer on 360dp mobile`() {
        composeTestRule.setContent {
            AdminAppIconManagementTab()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_app_icon_management_tab").assertIsDisplayed()
        composeTestRule.onNodeWithText("App Icon Studio").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_icon_studio_scroll_container").assertIsDisplayed()

        // Filter to a multi-app group (~10+ apps = >2500dp total height) so scrolling traverses multiple full screens cleanly
        composeTestRule.onNodeWithTag("input_search_apps").performTextInput("ssc")
        composeTestRule.waitForIdle()

        // Scroll all the way to the bottom summary footer inside the unified lazy container
        composeTestRule.onNodeWithTag("app_icon_studio_scroll_container")
            .performScrollToNode(hasTestTag("app_icon_studio_bottom_footer"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_icon_studio_bottom_footer").assertIsDisplayed()
        val footerBounds = composeTestRule.onNodeWithTag("app_icon_studio_bottom_footer").getUnclippedBoundsInRoot()
        assertTrue("Bottom footer should stay within 360dp width", footerBounds.right <= 360.dp)
        assertTrue("Bottom footer should fit cleanly inside 640dp viewport when scrolled", footerBounds.bottom <= 640.dp)
    }

    @Test
    fun `search status filters and studio modal work cleanly on mobile`() {
        composeTestRule.setContent {
            AdminAppIconManagementTab()
        }
        composeTestRule.waitForIdle()

        val firstApp = AppIconManager.appIconsState.value.first()

        // Search for first app
        composeTestRule.onNodeWithTag("input_search_apps").performTextInput(firstApp.appId)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_icon_card_${firstApp.appId}").assertIsDisplayed()

        // Toggle Status filters drawer
        composeTestRule.onNodeWithText("Status", substring = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Android Launcher Status").assertIsDisplayed()
        composeTestRule.onNodeWithText("Google Play Store Status").assertIsDisplayed()

        // Scroll back down to the app card after expanding the Status filter drawer
        composeTestRule.onNodeWithTag("app_icon_studio_scroll_container")
            .performScrollToNode(hasTestTag("btn_studio_${firstApp.appId}"))
        composeTestRule.waitForIdle()

        // Open Preview Studio modal and verify responsive compact simulator renders within 360dp
        composeTestRule.onNodeWithTag("btn_studio_${firstApp.appId}").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_icon_preview_studio_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_close_button").performClick()
        composeTestRule.waitForIdle()

        // Scroll back to top header before opening Bulk Upload & Export buttons
        composeTestRule.onNodeWithTag("app_icon_studio_scroll_container")
            .performScrollToNode(hasTestTag("btn_bulk_upload"))
        composeTestRule.waitForIdle()

        // Verify Bulk Upload & Export modals open cleanly
        composeTestRule.onNodeWithTag("btn_bulk_upload").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bulk_icon_upload_modal").assertIsDisplayed()
        composeTestRule.onNodeWithText("Close").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_export_inventory").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("export_inventory_modal").assertIsDisplayed()
    }
}
