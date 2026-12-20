package com.example.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.screens.AdminDashboardScreen
import com.example.util.AdminUnsavedChangesRegistry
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
@Config(sdk = [34], application = Application::class, packageName = "com.example", qualifiers = "w412dp-h915dp")
class AdminTabNavigationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setup() {
        AdminUnsavedChangesRegistry.clearAll()
    }

    @After
    fun tearDown() {
        AdminUnsavedChangesRegistry.clearAll()
    }

    @Test
    fun `unmodified tabs navigate immediately and dirty tabs confirm discard`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            AdminDashboardScreen(onSwitchToUserPage = {})
        }
        composeTestRule.mainClock.advanceTimeBy(600L)

        // Unmodified tab switch from tab 0 -> tab 1 must proceed immediately without confirmation dialog
        composeTestRule.onNodeWithTag("admin_tab_1").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithText("Discard Unsaved Changes").assertDoesNotExist()
        composeTestRule.onNodeWithTag("unsaved_tab_leave_confirm").assertDoesNotExist()

        // Mark current tab (1) dirty, switch to tab 2 -> must prompt Stay Here / Leave Tab / Discard Unsaved Changes
        AdminUnsavedChangesRegistry.setDirty(1, true)
        composeTestRule.onNodeWithTag("admin_tab_2").performClick()
        composeTestRule.mainClock.advanceTimeBy(250L)
        composeTestRule.onNodeWithText("Discard Unsaved Changes").assertExists()
        composeTestRule.onNodeWithText("Stay Here").assertExists()
        composeTestRule.onNodeWithText("Leave Tab").assertExists()

        // Clicking Stay Here keeps us on tab 1 with dirty state preserved
        composeTestRule.onNodeWithTag("unsaved_tab_stay").performClick()
        composeTestRule.mainClock.advanceTimeBy(250L)
        assertTrue(AdminUnsavedChangesRegistry.isDirty(1))

        // Clicking Leave Tab navigates and clears dirty flag
        composeTestRule.onNodeWithTag("admin_tab_2").performClick()
        composeTestRule.mainClock.advanceTimeBy(250L)
        composeTestRule.onNodeWithTag("unsaved_tab_leave_confirm").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.onNodeWithTag("unsaved_tab_leave_confirm").assertDoesNotExist()
        assertFalse(AdminUnsavedChangesRegistry.isDirty(1))
        composeTestRule.mainClock.autoAdvance = true
    }
}
