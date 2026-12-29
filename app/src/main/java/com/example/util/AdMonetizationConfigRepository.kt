package com.example.util

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/**
 * Firestore synchronization for Global and App-Wise Ads Monetization Configuration.
 *
 * Uses existing `global_admin_configs/{docId}` rules (public read, Super-Admin write-only):
 * - Global default document: `global_admin_configs/ads_global_config`
 * - Per-app override document: `global_admin_configs/ads_app_config__<appId>`
 *
 * Never stores secrets or API keys. Never writes one app's AdMob App ID or Unit IDs
 * into the Global document or into another app's document.
 */
object AdMonetizationConfigRepository {
    private const val TAG = "AdMonetizationCfgRepo"
    const val COLLECTION = "global_admin_configs"
    const val GLOBAL_DOC_ID = "ads_global_config"
    const val APP_DOC_PREFIX = "ads_app_config__"

    fun appDocId(appId: String): String =
        "$APP_DOC_PREFIX${TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }}"

    fun configToMap(
        config: AdManagementConfig,
        scope: String,
        useCustomOverride: Boolean,
        includeAppSpecificIds: Boolean,
        updatedBy: String = ""
    ): Map<String, Any> {
        val placementsObj = JSONObject()
        config.enabledPlacements.forEach { (k, v) -> placementsObj.put(k, v) }
        val map = mutableMapOf<String, Any>(
            "scope" to scope,
            "useCustomOverride" to useCustomOverride,
            "adProvider" to config.adProvider,
            "isAdsGloballyEnabledForFreeUsers" to config.isAdsGloballyEnabledForFreeUsers,
            "isAdMobEnabled" to config.isAdMobEnabled,
            "isThirdPartyAdsEnabled" to config.isThirdPartyAdsEnabled,
            "bonusXpAmount" to config.bonusXpAmount,
            "isMetaAudienceNetworkEnabled" to config.isMetaAudienceNetworkEnabled,
            "isAppLovinEnabled" to config.isAppLovinEnabled,
            "isUnityAdsEnabled" to config.isUnityAdsEnabled,
            "isInMobiEnabled" to config.isInMobiEnabled,
            "isMintegralEnabled" to config.isMintegralEnabled,
            "isPangleEnabled" to config.isPangleEnabled,
            "isIronSourceEnabled" to config.isIronSourceEnabled,
            "isLiftoffEnabled" to config.isLiftoffEnabled,
            "isDtExchangeEnabled" to config.isDtExchangeEnabled,
            "isChartboostEnabled" to config.isChartboostEnabled,
            "isBannerAdsEnabled" to config.isBannerAdsEnabled,
            "isInterstitialAdsEnabled" to config.isInterstitialAdsEnabled,
            "isRewardedAdsEnabled" to config.isRewardedAdsEnabled,
            "isNativeAdsEnabled" to config.isNativeAdsEnabled,
            "isAppOpenAdsEnabled" to config.isAppOpenAdsEnabled,
            "enabledPlacementsJson" to placementsObj.toString(),
            "minInterstitialIntervalSeconds" to config.minInterstitialIntervalSeconds.coerceIn(30, 3600),
            "maxAdsPerSession" to config.maxAdsPerSession.coerceIn(1, 200),
            "maxAdsPerDay" to config.maxAdsPerDay.coerceIn(1, 500),
            "appOpenMinIntervalSeconds" to config.appOpenMinIntervalSeconds.coerceIn(60, 86400),
            "bannerRefreshIntervalSeconds" to config.bannerRefreshIntervalSeconds.coerceIn(30, 600),
            "consentRequired" to config.consentRequired,
            "personalizedAdsConsentGranted" to config.personalizedAdsConsentGranted,
            "updatedAtMs" to System.currentTimeMillis()
        )
        if (updatedBy.isNotBlank()) map["updatedBy"] = updatedBy
        if (includeAppSpecificIds) {
            map["androidAppId"] = config.androidAppId.trim()
            map["adMobBannerUnitId"] = config.adMobBannerUnitId.trim()
            map["adMobInterstitialUnitId"] = config.adMobInterstitialUnitId.trim()
            map["adMobRewardedUnitId"] = config.adMobRewardedUnitId.trim()
            map["adMobNativeUnitId"] = config.adMobNativeUnitId.trim()
            map["adMobAppOpenUnitId"] = config.adMobAppOpenUnitId.trim()
        }
        return map
    }

