package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.model.AppIconConfig
import com.example.model.AppIconStatus
import com.example.model.AppIconTarget
import com.example.model.BulkMatchConfidence
import com.example.model.LauncherIconStatus
import com.example.model.PlayStoreIconStatus
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import com.example.util.AppIconManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comprehensive Unit Test Suite for Independent Android Launcher & Google Play Store Icon Management:
 * - 264 Apps Partitioned across 9 Firebase Projects (max 30 apps per project)
 * - Strict Independence Invariant: Modifying Launcher NEVER touches Play Store, and vice-versa
 * - Android Launcher Icon Pipeline: Upload, Build Required status, Adaptive XML & Mipmaps generation, Released status
 * - Google Play Store Icon Pipeline: Upload, 512x512 Validation, Ready to Publish, Confirmed Live verification
 * - Intentional Dual-Track Sync: Explicit admin synchronization with isolated versions and R2 paths
 * - Independent Versioning, Rollback & Deletion for each track
 * - CSV & JSON Inventory Export with dedicated columns for both tracks
 * - Single-Admin Security & Access Enforcement for Tab 26
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class AppIconManagementTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        AdminSessionManager.logout(context)
        AppIconManager.resetForTesting(context)
        AppIconManager.initialize(context)
    }

    @After
    fun tearDown() {
        AdminSessionManager.logout(context)
    }

    @Test
    fun testAll264AppsSeededAcross9FirebaseProjectsWithDualTracks() {
        val apps = AppIconManager.appIconsState.value
        assertEquals("Total apps must equal exactly 264", 264, apps.size)

        // Verify distribution across exactly 9 projects: android-apps-001 through android-apps-009
        val projectGroups = apps.groupBy { it.firebaseProjectId }
        assertEquals("Must contain exactly 9 Firebase projects", 9, projectGroups.size)

        val expectedCounts = mapOf(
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
        expectedCounts.forEach { (projectId, expectedCount) ->
            val projectApps = projectGroups[projectId]
            assertNotNull("Project $projectId must exist", projectApps)
            assertEquals("Project $projectId must contain exactly $expectedCount apps", expectedCount, projectApps?.size)
        }

        // Verify each app has unique appId, package name, tenantId, and expected track state
        apps.forEach { app ->
            assertTrue("App ID must not be blank", app.appId.isNotBlank())
            assertTrue("App Name must not be blank", app.appName.isNotBlank())
            assertTrue("Package name must be valid", app.packageName.startsWith("com."))
            assertTrue("Tenant ID must not be blank", app.tenantId.isNotBlank())
            assertEquals("Launcher URL must be blank for ${app.appId}", "", app.launcherIconUrl)
            assertEquals("Launcher R2 path must be blank for ${app.appId}", "", app.launcherIconR2Path)
            assertEquals("Launcher version must be 0 for ${app.appId}", 0, app.launcherVersion)
            assertTrue("Launcher versions must be empty for ${app.appId}", app.launcherVersions.isEmpty())
            assertFalse("Launcher prepared flag must be false for ${app.appId}", app.launcherIconPrepared)
            assertFalse("In-app branding flag must be false for ${app.appId}", app.inAppBrandingPublished)
            assertTrue("Must have initial Play Store version", app.playStoreVersions.isNotEmpty())
            assertTrue("Play Store URL must not be blank", app.playStoreIconUrl.isNotBlank())
        }
    }

    @Test
    fun testAll264AppLaunchersPurgedWithoutAffectingPlayStore() {
        val apps = AppIconManager.appIconsState.value
        assertEquals(264, apps.size)
        assertEquals(12, AppIconManager.REMOVED_AP_LAUNCHER_APP_IDS.size)

        apps.forEach { config ->
            assertEquals("Launcher URL must be blank for ${config.appId}", "", config.launcherIconUrl)
            assertEquals("Launcher R2 path must be blank for ${config.appId}", "", config.launcherIconR2Path)
            assertEquals("Launcher version must be 0 for ${config.appId}", 0, config.launcherVersion)
            assertTrue("Launcher versions must be empty for ${config.appId}", config.launcherVersions.isEmpty())
            assertFalse("Launcher prepared must be false for ${config.appId}", config.launcherIconPrepared)
            assertFalse("In-app branding must be false for ${config.appId}", config.inAppBrandingPublished)
            assertEquals(
                "Effective launcher URL must be blank for ${config.appId}",
                "",
                AppIconManager.getEffectiveAppIconUrl(config, AppIconTarget.LAUNCHER)
            )
            assertTrue("Play Store icon must remain intact for ${config.appId}", config.playStoreIconUrl.isNotBlank())
        }

        // Verify refresh preserves the purged launcher state across all apps
        AppIconManager.refresh(context)
        assertTrue(AppIconManager.appIconsState.value.all {
            it.launcherIconUrl.isBlank() && it.launcherVersion == 0 && it.launcherVersions.isEmpty() && it.playStoreIconUrl.isNotBlank()
        })
    }

    @Test
    fun testRejectsUnknownImageFormatInsteadOfTreatingItAsPng() {
        val result = AppIconManager.validateImageBytes(byteArrayOf(1, 2, 3, 4))

        assertFalse(result.isValid)
        assertEquals("UNKNOWN", result.format)
        assertTrue(result.errors.any { it.contains("PNG, JPEG, or WebP") })
    }

    /**
     * Strict Independence Invariant:
     * Changing Android Launcher Icon must NEVER automatically modify Google Play Store Listing Icon.
     */
    @Test
    fun testIndependentAndroidLauncherIconUpload() = runBlocking {
        val targetAppId = "appsc_group1"
        val originalConfig = AppIconManager.getConfigForApp(targetAppId)
        val initialPlayStoreUrl = originalConfig.playStoreIconUrl
        val initialPlayStoreVersion = originalConfig.playStoreVersion
        val initialPlayStoreStatus = originalConfig.playStoreStatus
        val initialPlayStoreVersionsCount = originalConfig.playStoreVersions.size

        val newLauncherUrl = "https://cdn.appscprep.com/staging/new_launcher_icon.png"
        val testEmail = "sobhadhanaraju2@gmail.com"

        val updated = AppIconManager.uploadLauncherIcon(
            appId = targetAppId,
            sourceUriOrUrl = newLauncherUrl,
            uploadedByEmail = testEmail,
            note = "Launcher upgrade v2",
            context = context
        )

        assertNotNull("Updated app config must not be null", updated)
        // 1. Launcher track must be updated
        assertEquals("Launcher version must increment", originalConfig.launcherVersion + 1, updated?.launcherVersion)
        assertEquals("Launcher URL must match new URL", newLauncherUrl, updated?.launcherIconUrl)
        assertEquals("Launcher status must be UPDATED", LauncherIconStatus.UPDATED, updated?.launcherStatus)
        assertTrue("Launcher R2 path must target launcher folder", updated?.launcherIconR2Path?.contains("/launcher/") == true)
        assertEquals("Launcher versions must increase by 1", originalConfig.launcherVersions.size + 1, updated?.launcherVersions?.size)

        // 2. Play Store track must be 100% UNTOUCHED
        assertEquals("Play Store URL must NOT change", initialPlayStoreUrl, updated?.playStoreIconUrl)
        assertEquals("Play Store version must NOT change", initialPlayStoreVersion, updated?.playStoreVersion)
        assertEquals("Play Store status must NOT change", initialPlayStoreStatus, updated?.playStoreStatus)
        assertEquals("Play Store versions count must NOT change", initialPlayStoreVersionsCount, updated?.playStoreVersions?.size)
    }

    /**
     * Strict Independence Invariant:
     * Changing Google Play Store Listing Icon must NEVER automatically modify Android Launcher Icon.
     */
    @Test
    fun testIndependentGooglePlayStoreListingIconUpload() = runBlocking {
        val targetAppId = "appsc_group2"
        val originalConfig = AppIconManager.getConfigForApp(targetAppId)
        val initialLauncherUrl = originalConfig.launcherIconUrl
        val initialLauncherVersion = originalConfig.launcherVersion
        val initialLauncherStatus = originalConfig.launcherStatus
        val initialLauncherVersionsCount = originalConfig.launcherVersions.size

        val newPlayStoreUrl = "https://cdn.appscprep.com/staging/storefront_512.png"
        val testEmail = "sobhadhanaraju2@gmail.com"

        val updated = AppIconManager.uploadPlayStoreIcon(
            appId = targetAppId,
            sourceUriOrUrl = newPlayStoreUrl,
            uploadedByEmail = testEmail,
            note = "Play Store high-res listing update",
            context = context
        )

        assertNotNull("Updated app config must not be null", updated)
        // 1. Play Store track must be updated
        assertEquals("Play Store version must increment", originalConfig.playStoreVersion + 1, updated?.playStoreVersion)
        assertEquals("Play Store URL must match new URL", newPlayStoreUrl, updated?.playStoreIconUrl)
        assertEquals("Play Store status must be DRAFT", PlayStoreIconStatus.DRAFT, updated?.playStoreStatus)
        assertTrue("Play Store R2 path must target playstore folder", updated?.playStoreIconR2Path?.contains("/playstore/") == true)
        assertEquals("Play Store versions must increase by 1", originalConfig.playStoreVersions.size + 1, updated?.playStoreVersions?.size)

        // 2. Launcher track must be 100% UNTOUCHED
        assertEquals("Launcher URL must NOT change", initialLauncherUrl, updated?.launcherIconUrl)
        assertEquals("Launcher version must NOT change", initialLauncherVersion, updated?.launcherVersion)
        assertEquals("Launcher status must NOT change", initialLauncherStatus, updated?.launcherStatus)
        assertEquals("Launcher versions count must NOT change", initialLauncherVersionsCount, updated?.launcherVersions?.size)
    }

    /**
     * Intentional Sync: Admin explicitly requests updating both tracks with the same artwork.
     * Must maintain separate isolated paths and version records for each track.
     */
    @Test
    fun testIntentionalDualTrackSync() = runBlocking {
        val targetAppId = "police_si"
        val sharedArtworkUrl = "https://cdn.appscprep.com/branding/police_si_master.png"

        val synced = AppIconManager.syncArtworkToBoth(
            appId = targetAppId,
            sourceUriOrUrl = sharedArtworkUrl,
            uploadedByEmail = "admin@learning-academy.in",
            note = "Master rebranding sync",
            context = context
        )

        assertNotNull("Synced config must not be null", synced)
        assertEquals("Launcher URL must match shared artwork", sharedArtworkUrl, synced?.launcherIconUrl)
        assertEquals("Play Store URL must match shared artwork", sharedArtworkUrl, synced?.playStoreIconUrl)
        assertTrue("Launcher R2 path must be in launcher directory", synced?.launcherIconR2Path?.contains("/launcher/") == true)
        assertTrue("Play Store R2 path must be in playstore directory", synced?.playStoreIconR2Path?.contains("/playstore/") == true)
        assertNotEquals("R2 paths must be distinct", synced?.launcherIconR2Path, synced?.playStoreIconR2Path)
    }

    /**
     * Android Launcher Icon Lifecycle:
     * Draft/Updated -> Build Required (prepareLauncherAssets) -> Released (markLauncherReleased)
     */
    @Test
    fun testLauncherIconLifecycleTransitions() = runBlocking {
        val targetAppId = "bank_po"

        // 1. Upload new launcher icon -> UPDATED
        AppIconManager.uploadLauncherIcon(
            appId = targetAppId,
            sourceUriOrUrl = "https://cdn.appscprep.com/launcher/bank_po_v2.png",
            context = context
        )
        val configUpdated = AppIconManager.getConfigForApp(targetAppId)
        assertEquals(LauncherIconStatus.UPDATED, configUpdated.launcherStatus)
        assertFalse(configUpdated.launcherIconPrepared)

        // 2. Prepare launcher assets -> BUILD_REQUIRED
        val bundle = AppIconManager.prepareLauncherAssets(targetAppId, context)
        val configBuildReq = AppIconManager.getConfigForApp(targetAppId)
        assertEquals("Status must transition to BUILD_REQUIRED", LauncherIconStatus.BUILD_REQUIRED, configBuildReq.launcherStatus)
        assertTrue("Launcher assets must be marked prepared", configBuildReq.launcherIconPrepared)

        // Verify Android adaptive icon assets
        assertTrue("Foreground XML must be generated", bundle.foregroundXml.contains("layer-list"))
        assertTrue("Background XML must be generated", bundle.backgroundXml.contains("shape"))
        assertTrue("Adaptive XML must be generated", bundle.adaptiveIconXml.contains("adaptive-icon"))
        assertTrue("Adaptive XML alias must work", bundle.adaptiveXml.contains("adaptive-icon"))
        assertEquals("Must generate 5 mipmap densities", 5, bundle.densitySizesMap.size)
        assertTrue("Must include mdpi 48px", bundle.densitySizesMap.containsKey("mdpi"))
        assertTrue("Must include xxxhdpi 192px", bundle.densitySizesMap.containsKey("xxxhdpi"))

        // 3. Mark released after APK build -> RELEASED
        val released = AppIconManager.markLauncherReleased(targetAppId, context)
        assertTrue(released)
        val configReleased = AppIconManager.getConfigForApp(targetAppId)
        assertEquals("Status must transition to RELEASED", LauncherIconStatus.RELEASED, configReleased.launcherStatus)
    }

    /**
     * Google Play Store Icon Lifecycle & Verification:
     * Draft -> Validated (512x512 check) -> Ready to Publish -> Confirmed Published.
     * Crucial rule: Never mark as Published unless confirmed live on Play Store.
     */
    @Test
    fun testPlayStoreIconLifecycleAndVerificationRequirement() = runBlocking {
        val targetAppId = "rrb_ntpc"

        // 1. Upload new Play Store icon -> DRAFT
        AppIconManager.uploadPlayStoreIcon(
            appId = targetAppId,
            sourceUriOrUrl = "https://cdn.appscprep.com/playstore/rrb_ntpc_v2.png",
            context = context
        )
        val configDraft = AppIconManager.getConfigForApp(targetAppId)
        assertEquals(PlayStoreIconStatus.DRAFT, configDraft.playStoreStatus)
        assertFalse(configDraft.playStoreListingAssetReady)

        // 2. Validate asset -> VALIDATED
        val validation = AppIconManager.validatePlayStoreAsset(targetAppId, context)
        assertTrue("Asset must pass validation", validation.isValid)
        assertTrue("Must be Play Store compliant (512x512)", validation.isPlayStoreCompliant)

        val configValidated = AppIconManager.getConfigForApp(targetAppId)
        assertEquals(PlayStoreIconStatus.VALIDATED, configValidated.playStoreStatus)
        assertTrue(configValidated.playStoreListingAssetReady)

        // 3. Mark Ready to Publish -> READY_TO_PUBLISH
        val ready = AppIconManager.markPlayStoreReadyToPublish(targetAppId, context)
        assertTrue(ready)
        val configReady = AppIconManager.getConfigForApp(targetAppId)
        assertEquals(PlayStoreIconStatus.READY_TO_PUBLISH, configReady.playStoreStatus)

        // 4. Must NOT be published yet
        assertFalse("Cannot be published before explicit confirmation", configReady.playStoreStatus == PlayStoreIconStatus.PUBLISHED)

        // 5. Confirm Play Store published -> PUBLISHED
        val confirmed = AppIconManager.confirmPlayStorePublished(
            appId = targetAppId,
            confirmationReference = "PLAY-CONSOLE-REF-98765",
            context = context
        )
        assertTrue(confirmed)
        val configPublished = AppIconManager.getConfigForApp(targetAppId)
        assertEquals(PlayStoreIconStatus.PUBLISHED, configPublished.playStoreStatus)
    }

    /**
     * Independent Rollback & Deletion:
     * Rolling back or deleting versions on Launcher track does not affect Play Store track, and vice-versa.
     */
    @Test
    fun testIndependentRollbackAndVersionDelete() = runBlocking {
        val targetAppId = "ssc_cgl"
        val initialConfig = AppIconManager.getConfigForApp(targetAppId)
        val initialPlayStoreUrl = initialConfig.playStoreIconUrl

        // Upload v1 and v2 for Launcher
        val v1LauncherUrl = "https://cdn.appscprep.com/launcher/v1.png"
        AppIconManager.uploadLauncherIcon(
            appId = targetAppId,
            sourceUriOrUrl = v1LauncherUrl,
            context = context
        )
        AppIconManager.uploadLauncherIcon(
            appId = targetAppId,
            sourceUriOrUrl = "https://cdn.appscprep.com/launcher/v2.png",
            context = context
        )
        val withV2Launcher = AppIconManager.getConfigForApp(targetAppId)
        assertEquals(2, withV2Launcher.launcherVersion)
        assertEquals(1, withV2Launcher.playStoreVersion) // Play store still v1!

        // Upload v2 for Play Store
        AppIconManager.uploadPlayStoreIcon(
            appId = targetAppId,
            sourceUriOrUrl = "https://cdn.appscprep.com/playstore/v2.png",
            context = context
        )
        val withBothV2 = AppIconManager.getConfigForApp(targetAppId)
        assertEquals(2, withBothV2.launcherVersion)
        assertEquals(2, withBothV2.playStoreVersion)

        // Roll back Launcher to v1
        val rolledBackLauncher = AppIconManager.rollbackLauncherVersion(targetAppId, 1, context)
        assertTrue(rolledBackLauncher)

        val afterLauncherRollback = AppIconManager.getConfigForApp(targetAppId)
        assertEquals("Launcher should be restored to v1", 1, afterLauncherRollback.launcherVersion)
        assertEquals("Launcher URL should match v1", v1LauncherUrl, afterLauncherRollback.launcherIconUrl)
        assertEquals("Play Store must REMAIN v2", 2, afterLauncherRollback.playStoreVersion)

        // Roll back Play Store to v1
        val rolledBackPlayStore = AppIconManager.rollbackPlayStoreVersion(targetAppId, 1, context)
        assertTrue(rolledBackPlayStore)

        val afterPlayStoreRollback = AppIconManager.getConfigForApp(targetAppId)
        assertEquals("Play Store should be restored to v1", 1, afterPlayStoreRollback.playStoreVersion)
        assertEquals("Play Store URL should match original", initialPlayStoreUrl, afterPlayStoreRollback.playStoreIconUrl)

        // Delete inactive launcher v2 and verify deletion persists across refresh
        val deletedLauncherV2 = AppIconManager.deleteLauncherVersion(targetAppId, 2)
        assertTrue("Deleting inactive launcher v2 must succeed", deletedLauncherV2)

        AppIconManager.refresh(context)
        val finalConfig = AppIconManager.getConfigForApp(targetAppId)
        assertEquals("Launcher should only have 1 version after refresh", 1, finalConfig.launcherVersions.size)
        assertEquals("Play Store should still have 2 versions", 2, finalConfig.playStoreVersions.size)
    }

    @Test
    fun testRemoveCustomLauncherIconForAppscGroup2PurgesStateAndPersistsAcrossRefresh() = runBlocking {
        val targetAppId = "andhra-pradesh-appsc-group-2"
        val customLauncherUrl = "https://cdn.appscprep.com/app-icons/appsc-group-2/custom_launcher_v9.png"
        val playStoreUrlBefore = AppIconManager.getConfigForApp(targetAppId).playStoreIconUrl

        // Upload and publish custom launcher icon for APPSC Group-2
        AppIconManager.uploadLauncherIcon(
            appId = targetAppId,
            sourceUriOrUrl = customLauncherUrl,
            context = context
        )
        AppIconManager.publishInApp(targetAppId, customLauncherUrl, context)
        assertEquals(customLauncherUrl, AppIconManager.getEffectiveAppIconUrl(AppIconManager.getConfigForApp(targetAppId), AppIconTarget.LAUNCHER))

        // Delete the custom launcher icon
        val afterRemove = AppIconManager.removeIcon(targetAppId, AppIconTarget.LAUNCHER, context)
        assertEquals("", afterRemove.launcherIconUrl)
        assertEquals(0, afterRemove.launcherVersion)
        assertTrue("Launcher versions must be empty after removal", afterRemove.launcherVersions.isEmpty())
        assertFalse("In-app branding flag must be cleared on launcher removal", afterRemove.inAppBrandingPublished)
        assertEquals(
            "Effective launcher URL must be blank and never fall back to Play Store icon",
            "",
            AppIconManager.getEffectiveAppIconUrl(afterRemove, AppIconTarget.LAUNCHER)
        )
        assertEquals("", afterRemove.currentIconUrl)
        assertEquals("", afterRemove.activeIconUrl)
        assertEquals(
            "Play Store track must remain untouched when removing launcher icon",
            playStoreUrlBefore,
            afterRemove.playStoreIconUrl
        )

        // Verify SampleData entry no longer holds the deleted launcher icon URL
        val sampleEntry = com.example.data.SampleData.appsListState.firstOrNull {
            com.example.util.TenantAuthManager.normalizeInternalAppId(it.id) == targetAppId
        }
        if (sampleEntry != null) {
            assertEquals("", sampleEntry.iconUrl)
            assertEquals("", sampleEntry.logoUrl)
        }

        // Simulate app reload / inventory refresh — deleted custom icon must NOT reappear
        AppIconManager.refresh(context)
        val afterRefresh = AppIconManager.getConfigForApp(targetAppId)
        assertEquals("", afterRefresh.launcherIconUrl)
        assertEquals(0, afterRefresh.launcherVersion)
        assertTrue(afterRefresh.launcherVersions.isEmpty())
        assertEquals("", AppIconManager.getEffectiveAppIconUrl(afterRefresh, AppIconTarget.LAUNCHER))
    }

    @Test
    fun testBulkUploadAutoMatchingAccuracy() {
        val apps = AppIconManager.appIconsState.value

        val testFiles = listOf(
            "andhra-pradesh-appsc-group-1_icon.png" to "https://cdn.test.com/appsc_group1.png",
            "com.independent.examapps.andhrapradesh.appscgroup2.webp" to "https://cdn.test.com/appscgroup2.webp",
            "Junior Assistant & Typist Exam.png" to "https://cdn.test.com/jat.png"
        )

        val matched = AppIconManager.bulkMatchUploadedIcons(testFiles, apps, AppIconTarget.PLAY_STORE)
        assertEquals("Must return match result for all 3 files", 3, matched.size)

        // File 1 matches the app ID with a conventional icon suffix.
        val match1 = matched.find { it.originalFileName == "andhra-pradesh-appsc-group-1_icon.png" }
        assertNotNull(match1)
        assertEquals("andhra-pradesh-appsc-group-1", match1?.matchedAppId)
        assertEquals(BulkMatchConfidence.HIGH, match1?.matchConfidence)
        assertEquals(AppIconTarget.PLAY_STORE, match1?.targetType)

        // File 2 matches by package name
        val match2 = matched.find {
            it.originalFileName == "com.independent.examapps.andhrapradesh.appscgroup2.webp"
        }
        assertNotNull(match2)
        assertEquals("andhra-pradesh-appsc-group-2", match2?.matchedAppId)
        assertEquals(BulkMatchConfidence.HIGH, match2?.matchConfidence)
    }

    @Test
    fun testTelanganaBulkUploadMatchesEachFilenameToItsApp() {
        val expectedMatches = linkedMapOf(
            "Telangana Forest Beat Officer.jpeg" to "telangana-telangana-forest-beat-officer",
            "Telangana Forest Section Officer.jpeg" to "telangana-telangana-forest-section-officer",
            "Telangana Police Constable.jpeg" to "telangana-telangana-police-constable",
            "Telangana Police SI.jpeg" to "telangana-telangana-police-si",
            "TG DSC.jpeg" to "telangana-tg-dsc",
            "TG TET.jpeg" to "telangana-tg-tet",
            "TGPSC Group 1.jpeg" to "telangana-tgpsc-group-1",
            "TGPSC Group 2.jpeg" to "telangana-tgpsc-group-2",
            "TGPSC Group 3.jpeg" to "telangana-tgpsc-group-3",
            "TGPSC Group 4.jpeg" to "telangana-tgpsc-group-4"
        )
        val files = expectedMatches.keys.map { it to "file:///$it" }

        val matches = AppIconManager.bulkMatchUploadedIcons(files, AppIconManager.appIconsState.value)
            .associate { it.fileName to it.matchedAppId }

        assertEquals(expectedMatches, matches)
    }

    @Test
    fun testExportInventoryReportCsvAndJsonWithDualTracks() {
        val apps = AppIconManager.appIconsState.value

        val csv = AppIconManager.exportInventoryReportCsv(apps)
        assertTrue("CSV must contain launcher columns", csv.contains("Launcher Version,Launcher Status,Launcher URL,Launcher Prepared"))
        assertTrue("CSV must contain Play Store columns", csv.contains("Play Store Version,Play Store Status,Play Store URL,Play Store Asset Ready"))
        assertEquals("CSV must contain 265 lines (header + 264 apps)", 265, csv.lines().filter { it.isNotBlank() }.size)

        val json = AppIconManager.exportInventoryReportJson(apps)
        assertTrue("JSON must start with array bracket", json.trim().startsWith("["))
        assertTrue("JSON must end with array bracket", json.trim().endsWith("]"))
        assertTrue("JSON must contain launcher fields", json.contains("launcherVersion"))
        assertTrue("JSON must contain playStore fields", json.contains("playStoreVersion"))
        assertTrue("JSON must contain canonical APPSC Group-1 app", json.contains("\"appId\":\"andhra-pradesh-appsc-group-1\""))
        assertTrue("JSON must contain canonical APPSC Group-2 app", json.contains("\"appId\":\"andhra-pradesh-appsc-group-2\""))
    }

    @Test
    fun testSingleAdminSecurityEnforcement() {
        // Unauthenticated session must be blocked from Tab 26
        assertFalse("Unauthenticated session cannot access Admin Tab 26", AdminSessionManager.canAccessAdminTab(context, 26))

        // Reviewer role must be blocked from Tab 26 (restricted to Single Admin)
        AdminSessionManager.setAdminLoggedIn(context, true, role = AdminRole.REVIEWER)
        assertFalse("Reviewer cannot access Tab 26", AdminSessionManager.canAccessAdminTab(context, 26))

        // Authorized Single Admin with claims must have access
        AdminSessionManager.setAdminLoggedIn(context, true, role = AdminRole.ADMIN)
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "admin_verified_uid",
            tenantId = "tenant-appsc-global"
        )
        assertTrue("Verified Single Admin must have access to Tab 26", AdminSessionManager.canAccessAdminTab(context, 26))
    }
}
