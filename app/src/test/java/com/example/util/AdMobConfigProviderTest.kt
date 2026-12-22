package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies strict Debug/Release separation, demo/placeholder rejection,
 * publisher matching, format isolation, and safe disable behavior.
 */
class AdMobConfigProviderTest {

    private val centralPublisher = "pub-1234567890123456"
    private val validProdAppId = "ca-app-pub-1234567890123456~1111111111"
    private val validProdBannerUnit = "ca-app-pub-1234567890123456/2222222222"
    private val validProdNativeUnit = "ca-app-pub-1234567890123456/3333333333"
    private val otherPublisherAppId = "ca-app-pub-9876543210987654~4444444444"
    private val otherPublisherUnit = "ca-app-pub-9876543210987654/5555555555"
    private val demoAppId = "ca-app-pub-3940256099942544~3347511713"
    private val demoBannerUnit = "ca-app-pub-3940256099942544/6300978111"

    @Test
    fun releaseRejectsGoogleDemoAppAndUnitIds() {
        assertFalse(AdMobConfigProvider.validateAppId(demoAppId, allowDemo = false).isValid)
        assertFalse(AdMobConfigProvider.validateUnitId(demoBannerUnit, allowDemo = false).isValid)
        assertTrue(AdMobConfigProvider.validateAppId(demoAppId, allowDemo = true).isValid)
        assertTrue(AdMobConfigProvider.validateUnitId(demoBannerUnit, allowDemo = true).isValid)
    }

    @Test
    fun releaseRejectsPlaceholderAndDummyIds() {
        assertFalse(AdMobConfigProvider.validateUnitId("ca-app-pub-test-unit", allowDemo = false).isValid)
        assertFalse(AdMobConfigProvider.validateAppId("ca-app-pub-0000000000000000~1111111111", allowDemo = false).isValid)
        assertFalse(AdMobConfigProvider.validateUnitId("ca-app-pub-1234567890123456/0000000000", allowDemo = false).isValid)
        assertFalse(AdMobConfigProvider.validateUnitId("ca-app-pub-1234567890123456/1234567890", allowDemo = false).isValid)
    }

    @Test
    fun releaseRejectsCrossPublisherIds() {
        assertFalse(
            AdMobConfigProvider.validateAppId(
                appId = otherPublisherAppId,
                allowDemo = false,
                expectedPublisherId = centralPublisher
            ).isValid
        )
        assertFalse(
            AdMobConfigProvider.validateUnitId(
                unitId = otherPublisherUnit,
                allowDemo = false,
                expectedPublisherId = centralPublisher,
                expectedAppId = validProdAppId
            ).isValid
        )
    }

    @Test
    fun unconfiguredReleaseBuildSafelyDisablesAds() {
        val effectiveAppId = AdMobConfigProvider.resolveEffectiveAppId(
            configuredOverride = demoAppId,
            isDebugBuild = false,
            buildManifestAppId = "",
            expectedPublisherId = "",
            adsConfiguredFlag = false
        )
        assertEquals("", effectiveAppId)
        assertFalse(
            AdMobConfigProvider.canInitializeSdk(
                isDebugBuild = false,
                adsConfiguredFlag = false,
                effectiveAppId = effectiveAppId,
                expectedPublisherId = ""
            )
        )
        assertEquals(
            "",
            AdMobConfigProvider.resolveEffectiveUnitId(
                format = AdFormat.BANNER,
                configuredUnitId = validProdBannerUnit,
                isDebugBuild = false,
                effectiveAppId = effectiveAppId,
                buildDefaultUnitId = "",
                expectedPublisherId = centralPublisher
            )
        )
    }

    @Test
    fun debugBuildAlwaysUsesDemoIdsEvenWhenProductionIdsArePassed() {
        val effectiveAppId = AdMobConfigProvider.resolveEffectiveAppId(
            configuredOverride = validProdAppId,
            isDebugBuild = true,
            buildManifestAppId = demoAppId,
            expectedPublisherId = centralPublisher,
            adsConfiguredFlag = true
        )
        assertEquals(demoAppId, effectiveAppId)

        val effectiveUnit = AdMobConfigProvider.resolveEffectiveUnitId(
            format = AdFormat.BANNER,
            configuredUnitId = validProdBannerUnit,
            isDebugBuild = true,
            effectiveAppId = effectiveAppId,
            buildDefaultUnitId = demoBannerUnit,
            expectedPublisherId = centralPublisher
        )
        assertEquals(demoBannerUnit, effectiveUnit)
    }

