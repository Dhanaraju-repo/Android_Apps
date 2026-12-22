package com.example.util

import com.example.BuildConfig
import com.google.android.gms.ads.AdRequest

/**
 * Result of validating a production AdMob App ID or Ad Unit ID.
 */
data class AdMobValidationResult(
    val isValid: Boolean,
    val reason: String = ""
)

/**
 * Build-time and runtime guardrails for central multi-app Google AdMob configuration.
 *
 * Guarantees:
 * 1. DEBUG builds always resolve to official Google demo IDs and registered test devices.
 *    Live production ads can never be requested during development testing.
 * 2. RELEASE builds never accept Google demo IDs, fake/placeholder IDs, or cross-publisher IDs.
 * 3. Apps awaiting AdMob registration safely disable ads instead of crashing or reusing another
 *    app's IDs.
 * 4. Format isolation: missing unit IDs disable only that specific ad format; never fall back to
 *    another format's unit ID.
 */
object AdMobConfigProvider {
    const val GOOGLE_DEMO_PUBLISHER_DIGITS = "3940256099942544"
    private val PUBLISHER_ID_REGEX = Regex("^pub-(\\d{16})$")
    private val APP_ID_REGEX = Regex("^ca-app-pub-(\\d{16})~(\\d{10})$")
    private val UNIT_ID_REGEX = Regex("^ca-app-pub-(\\d{16})/(\\d{10})$")
    private val PLACEHOLDER_MARKERS = listOf("test", "demo", "example", "placeholder", "xxxx", "sample", "fake")

    fun extractPublisherDigits(id: String): String? {
        val trimmed = id.trim()
        PUBLISHER_ID_REGEX.matchEntire(trimmed)?.let { return it.groupValues[1] }
        APP_ID_REGEX.matchEntire(trimmed)?.let { return it.groupValues[1] }
        UNIT_ID_REGEX.matchEntire(trimmed)?.let { return it.groupValues[1] }
        return null
    }

    fun isDemoId(id: String): Boolean {
        val trimmed = id.trim()
        if (trimmed.isEmpty()) return false
        return extractPublisherDigits(trimmed) == GOOGLE_DEMO_PUBLISHER_DIGITS ||
            trimmed.contains(GOOGLE_DEMO_PUBLISHER_DIGITS)
    }

    fun isPlaceholderId(id: String): Boolean {
        val trimmed = id.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (PLACEHOLDER_MARKERS.any { lower.contains(it) }) return true
        val suffix = trimmed.substringAfter('~', "").ifEmpty { trimmed.substringAfter('/', "") }
        val pub = extractPublisherDigits(trimmed).orEmpty()
        if (pub.isNotEmpty() && pub.all { it == '0' }) return true
        if (suffix.isNotEmpty() && (suffix.all { it == '0' } || suffix == "1234567890")) return true
        return false
    }

    fun isValidPublisherId(publisherId: String, allowDemo: Boolean = false): Boolean {
        val match = PUBLISHER_ID_REGEX.matchEntire(publisherId.trim()) ?: return false
        val digits = match.groupValues[1]
        if (digits.all { it == '0' }) return false
        if (!allowDemo && digits == GOOGLE_DEMO_PUBLISHER_DIGITS) return false
        return true
    }

    fun validateAppId(
        appId: String,
        allowDemo: Boolean = false,
        expectedPublisherId: String = ""
    ): AdMobValidationResult {
        val trimmed = appId.trim()
        if (trimmed.isEmpty()) {
            return AdMobValidationResult(false, "AdMob App ID is blank")
        }
        if (!allowDemo && isDemoId(trimmed)) {
            return AdMobValidationResult(false, "Google demo App ID is forbidden in production")
        }
        if (isPlaceholderId(trimmed)) {
            return AdMobValidationResult(false, "Placeholder or dummy App ID is not allowed")
        }
        val match = APP_ID_REGEX.matchEntire(trimmed)
            ?: return AdMobValidationResult(false, "Invalid App ID format (expected ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY)")
        if (!allowDemo && expectedPublisherId.isNotBlank()) {
            val expectedDigits = extractPublisherDigits(expectedPublisherId)
            if (expectedDigits != null && match.groupValues[1] != expectedDigits) {
                return AdMobValidationResult(false, "App ID publisher does not match central publisher $expectedPublisherId")
            }
        }
        return AdMobValidationResult(true)
    }

