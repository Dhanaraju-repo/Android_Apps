package com.example.util

import com.example.data.SampleData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Comprehensive Ads Monetization Audit verification suite covering:
 * - Frequency capping (session cap, daily cap, midnight rollover, interstitial & app-open intervals)
 * - Genuine ILRD revenue, impression, click, CTR, eCPM, and CSV export (zero fake revenue)
 * - Strict Global vs App-wise configuration isolation across 264 apps
 * - Mediation network registry toggles (AppLovin, Unity Ads, Meta, etc.)
 * - Authoritative 264-app AdMob registry JSON parsing
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdsMonetizationAuditTest {

    @Before
    fun setup() {
        SubscriptionAdManager.resetForTesting()
        SampleData.currentActiveAppId.value = "andhra-pradesh-appsc-group-2"
        SampleData.userProfileState.value = SampleData.userProfileState.value.copy(
            isLoggedIn = true,
            isProSubscribed = false,
            proPlanName = "",
            expiresAt = 0L,
            isSubscriptionCancelled = false
        )
    }

    @After
    fun tearDown() {
        SubscriptionAdManager.resetForTesting()
    }

    @Test
    fun frequencyCapsEnforceSessionDailyAndInterstitialIntervals() = runBlocking {
        val baseTime = 1_700_000_000_000L
        SubscriptionAdManager.updateAdConfig(
            AdManagementConfig(
                adProvider = "ADMOB",
                isAdsGloballyEnabledForFreeUsers = true,
                isAdMobEnabled = true,
                maxAdsPerSession = 2,
                maxAdsPerDay = 3,
                minInterstitialIntervalSeconds = 180,
                appOpenMinIntervalSeconds = 300
            ),
            null,
            "andhra-pradesh-appsc-group-2"
        )
        SubscriptionAdManager.refreshSubscriptionEligibility(null, "andhra-pradesh-appsc-group-2", baseTime)

        assertTrue(SubscriptionAdManager.canShowInterstitialNow(baseTime))
        assertTrue(SubscriptionAdManager.canShowAppOpenNow(baseTime))

        // 1st impression: interstitial
        SubscriptionAdManager.recordAdImpression(AdFormat.INTERSTITIAL, AdPlacement.RESULT_INTERSTITIAL, "Google AdMob", "andhra-pradesh-appsc-group-2", baseTime)
        assertFalse("Interstitial must respect 180s interval", SubscriptionAdManager.canShowInterstitialNow(baseTime + 60_000L))
        assertTrue("Interstitial allowed after 180s", SubscriptionAdManager.canShowInterstitialNow(baseTime + 181_000L))

        // 2nd impression: app open (hits maxAdsPerSession = 2)
        SubscriptionAdManager.recordAdImpression(AdFormat.APP_OPEN, AdPlacement.APP_OPEN_LAUNCH, "Google AdMob", "andhra-pradesh-appsc-group-2", baseTime + 10_000L)
        assertFalse("Banner must be blocked once maxAdsPerSession is reached", SubscriptionAdManager.canLoadOrShowAd(AdFormat.BANNER, AdPlacement.HOME_BANNER, baseTime + 20_000L))
        assertFalse("App Open blocked inside interval and session cap", SubscriptionAdManager.canShowAppOpenNow(baseTime + 100_000L))
        assertTrue("Rewarded ad remains voluntary until hard daily cap", SubscriptionAdManager.canLoadOrShowAd(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED, baseTime + 20_000L))

        // 3rd impression hits daily cap = 3
        SubscriptionAdManager.recordAdImpression(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED, "Google AdMob", "andhra-pradesh-appsc-group-2", baseTime + 30_000L)
        assertFalse("All formats including Rewarded must stop at maxAdsPerDay", SubscriptionAdManager.canLoadOrShowAd(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED, baseTime + 31_000L))

        // Next calendar day resets daily cap
        val nextDay = baseTime + 26L * 3600L * 1000L
        assertTrue("Daily cap resets after midnight rollover", SubscriptionAdManager.canLoadOrShowAd(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED, nextDay))
    }

    @Test
    fun ilrdAnalyticsTracksZeroFakeRevenueAndComputesAccurateEcpmCtr() {
        // Impression alone must NOT invent fake revenue
        SubscriptionAdManager.recordAdImpression(AdFormat.BANNER, AdPlacement.HOME_BANNER, "Google AdMob", "andhra-pradesh-appsc-group-2")
        SubscriptionAdManager.recordAdImpression(AdFormat.BANNER, AdPlacement.HOME_BANNER, "Google AdMob", "andhra-pradesh-appsc-group-2")
        SubscriptionAdManager.recordAdImpression(AdFormat.INTERSTITIAL, AdPlacement.RESULT_INTERSTITIAL, "AppLovin", "andhra-pradesh-ap-dsc")

        assertEquals(0L, SubscriptionAdManager.totalRevenueMicros.value)
        assertEquals(0.0, SubscriptionAdManager.estimatedTotalRevenue.value, 0.000001)
        assertFalse(SubscriptionAdManager.analyticsSnapshot.value.hasPaidRevenueData)

        // Genuine clicks + ILRD paid events
        SubscriptionAdManager.recordAdClick(AdFormat.BANNER, AdPlacement.HOME_BANNER, "Google AdMob", "andhra-pradesh-appsc-group-2")
        SubscriptionAdManager.recordPaidEvent(AdFormat.BANNER, AdPlacement.HOME_BANNER, "Google AdMob", valueMicros = 2_000L, currencyCode = "USD", appId = "andhra-pradesh-appsc-group-2")
        SubscriptionAdManager.recordPaidEvent(AdFormat.INTERSTITIAL, AdPlacement.RESULT_INTERSTITIAL, "AppLovin", valueMicros = 10_000L, currencyCode = "USD", appId = "andhra-pradesh-ap-dsc")

        val snap = SubscriptionAdManager.analyticsSnapshot.value
        assertTrue(snap.hasPaidRevenueData)
        assertEquals(3L, snap.overall.impressions)
        assertEquals(1L, snap.overall.clicks)
        assertEquals(12_000L, snap.overall.revenueMicros)
        assertEquals(0.012, snap.overall.revenueUsd, 0.000001)
        assertEquals(4.0, snap.overall.ecpmUsd, 0.001) // ($0.012 / 3) * 1000 = $4.00
        assertEquals(33.333, snap.overall.ctrPercent, 0.01)

        // Strict app & network isolation
        assertEquals(0.002, snap.byApp["andhra-pradesh-appsc-group-2"]!!.revenueUsd, 0.000001)
        assertEquals(0.010, snap.byApp["andhra-pradesh-ap-dsc"]!!.revenueUsd, 0.000001)
        assertEquals(0.010, snap.byNetwork["AppLovin"]!!.revenueUsd, 0.000001)
        assertEquals(0.002, snap.byFormat["BANNER"]!!.revenueUsd, 0.000001)

        val csv = snap.toCsv()
        assertTrue(csv.contains("OVERALL,\"ALL_APPS\",\"ALL_FORMATS\""))
        assertTrue(csv.contains("NETWORK,\"AppLovin\",\"ALL_FORMATS\""))
        assertTrue(csv.contains("APP,\"andhra-pradesh-ap-dsc\",\"ALL_FORMATS\""))
    }

    @Test
    fun globalAndAppSpecificConfigsNeverLeakAcrossApps() {
        val globalCfg = AdManagementConfig(
            adProvider = "ADMOB",
            isAdsGloballyEnabledForFreeUsers = true,
            isAdMobEnabled = true,
            maxAdsPerDay = 15,
            isBannerAdsEnabled = true
        )
        SubscriptionAdManager.updateGlobalAdConfig(globalCfg, null)

        // Override ONLY app B to disable Banner ads and cap at 5/day
        val appBCfg = globalCfg.copy(isBannerAdsEnabled = false, maxAdsPerDay = 5)
        SubscriptionAdManager.updateAppAdConfig("andhra-pradesh-ap-dsc", appBCfg, useCustomOverride = true, context = null)

        // App A still inherits global defaults
        assertFalse(SubscriptionAdManager.hasCustomOverrideForApp("andhra-pradesh-appsc-group-2"))
        assertTrue(SubscriptionAdManager.getConfigForApp("andhra-pradesh-appsc-group-2").isBannerAdsEnabled)
        assertEquals(15, SubscriptionAdManager.getConfigForApp("andhra-pradesh-appsc-group-2").maxAdsPerDay)

        // App B keeps its custom override
        assertTrue(SubscriptionAdManager.hasCustomOverrideForApp("andhra-pradesh-ap-dsc"))
        assertFalse(SubscriptionAdManager.getConfigForApp("andhra-pradesh-ap-dsc").isBannerAdsEnabled)
        assertEquals(5, SubscriptionAdManager.getConfigForApp("andhra-pradesh-ap-dsc").maxAdsPerDay)

        // Clearing override restores global inheritance
        SubscriptionAdManager.clearAppOverride("andhra-pradesh-ap-dsc", null)
        assertFalse(SubscriptionAdManager.hasCustomOverrideForApp("andhra-pradesh-ap-dsc"))
        assertTrue(SubscriptionAdManager.getConfigForApp("andhra-pradesh-ap-dsc").isBannerAdsEnabled)

        // Firestore payload for GLOBAL must NEVER include app-specific AdMob App/Unit IDs
        val globalMap = AdMonetizationConfigRepository.configToMap(
            config = globalCfg.copy(
                androidAppId = "ca-app-pub-3955274649048436~5487222121",
                adMobInterstitialUnitId = "ca-app-pub-3955274649048436/8097977553"
            ),
            scope = "GLOBAL",
            useCustomOverride = false,
            includeAppSpecificIds = false
        )
        assertFalse(globalMap.containsKey("androidAppId"))
        assertFalse(globalMap.containsKey("adMobInterstitialUnitId"))
    }

    @Test
    fun mediationNetworkRegistrySupportsFuturePartnersIndependently() {
        val cfg = AdManagementConfig(adProvider = "MEDIATION", isAdMobEnabled = true, isThirdPartyAdsEnabled = true)
        val withAppLovin = MediationNetworkRegistry.setNetworkEnabled(cfg, "applovin", true)
        assertTrue(MediationNetworkRegistry.isNetworkEnabled(withAppLovin, "applovin"))
        assertFalse(MediationNetworkRegistry.isNetworkEnabled(withAppLovin, "unity"))
        assertTrue(MediationNetworkRegistry.isNetworkEnabled(withAppLovin, "admob"))

        val withUnity = MediationNetworkRegistry.setNetworkEnabled(withAppLovin, "unity", true)
        assertTrue(MediationNetworkRegistry.isNetworkEnabled(withUnity, "applovin"))
        assertTrue(MediationNetworkRegistry.isNetworkEnabled(withUnity, "unity"))
        assertFalse(MediationNetworkRegistry.isNetworkEnabled(withUnity, "meta"))

        assertTrue(MediationNetworkRegistry.supportedNetworks.first { it.id == "admob" }.isAdapterInstalledOnClasspath())
    }

    @Test
    fun admobRegistryFileContainsAll264AppsAndValidAppscGroup2Entry() {
        val candidates = listOf(
            File("admob-configs/admob_registry.json"),
            File("app/admob-configs/admob_registry.json")
        )
        val registryFile = candidates.firstOrNull { it.isFile }
        assertNotNull("admob_registry.json must exist", registryFile)
        val snapshot = AdMobRegistryAssetLoader.parseJson(registryFile!!.readText(Charsets.UTF_8))
        assertEquals(264, snapshot.apps.size)
        assertEquals("pub-3955274649048436", snapshot.publisherId)
        val appsc = snapshot.findByAppId("andhra-pradesh-appsc-group-2")
        assertNotNull(appsc)
        assertEquals("CONFIGURED", appsc!!.status)
        assertTrue(appsc.adsEnabled)
        assertEquals("ca-app-pub-3955274649048436~5487222121", appsc.admobAppId)
        assertEquals("ca-app-pub-3955274649048436/8097977553", appsc.interstitialUnitId)
        assertEquals("ca-app-pub-3955274649048436/2107284271", appsc.rewardedUnitId)
        assertEquals(2, appsc.configuredFormatsCount)
        assertEquals("CONFIGURED", snapshot.registrationStatus(appsc))
        assertEquals("ADS_ENABLED", appsc.adsStatus)
    }

    @Test
    fun registeredIdsRemainConfiguredWhenAdsAreDisabled() {
        val registryFile = listOf(
            File("admob-configs/admob_registry.json"),
            File("app/admob-configs/admob_registry.json")
        ).first { it.isFile }
        val snapshot = AdMobRegistryAssetLoader.parseJson(registryFile.readText(Charsets.UTF_8))
        val mpesbGroup4 = snapshot.findByAppId("madhya-pradesh-mpesb-group-4")
        assertNotNull(mpesbGroup4)
        assertFalse(mpesbGroup4!!.adsEnabled)
        assertEquals("CONFIGURED", snapshot.registrationStatus(mpesbGroup4))
        assertEquals("ADS_DISABLED", mpesbGroup4.adsStatus)
        assertEquals("PARTIAL", mpesbGroup4.copy(rewardedUnitId = "").registrationStatus(snapshot.publisherId))
        assertEquals(
            "PARTIAL",
            mpesbGroup4.copy(interstitialUnitId = "invalid-unit-id").registrationStatus(snapshot.publisherId)
        )
        val duplicateSnapshot = snapshot.copy(
            apps = snapshot.apps + mpesbGroup4.copy(id = "${mpesbGroup4.id}-duplicate")
        )
        assertEquals("PARTIAL", duplicateSnapshot.registrationStatus(mpesbGroup4))
    }
}
