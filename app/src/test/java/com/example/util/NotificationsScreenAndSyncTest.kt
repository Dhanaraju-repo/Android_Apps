package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.AdminNotificationModel
import com.example.model.NotificationAudience
import com.example.model.NotificationCategory
import com.example.model.NotificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class NotificationsScreenAndSyncTest {

    private lateinit var context: Context
    private val appId = "andhra-pradesh-appsc-group-2"
    private val userUid = "uid_student_alpha"
    private val userEmail = "alpha@example.com"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.adminNotificationsState.clear()
        SampleData.currentActiveAppId.value = appId
        SampleData.userProfileState.value = SampleData.userProfileState.value.copy(
            isLoggedIn = true,
            firebaseUid = userUid,
            email = userEmail,
            targetAppId = appId
        )
    }

    @Test
    fun `direct subscription notification without deep link keeps full message and metadata intact`() {
        val longBody = (1..40).joinToString(" ") {
            "Sentence $it: Your Premium subscription assigned by the administrator grants full access across all subjects and mock tests."
        }
        val notif = AdminNotificationModel(
            id = "notif-direct-sub-001",
            title = "Premium Subscription Assigned",
            message = longBody,
            description = "Assigned by Learning Academy Admin with 90 days validity.",
            senderName = "Learning Academy Admin (admin@learning-academy.in)",
            category = NotificationCategory.SUBSCRIPTION,
            audience = NotificationAudience.SPECIFIC,
            status = NotificationStatus.SENT,
            targetAppIds = listOf(appId),
            targetUserId = userUid,
            targetUserEmail = userEmail,
            notificationType = "SUBSCRIPTION_ASSIGNED",
            deepLink = null,
            sentAt = System.currentTimeMillis()
        )
        SampleData.adminNotificationsState.add(notif)

        val visible = SampleData.filterVisibleUserNotifications(
            notifications = SampleData.adminNotificationsState,
            appId = appId,
            userId = userUid,
            userEmail = userEmail
        )
        assertEquals(1, visible.size)
        val item = visible.first()
        assertEquals(longBody, item.message)
        assertTrue(item.message.length > 2000)
        assertEquals("Assigned by Learning Academy Admin with 90 days validity.", item.description)
        assertEquals("Learning Academy Admin (admin@learning-academy.in)", item.senderName)
        assertEquals(NotificationCategory.SUBSCRIPTION, item.category)
    }

    @Test
    fun `read status persists across simulated app restart and updates unread count accurately`() {
        val now = System.currentTimeMillis()
        val n1 = AdminNotificationModel(
            id = "notif-read-1",
            title = "Subscription Renewal",
            message = "Your plan expires in 3 days.",
            category = NotificationCategory.SUBSCRIPTION,
            status = NotificationStatus.SENT,
            targetAppIds = listOf("ALL"),
            sentAt = now
        )
        val n2 = AdminNotificationModel(
            id = "notif-read-2",
            title = "Payment Confirmation",
            message = "Payment received.",
            category = NotificationCategory.OFFERS,
            status = NotificationStatus.SENT,
            targetAppIds = listOf(appId),
            sentAt = now - 10_000L
        )
        SampleData.adminNotificationsState.addAll(listOf(n1, n2))

        assertEquals(2, SampleData.getUnreadNotificationCount())

        SampleData.markNotificationAsRead(n1.id, context = context, appId = appId, userId = userUid)
        assertEquals(1, SampleData.getUnreadNotificationCount())
        assertTrue(SampleData.isNotificationReadForUser(n1.id, appId, userUid))

        // Simulate app restart: wipe in-memory list and re-add fresh unread copies from server
        SampleData.adminNotificationsState.clear()
        SampleData.adminNotificationsState.addAll(listOf(n1.copy(isRead = false), n2.copy(isRead = false)))
        SampleData.hydrateNotificationStateFromLocal(context = context, appId = appId, userId = userUid)

        val afterRestart = SampleData.filterVisibleUserNotifications(
            notifications = SampleData.adminNotificationsState,
            appId = appId,
            userId = userUid,
            userEmail = userEmail
        )
        assertTrue(afterRestart.first { it.id == n1.id }.isRead)
        assertFalse(afterRestart.first { it.id == n2.id }.isRead)
        assertEquals(1, SampleData.getUnreadNotificationCount())
    }

    @Test
    fun `user dismiss hides notification from user inbox without deleting admin record`() {
        val notif = AdminNotificationModel(
            id = "notif-dismiss-safe-1",
            title = "System Maintenance",
            message = "Scheduled maintenance window tonight.",
            category = NotificationCategory.SYSTEM,
            status = NotificationStatus.SENT,
            targetAppIds = listOf("ALL"),
            sentAt = System.currentTimeMillis()
        )
        SampleData.adminNotificationsState.add(notif)

        SampleData.dismissNotificationForUser(notif.id, context = context, appId = appId, userId = userUid)

        // Admin source record MUST still exist
        assertTrue(SampleData.adminNotificationsState.any { it.id == notif.id })
        // User inbox MUST hide it
        val visible = SampleData.filterVisibleUserNotifications(
            notifications = SampleData.adminNotificationsState,
            appId = appId,
            userId = userUid,
            userEmail = userEmail
        )
        assertTrue(visible.none { it.id == notif.id })
    }

    @Test
    fun `specific user notifications are strictly isolated from other users and apps`() {
        val now = System.currentTimeMillis()
        val targeted = AdminNotificationModel(
            id = "notif-specific-alpha",
            title = "Private Direct Notice",
            message = "For alpha only.",
            category = NotificationCategory.IMPORTANT,
            audience = NotificationAudience.SPECIFIC,
            status = NotificationStatus.SENT,
            targetAppIds = listOf(appId),
            targetUserId = userUid,
            targetUserEmail = userEmail,
            sentAt = now
        )
        val otherAppBroadcast = AdminNotificationModel(
            id = "notif-other-app",
            title = "Other Exam Notice",
            message = "For another exam app.",
            category = NotificationCategory.GENERAL,
            audience = NotificationAudience.ALL,
            status = NotificationStatus.SENT,
            targetAppIds = listOf("telangana-tspsc-group-2"),
            sentAt = now - 1000L
        )
        val allBroadcast = AdminNotificationModel(
            id = "notif-global-all",
            title = "General Announcement",
            message = "Welcome to Learning Academy.",
            category = NotificationCategory.GENERAL,
            audience = NotificationAudience.ALL,
            status = NotificationStatus.SENT,
            targetAppIds = listOf("ALL"),
            sentAt = now - 2000L
        )
        val draftOnly = AdminNotificationModel(
            id = "notif-draft",
            title = "Draft",
            message = "Should not show.",
            status = NotificationStatus.DRAFT,
            targetAppIds = listOf("ALL"),
            sentAt = now - 3000L
        )
        SampleData.adminNotificationsState.addAll(listOf(targeted, otherAppBroadcast, allBroadcast, draftOnly))

        val alphaVisible = SampleData.filterVisibleUserNotifications(
            notifications = SampleData.adminNotificationsState,
            appId = appId,
            userId = userUid,
            userEmail = userEmail
        ).map { it.id }
        assertEquals(listOf("notif-specific-alpha", "notif-global-all"), alphaVisible)

        val betaVisible = SampleData.filterVisibleUserNotifications(
            notifications = SampleData.adminNotificationsState,
            appId = appId,
            userId = "uid_student_beta",
            userEmail = "beta@example.com"
        ).map { it.id }
        assertEquals(listOf("notif-global-all"), betaVisible)
    }

    @Test
    fun `mergeFetchedNotifications preserves existing read receipts when remote copy arrives unread`() {
        val id = "notif-merge-001"
        SampleData.markNotificationAsRead(id, context = context, appId = appId, userId = userUid)
        SampleData.mergeFetchedNotifications(
            remoteNotifications = listOf(
                AdminNotificationModel(
                    id = id,
                    title = "Important Exam Alert",
                    message = "Updated notification body.",
                    category = NotificationCategory.EXAM_UPDATES,
                    status = NotificationStatus.SENT,
                    targetAppIds = listOf("ALL"),
                    isRead = false,
                    sentAt = System.currentTimeMillis()
                )
            ),
            appId = appId,
            userId = userUid
        )
        val merged = SampleData.adminNotificationsState.first { it.id == id }
        assertTrue(merged.isRead)
        assertEquals("Updated notification body.", merged.message)
    }
}
