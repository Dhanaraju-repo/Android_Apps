package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.AdminUserModel
import com.example.model.UserAccountStatus
import com.example.ui.screens.AdminUsersListScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class AdminUsersListStateRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `users list reflects same-size in-place status update`() {
        val appId = SampleData.currentActiveAppId.value
        val email = "users-probe@example.test"
        val user = AdminUserModel(
            id = "users-probe",
            appId = appId,
            name = "Users Probe",
            email = email,
            phone = "",
            registeredAt = 1L,
            lastActiveAt = 1L,
            isPremium = false,
            subscriptionPlan = null,
            status = UserAccountStatus.ACTIVE,
            totalMcqsAttempted = 0,
            totalMockTestsAttempted = 0,
            averageAccuracy = 0.0
        )
        val previousUsers = SampleData.adminUsersState.toList()

        try {
            SampleData.adminUsersState.clear()
            SampleData.adminUsersState.add(user)

            composeTestRule.setContent {
                AdminUsersListScreen(onUserSelect = {})
            }
            composeTestRule.waitForIdle()

            composeTestRule.runOnIdle {
                SampleData.adminUsersState[0] = user.copy(status = UserAccountStatus.BLOCKED)
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Blocked").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText(email).assertIsDisplayed()
            composeTestRule.onNodeWithText("BLOCKED").assertIsDisplayed()
        } finally {
            composeTestRule.runOnIdle {
                SampleData.adminUsersState.clear()
                SampleData.adminUsersState.addAll(previousUsers)
            }
        }
    }
}
