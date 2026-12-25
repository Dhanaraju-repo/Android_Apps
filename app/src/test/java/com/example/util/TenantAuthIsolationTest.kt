package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.BookmarkEntity
import com.example.db.UserEntitlementEntity
import com.example.db.UserProgressEntity
import com.example.model.TenantAuthBinding
import com.example.model.TenantAuthValidationResult
import com.google.gson.Gson
import com.google.gson.JsonParser
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class TenantAuthIsolationTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        TenantAuthManager.resetForTests(context)
        SampleData.initializeWithContext(context)
        TenantAuthManager.ensureInitialized(context)
    }

    @Test
    fun `apps_config and tenant_auth_mapping have 264 unified exam entries with 1-to-1 unique firebaseAuthTenantIds`() {
        val appsJson = context.assets.open("apps_config.json").bufferedReader().use { it.readText() }
        val mappingJson = context.assets.open("tenant_auth_mapping.json").bufferedReader().use { it.readText() }

        val appsArray = JsonParser.parseString(appsJson).asJsonArray
        val mappingArray = JsonParser.parseString(mappingJson).asJsonArray

        assertEquals("Expected 264 unified exam apps in apps_config.json", 264, appsArray.size())
        assertEquals("Expected 264 unified exam mappings in tenant_auth_mapping.json", 264, mappingArray.size())

        val appIds = mutableSetOf<String>()
        val packageNames = mutableSetOf<String>()
        val firebaseTenantIds = mutableSetOf<String>()
        val projectCounts = mutableMapOf<String, Int>()
        val mappingByAppId = mutableMapOf<String, String>()

        for (elem in mappingArray) {
            val obj = elem.asJsonObject
            val internalId = obj.get("internalAppTenantId").asString
            val pkg = obj.get("packageName").asString
            val fbTenantId = obj.get("firebaseAuthTenantId").asString
            val projectId = obj.get("firebaseProjectId").asString
            val projectNumber = obj.get("firebaseProjectNumber").asString

            assertTrue("firebaseProjectId must be non-blank for $internalId", projectId.isNotBlank())
            assertTrue("firebaseProjectNumber must be non-blank for $internalId", projectNumber.isNotBlank())
            assertTrue("firebaseAuthTenantId must be non-blank", fbTenantId.isNotBlank())
            assertTrue("firebaseAuthTenantId <= 64 chars: $fbTenantId", fbTenantId.length <= 64)
            assertTrue(
                "firebaseAuthTenantId must match [A-Za-z0-9-]+: $fbTenantId",
                fbTenantId.matches(Regex("^[A-Za-z0-9-]+$"))
            )
            assertTrue("Duplicate internalAppTenantId: $internalId", appIds.add(internalId))
            assertTrue("Duplicate packageName: $pkg", packageNames.add(pkg))
            assertTrue("Duplicate firebaseAuthTenantId: $fbTenantId", firebaseTenantIds.add(fbTenantId))
            projectCounts[projectId] = (projectCounts[projectId] ?: 0) + 1
            mappingByAppId[internalId] = fbTenantId
        }

        val expectedProjectCounts = mapOf(
            "android-apps-001" to 30,
            "android-apps-002" to 29,
            "android-apps-003" to 30,
            "android-apps-004" to 25,
            "android-apps-005" to 30,
            "android-apps-006" to 30,
            "android-apps-007" to 30,
            "android-apps-008" to 30,
            "android-apps-009" to 30
        )
        assertEquals("Expected exactly 9 Firebase projects", 9, projectCounts.size)
        expectedProjectCounts.forEach { (expectedProject, expectedCount) ->
            assertEquals("Expected exactly $expectedCount apps in $expectedProject", expectedCount, projectCounts[expectedProject])
        }

        for (elem in appsArray) {
            val obj = elem.asJsonObject
            val id = obj.get("id").asString
            val appProject = obj.get("firebaseProjectId").asString
            assertTrue("Missing mapping for app ID $id", mappingByAppId.containsKey(id))
            assertTrue("apps_config.json must declare non-blank firebaseProjectId for $id", appProject.isNotBlank())
        }

        val distribution = TenantAuthManager.getProjectDistributionSummary()
        assertEquals(9, distribution.size)
        expectedProjectCounts.forEach { (proj, expectedCount) ->
            assertEquals(expectedCount, distribution[proj])
        }

        val tenantProjectBinding = TenantAuthManager.resolveBindingForAppId("telangana-tg-dsc")
        assertEquals("android-apps-001", tenantProjectBinding.firebaseProjectId)

        val secondProjectBinding = TenantAuthManager.resolveBindingForAppId("kerala-kerala-psc-ldc")
        assertEquals("android-apps-002", secondProjectBinding.firebaseProjectId)

        val unregisteredBinding = TenantAuthManager.resolveBindingForAppId("unregistered-mystery-exam")
        assertFalse("Apps without a registered Firebase config must fail closed", unregisteredBinding.isTenantAuthEnabled)
        assertFalse("Apps without a registered Firebase config must fail closed", unregisteredBinding.isIdentityPlatformEnabled)
    }

    @Test
    fun `priority targets resolve to exact expected tenant IDs and packages`() {
        val appscBinding = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2")
        assertEquals("andhra-pradesh-appsc-group-2", appscBinding.internalAppTenantId)
        assertEquals("APPSC-Group-2-ll5o9", appscBinding.firebaseAuthTenantId)
        assertEquals("com.independent.examapps.andhrapradesh.appscgroup2", appscBinding.packageName)

        val dscBinding = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-ap-dsc")
        assertEquals("andhra-pradesh-ap-dsc", dscBinding.internalAppTenantId)
        assertEquals("tn-andhra-pradesh-ap-dsc", dscBinding.firebaseAuthTenantId)
        assertEquals("com.independent.examapps.andhrapradesh.apdsc", dscBinding.packageName)

        assertNotEquals(appscBinding.firebaseAuthTenantId, dscBinding.firebaseAuthTenantId)
    }

    @Test
    fun `verifyTenantValues rejects parent project null tenant and cross-tenant tokens`() {
        val appscBinding = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2")
        val dscBinding = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-ap-dsc")

        // 1. Rejects a null tenant that is not the central identity project
        val nullTenantResult = TenantAuthManager.verifyTenantValues(
            uid = "uid_shared_parent",
            isAnonymous = false,
            actualTenantId = null,
            expectedBinding = appscBinding
        )
        assertTrue(nullTenantResult is TenantAuthValidationResult.TenantMismatch)

        val otherProjectCentral = TenantAuthManager.verifyTenantValues(
            uid = "uid_other_project_parent",
            isAnonymous = false,
            actualTenantId = null,
            expectedBinding = appscBinding,
            actualProjectId = "android-apps-002"
        )
        assertTrue(otherProjectCentral is TenantAuthValidationResult.TenantMismatch)

        val centralForAppsc = TenantAuthManager.verifyTenantValues(
            uid = "uid_central",
            isAnonymous = false,
            actualTenantId = null,
            expectedBinding = appscBinding,
            actualProjectId = "android-apps-001"
        )
        val centralForDsc = TenantAuthManager.verifyTenantValues(
            uid = "uid_central",
            isAnonymous = false,
            actualTenantId = null,
            expectedBinding = dscBinding,
            actualProjectId = "android-apps-001"
        )
        assertTrue(centralForAppsc is TenantAuthValidationResult.Valid)
        assertTrue(centralForDsc is TenantAuthValidationResult.Valid)
        assertEquals("uid_central", (centralForAppsc as TenantAuthValidationResult.Valid).uid)
        assertEquals((centralForDsc as TenantAuthValidationResult.Valid).uid, (centralForAppsc as TenantAuthValidationResult.Valid).uid)

        // 2. Rejects user authenticated in AP DSC when checked against APPSC Group 2
        val crossTenantResult = TenantAuthManager.verifyTenantValues(
            uid = "uid_dsc_user",
            isAnonymous = false,
            actualTenantId = dscBinding.firebaseAuthTenantId,
            expectedBinding = appscBinding
        )
        assertTrue(crossTenantResult is TenantAuthValidationResult.TenantMismatch)
        val mismatch = crossTenantResult as TenantAuthValidationResult.TenantMismatch
        assertEquals(appscBinding.firebaseAuthTenantId, mismatch.expectedTenantId)
        assertEquals(dscBinding.firebaseAuthTenantId, mismatch.actualTenantId)

        // 3. Rejects anonymous user even with tenant
        val anonResult = TenantAuthManager.verifyTenantValues(
            uid = "uid_anon",
            isAnonymous = true,
            actualTenantId = appscBinding.firebaseAuthTenantId,
            expectedBinding = appscBinding
        )
        assertTrue(anonResult is TenantAuthValidationResult.Unauthenticated)

        // 4. Rejects cross-project session even if tenantId matches
        val crossProjectResult = TenantAuthManager.verifyTenantValues(
            uid = "uid_other_project",
            isAnonymous = false,
            actualTenantId = appscBinding.firebaseAuthTenantId,
            expectedBinding = appscBinding,
            actualProjectId = "android-apps-002"
        )
        assertTrue(crossProjectResult is TenantAuthValidationResult.TenantMismatch)

        // 5. Accepts matching project and tenant user
        val validResult = TenantAuthManager.verifyTenantValues(
            uid = "uid_valid_appsc",
            isAnonymous = false,
            actualTenantId = appscBinding.firebaseAuthTenantId,
            expectedBinding = appscBinding,
            actualProjectId = appscBinding.firebaseProjectId
        )
        assertTrue(validResult is TenantAuthValidationResult.Valid)
        assertEquals("uid_valid_appsc", (validResult as TenantAuthValidationResult.Valid).uid)
    }

    @Test
    fun `same email registered in two tenants stays strictly isolated in directory and subscriptions`() {
        val email = "candidate_isolation_test@example.com"
        val appscId = "andhra-pradesh-appsc-group-2"
        val dscId = "andhra-pradesh-ap-dsc"
        val now = System.currentTimeMillis()

        SampleData.ensureAdminUser(
            com.example.model.AdminUserModel(
                id = "uid_appsc_test_1",
                appId = appscId,
                name = "Candidate APPSC",
                email = email,
                phone = "",
                registeredAt = now,
                lastActiveAt = now,
                isPremium = false,
                subscriptionPlan = null,
                status = com.example.model.UserAccountStatus.ACTIVE,
                totalMcqsAttempted = 0,
                totalMockTestsAttempted = 0,
                averageAccuracy = 0.0
            )
        )
        SampleData.ensureAdminUser(
            com.example.model.AdminUserModel(
                id = "uid_dsc_test_1",
                appId = dscId,
                name = "Candidate DSC",
                email = email,
                phone = "",
                registeredAt = now,
                lastActiveAt = now,
                isPremium = false,
                subscriptionPlan = null,
                status = com.example.model.UserAccountStatus.ACTIVE,
                totalMcqsAttempted = 0,
                totalMockTestsAttempted = 0,
                averageAccuracy = 0.0
            )
        )

        val appscUserBefore = SampleData.findUserByGmail(email, appscId)
        val dscUserBefore = SampleData.findUserByGmail(email, dscId)
        assertNotNull(appscUserBefore)
        assertNotNull(dscUserBefore)
        assertFalse(appscUserBefore!!.isPremium)
        assertFalse(dscUserBefore!!.isPremium)

        // Upgrade ONLY AP DSC subscription for this email
        SampleData.assignOrUpdateUserSubscription(
            userId = dscUserBefore.id,
            userEmail = email,
            planTitle = "AP DSC Annual Pro",
            durationDays = 365,
            adminEmail = "admin@example.com",
            action = "ASSIGN",
            appId = dscId
        )

        val appscUserAfter = SampleData.findUserByGmail(email, appscId)!!
        val dscUserAfter = SampleData.findUserByGmail(email, dscId)!!

        assertTrue("AP DSC user should be subscribed", dscUserAfter.isPremium && dscUserAfter.isSubscriptionActive())
        assertFalse("APPSC user must remain unsubscribed (isolated per tenant)", appscUserAfter.isPremium)
        assertNull("Unregistered tenant must return null", SampleData.findUserByGmail(email, "nonexistent-tenant-id"))
    }

    @Test
    fun `dynamic branding differs cleanly between APPSC Group 2 and AP DSC without leakage`() {
        val appscId = "andhra-pradesh-appsc-group-2"
        val dscId = "andhra-pradesh-ap-dsc"
        com.example.util.AdminSessionManager.setAdminLoggedIn(context, true)

        SampleData.setActiveApp(dscId)
        val dscTopBar = SampleData.getTopBarConfigForApp(dscId)
        val dscLogin = SampleData.getLoginHeaderConfigForApp(dscId)
        val dscLegalDocs = SampleData.getDefaultLegalDocs()

        assertTrue("Expected AP DSC topbar title to contain AP DSC, was ${dscTopBar.title}", dscTopBar.title.contains("AP DSC", ignoreCase = true))
        assertFalse("AP DSC topbar must not leak APPSC Group 2", dscTopBar.title.contains("APPSC", ignoreCase = true))
        assertTrue("AP DSC login card must reference AP DSC", dscLogin.cardTitle.contains("AP DSC", ignoreCase = true))
        assertFalse("AP DSC login card must not leak APPSC", dscLogin.cardTitle.contains("APPSC", ignoreCase = true))
        assertTrue(
            "AP DSC legal docs must brand as AP DSC",
            dscLegalDocs.any { it.content.contains("AP DSC") && !it.content.contains("APPSC Group-2") }
        )

        SampleData.setActiveApp(appscId)
        val appscTopBar = SampleData.getTopBarConfigForApp(appscId)
        assertTrue("Expected APPSC Group 2 topbar title, was ${appscTopBar.title}", appscTopBar.title.contains("APPSC Group 2", ignoreCase = true))
    }

    @Test
    fun `scoped preferences and user document IDs do not collide across tenants`() {
        val appscPrefs = TenantAuthManager.getScopedProfilePrefsName("andhra-pradesh-appsc-group-2")
        val dscPrefs = TenantAuthManager.getScopedProfilePrefsName("andhra-pradesh-ap-dsc")
        assertNotEquals(appscPrefs, dscPrefs)

        val uid = "same_uid_123"
        val appscDocId = TenantAuthManager.getScopedUserDocId("andhra-pradesh-appsc-group-2", uid)
        val dscDocId = TenantAuthManager.getScopedUserDocId("andhra-pradesh-ap-dsc", uid)
        assertNotEquals(appscDocId, dscDocId)
        assertEquals("andhra-pradesh-appsc-group-2__same_uid_123", appscDocId)
        assertEquals("andhra-pradesh-ap-dsc__same_uid_123", dscDocId)
    }

    @Test
    fun `account scope cleanup removes user cache but preserves verified entitlements`() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            database.userProgressDao().upsertProgress(UserProgressEntity(appId = "andhra-pradesh-appsc-group-2"))
            database.bookmarkDao().insertBookmark(
                BookmarkEntity(
                    id = "question-1",
                    appId = "andhra-pradesh-appsc-group-2",
                    subjectId = "subject-1",
                    questionText = "Question",
                    optionA = "A",
                    optionB = "B",
                    optionC = "C",
                    optionD = "D",
                    correctOption = "A"
                )
            )
            database.userEntitlementDao().insertEntitlement(
                UserEntitlementEntity(
                    transactionId = "verified-payment-1",
                    appId = "andhra-pradesh-appsc-group-2",
                    userId = "uid-1",
                    firebaseProjectId = "project-1",
                    firebaseAuthTenantId = "tenant-1",
                    planTitle = "Annual"
                )
            )

            TenantLocalDataIsolation.clearUserScopedData(database)

            assertNull(database.userProgressDao().getUserProgressDirect("andhra-pradesh-appsc-group-2"))
            assertEquals(0, database.bookmarkDao().getBookmarkCount("andhra-pradesh-appsc-group-2"))
            assertNotNull(database.userEntitlementDao().getEntitlementByTransactionId("verified-payment-1"))
        } finally {
            database.close()
        }
    }

    @Test
    fun `loadAppsConfigJson preserves console tenant IDs for target apps and leaves others untouched`() {
        SampleData.loadAppsConfigJson(context)
        val appscModel = SampleData.appsListState.find { it.id == "andhra-pradesh-appsc-group-2" }
        val dscModel = SampleData.appsListState.find { it.id == "andhra-pradesh-ap-dsc" }
        val otherModel = SampleData.appsListState.find { it.id == "andhra-pradesh-ap-tet" }

        assertNotNull(appscModel)
        assertNotNull(dscModel)
        assertNotNull(otherModel)

        assertEquals("APPSC-Group-2-ll5o9", appscModel!!.firebaseAuthTenantId)
        assertEquals("tn-andhra-pradesh-ap-dsc", dscModel!!.firebaseAuthTenantId)
        assertEquals("tn-andhra-pradesh-ap-tet", otherModel!!.firebaseAuthTenantId)
    }

    @Test
    fun `stale derived or obsolete live app entries never overwrite provisioned Identity Platform tenant IDs`() {
        val dscIdx = SampleData.appsListState.indexOfFirst { it.id == "andhra-pradesh-ap-dsc" }
        val appscIdx = SampleData.appsListState.indexOfFirst { it.id == "andhra-pradesh-appsc-group-2" }
        assertTrue(dscIdx >= 0)
        assertTrue(appscIdx >= 0)
        val originalDsc = SampleData.appsListState[dscIdx]
        val originalAppsc = SampleData.appsListState[appscIdx]
        try {
            SampleData.appsListState[dscIdx] = originalDsc.copy(firebaseAuthTenantId = "tn-andhra-pradesh-ap-dsc")
            SampleData.appsListState[appscIdx] = originalAppsc.copy(firebaseAuthTenantId = "obsolete-deleted-tenant-id")
            assertEquals("tn-andhra-pradesh-ap-dsc", TenantAuthManager.resolveBindingForAppId("andhra-pradesh-ap-dsc").firebaseAuthTenantId)
            assertEquals("APPSC-Group-2-ll5o9", TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2").firebaseAuthTenantId)
        } finally {
            SampleData.appsListState[dscIdx] = originalDsc
            SampleData.appsListState[appscIdx] = originalAppsc
        }
    }

    @Test
    fun `getTenantAuth enforces active tenantId for each of the two apps`() {
        val appscAuth = FirebaseSyncManager.getTenantAuth("andhra-pradesh-appsc-group-2", context)
        assertEquals("APPSC-Group-2-ll5o9", appscAuth.tenantId)

        val dscAuth = FirebaseSyncManager.getTenantAuth("andhra-pradesh-ap-dsc", context)
        assertEquals("tn-andhra-pradesh-ap-dsc", dscAuth.tenantId)
    }

    @Test
    fun `switching active apps keeps selected branding and Firebase auth tenant aligned`() {
        val tenants = listOf(
            "andhra-pradesh-appsc-group-2" to "APPSC-Group-2-ll5o9",
            "andhra-pradesh-ap-dsc" to "tn-andhra-pradesh-ap-dsc"
        )

        tenants.forEach { (appId, expectedFirebaseTenantId) ->
            SampleData.setActiveApp(appId, preserveAdminSession = false)

            val activeBinding = TenantAuthManager.resolveActiveTenantBinding(context = context)
            val auth = FirebaseSyncManager.getTenantAuth(appId, context)

            assertEquals(appId, SampleData.currentActiveAppId.value)
            assertEquals(appId, activeBinding.internalAppTenantId)
            assertEquals(expectedFirebaseTenantId, activeBinding.firebaseAuthTenantId)
            assertEquals(expectedFirebaseTenantId, auth.tenantId)
            assertTrue(SampleData.getActiveAppDisplayName().isNotBlank())
        }
    }

    @Test
    fun `logout resets session state, subscription flags, and scoped preferences`() {
        SampleData.setActiveApp("andhra-pradesh-ap-dsc")
        SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(
            name = "Test Candidate",
            email = "candidate@example.com",
            targetAppId = "andhra-pradesh-ap-dsc",
            isLoggedIn = true,
            isProSubscribed = true,
            proPlanName = "AP DSC Annual Pro"
        )
        assertTrue(SampleData.sampleUserProfile.isLoggedIn)

        SampleData.logout()

        assertFalse(SampleData.sampleUserProfile.isLoggedIn)
        assertFalse(SampleData.sampleUserProfile.isProSubscribed)
        assertEquals("", SampleData.sampleUserProfile.email)
        assertEquals("tn-andhra-pradesh-ap-dsc", FirebaseSyncManager.auth.tenantId)
    }

    @Test
    fun `updateAdminOverride rejects stale derived or remote obsolete Firestore overrides for provisioned target apps`() {
        val staleAppsc = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2")
            .copy(firebaseAuthTenantId = "tn-andhra-pradesh-appsc-group-2", identityPlatformProvisioned = false)
        val obsoleteRemoteAppsc = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2")
            .copy(firebaseAuthTenantId = "obsolete-deleted-tenant-id", identityPlatformProvisioned = true)
        val staleDsc = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-ap-dsc")
            .copy(firebaseAuthTenantId = "tn-andhra-pradesh-ap-dsc", identityPlatformProvisioned = false)

        TenantAuthManager.updateAdminOverride(staleAppsc)
        TenantAuthManager.updateAdminOverride(obsoleteRemoteAppsc, isRemoteSync = true)
        TenantAuthManager.updateAdminOverride(staleDsc)

        assertEquals(
            "APPSC-Group-2-ll5o9",
            TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2").firebaseAuthTenantId
        )
        assertEquals(
            "tn-andhra-pradesh-ap-dsc",
            TenantAuthManager.resolveBindingForAppId("andhra-pradesh-ap-dsc").firebaseAuthTenantId
        )
    }

    @Test
    fun `repeated tenant auth configuration switches maintain isolation cleanly`() {
        val dscBinding = TenantAuthManager.configureAuthForTenant(
            auth = FirebaseSyncManager.auth,
            appIdOverride = "andhra-pradesh-ap-dsc",
            context = context
        )
        assertEquals("tn-andhra-pradesh-ap-dsc", dscBinding.firebaseAuthTenantId)
        assertEquals("tn-andhra-pradesh-ap-dsc", FirebaseSyncManager.auth.tenantId)

        val appscBinding = TenantAuthManager.configureAuthForTenant(
            auth = FirebaseSyncManager.auth,
            appIdOverride = "andhra-pradesh-appsc-group-2",
            context = context
        )
        assertEquals("APPSC-Group-2-ll5o9", appscBinding.firebaseAuthTenantId)
        assertEquals("APPSC-Group-2", appscBinding.firebaseAuthTenantDisplayName)
        assertEquals("APPSC-Group-2-ll5o9", FirebaseSyncManager.auth.tenantId)
    }

    @Test
    fun `legacy language suffixed app IDs resolve seamlessly to unified parent binding`() {
        val legacyEnBinding = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2-en")
        val legacyTeBinding = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2-te")
        val unifiedBinding = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2")

        assertEquals(unifiedBinding.firebaseAuthTenantId, legacyEnBinding.firebaseAuthTenantId)
        assertEquals(unifiedBinding.firebaseAuthTenantId, legacyTeBinding.firebaseAuthTenantId)
        assertEquals("APPSC-Group-2-ll5o9", unifiedBinding.firebaseAuthTenantId)
    }

    @Test
    fun `preferences, notification settings, device session IDs, and practice history stay strictly isolated across tenants and projects`() {
        val appscId = "andhra-pradesh-appsc-group-2" // android-apps-001
        val dscId = "andhra-pradesh-ap-dsc"          // android-apps-001 (same project, different tenant)
        val keralaId = "kerala-kerala-psc-ldc"       // android-apps-002 (different project & tenant)

        // 1. Device session IDs must be distinct across all 3 apps
        val appscDeviceId = SessionManager.getDeviceId(context, appscId)
        val dscDeviceId = SessionManager.getDeviceId(context, dscId)
        val keralaDeviceId = SessionManager.getDeviceId(context, keralaId)
        assertNotEquals(appscDeviceId, dscDeviceId)
        assertNotEquals(appscDeviceId, keralaDeviceId)
        assertNotEquals(dscDeviceId, keralaDeviceId)

        // 2. Preferences and notification settings must stay isolated per app and user
        SampleData.setActiveApp(appscId)
        UserPreferencesManager.setAiMentorHomeVisible(context, false)
        NotificationSettingsManager.saveDailyQuestionTarget(context, 75)
        NotificationSettingsManager.saveNotificationsEnabled(context, false)

        assertFalse(UserPreferencesManager.isAiMentorHomeVisible(context))
        assertEquals(75, NotificationSettingsManager.getDailyQuestionTarget(context))
        assertFalse(NotificationSettingsManager.isNotificationsEnabled(context))

        // Switch to AP DSC (same project) -> must see clean defaults, NOT APPSC's settings
        SampleData.setActiveApp(dscId)
        assertTrue(UserPreferencesManager.isAiMentorHomeVisible(context))
        assertEquals(NotificationSettingsManager.DEFAULT_DAILY_QUESTION_TARGET, NotificationSettingsManager.getDailyQuestionTarget(context))
        assertTrue(NotificationSettingsManager.isNotificationsEnabled(context))

        // Switch to Kerala PSC (different project) -> must also see clean defaults
        SampleData.setActiveApp(keralaId)
        assertTrue(UserPreferencesManager.isAiMentorHomeVisible(context))
        assertEquals(NotificationSettingsManager.DEFAULT_DAILY_QUESTION_TARGET, NotificationSettingsManager.getDailyQuestionTarget(context))

        // 3. Practice session history must stay isolated across apps even with identical sessionId
        PracticeSessionManager.clearAllSessions(context)
        SampleData.setActiveApp(appscId)
        PracticeSessionManager.saveSession(
            context,
            PracticeSession(
                sessionId = "shared-set-1",
                startTimestamp = 1000L,
                elapsedTime = 120L,
                questionIdsOrder = listOf("q1", "q2"),
                currentQuestionIndex = 1,
                userAnswers = mapOf("q1" to "A"),
                markedForReviewIds = emptySet(),
                isCompleted = true,
                appId = appscId
            )
        )
        assertNotNull(PracticeSessionManager.getSession(context, "shared-set-1", appscId))
        assertNull("AP DSC must not see APPSC practice session", PracticeSessionManager.getSession(context, "shared-set-1", dscId))
        assertNull("Kerala PSC must not see APPSC practice session", PracticeSessionManager.getSession(context, "shared-set-1", keralaId))

        // Returning to APPSC retains APPSC's own settings & practice session
        SampleData.setActiveApp(appscId)
        assertFalse(UserPreferencesManager.isAiMentorHomeVisible(context))
        assertEquals(75, NotificationSettingsManager.getDailyQuestionTarget(context))
        assertNotNull(PracticeSessionManager.getSession(context, "shared-set-1", appscId))
    }

    @Test
    fun `central identity auth passes validation across all 9 firebase projects while rejecting non-central or cross-project tokens`() {
        val sampleAppsPerProject = (1..9).map { projectIdx ->
            val projectId = "android-apps-00$projectIdx"
            val binding = TenantAuthManager.getAllBindings().firstOrNull { it.firebaseProjectId == projectId }
            assertNotNull("Expected at least one app bound to $projectId", binding)
            binding!!
        }

        sampleAppsPerProject.forEach { binding ->
            val centralValid = TenantAuthManager.verifyTenantValues(
                uid = "central_google_uid_123",
                isAnonymous = false,
                actualTenantId = null,
                expectedBinding = binding,
                actualProjectId = CentralIdentityAuthManager.PROJECT_ID
            )
            assertTrue(
                "Central Identity should validate for ${binding.internalAppTenantId} in ${binding.firebaseProjectId}",
                centralValid is TenantAuthValidationResult.Valid
            )

            val nonCentralNullRejected = TenantAuthManager.verifyTenantValues(
                uid = "rogue_null_tenant_uid",
                isAnonymous = false,
                actualTenantId = null,
                expectedBinding = binding,
                actualProjectId = "android-apps-009"
            )
            assertTrue(
                "Non-central null-tenant user must be rejected for ${binding.internalAppTenantId}",
                nonCentralNullRejected is TenantAuthValidationResult.TenantMismatch
            )
        }
    }

    @Test
    fun `one central uid validates across every exam app without a per-app auth tenant`() {
        val bindings = TenantAuthManager.getAllBindings()
        assertEquals("Expected all 264 exam app mappings", 264, bindings.size)

        bindings.forEach { binding ->
            val centralValid = TenantAuthManager.verifyTenantValues(
                uid = "shared_central_uid",
                isAnonymous = false,
                actualTenantId = null,
                expectedBinding = binding,
                actualProjectId = CentralIdentityAuthManager.PROJECT_ID
            )
            assertTrue(
                "The shared central UID must validate for ${binding.internalAppTenantId}",
                centralValid is TenantAuthValidationResult.Valid
            )
        }
    }

    @Test
    fun `merged apps preserve verified Firebase tenant IDs and safe legacy redirects`() {
        val opsc = TenantAuthManager.resolveBindingForAppId("odisha-opsc-ocs")
        assertEquals("odisha-opsc-ocs", opsc.internalAppTenantId)
        assertEquals("tn-odisha-opsc-oas", opsc.firebaseAuthTenantId)
        assertEquals("com.independent.examapps.odisha.opscoas", opsc.packageName)
        assertEquals("odisha-opsc-ocs", TenantAuthManager.normalizeInternalAppId("odisha-opsc-oas"))
        assertEquals("odisha-opsc-ocs", TenantAuthManager.normalizeInternalAppId("odisha-opsc-group-b"))
        assertEquals("odisha-opsc-ocs", TenantAuthManager.normalizeInternalAppId("odisha-opsc-group-b-or"))

        val osssc = TenantAuthManager.resolveBindingForAppId("odisha-os-osssc-cre-ri-ari-amin")
        assertEquals("odisha-os-osssc-cre-ri-ari-amin", osssc.internalAppTenantId)
        assertEquals("tn-odisha-osssc-ri", osssc.firebaseAuthTenantId)
        assertEquals("com.independent.examapps.odisha.ossscri", osssc.packageName)
        assertEquals("odisha-os-osssc-cre-ri-ari-amin", TenantAuthManager.normalizeInternalAppId("odisha-osssc-ri"))
        assertEquals("odisha-os-osssc-cre-ri-ari-amin", TenantAuthManager.normalizeInternalAppId("odisha-osssc-ari"))
        assertEquals("odisha-os-osssc-cre-ri-ari-amin", TenantAuthManager.normalizeInternalAppId("odisha-osssc-amin"))
        assertEquals("odisha-os-osssc-cre-ri-ari-amin", TenantAuthManager.normalizeInternalAppId("odisha-osssc-amin-en"))

        val bpsc = TenantAuthManager.resolveBindingForAppId("bihar-bpsc-tre")
        assertEquals("bihar-bpsc-tre", bpsc.internalAppTenantId)
        assertEquals("tn-bihar-bpsc-tre", bpsc.firebaseAuthTenantId)
        assertEquals("BPSC TRE (Teacher Recruitment)", bpsc.appName)
        assertEquals("BPSC TRE", bpsc.shortName)
        assertEquals("bihar-bpsc-tre", TenantAuthManager.normalizeInternalAppId("bihar-bpsc-teacher-recruitment"))
        assertEquals("bihar-bpsc-tre", TenantAuthManager.normalizeInternalAppId("bihar-bpsc-teacher-recruitment-hi"))

        assertEquals("tamil-nadu-tnpsc-group-2", TenantAuthManager.normalizeInternalAppId("tamil-nadu-tnpsc-group-2a"))
        assertEquals("tamil-nadu-tnpsc-group-2", TenantAuthManager.normalizeInternalAppId("tamil-nadu-tnpsc-group-2a-ta"))

        // Retired bihar-btet must NOT be silently redirected to bihar-stet
        assertEquals("bihar-btet", TenantAuthManager.normalizeInternalAppId("bihar-btet"))
        assertFalse(TenantAuthManager.resolveBindingForAppId("bihar-btet").isTenantAuthEnabled)
    }
}