    @Test
    fun releaseFormatIsolationNeverSubstitutesAnotherFormatUnitId() {
        val effectiveAppId = AdMobConfigProvider.resolveEffectiveAppId(
            configuredOverride = validProdAppId,
            isDebugBuild = false,
            buildManifestAppId = validProdAppId,
            expectedPublisherId = centralPublisher,
            adsConfiguredFlag = true
        )
        assertEquals(validProdAppId, effectiveAppId)
        assertEquals(
            validProdBannerUnit,
            AdMobConfigProvider.resolveEffectiveUnitId(
                format = AdFormat.BANNER,
                configuredUnitId = validProdBannerUnit,
                isDebugBuild = false,
                effectiveAppId = effectiveAppId,
                buildDefaultUnitId = validProdBannerUnit,
                expectedPublisherId = centralPublisher
            )
        )
        // Missing native unit disables ONLY native — never falls back to banner
        assertEquals(
            "",
            AdMobConfigProvider.resolveEffectiveUnitId(
                format = AdFormat.NATIVE,
                configuredUnitId = "",
                isDebugBuild = false,
                effectiveAppId = effectiveAppId,
                buildDefaultUnitId = "",
                expectedPublisherId = centralPublisher
            )
        )
        assertEquals(
            validProdNativeUnit,
            AdMobConfigProvider.resolveEffectiveUnitId(
                format = AdFormat.NATIVE,
                configuredUnitId = validProdNativeUnit,
                isDebugBuild = false,
                effectiveAppId = effectiveAppId,
                buildDefaultUnitId = validProdNativeUnit,
                expectedPublisherId = centralPublisher
            )
        )
    }

    @Test
    fun appscGroup2ProductionIdsValidateAndAutoEnableOnlyInRelease() {
        val publisherId = "pub-3955274649048436"
        val appId = "ca-app-pub-3955274649048436~5487222121"
        val interstitialId = "ca-app-pub-3955274649048436/8097977553"
        val rewardedId = "ca-app-pub-3955274649048436/2107284271"

        assertTrue(AdMobConfigProvider.isValidPublisherId(publisherId, allowDemo = false))
        assertTrue(AdMobConfigProvider.validateAppId(appId, allowDemo = false, expectedPublisherId = publisherId).isValid)
        assertTrue(AdMobConfigProvider.validateUnitId(interstitialId, allowDemo = false, expectedPublisherId = publisherId, expectedAppId = appId).isValid)
        assertTrue(AdMobConfigProvider.validateUnitId(rewardedId, allowDemo = false, expectedPublisherId = publisherId, expectedAppId = appId).isValid)

        assertTrue(
            AdMobConfigProvider.shouldAutoEnableConfiguredProductionAds(
                isDebugBuild = false,
                adsConfiguredFlag = true,
                buildManifestAppId = appId,
                expectedPublisherId = publisherId
            )
        )
        assertFalse(
            AdMobConfigProvider.shouldAutoEnableConfiguredProductionAds(
                isDebugBuild = true,
                adsConfiguredFlag = true,
                buildManifestAppId = appId,
                expectedPublisherId = publisherId
            )
        )
        assertFalse(
            AdMobConfigProvider.shouldAutoEnableConfiguredProductionAds(
                isDebugBuild = false,
                adsConfiguredFlag = false,
                buildManifestAppId = "",
                expectedPublisherId = publisherId
            )
        )
        assertEquals(
            interstitialId,
            AdMobConfigProvider.resolveEffectiveUnitId(
                format = AdFormat.INTERSTITIAL,
                configuredUnitId = interstitialId,
                isDebugBuild = false,
                effectiveAppId = appId,
                buildDefaultUnitId = interstitialId,
                expectedPublisherId = publisherId
            )
        )
        assertEquals(
            rewardedId,
            AdMobConfigProvider.resolveEffectiveUnitId(
                format = AdFormat.REWARDED,
                configuredUnitId = rewardedId,
                isDebugBuild = false,
                effectiveAppId = appId,
                buildDefaultUnitId = rewardedId,
                expectedPublisherId = publisherId
            )
        )
        assertEquals(
            "",
            AdMobConfigProvider.resolveEffectiveUnitId(
                format = AdFormat.BANNER,
                configuredUnitId = "",
                isDebugBuild = false,
                effectiveAppId = appId,
                buildDefaultUnitId = "",
                expectedPublisherId = publisherId
            )
        )
    }
}
