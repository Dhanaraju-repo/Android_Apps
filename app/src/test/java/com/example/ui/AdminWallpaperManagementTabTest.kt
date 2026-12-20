package com.example.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.SampleData
import com.example.model.AppWallpaperModel
import com.example.ui.screens.AdminWallpaperManagementTab
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, packageName = "com.example", qualifiers = "w360dp-h640dp")
class AdminWallpaperManagementTabTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var originalWallpapers: List<AppWallpaperModel>

    @Before
    fun saveState() {
        originalWallpapers = SampleData.appWallpapersState.toList()
        SampleData.appWallpapersState.clear()
    }

    @After
    fun restoreState() {
        SampleData.appWallpapersState.clear()
        SampleData.appWallpapersState.addAll(originalWallpapers)
    }

    @Test
    fun `empty state and populated wallpaper cards maintain compact vertical spacing`() {
        composeTestRule.setContent {
            AdminWallpaperManagementTab()
        }

        // Empty state renders compactly without excessive vertical padding
        composeTestRule.onNodeWithTag("admin_wallpaper_management_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wallpaper_action_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wallpaper_empty_state").assertIsDisplayed()

        val emptyBounds = composeTestRule.onNodeWithTag("wallpaper_empty_state").getUnclippedBoundsInRoot()
        val emptyHeight = emptyBounds.bottom - emptyBounds.top
        assertTrue(
            "Expected compact empty-state card height < 160.dp, was $emptyHeight",
            emptyHeight < 160.dp
        )

        // Populate multiple wallpapers and verify card height and gap
        val first = AppWallpaperModel(
            id = "wp_test_1",
            url = "https://example.com/wallpapers/hero_bg_1.png",
            screenName = "Global Default",
            isEnabled = true,
            order = 0,
            mappedAppIds = emptyList()
        )
        val second = AppWallpaperModel(
            id = "wp_test_2",
            url = "https://example.com/wallpapers/login_bg_2.png",
            screenName = "Login Screen",
            isEnabled = false,
            order = 1,
            mappedAppIds = emptyList()
        )
        composeTestRule.runOnIdle {
            SampleData.appWallpapersState.addAll(listOf(first, second))
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("wallpaper_card_wp_test_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wallpaper_card_wp_test_2").assertIsDisplayed()

        val card1Bounds = composeTestRule.onNodeWithTag("wallpaper_card_wp_test_1").getUnclippedBoundsInRoot()
        val card2Bounds = composeTestRule.onNodeWithTag("wallpaper_card_wp_test_2").getUnclippedBoundsInRoot()
        val card1Height = card1Bounds.bottom - card1Bounds.top
        val cardGap = card2Bounds.top - card1Bounds.bottom

        val switchBounds = composeTestRule.onNodeWithTag("wallpaper_switch_wp_test_1").getUnclippedBoundsInRoot()

        assertTrue(
            "Expected compact wallpaper card height <= 140.dp (accounting for Robolectric fallback font metrics), was $card1Height",
            card1Height <= 140.dp
        )
        assertTrue(
            "Expected Switch to sit in the right controls column (not stacked below card details)",
            switchBounds.left > card1Bounds.left + (card1Bounds.right - card1Bounds.left) / 2f
        )
        assertTrue(
            "Expected vertical gap between wallpaper cards around 8.dp (<= 12.dp), was $cardGap",
            cardGap in 4.dp..12.dp
        )

        // Switch toggle works cleanly inside the right control column
        composeTestRule.onNodeWithTag("wallpaper_switch_wp_test_1").assertIsOn().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wallpaper_switch_wp_test_1").assertIsOff()
        assertFalse(SampleData.appWallpapersState.first { it.id == "wp_test_1" }.isEnabled)
    }

    @Test
    @Config(sdk = [34], application = Application::class, packageName = "com.example", qualifiers = "w800dp-h1280dp")
    fun `add wallpaper dialog opens cleanly with compact layout on tablet`() {
        composeTestRule.setContent {
            AdminWallpaperManagementTab()
        }

        composeTestRule.onNodeWithText("Add Wallpaper").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Configure New Background").assertIsDisplayed()
        composeTestRule.onNodeWithText("1. Target Apps").assertIsDisplayed()
        composeTestRule.onNodeWithText("One App").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("2. Target Screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("3. Background Source").assertIsDisplayed()
    }
}