    fun mapToConfig(
        data: Map<String, Any?>,
        baseConfig: AdManagementConfig,
        applyAppSpecificIds: Boolean
    ): AdManagementConfig {
        val placementsMap = baseConfig.enabledPlacements.toMutableMap()
        val rawPlacements = data["enabledPlacementsJson"] as? String
        if (!rawPlacements.isNullOrBlank()) {
            try {
                val obj = JSONObject(rawPlacements)
                AdPlacement.entries.forEach { placement ->
                    if (obj.has(placement.key)) {
                        placementsMap[placement.key] = obj.optBoolean(placement.key, true)
                    }
                }
            } catch (_: Throwable) {}
        }
        return baseConfig.copy(
            adProvider = (data["adProvider"] as? String) ?: baseConfig.adProvider,
            isAdsGloballyEnabledForFreeUsers = (data["isAdsGloballyEnabledForFreeUsers"] as? Boolean)
                ?: baseConfig.isAdsGloballyEnabledForFreeUsers,
            isAdMobEnabled = (data["isAdMobEnabled"] as? Boolean) ?: baseConfig.isAdMobEnabled,
            isThirdPartyAdsEnabled = (data["isThirdPartyAdsEnabled"] as? Boolean)
                ?: baseConfig.isThirdPartyAdsEnabled,
            bonusXpAmount = (data["bonusXpAmount"] as? Number)?.toInt() ?: baseConfig.bonusXpAmount,
            isMetaAudienceNetworkEnabled = (data["isMetaAudienceNetworkEnabled"] as? Boolean)
                ?: baseConfig.isMetaAudienceNetworkEnabled,
            isAppLovinEnabled = (data["isAppLovinEnabled"] as? Boolean) ?: baseConfig.isAppLovinEnabled,
            isUnityAdsEnabled = (data["isUnityAdsEnabled"] as? Boolean) ?: baseConfig.isUnityAdsEnabled,
            isInMobiEnabled = (data["isInMobiEnabled"] as? Boolean) ?: baseConfig.isInMobiEnabled,
            isMintegralEnabled = (data["isMintegralEnabled"] as? Boolean) ?: baseConfig.isMintegralEnabled,
            isPangleEnabled = (data["isPangleEnabled"] as? Boolean) ?: baseConfig.isPangleEnabled,
            isIronSourceEnabled = (data["isIronSourceEnabled"] as? Boolean) ?: baseConfig.isIronSourceEnabled,
            isLiftoffEnabled = (data["isLiftoffEnabled"] as? Boolean) ?: baseConfig.isLiftoffEnabled,
            isDtExchangeEnabled = (data["isDtExchangeEnabled"] as? Boolean) ?: baseConfig.isDtExchangeEnabled,
            isChartboostEnabled = (data["isChartboostEnabled"] as? Boolean) ?: baseConfig.isChartboostEnabled,
            isBannerAdsEnabled = (data["isBannerAdsEnabled"] as? Boolean) ?: baseConfig.isBannerAdsEnabled,
            isInterstitialAdsEnabled = (data["isInterstitialAdsEnabled"] as? Boolean) ?: baseConfig.isInterstitialAdsEnabled,
            isRewardedAdsEnabled = (data["isRewardedAdsEnabled"] as? Boolean) ?: baseConfig.isRewardedAdsEnabled,
            isNativeAdsEnabled = (data["isNativeAdsEnabled"] as? Boolean) ?: baseConfig.isNativeAdsEnabled,
            isAppOpenAdsEnabled = (data["isAppOpenAdsEnabled"] as? Boolean) ?: baseConfig.isAppOpenAdsEnabled,
            enabledPlacements = placementsMap,
            minInterstitialIntervalSeconds = ((data["minInterstitialIntervalSeconds"] as? Number)?.toInt()
                ?: baseConfig.minInterstitialIntervalSeconds).coerceIn(30, 3600),
            maxAdsPerSession = ((data["maxAdsPerSession"] as? Number)?.toInt()
                ?: baseConfig.maxAdsPerSession).coerceIn(1, 200),
            maxAdsPerDay = ((data["maxAdsPerDay"] as? Number)?.toInt()
                ?: baseConfig.maxAdsPerDay).coerceIn(1, 500),
            appOpenMinIntervalSeconds = ((data["appOpenMinIntervalSeconds"] as? Number)?.toInt()
                ?: baseConfig.appOpenMinIntervalSeconds).coerceIn(60, 86400),
            bannerRefreshIntervalSeconds = ((data["bannerRefreshIntervalSeconds"] as? Number)?.toInt()
                ?: baseConfig.bannerRefreshIntervalSeconds).coerceIn(30, 600),
            consentRequired = (data["consentRequired"] as? Boolean) ?: baseConfig.consentRequired,
            personalizedAdsConsentGranted = (data["personalizedAdsConsentGranted"] as? Boolean)
                ?: baseConfig.personalizedAdsConsentGranted,
            androidAppId = if (applyAppSpecificIds) {
                (data["androidAppId"] as? String)?.trim().orEmpty().ifBlank { baseConfig.androidAppId }
            } else baseConfig.androidAppId,
            adMobBannerUnitId = if (applyAppSpecificIds) {
                (data["adMobBannerUnitId"] as? String)?.trim() ?: baseConfig.adMobBannerUnitId
            } else baseConfig.adMobBannerUnitId,
            adMobInterstitialUnitId = if (applyAppSpecificIds) {
                (data["adMobInterstitialUnitId"] as? String)?.trim() ?: baseConfig.adMobInterstitialUnitId
            } else baseConfig.adMobInterstitialUnitId,
            adMobRewardedUnitId = if (applyAppSpecificIds) {
                (data["adMobRewardedUnitId"] as? String)?.trim() ?: baseConfig.adMobRewardedUnitId
            } else baseConfig.adMobRewardedUnitId,
            adMobNativeUnitId = if (applyAppSpecificIds) {
                (data["adMobNativeUnitId"] as? String)?.trim() ?: baseConfig.adMobNativeUnitId
            } else baseConfig.adMobNativeUnitId,
            adMobAppOpenUnitId = if (applyAppSpecificIds) {
                (data["adMobAppOpenUnitId"] as? String)?.trim() ?: baseConfig.adMobAppOpenUnitId
            } else baseConfig.adMobAppOpenUnitId
        )
    }

