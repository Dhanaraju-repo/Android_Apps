package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.model.UserRole
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import org.junit.After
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
class AdminSessionManagerTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        AdminSessionManager.logout(context)
    }

    @After
    fun tearDown() {
        AdminSessionManager.logout(context)
    }

    @Test
    fun testAdminEmailValidation() {
        assertTrue(AdminSessionManager.validateEmail("sobhadhanaraju2@gmail.com"))
        assertTrue(AdminSessionManager.validateEmail("SOBHADHANARAJU2@GMAIL.COM"))
        assertFalse(AdminSessionManager.validateEmail("sobhadhanaraju1@gmail.com"))
        assertFalse(AdminSessionManager.validateEmail("sobhadhanaraju0@gmail.com"))
        assertFalse(AdminSessionManager.validateEmail("infinitylabs.developer@gmail.com"))
        assertTrue(AdminSessionManager.validateEmail("google.reviewer@appscprep.internal"))
        assertFalse(AdminSessionManager.validateEmail("unauthorized@example.com"))
        assertFalse(AdminSessionManager.validateEmail(""))
        assertFalse(AdminSessionManager.validateEmail(null))
    }

    @Test
    fun testReviewerSessionReadOnlyAndLockedToOwnTenant() {
        val now = System.currentTimeMillis()
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = AdminSessionManager.DEFAULT_REVIEWER_EMAIL,
            role = AdminRole.REVIEWER,
            sessionAppId = "andhra-pradesh-appsc-group-2-en",
            nowMs = now
        )

        assertTrue(AdminSessionManager.isAdminLoggedIn(context, nowMs = now + 10_000L))
        assertTrue(AdminSessionManager.isReviewerSession(context))
        assertFalse(AdminSessionManager.isSingleAdminSession(context))
        assertFalse(AdminSessionManager.canModifyProductionData(context))
        assertFalse(AdminSessionManager.canDeleteProductionData(context))

        // Permitted read-only tabs vs restricted Admin-only tabs (15, 16, 17)
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 0))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 10))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 15))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 16))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 17))

        // Locked to own session app only
        assertTrue(
            AdminSessionManager.canSwitchToApp(
                context = context,
                targetAppId = "andhra-pradesh-appsc-group-2-en",
                targetTenantId = "tn-andhra-pradesh-appsc-group-2-en"
            )
        )
        assertFalse(
            AdminSessionManager.canSwitchToApp(
                context = context,
                targetAppId = "andhra-pradesh-ap-dsc-en",
                targetTenantId = "tn-andhra-pradesh-ap-dsc-en"
            )
        )
    }

    @Test
    fun testSingleAdminVerifiedPermissionsAndMultiAppAccess() {
        val now = System.currentTimeMillis()
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN,
            sessionAppId = "andhra-pradesh-appsc-group-2-en",
            nowMs = now
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_single_admin",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en",
            appId = "andhra-pradesh-appsc-group-2-en"
        )

        assertTrue(AdminSessionManager.isSingleAdminSession(context))
        assertTrue(AdminSessionManager.hasActiveVerifiedAdminSession(context, "uid_single_admin", nowMs = now + 5_000L))
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, "uid_other_user", nowMs = now + 5_000L))
        assertTrue(AdminSessionManager.canModifyProductionData(context))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 15))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 16))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 17))
        assertTrue(
            AdminSessionManager.canSwitchToApp(
                context = context,
                targetAppId = "andhra-pradesh-ap-dsc-en",
                targetTenantId = "tn-andhra-pradesh-ap-dsc-en"
            )
        )

        // Unverified Firebase record blocks Single-Admin session even if role is ADMIN
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = false,
            uid = "uid_single_admin",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en",
            appId = "andhra-pradesh-appsc-group-2-en"
        )
        assertFalse(AdminSessionManager.isSingleAdminSession(context))
        assertFalse(AdminSessionManager.isFirebaseAdminVerified(context))
    }

    @Test
    fun testSessionExpiryAutoInvalidatesCredentials() {
        val loginTime = System.currentTimeMillis()
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN,
            sessionTtlMs = 60_000L,
            nowMs = loginTime
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_expiring",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )

        assertTrue(AdminSessionManager.isAdminLoggedIn(context, nowMs = loginTime + 30_000L))
        assertFalse(AdminSessionManager.isSessionExpired(context, nowMs = loginTime + 30_000L))

        // Once past TTL, isAdminLoggedIn fails closed and clears stale prefs
        assertFalse(AdminSessionManager.isAdminLoggedIn(context, nowMs = loginTime + 61_000L))
        assertTrue(AdminSessionManager.isSessionExpired(context, nowMs = loginTime + 61_000L))
        assertFalse(AdminSessionManager.isFirebaseAdminVerified(context))
        assertEquals("", AdminSessionManager.getVerifiedFirebaseUid(context))
    }

    @Test
    fun testLogoutClearsAdminStateAndResetsUserRole() {
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_logout_test",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        SampleData.isInAdminPortalState.value = true
        SampleData.userProfileState.value = SampleData.userProfileState.value.copy(
            role = UserRole.ADMIN,
            isLoggedIn = true,
            firebaseUid = "uid_logout_test"
        )

        AdminSessionManager.logout(context)

        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertFalse(AdminSessionManager.isFirebaseAdminVerified(context))
        assertFalse(AdminSessionManager.isSingleAdminSession(context))
        assertFalse(SampleData.isInAdminPortalState.value)
        assertEquals(UserRole.USER, SampleData.userProfileState.value.role)
        assertFalse(SampleData.userProfileState.value.isLoggedIn)
        assertEquals("", SampleData.userProfileState.value.firebaseUid)
    }
}
