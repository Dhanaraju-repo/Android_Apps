package com.example.util

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/**
 * Aggregated metrics for a single slice (format, network, app, or overall).
 * Revenue is accumulated strictly from genuine Google Mobile Ads ILRD OnPaidEventListener callbacks.
 */
data class AdMetricBucket(
    val impressions: Long = 0L,
    val clicks: Long = 0L,
    val revenueMicros: Long = 0L,
    val paidEventsCount: Long = 0L,
    val currencyCode: String = "USD"
) {
    val revenueUsd: Double
        get() = revenueMicros / 1_000_000.0

    val ctrPercent: Double
        get() = if (impressions > 0L) (clicks.toDouble() / impressions.toDouble()) * 100.0 else 0.0

    val ecpmUsd: Double
        get() = if (impressions > 0L) (revenueUsd / impressions.toDouble()) * 1000.0 else 0.0

    operator fun plus(other: AdMetricBucket): AdMetricBucket = AdMetricBucket(
        impressions = impressions + other.impressions,
        clicks = clicks + other.clicks,
        revenueMicros = revenueMicros + other.revenueMicros,
        paidEventsCount = paidEventsCount + other.paidEventsCount,
        currencyCode = other.currencyCode.ifBlank { currencyCode }
    )
}

/**
 * Complete Ads Analytics Snapshot for Admin Panel dashboard & CSV exports.
 */
data class AdAnalyticsSnapshot(
    val overall: AdMetricBucket = AdMetricBucket(),
    val byFormat: Map<String, AdMetricBucket> = emptyMap(),
    val byNetwork: Map<String, AdMetricBucket> = emptyMap(),
    val byApp: Map<String, AdMetricBucket> = emptyMap(),
    val byAppAndFormat: Map<String, Map<String, AdMetricBucket>> = emptyMap(),
    val lastUpdatedMs: Long = 0L
) {
    val hasPaidRevenueData: Boolean
        get() = overall.paidEventsCount > 0L

    fun toCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("Scope,Key,Format,Impressions,Clicks,CTR_Percent,eCPM_USD,Estimated_Revenue_USD,Paid_Events,Currency")
        fun row(scope: String, key: String, format: String, b: AdMetricBucket) {
            val escKey = "\"${key.replace("\"", "\"\"")}\""
            val escFmt = "\"${format.replace("\"", "\"\"")}\""
            sb.appendLine(
                "$scope,$escKey,$escFmt,${b.impressions},${b.clicks}," +
                    String.format(Locale.US, "%.2f", b.ctrPercent) + "," +
                    String.format(Locale.US, "%.4f", b.ecpmUsd) + "," +
                    String.format(Locale.US, "%.6f", b.revenueUsd) + "," +
                    "${b.paidEventsCount},${b.currencyCode}"
            )
        }
        row("OVERALL", "ALL_APPS", "ALL_FORMATS", overall)
        byFormat.toSortedMap().forEach { (fmt, b) -> row("FORMAT", "ALL_APPS", fmt, b) }
        byNetwork.toSortedMap().forEach { (net, b) -> row("NETWORK", net, "ALL_FORMATS", b) }
        byApp.toSortedMap().forEach { (app, b) -> row("APP", app, "ALL_FORMATS", b) }
        byAppAndFormat.toSortedMap().forEach { (app, fmtMap) ->
            fmtMap.toSortedMap().forEach { (fmt, b) -> row("APP_FORMAT", app, fmt, b) }
        }
        return sb.toString()
    }
}

/**
 * Snapshot of a Mobile Ads mediation adapter initialization status.
 */
data class MediationAdapterStatusSnapshot(
    val adapterClassName: String,
    val state: String, // "READY", "NOT_READY", "NOT_INITIALIZED", "NOT_INSTALLED"
    val description: String = "",
    val latencyMs: Int = 0
)

/**
 * Declarative specification for Google AdMob and future Mediation partner networks.
 */
data class MediationNetworkSpec(
    val id: String,
    val displayName: String,
    val adapterClassName: String,
    val description: String,
    val isBuiltIn: Boolean = false
) {
    fun isAdapterInstalledOnClasspath(): Boolean {
        if (isBuiltIn) return true
        return try {
            Class.forName(adapterClassName)
            true
        } catch (_: Throwable) {
            false
        }
    }
}