    suspend fun fetchGlobalConfig(
        firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    ): Result<AdManagementConfig?> = runCatching {
        val snap = firestore.collection(COLLECTION).document(GLOBAL_DOC_ID).get().await()
        if (!snap.exists()) return@runCatching null
        val data = snap.data ?: return@runCatching null
        mapToConfig(data, AdManagementConfig(), applyAppSpecificIds = false)
    }.onFailure { Log.w(TAG, "fetchGlobalConfig note: ${it.message}") }

    suspend fun saveGlobalConfig(
        config: AdManagementConfig,
        updatedBy: String,
        firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    ): Result<Unit> = runCatching {
        val payload = configToMap(
            config = config,
            scope = "GLOBAL",
            useCustomOverride = false,
            includeAppSpecificIds = false,
            updatedBy = updatedBy
        )
        firestore.collection(COLLECTION).document(GLOBAL_DOC_ID)
            .set(payload, SetOptions.merge()).await()
        Unit
    }.onFailure { Log.w(TAG, "saveGlobalConfig failed: ${it.message}") }

    suspend fun fetchAppOverrideConfig(
        appId: String,
        fallbackBase: AdManagementConfig,
        firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    ): Result<Pair<Boolean, AdManagementConfig>?> = runCatching {
        val snap = firestore.collection(COLLECTION).document(appDocId(appId)).get().await()
        if (!snap.exists()) return@runCatching null
        val data = snap.data ?: return@runCatching null
        val useOverride = (data["useCustomOverride"] as? Boolean) ?: true
        val parsed = mapToConfig(data, fallbackBase, applyAppSpecificIds = true)
            .copy(targetAppScope = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId })
        useOverride to parsed
    }.onFailure { Log.w(TAG, "fetchAppOverrideConfig($appId) note: ${it.message}") }

    suspend fun saveAppOverrideConfig(
        appId: String,
        config: AdManagementConfig,
        useCustomOverride: Boolean,
        updatedBy: String,
        firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    ): Result<Unit> = runCatching {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        val payload = configToMap(
            config = config.copy(targetAppScope = cleanAppId),
            scope = cleanAppId,
            useCustomOverride = useCustomOverride,
            includeAppSpecificIds = true,
            updatedBy = updatedBy
        )
        firestore.collection(COLLECTION).document(appDocId(cleanAppId))
            .set(payload, SetOptions.merge()).await()
        Unit
    }.onFailure { Log.w(TAG, "saveAppOverrideConfig($appId) failed: ${it.message}") }

    suspend fun deleteAppOverrideConfig(
        appId: String,
        firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    ): Result<Unit> = runCatching {
        firestore.collection(COLLECTION).document(appDocId(appId)).delete().await()
        Unit
    }.onFailure { Log.w(TAG, "deleteAppOverrideConfig($appId) failed: ${it.message}") }
}
