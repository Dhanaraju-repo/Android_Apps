package com.example.service

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.db.AppDatabase
import com.example.db.UserEntitlementEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class SubscriptionPaymentVerificationServiceTest {

    @Test
    fun `only active Google Play entitlement responses grant local access`() {
        assertTrue(isActiveGooglePlayEntitlement("ACTIVE"))
        listOf("PENDING", "CANCELLED", "ON_HOLD", "PAUSED", "REVOKED", "EXPIRED", "")
            .forEach { status ->
                assertFalse(
                    "$status must not grant access",
                    isActiveGooglePlayEntitlement(status)
                )
            }
    }

    @Test
    fun `active entitlement lookup requires exact project tenant app and uid`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val now = System.currentTimeMillis()
            val correct = entitlement("correct", "project-a", "tenant-a", "app-a", "uid-a", now)
            database.userEntitlementDao().insertEntitlement(correct)
            database.userEntitlementDao().insertEntitlement(
                entitlement("other-project", "project-b", "tenant-a", "app-a", "uid-a", now)
            )
            database.userEntitlementDao().insertEntitlement(
                entitlement("other-tenant", "project-a", "tenant-b", "app-a", "uid-a", now)
            )
            database.userEntitlementDao().insertEntitlement(
                entitlement("other-app", "project-a", "tenant-a", "app-b", "uid-a", now)
            )
            database.userEntitlementDao().insertEntitlement(
                entitlement("other-user", "project-a", "tenant-a", "app-a", "uid-b", now)
            )

            val active = database.userEntitlementDao().getScopedActiveEntitlementDirect(
                firebaseProjectId = "project-a",
                firebaseAuthTenantId = "tenant-a",
                appId = "app-a",
                userId = "uid-a",
                currentTime = now
            )
            val otherTenant = database.userEntitlementDao().getScopedActiveEntitlementDirect(
                firebaseProjectId = "project-a",
                firebaseAuthTenantId = "tenant-b",
                appId = "app-a",
                userId = "uid-a",
                currentTime = now
            )
            val otherUid = database.userEntitlementDao().getScopedActiveEntitlementDirect(
                firebaseProjectId = "project-a",
                firebaseAuthTenantId = "tenant-a",
                appId = "app-a",
                userId = "uid-c",
                currentTime = now
            )

            assertEquals("correct", active?.transactionId)
            assertEquals("other-tenant", otherTenant?.transactionId)
            assertNull(otherUid)
        } finally {
            database.close()
        }
    }

    @Test
    fun `payment verification and privileged subscription operations fail closed without verified identity`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val service = SubscriptionPaymentVerificationService.createForTesting(
                context = context,
                entitlementDao = database.userEntitlementDao()
            )

            // 1. Non-Google-Play providers are rejected immediately.
            val legacyResult = service.verifyAndActivateSubscription(
                com.example.model.PaymentVerificationRequest(
                    provider = com.example.model.PaymentProvider.RAZORPAY,
                    providerPaymentId = "pay_123",
                    providerOrderId = "order_123",
                    providerSignature = "sig_123",
                    planId = "annual_pro",
                    planTitle = "Annual Pro",
                    amountRupees = 499,
                    durationHours = 365 * 24,
                    userId = "uid_user_1",
                    appId = "andhra-pradesh-appsc-group-2"
                )
            )
            org.junit.Assert.assertTrue(legacyResult is com.example.model.PaymentVerificationResult.Failed)
            org.junit.Assert.assertEquals(
                "UNSUPPORTED_PROVIDER",
                (legacyResult as com.example.model.PaymentVerificationResult.Failed).errorCode
            )

            // 2. Google Play verification fails closed without a verified tenant identity.
            val playResult = service.verifyAndActivateSubscription(
                com.example.model.PaymentVerificationRequest(
                    provider = com.example.model.PaymentProvider.GOOGLE_PLAY,
                    providerPaymentId = "",
                    providerOrderId = "",
                    purchaseToken = "tok_123",
                    productId = "appsc_g2_sub_1m",
                    basePlanId = "monthly-plan",
                    packageName = "com.independent.examapps.andhrapradesh.appscgroup2",
                    planId = "1_month",
                    planTitle = "1 Month",
                    amountRupees = 299,
                    durationHours = 30 * 24,
                    userId = "uid_user_1",
                    appId = "andhra-pradesh-appsc-group-2"
                )
            )
            org.junit.Assert.assertTrue(playResult is com.example.model.PaymentVerificationResult.Failed)
            org.junit.Assert.assertEquals(
                "PAYMENT_VERIFICATION_FAILED",
                (playResult as com.example.model.PaymentVerificationResult.Failed).errorCode
            )

            // 3. Admin grant/revoke fails closed with SecurityException
            var grantError: Throwable? = null
            try {
                service.manageAdminSubscription(
                    userId = "uid_user_1",
                    planTitle = "Annual Pro",
                    durationDays = 365,
                    action = "GRANT",
                    reason = "Test grant",
                    appId = "andhra-pradesh-appsc-group-2-en"
                )
            } catch (t: Throwable) {
                grantError = t
            }
            org.junit.Assert.assertTrue(grantError is SecurityException)
        } finally {
            database.close()
        }
    }

    @Test
    fun `parseAuthoritativeEntitlementMap parses active central Admin grant and rejects expired revoked or mismatched docs`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val service = SubscriptionPaymentVerificationService.createForTesting(
                context = context,
                entitlementDao = database.userEntitlementDao()
            )
            val now = 1_800_000_000_000L
            val identity = com.example.model.TenantAccountIdentity(
                firebaseProjectId = "android-apps-001",
                firebaseAuthTenantId = "APPSC-Group-2-ll5o9",
                appId = "andhra-pradesh-appsc-group-2",
                uid = "user_uid_123"
            )
            val activeCentral = mapOf<String, Any?>(
                "transactionId" to "ADMIN_tx_001",
                "appId" to identity.appId,
                "uid" to identity.uid,
                "firebaseProjectId" to identity.firebaseProjectId,
                "firebaseAuthTenantId" to identity.firebaseAuthTenantId,
                "isProSubscribed" to true,
                "isSubscriptionCancelled" to false,
                "subscriptionStatus" to "ACTIVE",
                "proPlanName" to "3 Months Pro",
                "planId" to "3_months",
                "provider" to "ADMIN_GRANTED",
                "amountRupees" to 799,
                "currency" to "INR",
                "activatedAt" to now - 86_400_000L,
                "expiresAt" to now + 89L * 86_400_000L,
                "isAdminGranted" to true,
                "isVerified" to true
            )

            val parsed = service.parseAuthoritativeEntitlementMap(
                docId = "current",
                remote = activeCentral,
                identity = identity,
                isCentralDoc = true,
                nowMs = now
            )
            org.junit.Assert.assertNotNull(parsed)
            assertEquals("ADMIN_tx_001", parsed?.transactionId)
            assertEquals("3 Months Pro", parsed?.planTitle)
            assertEquals(now - 86_400_000L, parsed?.startDate)
            assertEquals(now + 89L * 86_400_000L, parsed?.expiryTimestamp)
            assertEquals(true, parsed?.isAdminGranted)
            assertEquals("ADMIN_GRANTED", parsed?.provider)
            assertEquals(799, parsed?.amountRupees)

            // Expired doc must return null (returns user to Free)
            assertNull(
                service.parseAuthoritativeEntitlementMap(
                    docId = "current",
                    remote = activeCentral + ("expiresAt" to now - 1L),
                    identity = identity,
                    isCentralDoc = true,
                    nowMs = now
                )
            )
            // Revoked / cancelled doc must return null
            assertNull(
                service.parseAuthoritativeEntitlementMap(
                    docId = "current",
                    remote = activeCentral + ("isSubscriptionCancelled" to true),
                    identity = identity,
                    isCentralDoc = true,
                    nowMs = now
                )
            )
            // Cross-app doc must return null
            assertNull(
                service.parseAuthoritativeEntitlementMap(
                    docId = "current",
                    remote = activeCentral + ("appId" to "other-exam-app"),
                    identity = identity,
                    isCentralDoc = true,
                    nowMs = now
                )
            )
            // Cross-user doc must return null
            assertNull(
                service.parseAuthoritativeEntitlementMap(
                    docId = "current",
                    remote = activeCentral + ("uid" to "other_user_uid"),
                    identity = identity,
                    isCentralDoc = true,
                    nowMs = now
                )
            )
            // Remaining validity formatter checks
            assertEquals("29 days left", com.example.ui.components.formatRemainingValidity(now + 29L * 86_400_000L + 1000L, now))
            assertEquals("1 day left", com.example.ui.components.formatRemainingValidity(now + 25L * 3_600_000L, now))
            assertEquals("5 hrs left", com.example.ui.components.formatRemainingValidity(now + 5L * 3_600_000L + 1000L, now))
            assertEquals("Expired", com.example.ui.components.formatRemainingValidity(now - 5000L, now))
        } finally {
            database.close()
        }
    }

    private fun entitlement(
        transactionId: String,
        projectId: String,
        tenantId: String,
        appId: String,
        userId: String,
        now: Long
    ) = UserEntitlementEntity(
        transactionId = transactionId,
        appId = appId,
        userId = userId,
        firebaseProjectId = projectId,
        firebaseAuthTenantId = tenantId,
        planTitle = "Annual",
        expiryTimestamp = now + 86_400_000L,
        expiryDate = now + 86_400_000L,
        purchaseTimestamp = now
    )
}
