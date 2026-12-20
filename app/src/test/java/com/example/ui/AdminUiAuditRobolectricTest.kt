package com.example.ui

import android.app.Application
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import com.example.data.SampleData
import com.example.model.TopBarConfig
import com.example.ui.screens.AdminHeaderAndNavigationTab
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, packageName = "com.example", qualifiers = "w412dp-h915dp")
class AdminUiAuditRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun pumpUi(ms: Long = 250L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
    }

    @Test
    fun `header drafts remain tenant scoped`() {
        val apps = SampleData.appsListState.take(2)
        val firstApp = apps[0]
        val secondApp = apps[1]
        val firstConfig = TopBarConfig(title = "First tenant title")
        val secondConfig = TopBarConfig(title = "Second tenant title")
        SampleData.appTopBarConfigsState[firstApp.id] = firstConfig
        SampleData.appTopBarConfigsState[secondApp.id] = secondConfig
        SampleData.setActiveApp(firstApp.id, preserveAdminSession = true)

        composeTestRule.setContent { AdminHeaderAndNavigationTab() }
        pumpUi()
        composeTestRule.onNodeWithTag("header_main_title_field")
            .performTextReplacement("Unsaved first tenant draft")

        SampleData.setActiveApp(secondApp.id, preserveAdminSession = true)
        pumpUi()
        composeTestRule.onNodeWithTag("header_main_title_field")
            .assertTextContains("Second tenant title")
        SampleData.setActiveApp(firstApp.id, preserveAdminSession = true)
        pumpUi()
        composeTestRule.onNodeWithTag("header_main_title_field")
            .assertTextContains("Unsaved first tenant draft")
        assertTrue(SampleData.appTopBarConfigsState[secondApp.id]?.title == "Second tenant title")
        assertTrue(SampleData.appTopBarConfigsState[firstApp.id]?.title == "First tenant title")
    }

}