object MediationNetworkRegistry {
    val supportedNetworks: List<MediationNetworkSpec> = listOf(
        MediationNetworkSpec(
            id = "admob",
            displayName = "Google AdMob",
            adapterClassName = "com.google.android.gms.ads.MobileAds",
            description = "Primary demand source (SDK 24.5.0 bundled).",
            isBuiltIn = true
        ),
        MediationNetworkSpec(
            id = "applovin",
            displayName = "AppLovin",
            adapterClassName = "com.google.ads.mediation.applovin.AppLovinMediationAdapter",
            description = "Ready for bidding & waterfall mediation via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "unity",
            displayName = "Unity Ads",
            adapterClassName = "com.google.ads.mediation.unity.UnityMediationAdapter",
            description = "Ready for rewarded/interstitial mediation via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "meta",
            displayName = "Meta Audience Network",
            adapterClassName = "com.google.ads.mediation.facebook.FacebookMediationAdapter",
            description = "Bidding-only mediation partner via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "inmobi",
            displayName = "InMobi",
            adapterClassName = "com.google.ads.mediation.inmobi.InMobiMediationAdapter",
            description = "Strong India eCPM fill for Banner, Native & Interstitial."
        ),
        MediationNetworkSpec(
            id = "mintegral",
            displayName = "Mintegral",
            adapterClassName = "com.google.ads.mediation.mintegral.MintegralMediationAdapter",
            description = "Ready for bidding & waterfall mediation via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "pangle",
            displayName = "Pangle",
            adapterClassName = "com.google.ads.mediation.pangle.PangleMediationAdapter",
            description = "Ready for bidding & waterfall mediation via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "ironsource",
            displayName = "ironSource",
            adapterClassName = "com.google.ads.mediation.ironsource.IronSourceMediationAdapter",
            description = "Ready for rewarded & interstitial mediation via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "liftoff",
            displayName = "Liftoff (Vungle)",
            adapterClassName = "com.google.ads.mediation.vungle.VungleMediationAdapter",
            description = "Ready for bidding & waterfall mediation via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "dtexchange",
            displayName = "DT Exchange (Fyber)",
            adapterClassName = "com.google.ads.mediation.fyber.FyberMediationAdapter",
            description = "Ready for bidding & waterfall mediation via AdMob adapter."
        ),
        MediationNetworkSpec(
            id = "chartboost",
            displayName = "Chartboost",
            adapterClassName = "com.google.ads.mediation.chartboost.ChartboostMediationAdapter",
            description = "Ready for waterfall mediation via AdMob adapter."
        )
    )

    fun isNetworkEnabled(config: AdManagementConfig, networkId: String): Boolean = when (networkId) {
        "admob" -> config.isAdMobEnabled
        "applovin" -> config.isAppLovinEnabled
        "unity" -> config.isUnityAdsEnabled
        "meta" -> config.isMetaAudienceNetworkEnabled
        "inmobi" -> config.isInMobiEnabled
        "mintegral" -> config.isMintegralEnabled
        "pangle" -> config.isPangleEnabled
        "ironsource" -> config.isIronSourceEnabled
        "liftoff" -> config.isLiftoffEnabled
        "dtexchange" -> config.isDtExchangeEnabled
        "chartboost" -> config.isChartboostEnabled
        else -> false
    }

    fun setNetworkEnabled(
        config: AdManagementConfig,
        networkId: String,
        enabled: Boolean
    ): AdManagementConfig = when (networkId) {
        "admob" -> config.copy(isAdMobEnabled = enabled)
        "applovin" -> config.copy(isAppLovinEnabled = enabled)
        "unity" -> config.copy(isUnityAdsEnabled = enabled)
        "meta" -> config.copy(isMetaAudienceNetworkEnabled = enabled)
        "inmobi" -> config.copy(isInMobiEnabled = enabled)
        "mintegral" -> config.copy(isMintegralEnabled = enabled)
        "pangle" -> config.copy(isPangleEnabled = enabled)
        "ironsource" -> config.copy(isIronSourceEnabled = enabled)
        "liftoff" -> config.copy(isLiftoffEnabled = enabled)
        "dtexchange" -> config.copy(isDtExchangeEnabled = enabled)
        "chartboost" -> config.copy(isChartboostEnabled = enabled)
        else -> config
    }
}