    fun validateUnitId(
        unitId: String,
        allowDemo: Boolean = false,
        expectedPublisherId: String = "",
        expectedAppId: String = ""
    ): AdMobValidationResult {
        val trimmed = unitId.trim()
        if (trimmed.isEmpty()) {
            return AdMobValidationResult(false, "Ad Unit ID is blank")
        }
        if (!allowDemo && isDemoId(trimmed)) {
            return AdMobValidationResult(false, "Google demo Ad Unit ID is forbidden in production")
        }
        if (isPlaceholderId(trimmed)) {
            return AdMobValidationResult(false, "Placeholder or dummy Ad Unit ID is not allowed")
        }
        val match = UNIT_ID_REGEX.matchEntire(trimmed)
            ?: return AdMobValidationResult(false, "Invalid Ad Unit ID format (expected ca-app-pub-XXXXXXXXXXXXXXXX/YYYYYYYYYY)")
        val unitPublisherDigits = match.groupValues[1]
        if (!allowDemo) {
            val expectedDigits = extractPublisherDigits(expectedAppId)
                ?: extractPublisherDigits(expectedPublisherId)
            if (expectedDigits != null && unitPublisherDigits != expectedDigits) {
                return AdMobValidationResult(false, "Ad Unit ID publisher does not match this app's publisher account")
            }
        }
        return AdMobValidationResult(true)
    }

    fun buildDefaultAppId(): String = BuildConfig.ADMOB_APP_ID

    fun buildDefaultUnitId(format: AdFormat): String = when (format) {
        AdFormat.BANNER -> BuildConfig.ADMOB_BANNER_UNIT_ID
        AdFormat.INTERSTITIAL -> BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID
        AdFormat.REWARDED -> BuildConfig.ADMOB_REWARDED_UNIT_ID
        AdFormat.NATIVE -> BuildConfig.ADMOB_NATIVE_UNIT_ID
        AdFormat.APP_OPEN -> BuildConfig.ADMOB_APP_OPEN_UNIT_ID
    }

    fun isDebugBuild(): Boolean = BuildConfig.DEBUG || BuildConfig.ADMOB_USE_TEST_MODE

    fun isBuildConfiguredForAds(): Boolean = BuildConfig.ADMOB_ADS_CONFIGURED

    fun expectedPublisherId(): String = BuildConfig.ADMOB_PUBLISHER_ID

    /**
     * Resolves the effective AdMob App ID that is actually allowed at runtime.
     * - DEBUG: Always returns the build-configured Google test App ID.
     * - RELEASE: Always returns the build-configured verified manifest App ID (or "" if unregistered).
     *   Admin runtime overrides cannot silently switch a Release build to a different app's ID or demo ID.
     */
    fun resolveEffectiveAppId(
        configuredOverride: String = BuildConfig.ADMOB_APP_ID,
        isDebugBuild: Boolean = isDebugBuild(),
        buildManifestAppId: String = BuildConfig.ADMOB_APP_ID,
        expectedPublisherId: String = expectedPublisherId(),
        adsConfiguredFlag: Boolean = isBuildConfiguredForAds()
    ): String {
        if (isDebugBuild) {
            return if (validateAppId(buildManifestAppId, allowDemo = true).isValid) buildManifestAppId else ""
        }
        if (!adsConfiguredFlag) return ""
        val candidate = buildManifestAppId.trim()
        if (!validateAppId(candidate, allowDemo = false, expectedPublisherId = expectedPublisherId).isValid) {
            return ""
        }
        // Reject conflicting runtime override pointing at another app or demo ID
        if (configuredOverride.isNotBlank() && configuredOverride.trim() != candidate) {
            val overrideCheck = validateAppId(configuredOverride, allowDemo = false, expectedPublisherId = expectedPublisherId)
            if (!overrideCheck.isValid) return ""
        }
        return candidate
    }

    /**
     * Resolves the effective Ad Unit ID for a single format.
     * Never falls back to another format's unit ID or another publisher's ID.
     */
    fun resolveEffectiveUnitId(
        format: AdFormat,
        configuredUnitId: String,
        isDebugBuild: Boolean = isDebugBuild(),
        effectiveAppId: String = resolveEffectiveAppId(),
        buildDefaultUnitId: String = buildDefaultUnitId(format),
        expectedPublisherId: String = expectedPublisherId()
    ): String {
        if (effectiveAppId.isBlank()) return ""
        if (isDebugBuild) {
            return if (validateUnitId(buildDefaultUnitId, allowDemo = true).isValid) buildDefaultUnitId else ""
        }
        val candidate = configuredUnitId.trim().ifBlank { buildDefaultUnitId.trim() }
        val check = validateUnitId(
            unitId = candidate,
            allowDemo = false,
            expectedPublisherId = expectedPublisherId,
            expectedAppId = effectiveAppId
        )
        return if (check.isValid) candidate else ""
    }

    fun canInitializeSdk(
        isDebugBuild: Boolean = isDebugBuild(),
        adsConfiguredFlag: Boolean = isBuildConfiguredForAds(),
        effectiveAppId: String = resolveEffectiveAppId(),
        expectedPublisherId: String = expectedPublisherId()
    ): Boolean {
        if (isDebugBuild) {
            return validateAppId(effectiveAppId, allowDemo = true).isValid
        }
        if (!adsConfiguredFlag) return false
        return validateAppId(effectiveAppId, allowDemo = false, expectedPublisherId = expectedPublisherId).isValid
    }

    /**
     * True only for Release builds that explicitly bundle verified, non-demo production AdMob IDs.
     * Debug builds and unregistered Release builds remain disabled by default until opted in.
     */
    fun shouldAutoEnableConfiguredProductionAds(
        isDebugBuild: Boolean = isDebugBuild(),
        adsConfiguredFlag: Boolean = isBuildConfiguredForAds(),
        buildManifestAppId: String = BuildConfig.ADMOB_APP_ID,
        expectedPublisherId: String = expectedPublisherId()
    ): Boolean {
        if (isDebugBuild || !adsConfiguredFlag) return false
        val effective = resolveEffectiveAppId(
            configuredOverride = buildManifestAppId,
            isDebugBuild = false,
            buildManifestAppId = buildManifestAppId,
            expectedPublisherId = expectedPublisherId,
            adsConfiguredFlag = true
        )
        return effective.isNotBlank()
    }

    fun testDeviceIds(
        isDebugBuild: Boolean = isDebugBuild(),
        rawCsv: String = BuildConfig.ADMOB_TEST_DEVICE_IDS
    ): List<String> {
        val parsed = rawCsv.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (isDebugBuild) {
            (listOf(AdRequest.DEVICE_ID_EMULATOR) + parsed).distinct()
        } else {
            parsed.distinct()
        }
    }

    fun statusSummary(): String {
        return when {
            isDebugBuild() -> "DEBUG TEST MODE (Official Google Demo IDs Only)"
            isBuildConfiguredForAds() && resolveEffectiveAppId().isNotBlank() ->
                "PRODUCTION VERIFIED (${resolveEffectiveAppId()})"
            else -> "AWAITING ADMOB REGISTRATION (Ads Safely Disabled)"
        }
    }
}