/**
 * Authoritative AdMob registry row loaded by the central Super Admin app (`admob_registry.json`).
 */
data class AdMobRegistryEntry(
    val id: String,
    val name: String,
    val packageName: String,
    val firebaseProjectId: String,
    val status: String,
    val adsEnabled: Boolean,
    val admobAppId: String,
    val bannerUnitId: String,
    val interstitialUnitId: String,
    val rewardedUnitId: String,
    val nativeUnitId: String,
    val appOpenUnitId: String,
    val notes: String = ""
) {
    val adsStatus: String
        get() = if (adsEnabled) "ADS_ENABLED" else "ADS_DISABLED"

    fun registrationStatus(publisherId: String): String {
        val appValid = AdMobConfigProvider.validateAppId(
            admobAppId,
            expectedPublisherId = publisherId
        ).isValid
        val interstitialValid = AdMobConfigProvider.validateUnitId(
            interstitialUnitId,
            expectedPublisherId = publisherId,
            expectedAppId = admobAppId
        ).isValid
        val rewardedValid = AdMobConfigProvider.validateUnitId(
            rewardedUnitId,
            expectedPublisherId = publisherId,
            expectedAppId = admobAppId
        ).isValid
        return if (appValid && interstitialValid && rewardedValid) "CONFIGURED" else "PARTIAL"
    }

    val configuredFormatsCount: Int
        get() = listOf(bannerUnitId, interstitialUnitId, rewardedUnitId, nativeUnitId, appOpenUnitId)
            .count { it.isNotBlank() }
}

data class AdMobRegistrySnapshot(
    val publisherId: String = "",
    val publisherAccountEmail: String = "",
    val apps: List<AdMobRegistryEntry> = emptyList()
) {
    fun findByAppId(appId: String): AdMobRegistryEntry? =
        apps.firstOrNull { it.id == appId }

    fun registrationStatus(entry: AdMobRegistryEntry): String {
        if (entry.registrationStatus(publisherId) != "CONFIGURED") return "PARTIAL"
        val idCounts = apps.flatMap { app ->
            listOf(
                app.admobAppId,
                app.bannerUnitId,
                app.interstitialUnitId,
                app.rewardedUnitId,
                app.nativeUnitId,
                app.appOpenUnitId
            ).filter { it.isNotBlank() }
        }.groupingBy { it }.eachCount()
        val requiredIds = listOf(entry.admobAppId, entry.interstitialUnitId, entry.rewardedUnitId)
        return if (requiredIds.all { idCounts[it] == 1 }) "CONFIGURED" else "PARTIAL"
    }
}

object AdMobRegistryAssetLoader {
    const val ASSET_FILE_NAME = "admob_registry.json"

    fun parseJson(raw: String): AdMobRegistrySnapshot {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("apps")
        val list = mutableListOf<AdMobRegistryEntry>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list += AdMobRegistryEntry(
                    id = obj.optString("id", "").trim(),
                    name = obj.optString("name", "").trim(),
                    packageName = obj.optString("package", "").trim(),
                    firebaseProjectId = obj.optString("firebaseProjectId", "").trim(),
                    status = obj.optString("status", "AWAITING_REGISTRATION").trim(),
                    adsEnabled = obj.optBoolean("adsEnabled", false),
                    admobAppId = obj.optString("admobAppId", "").trim(),
                    bannerUnitId = obj.optString("bannerUnitId", "").trim(),
                    interstitialUnitId = obj.optString("interstitialUnitId", "").trim(),
                    rewardedUnitId = obj.optString("rewardedUnitId", "").trim(),
                    nativeUnitId = obj.optString("nativeUnitId", "").trim(),
                    appOpenUnitId = obj.optString("appOpenUnitId", "").trim(),
                    notes = obj.optString("notes", "").trim()
                )
            }
        }
        return AdMobRegistrySnapshot(
            publisherId = root.optString("publisherId", "").trim(),
            publisherAccountEmail = root.optString("publisherAccountEmail", "").trim(),
            apps = list
        )
    }

    fun loadFromAssets(context: Context): AdMobRegistrySnapshot {
        return try {
            val raw = context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
            parseJson(raw)
        } catch (_: Throwable) {
            AdMobRegistrySnapshot()
        }
    }
}
