package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.UserEntitlementEntity
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Supported Advertising Formats across the application.
 */
enum class AdFormat {
    BANNER,
    INTERSTITIAL,
    REWARDED,
    NATIVE,
    APP_OPEN
}

/**
 * Supported Advertising Placement Locations across screens.
 */
enum class AdPlacement(val key: String, val displayName: String) {
    HOME_BANNER("home_banner", "Home Screen Banner"),
    HOME_NATIVE("home_native", "Home Screen Native Card"),
    SYLLABUS_BANNER("syllabus_banner", "Syllabus & Units Banner"),
    TOPICS_BANNER("topics_banner", "Topics & Sets Banner"),
    SUBTOPICS_BANNER("subtopics_banner", "Subtopics Banner"),
    CURRENT_AFFAIRS_BANNER("current_affairs_banner", "Current Affairs Banner"),
    PRACTICE_BANNER("practice_banner", "Practice Arena Banner"),
    PRACTICE_NATIVE("practice_native", "Practice Arena Native Card"),
    RESULT_INTERSTITIAL("result_interstitial", "Test Result Interstitial"),
    RESULT_BANNER("result_banner", "Result Screen Banner"),
    MOCK_TEST_NATIVE("mock_test_native", "Mock Test Native Card"),
    DAILY_REWARDED("daily_rewarded", "Rewarded Study Bonus Ad"),
    APP_OPEN_LAUNCH("app_open_launch", "App Open Launch Ad")
}

/**
 * Real-time Subscription Verification & Ad Eligibility State.
 */
enum class AdSubscriptionStatus {
    VERIFYING,
    PREMIUM_AD_FREE,
    FREE_ADS_ENABLED
}

/**
 * Admin-configurable Ad Provider, Format, Placement, Unit IDs & Frequency Configuration.
 */
data class AdManagementConfig(
    val adProvider: String = if (AdMobConfigProvider.shouldAutoEnableConfiguredProductionAds()) "ADMOB" else "DISABLED", // "DISABLED", "ADMOB", "MEDIATION"
    val isAdsGloballyEnabledForFreeUsers: Boolean = AdMobConfigProvider.shouldAutoEnableConfiguredProductionAds(),
    val isAdMobEnabled: Boolean = AdMobConfigProvider.shouldAutoEnableConfiguredProductionAds(),
    val isThirdPartyAdsEnabled: Boolean = false,
    val androidAppId: String = AdMobConfigProvider.buildDefaultAppId(),
    val isTestMode: Boolean = AdMobConfigProvider.isDebugBuild(),
    val bonusXpAmount: Int = 50,
    
    // Mediation Networks Switches
    val isMetaAudienceNetworkEnabled: Boolean = false,
    val isAppLovinEnabled: Boolean = false,
    val isUnityAdsEnabled: Boolean = false,
    val isInMobiEnabled: Boolean = false,
    val isMintegralEnabled: Boolean = false,
    val isPangleEnabled: Boolean = false,
    val isIronSourceEnabled: Boolean = false,
    val isLiftoffEnabled: Boolean = false,
    val isDtExchangeEnabled: Boolean = false,
    val isChartboostEnabled: Boolean = false,

    // Formats Switches
    val isBannerAdsEnabled: Boolean = true,
    val isInterstitialAdsEnabled: Boolean = true,
    val isRewardedAdsEnabled: Boolean = true,
    val isNativeAdsEnabled: Boolean = true,
    val isAppOpenAdsEnabled: Boolean = true,

    // App Scope Selection
    val targetAppScope: String = "ALL",

    // Placement Toggles Map
    val enabledPlacements: Map<String, Boolean> = AdPlacement.entries.associate { it.key to true },

    // Ad Unit IDs (debug build gets Google demo IDs via BuildConfig; release gets verified app-specific IDs or "")
    val adMobBannerUnitId: String = AdMobConfigProvider.buildDefaultUnitId(AdFormat.BANNER),
    val adMobInterstitialUnitId: String = AdMobConfigProvider.buildDefaultUnitId(AdFormat.INTERSTITIAL),
    val adMobRewardedUnitId: String = AdMobConfigProvider.buildDefaultUnitId(AdFormat.REWARDED),
    val adMobNativeUnitId: String = AdMobConfigProvider.buildDefaultUnitId(AdFormat.NATIVE),
    val adMobAppOpenUnitId: String = AdMobConfigProvider.buildDefaultUnitId(AdFormat.APP_OPEN),

    // Frequency & Capping Controls
    val minInterstitialIntervalSeconds: Int = 180,
    val maxAdsPerSession: Int = 10,
    val maxAdsPerDay: Int = 20,
    val appOpenMinIntervalSeconds: Int = 300,
    val bannerRefreshIntervalSeconds: Int = 60,

    // Privacy & Compliance
    val consentRequired: Boolean = true,
    val personalizedAdsConsentGranted: Boolean = true
)

/**
 * Active Ad Instance tracking for loaded/preloaded ads across formats.
 */
data class LoadedAdState(
    val format: AdFormat,
    val placement: AdPlacement,
    val adUnitId: String,
    val networkName: String = "Google AdMob",
    val loadedAtTimestamp: Long = System.currentTimeMillis(),
    val isLoaded: Boolean = true
)

/**
 * Centralized Subscription-Based Ad Manager.
 */
object SubscriptionAdManager {
    private const val TAG = "SubscriptionAdManager"
    private const val PREFS_NAME = "subscription_ad_manager_prefs"
    private const val KEY_AD_CONFIG_JSON = "ad_management_config_json"
    private const val KEY_GLOBAL_AD_CONFIG_JSON = "global_ad_management_config_json"
    private const val KEY_DAILY_DATE = "daily_ads_date_key"
    private const val KEY_DAILY_COUNT = "daily_ads_shown_count"
    private const val APP_OPEN_MAX_AGE_MS = 4L * 60L * 60L * 1000L

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var entitlementObserverJob: Job? = null
    private var expiryWatcherJob: Job? = null

    // Default to VERIFYING so ads NEVER flash before subscription verification completes
    private val _subscriptionStatus = MutableStateFlow(AdSubscriptionStatus.VERIFYING)
    val subscriptionStatus: StateFlow<AdSubscriptionStatus> = _subscriptionStatus.asStateFlow()

    private val _globalAdConfig = MutableStateFlow(AdManagementConfig())
    val globalAdConfig: StateFlow<AdManagementConfig> = _globalAdConfig.asStateFlow()

    private val _appAdConfigs = MutableStateFlow<Map<String, AdManagementConfig>>(emptyMap())
    val appAdConfigs: StateFlow<Map<String, AdManagementConfig>> = _appAdConfigs.asStateFlow()

    private val _adConfig = MutableStateFlow(AdManagementConfig())
    val adConfig: StateFlow<AdManagementConfig> = _adConfig.asStateFlow()

    // Reactive boolean flow for Compose UI components: true ONLY when verified FREE and ads are configured & enabled
    private val _shouldShowAds = MutableStateFlow(false)
    val shouldShowAds: StateFlow<Boolean> = _shouldShowAds.asStateFlow()

    // Real Google Mobile Ads RewardedAd, InterstitialAd & AppOpenAd instances and ready states
    @Volatile
    private var loadedRewardedAd: RewardedAd? = null

    private val _isRewardedAdReady = MutableStateFlow(false)
    val isRewardedAdReady: StateFlow<Boolean> = _isRewardedAdReady.asStateFlow()

    @Volatile
    private var loadedInterstitialAd: InterstitialAd? = null

    private val _isInterstitialAdReady = MutableStateFlow(false)
    val isInterstitialAdReady: StateFlow<Boolean> = _isInterstitialAdReady.asStateFlow()

    @Volatile
    private var loadedAppOpenAd: AppOpenAd? = null

    @Volatile
    private var loadedAppOpenTimestamp: Long = 0L

    private val _isAppOpenAdReady = MutableStateFlow(false)
    val isAppOpenAdReady: StateFlow<Boolean> = _isAppOpenAdReady.asStateFlow()

    private var isShowingAppOpenAd = false

    // Tracks currently loaded ad instances per placement
    private val _loadedAds = MutableStateFlow<Map<String, LoadedAdState>>(emptyMap())
    val loadedAds: StateFlow<Map<String, LoadedAdState>> = _loadedAds.asStateFlow()

    // Audit counters
    private val _adLoadRequestsCount = MutableStateFlow(0)
    val adLoadRequestsCount: StateFlow<Int> = _adLoadRequestsCount.asStateFlow()

    private val _blockedPremiumAdRequestsCount = MutableStateFlow(0)
    val blockedPremiumAdRequestsCount: StateFlow<Int> = _blockedPremiumAdRequestsCount.asStateFlow()

    // Revenue Analytics Flows (strictly fed by real AdMob callbacks — zero fake revenue)
    private val _totalImpressions = MutableStateFlow(0)
    val totalImpressions: StateFlow<Int> = _totalImpressions.asStateFlow()

    private val _totalClicks = MutableStateFlow(0)
    val totalClicks: StateFlow<Int> = _totalClicks.asStateFlow()

    private val _totalRevenueMicros = MutableStateFlow(0L)
    val totalRevenueMicros: StateFlow<Long> = _totalRevenueMicros.asStateFlow()

    private val _estimatedTotalRevenue = MutableStateFlow(0.0)
    val estimatedTotalRevenue: StateFlow<Double> = _estimatedTotalRevenue.asStateFlow()

    private val _revenueByFormat = MutableStateFlow<Map<String, Double>>(emptyMap())
    val revenueByFormat: StateFlow<Map<String, Double>> = _revenueByFormat.asStateFlow()

    private val _revenueByNetwork = MutableStateFlow<Map<String, Double>>(emptyMap())
    val revenueByNetwork: StateFlow<Map<String, Double>> = _revenueByNetwork.asStateFlow()

    private val _revenueByApp = MutableStateFlow<Map<String, Double>>(emptyMap())
    val revenueByApp: StateFlow<Map<String, Double>> = _revenueByApp.asStateFlow()

    private val _analyticsSnapshot = MutableStateFlow(AdAnalyticsSnapshot())
    val analyticsSnapshot: StateFlow<AdAnalyticsSnapshot> = _analyticsSnapshot.asStateFlow()

    // Frequency Tracking Timestamps & Counters
    @Volatile private var lastInterstitialShowTimestamp: Long = 0L
    @Volatile private var lastAppOpenShowTimestamp: Long = 0L
    @Volatile private var currentDailyDateKey: String = todayDateKey()

    private val _sessionAdsShownCount = MutableStateFlow(0)
    val sessionAdsShownCount: StateFlow<Int> = _sessionAdsShownCount.asStateFlow()

    private val _dailyAdsShownCount = MutableStateFlow(0)
    val dailyAdsShownCount: StateFlow<Int> = _dailyAdsShownCount.asStateFlow()
    private val claimedRewardIds = ConcurrentHashMap.newKeySet<String>()

    private fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))

    private fun syncDailyCapRollover(context: Context? = appContext, nowMillis: Long = System.currentTimeMillis()) {
        val today = todayDateKey(nowMillis)
        if (currentDailyDateKey != today) {
            currentDailyDateKey = today
            _dailyAdsShownCount.value = 0
            context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putString(KEY_DAILY_DATE, today)
                ?.putInt(KEY_DAILY_COUNT, 0)
                ?.apply()
        }
    }

    private fun loadPersistedDailyCap(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_DAILY_DATE, "").orEmpty()
        val today = todayDateKey()
        if (savedDate == today) {
            currentDailyDateKey = today
            _dailyAdsShownCount.value = prefs.getInt(KEY_DAILY_COUNT, 0).coerceAtLeast(0)
        } else {
            currentDailyDateKey = today
            _dailyAdsShownCount.value = 0
            prefs.edit().putString(KEY_DAILY_DATE, today).putInt(KEY_DAILY_COUNT, 0).apply()
        }
    }

    private fun persistDailyCap(context: Context?) {
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_DAILY_DATE, currentDailyDateKey)
            ?.putInt(KEY_DAILY_COUNT, _dailyAdsShownCount.value)
            ?.apply()
    }

    fun resetFrequencyCounters(context: Context? = appContext) {
        lastInterstitialShowTimestamp = 0L
        lastAppOpenShowTimestamp = 0L
        _sessionAdsShownCount.value = 0
        currentDailyDateKey = todayDateKey()
        _dailyAdsShownCount.value = 0
        persistDailyCap(context ?: appContext)
    }

    @Volatile private var appContext: Context? = null
    @Volatile private var customEntitlementDao: com.example.db.UserEntitlementDao? = null
    @Volatile private var currentVerifiedEntitlement: UserEntitlementEntity? = null

    private fun safeLogD(msg: String) { try { Log.d(TAG, msg) } catch (_: Throwable) {} }
    private fun safeLogI(msg: String) { try { Log.i(TAG, msg) } catch (_: Throwable) {} }
    private fun safeLogW(msg: String) { try { Log.w(TAG, msg) } catch (_: Throwable) {} }

    fun setEntitlementDaoForTesting(dao: com.example.db.UserEntitlementDao?) {
        customEntitlementDao = dao
    }

    /**
     * Initializes the centralized SubscriptionAdManager and loads per-app Admin settings.
     */
    fun initialize(context: Context, appId: String = SampleData.currentActiveAppId.value) {
        val ctx = context.applicationContext
        appContext = ctx
        loadPersistedDailyCap(ctx)
        loadPersistedGlobalAdConfig(ctx)
        loadPersistedAdConfig(ctx, appId)

        _subscriptionStatus.value = AdSubscriptionStatus.VERIFYING
        _shouldShowAds.value = false

        startRealTimeEntitlementObservation(ctx, appId)

        // Best-effort remote config refresh from Firestore global_admin_configs (never blocks startup)
        managerScope.launch {
            syncConfigsFromFirestore(appId, ctx)
        }
    }

    suspend fun syncConfigsFromFirestore(
        appId: String = SampleData.currentActiveAppId.value,
        context: Context? = appContext
    ) {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        val ctx = context?.applicationContext ?: appContext
        AdMonetizationConfigRepository.fetchGlobalConfig().getOrNull()?.let { globalCfg ->
            _globalAdConfig.value = globalCfg
            if (ctx != null) persistGlobalAdConfig(ctx, globalCfg)
            if (!_appAdConfigs.value.containsKey(normalizedAppId)) {
                _adConfig.value = applyBuildScopedIds(globalCfg)
                recalculateShouldShowAds()
            }
        }
        val baseForApp = _globalAdConfig.value
        AdMonetizationConfigRepository.fetchAppOverrideConfig(normalizedAppId, baseForApp)
            .getOrNull()
            ?.let { (useOverride, appCfg) ->
                if (useOverride) {
                    _appAdConfigs.update { it + (normalizedAppId to appCfg) }
                    if (ctx != null) persistAdConfig(ctx, appCfg, normalizedAppId)
                    if (TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value) == normalizedAppId) {
                        _adConfig.value = appCfg
                        recalculateShouldShowAds()
                    }
                } else {
                    _appAdConfigs.update { it - normalizedAppId }
                    if (TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value) == normalizedAppId) {
                        _adConfig.value = applyBuildScopedIds(_globalAdConfig.value)
                        recalculateShouldShowAds()
                    }
                }
            }
    }

    private fun applyBuildScopedIds(globalCfg: AdManagementConfig): AdManagementConfig =
        globalCfg.copy(
            androidAppId = AdMobConfigProvider.buildDefaultAppId(),
            adMobBannerUnitId = AdMobConfigProvider.buildDefaultUnitId(AdFormat.BANNER),
            adMobInterstitialUnitId = AdMobConfigProvider.buildDefaultUnitId(AdFormat.INTERSTITIAL),
            adMobRewardedUnitId = AdMobConfigProvider.buildDefaultUnitId(AdFormat.REWARDED),
            adMobNativeUnitId = AdMobConfigProvider.buildDefaultUnitId(AdFormat.NATIVE),
            adMobAppOpenUnitId = AdMobConfigProvider.buildDefaultUnitId(AdFormat.APP_OPEN)
        )

    fun hasCustomOverrideForApp(appId: String): Boolean {
        val clean = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        return _appAdConfigs.value.containsKey(clean)
    }

    fun getConfigForApp(appId: String): AdManagementConfig {
        val clean = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        return _appAdConfigs.value[clean] ?: applyBuildScopedIds(_globalAdConfig.value)
    }

    /**
     * Evaluates subscription entitlement from Room DB and verified user profile.
     */
    suspend fun refreshSubscriptionEligibility(
        context: Context? = appContext,
        appId: String = SampleData.currentActiveAppId.value,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): AdSubscriptionStatus = withContext(Dispatchers.IO) {
        val ctx = context?.applicationContext ?: appContext
        val identity = TenantAuthManager.currentAccountIdentity(appId, ctx)
        val dao = customEntitlementDao ?: if (ctx != null) {
            try { AppDatabase.getDatabase(ctx).userEntitlementDao() } catch (_: Throwable) { null }
        } else null

        val dbEntitlement = if (dao != null && identity != null) {
            try {
                dao.getScopedActiveEntitlementDirect(
                    firebaseProjectId = identity.firebaseProjectId,
                    firebaseAuthTenantId = identity.firebaseAuthTenantId,
                    appId = identity.appId,
                    userId = identity.uid,
                    currentTime = currentTimeMillis
                )
            } catch (e: Throwable) {
                safeLogW("Room entitlement lookup note: ${e.message}")
                null
            }
        } else null

        val profile = SampleData.userProfileState.value
        val hasValidProfileSubscription = identity != null &&
            SampleData.isUserPremium() &&
            profile.firebaseUid == identity.uid &&
            profile.firebaseAuthTenantId == identity.firebaseAuthTenantId &&
            profile.firebaseProjectId == identity.firebaseProjectId &&
            TenantAuthManager.normalizeInternalAppId(profile.targetAppId) == identity.appId &&
            profile.isLoggedIn &&
            profile.isProSubscribed &&
            !profile.isSubscriptionCancelled &&
            profile.expiresAt > currentTimeMillis &&
            profile.proPlanName.isNotBlank()

        val isVerifiedPremium = (dbEntitlement?.isVerified == true) || hasValidProfileSubscription
        currentVerifiedEntitlement = dbEntitlement

        if (isVerifiedPremium) {
            transitionToPremiumAdFree(
                expiryMillis = dbEntitlement?.expiryTimestamp ?: profile.expiresAt,
                currentTimeMillis = currentTimeMillis
            )
            AdSubscriptionStatus.PREMIUM_AD_FREE
        } else {
            transitionToFreeAdsEnabled()
            AdSubscriptionStatus.FREE_ADS_ENABLED
        }
    }

    private fun transitionToPremiumAdFree(expiryMillis: Long, currentTimeMillis: Long = System.currentTimeMillis()) {
        _subscriptionStatus.value = AdSubscriptionStatus.PREMIUM_AD_FREE
        _shouldShowAds.value = false
        destroyAllLoadedAds()

        expiryWatcherJob?.cancel()
        val remainingMs = expiryMillis - currentTimeMillis
        if (remainingMs > 0L && remainingMs < 30L * 24 * 3600 * 1000L) {
            expiryWatcherJob = managerScope.launch {
                delay(remainingMs + 50L)
                refreshSubscriptionEligibility()
            }
        }
    }

    private fun transitionToFreeAdsEnabled() {
        expiryWatcherJob?.cancel()
        _subscriptionStatus.value = AdSubscriptionStatus.FREE_ADS_ENABLED
        recalculateShouldShowAds()
    }

    fun effectiveAppId(): String = AdMobConfigProvider.resolveEffectiveAppId(
        configuredOverride = _adConfig.value.androidAppId
    )

    fun effectiveUnitIdFor(format: AdFormat): String {
        val cfg = _adConfig.value
        val configured = when (format) {
            AdFormat.BANNER -> cfg.adMobBannerUnitId
            AdFormat.INTERSTITIAL -> cfg.adMobInterstitialUnitId
            AdFormat.REWARDED -> cfg.adMobRewardedUnitId
            AdFormat.NATIVE -> cfg.adMobNativeUnitId
            AdFormat.APP_OPEN -> cfg.adMobAppOpenUnitId
        }
        return AdMobConfigProvider.resolveEffectiveUnitId(
            format = format,
            configuredUnitId = configured,
            effectiveAppId = effectiveAppId()
        )
    }

    fun canInitializeMobileAds(): Boolean = AdMobConfigProvider.canInitializeSdk(
        effectiveAppId = effectiveAppId()
    )

    private fun recalculateShouldShowAds() {
        val status = _subscriptionStatus.value
        val cfg = _adConfig.value
        val isProviderActive = cfg.adProvider != "DISABLED" && (cfg.isAdMobEnabled || cfg.isThirdPartyAdsEnabled)
        val hasValidAdMobApp = canInitializeMobileAds()
        _shouldShowAds.value = (status == AdSubscriptionStatus.FREE_ADS_ENABLED) &&
            cfg.isAdsGloballyEnabledForFreeUsers &&
            isProviderActive &&
            hasValidAdMobApp
    }

    private fun startRealTimeEntitlementObservation(context: Context, appId: String) {
        entitlementObserverJob?.cancel()
        entitlementObserverJob = managerScope.launch {
            try {
                refreshSubscriptionEligibility(context, appId)
                val identity = TenantAuthManager.currentAccountIdentity(appId, context)
                    ?: return@launch
                val db = AppDatabase.getDatabase(context)
                db.userEntitlementDao().getScopedActiveEntitlementFlow(
                    firebaseProjectId = identity.firebaseProjectId,
                    firebaseAuthTenantId = identity.firebaseAuthTenantId,
                    appId = identity.appId,
                    userId = identity.uid
                ).collect {
                    refreshSubscriptionEligibility(context, SampleData.currentActiveAppId.value)
                }
            } catch (e: Exception) {
                safeLogW("Entitlement flow observation note: ${e.message}")
                refreshSubscriptionEligibility(context, appId)
            }
        }
    }

    fun onSubscriptionVerifiedAndActivated(expiryTimestamp: Long = System.currentTimeMillis() + 86400_000L) {
        if (!SampleData.isUserPremium()) {
            appContext?.let { context ->
                managerScope.launch {
                    refreshSubscriptionEligibility(context, SampleData.currentActiveAppId.value)
                }
            }
            return
        }
        transitionToPremiumAdFree(expiryTimestamp)
        appContext?.let { ctx ->
            managerScope.launch {
                refreshSubscriptionEligibility(ctx, SampleData.currentActiveAppId.value)
            }
        }
    }

    fun onUserSessionChanged(context: Context? = appContext) {
        _subscriptionStatus.value = AdSubscriptionStatus.VERIFYING
        _shouldShowAds.value = false
        currentVerifiedEntitlement = null
        destroyAllLoadedAds()
        val ctx = context?.applicationContext ?: appContext
        managerScope.launch {
            refreshSubscriptionEligibility(ctx, SampleData.currentActiveAppId.value)
        }
    }

    fun onSubscriptionExpiredOrRevoked(context: Context? = appContext) {
        currentVerifiedEntitlement = null
        val ctx = context?.applicationContext ?: appContext
        managerScope.launch {
            refreshSubscriptionEligibility(ctx, SampleData.currentActiveAppId.value)
        }
    }

    fun canShowInterstitialNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!canLoadOrShowAd(AdFormat.INTERSTITIAL, AdPlacement.RESULT_INTERSTITIAL, nowMillis)) return false
        val cfg = _adConfig.value
        val intervalMs = cfg.minInterstitialIntervalSeconds.coerceAtLeast(0) * 1000L
        if (intervalMs > 0L && lastInterstitialShowTimestamp > 0 && (nowMillis - lastInterstitialShowTimestamp) < intervalMs) {
            return false
        }
        return true
    }

    fun canShowAppOpenNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (isShowingAppOpenAd) return false
        if (!canLoadOrShowAd(AdFormat.APP_OPEN, AdPlacement.APP_OPEN_LAUNCH, nowMillis)) return false
        val cfg = _adConfig.value
        val intervalMs = cfg.appOpenMinIntervalSeconds.coerceAtLeast(0) * 1000L
        if (intervalMs > 0L && lastAppOpenShowTimestamp > 0 && (nowMillis - lastAppOpenShowTimestamp) < intervalMs) {
            return false
        }
        return true
    }

    private fun isAppOpenAdFresh(nowMillis: Long = System.currentTimeMillis()): Boolean =
        loadedAppOpenAd != null &&
            loadedAppOpenTimestamp > 0L &&
            (nowMillis - loadedAppOpenTimestamp) < APP_OPEN_MAX_AGE_MS

    fun destroyAllLoadedAds() {
        loadedRewardedAd = null
        _isRewardedAdReady.value = false
        loadedInterstitialAd = null
        _isInterstitialAdReady.value = false
        loadedAppOpenAd = null
        loadedAppOpenTimestamp = 0L
        _isAppOpenAdReady.value = false
        if (_loadedAds.value.isNotEmpty()) {
            safeLogI("Destroying all active/preloaded ad instances for Premium Ad-Free enforcement.")
            _loadedAds.value = emptyMap()
        }
    }

    /**
     * Checks if a specific AdFormat and AdPlacement is eligible to load or show right now,
     * enforcing VIP Ad-Free status, provider/format/placement toggles, and session/daily caps.
     */
    fun canLoadOrShowAd(
        format: AdFormat,
        placement: AdPlacement? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (_subscriptionStatus.value != AdSubscriptionStatus.FREE_ADS_ENABLED) {
            return false
        }
        if (SampleData.isUserPremium()) {
            transitionToPremiumAdFree(SampleData.userProfileState.value.expiresAt, nowMillis)
            return false
        }

        syncDailyCapRollover(appContext, nowMillis)

        val cfg = _adConfig.value
        if (cfg.adProvider == "DISABLED") return false
        if (!cfg.isAdsGloballyEnabledForFreeUsers) return false
        if (!cfg.isAdMobEnabled && !cfg.isThirdPartyAdsEnabled) return false
        if (!canInitializeMobileAds()) return false

        val unitId = effectiveUnitIdFor(format)
        if (unitId.isBlank()) return false

        val formatAllowed = when (format) {
            AdFormat.BANNER -> cfg.isBannerAdsEnabled
            AdFormat.INTERSTITIAL -> cfg.isInterstitialAdsEnabled
            AdFormat.REWARDED -> cfg.isRewardedAdsEnabled
            AdFormat.NATIVE -> cfg.isNativeAdsEnabled
            AdFormat.APP_OPEN -> cfg.isAppOpenAdsEnabled
        }
        if (!formatAllowed) return false

        if (placement != null) {
            val placementAllowed = cfg.enabledPlacements[placement.key] ?: true
            if (!placementAllowed) return false
        }

        // Enforce configurable session and daily caps (rewarded ads are user-initiated, still honor hard daily cap)
        if (format != AdFormat.REWARDED && cfg.maxAdsPerSession > 0 && _sessionAdsShownCount.value >= cfg.maxAdsPerSession) {
            return false
        }
        if (cfg.maxAdsPerDay > 0 && _dailyAdsShownCount.value >= cfg.maxAdsPerDay) {
            return false
        }

        return true
    }

    /**
     * Preloads a genuine Google Mobile Ads InterstitialAd instance into memory.
     */
    fun preloadInterstitialAd(
        context: Context,
        placement: AdPlacement = AdPlacement.RESULT_INTERSTITIAL,
        onLoaded: ((Boolean) -> Unit)? = null
    ) {
        if (!canLoadOrShowAd(AdFormat.INTERSTITIAL, placement)) {
            loadedInterstitialAd = null
            _isInterstitialAdReady.value = false
            onLoaded?.invoke(false)
            return
        }
        val unitId = effectiveUnitIdFor(AdFormat.INTERSTITIAL)
        if (unitId.isBlank()) {
            loadedInterstitialAd = null
            _isInterstitialAdReady.value = false
            onLoaded?.invoke(false)
            return
        }
        if (loadedInterstitialAd != null && _isInterstitialAdReady.value) {
            onLoaded?.invoke(true)
            return
        }

        AdMobConsentManager.ensureInitializedAndRun(context) { initialized ->
            if (!initialized || !canLoadOrShowAd(AdFormat.INTERSTITIAL, placement)) {
                loadedInterstitialAd = null
                _isInterstitialAdReady.value = false
                onLoaded?.invoke(false)
                return@ensureInitializedAndRun
            }
            try {
                val adRequest = AdMobConsentManager.buildAdRequest()
                InterstitialAd.load(
                    context,
                    unitId,
                    adRequest,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            ad.setOnPaidEventListener { adValue ->
                                recordPaidEvent(
                                    format = AdFormat.INTERSTITIAL,
                                    placement = placement,
                                    networkName = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob",
                                    valueMicros = adValue.valueMicros,
                                    currencyCode = adValue.currencyCode,
                                    precisionType = adValue.precisionType
                                )
                            }
                            loadedInterstitialAd = ad
                            _isInterstitialAdReady.value = true
                            safeLogI("InterstitialAd preloaded for format INTERSTITIAL")
                            onLoaded?.invoke(true)
                        }

                        override fun onAdFailedToLoad(adError: LoadAdError) {
                            loadedInterstitialAd = null
                            _isInterstitialAdReady.value = false
                            safeLogW("InterstitialAd failed to load: ${adError.message} (code ${adError.code})")
                            onLoaded?.invoke(false)
                        }
                    }
                )
            } catch (e: Exception) {
                loadedInterstitialAd = null
                _isInterstitialAdReady.value = false
                safeLogW("InterstitialAd load exception: ${e.message}")
                onLoaded?.invoke(false)
            }
        }
    }

    /**
     * Displays a preloaded genuine InterstitialAd when frequency caps allow.
     */
    fun showInterstitialAd(
        activity: Activity,
        placement: AdPlacement = AdPlacement.RESULT_INTERSTITIAL,
        onAdClosed: () -> Unit
    ) {
        val ad = loadedInterstitialAd
        if (ad == null || !_isInterstitialAdReady.value || !canShowInterstitialNow()) {
            onAdClosed()
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdImpression() {
                val source = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                recordAdImpression(AdFormat.INTERSTITIAL, placement, source)
            }

            override fun onAdClicked() {
                val source = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                recordAdClick(AdFormat.INTERSTITIAL, placement, source)
            }

            override fun onAdDismissedFullScreenContent() {
                loadedInterstitialAd = null
                _isInterstitialAdReady.value = false
                onAdClosed()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                safeLogW("InterstitialAd failed to show: ${adError.message} (code ${adError.code})")
                loadedInterstitialAd = null
                _isInterstitialAdReady.value = false
                onAdClosed()
            }
        }
        try {
            ad.show(activity)
        } catch (e: Exception) {
            safeLogW("Error showing InterstitialAd: ${e.message}")
            loadedInterstitialAd = null
            _isInterstitialAdReady.value = false
            onAdClosed()
        }
    }

    /**
     * Preloads a genuine Google Mobile Ads RewardedAd instance into memory.
     */
    fun preloadRewardedAd(context: Context) {
        if (!canLoadOrShowAd(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED)) {
            _isRewardedAdReady.value = false
            loadedRewardedAd = null
            return
        }

        val unitId = effectiveUnitIdFor(AdFormat.REWARDED)
        if (unitId.isBlank()) {
            _isRewardedAdReady.value = false
            return
        }

        if (loadedRewardedAd != null && _isRewardedAdReady.value) {
            return
        }

        AdMobConsentManager.ensureInitializedAndRun(context) { initialized ->
            if (!initialized || !canLoadOrShowAd(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED)) {
                loadedRewardedAd = null
                _isRewardedAdReady.value = false
                return@ensureInitializedAndRun
            }
            try {
                val adRequest = AdMobConsentManager.buildAdRequest()
                RewardedAd.load(
                    context,
                    unitId,
                    adRequest,
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            ad.setOnPaidEventListener { adValue ->
                                recordPaidEvent(
                                    format = AdFormat.REWARDED,
                                    placement = AdPlacement.DAILY_REWARDED,
                                    networkName = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob",
                                    valueMicros = adValue.valueMicros,
                                    currencyCode = adValue.currencyCode,
                                    precisionType = adValue.precisionType
                                )
                            }
                            loadedRewardedAd = ad
                            _isRewardedAdReady.value = true
                            safeLogI("Genuine Google Mobile Ads RewardedAd preloaded.")
                        }

                        override fun onAdFailedToLoad(adError: LoadAdError) {
                            loadedRewardedAd = null
                            _isRewardedAdReady.value = false
                            safeLogW("RewardedAd failed to load: ${adError.message} (code ${adError.code})")
                        }
                    }
                )
            } catch (e: Exception) {
                loadedRewardedAd = null
                _isRewardedAdReady.value = false
                safeLogW("RewardedAd load exception: ${e.message}")
            }
        }
    }

    /**
     * Displays a preloaded genuine RewardedAd and grants verified rewards upon official completion.
     */
    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: (amount: Int, type: String) -> Unit,
        onAdClosed: () -> Unit
    ) {
        val ad = loadedRewardedAd
        if (ad == null || !_isRewardedAdReady.value || !canLoadOrShowAd(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED)) {
            onAdClosed()
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdImpression() {
                val source = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                recordAdImpression(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED, source)
            }

            override fun onAdClicked() {
                val source = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                recordAdClick(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED, source)
            }

            override fun onAdDismissedFullScreenContent() {
                loadedRewardedAd = null
                _isRewardedAdReady.value = false
                onAdClosed()
                preloadRewardedAd(activity)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                safeLogW("RewardedAd failed to show: ${adError.message} (code ${adError.code})")
                loadedRewardedAd = null
                _isRewardedAdReady.value = false
                onAdClosed()
                preloadRewardedAd(activity)
            }
        }

        try {
            ad.show(activity) { _ ->
                val xpGrant = _adConfig.value.bonusXpAmount
                val claimId = "reward_${System.currentTimeMillis()}_BONUS_XP"
                grantVerifiedReward(
                    claimId = claimId,
                    rewardType = "BONUS_XP",
                    overrideAmount = xpGrant
                ) { amount, type ->
                    onRewardEarned(amount, type)
                }
            }
        } catch (e: Exception) {
            safeLogW("Error showing RewardedAd: ${e.message}")
            loadedRewardedAd = null
            _isRewardedAdReady.value = false
            onAdClosed()
            preloadRewardedAd(activity)
        }
    }

    /**
     * Verified Reward Callback Handler.
     */
    fun grantVerifiedReward(
        claimId: String,
        rewardType: String = "BONUS_XP",
        overrideAmount: Int? = null,
        onRewardGranted: (amount: Int, type: String) -> Unit
    ): Boolean {
        if (SampleData.isUserPremium()) {
            return false
        }

        if (claimedRewardIds.contains(claimId)) {
            safeLogW("Duplicate reward claim blocked for claimId: $claimId")
            return false
        }

        claimedRewardIds.add(claimId)
        val rewardAmount = overrideAmount ?: when (rewardType) {
            "BONUS_XP" -> _adConfig.value.bonusXpAmount
            "PRACTICE_HINT" -> 1
            "DAILY_BONUS_SET" -> 1
            else -> 25
        }

        appContext?.let { ctx ->
            managerScope.launch {
                try {
                    val db = AppDatabase.getDatabase(ctx)
                    db.xpTransactionDao().insertTransaction(
                        com.example.db.XPTransactionEntity(
                            id = "xp_${claimId}",
                            userId = TenantAuthManager.resolveScopedUserId(context = ctx),
                            source = "REWARDED_AD_$rewardType",
                            sourceId = claimId,
                            xp = rewardAmount,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                } catch (e: Exception) {
                    safeLogW("Note persisting reward transaction: ${e.message}")
                }
            }
        }

        safeLogI("Verified reward granted: $rewardAmount $rewardType (claimId: $claimId)")
        onRewardGranted(rewardAmount, rewardType)
        return true
    }

    /**
     * Preloads a genuine Google Mobile Ads AppOpenAd (valid for 4 hours per AdMob policy).
     */
    fun preloadAppOpenAd(
        context: Context,
        placement: AdPlacement = AdPlacement.APP_OPEN_LAUNCH,
        onLoaded: ((Boolean) -> Unit)? = null
    ) {
        if (!canLoadOrShowAd(AdFormat.APP_OPEN, placement)) {
            loadedAppOpenAd = null
            loadedAppOpenTimestamp = 0L
            _isAppOpenAdReady.value = false
            onLoaded?.invoke(false)
            return
        }
        val unitId = effectiveUnitIdFor(AdFormat.APP_OPEN)
        if (unitId.isBlank()) {
            onLoaded?.invoke(false)
            return
        }
        if (isAppOpenAdFresh()) {
            onLoaded?.invoke(true)
            return
        }
        AdMobConsentManager.ensureInitializedAndRun(context) { initialized ->
            if (!initialized || !canLoadOrShowAd(AdFormat.APP_OPEN, placement)) {
                loadedAppOpenAd = null
                loadedAppOpenTimestamp = 0L
                _isAppOpenAdReady.value = false
                onLoaded?.invoke(false)
                return@ensureInitializedAndRun
            }
            try {
                val adRequest = AdMobConsentManager.buildAdRequest()
                AppOpenAd.load(
                    context,
                    unitId,
                    adRequest,
                    object : AppOpenAd.AppOpenAdLoadCallback() {
                        override fun onAdLoaded(ad: AppOpenAd) {
                            ad.setOnPaidEventListener { adValue ->
                                recordPaidEvent(
                                    format = AdFormat.APP_OPEN,
                                    placement = placement,
                                    networkName = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob",
                                    valueMicros = adValue.valueMicros,
                                    currencyCode = adValue.currencyCode,
                                    precisionType = adValue.precisionType
                                )
                            }
                            loadedAppOpenAd = ad
                            loadedAppOpenTimestamp = System.currentTimeMillis()
                            _isAppOpenAdReady.value = true
                            safeLogI("AppOpenAd preloaded.")
                            onLoaded?.invoke(true)
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            loadedAppOpenAd = null
                            loadedAppOpenTimestamp = 0L
                            _isAppOpenAdReady.value = false
                            safeLogW("AppOpenAd failed to load: ${loadAdError.message} (code ${loadAdError.code})")
                            onLoaded?.invoke(false)
                        }
                    }
                )
            } catch (e: Exception) {
                loadedAppOpenAd = null
                loadedAppOpenTimestamp = 0L
                _isAppOpenAdReady.value = false
                safeLogW("AppOpenAd load exception: ${e.message}")
                onLoaded?.invoke(false)
            }
        }
    }

    /**
     * Displays a fresh AppOpenAd only when the user is confirmed Free and interval/session/daily caps allow.
     */
    fun showAppOpenAdIfEligible(
        activity: Activity,
        placement: AdPlacement = AdPlacement.APP_OPEN_LAUNCH,
        onDismissed: () -> Unit = {}
    ) {
        if (!canShowAppOpenNow() || !isAppOpenAdFresh()) {
            onDismissed()
            return
        }
        val ad = loadedAppOpenAd ?: run {
            onDismissed()
            return
        }
        isShowingAppOpenAd = true
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdImpression() {
                val source = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                recordAdImpression(AdFormat.APP_OPEN, placement, source)
            }

            override fun onAdClicked() {
                val source = ad.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                recordAdClick(AdFormat.APP_OPEN, placement, source)
            }

            override fun onAdDismissedFullScreenContent() {
                loadedAppOpenAd = null
                loadedAppOpenTimestamp = 0L
                _isAppOpenAdReady.value = false
                isShowingAppOpenAd = false
                onDismissed()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                safeLogW("AppOpenAd failed to show: ${adError.message} (code ${adError.code})")
                loadedAppOpenAd = null
                loadedAppOpenTimestamp = 0L
                _isAppOpenAdReady.value = false
                isShowingAppOpenAd = false
                onDismissed()
            }
        }
        try {
            ad.show(activity)
        } catch (e: Exception) {
            safeLogW("Error showing AppOpenAd: ${e.message}")
            loadedAppOpenAd = null
            loadedAppOpenTimestamp = 0L
            _isAppOpenAdReady.value = false
            isShowingAppOpenAd = false
            onDismissed()
        }
    }

    private fun updateAnalytics(
        format: AdFormat,
        networkName: String,
        appId: String,
        delta: AdMetricBucket
    ) {
        val fmtKey = format.name
        val netKey = networkName.ifBlank { "Google AdMob" }
        val appKey = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.ifBlank { "unknown" } }

        _analyticsSnapshot.update { current ->
            val nextOverall = current.overall + delta
            val nextByFormat = current.byFormat.toMutableMap().apply {
                put(fmtKey, (get(fmtKey) ?: AdMetricBucket()) + delta)
            }
            val nextByNetwork = current.byNetwork.toMutableMap().apply {
                put(netKey, (get(netKey) ?: AdMetricBucket()) + delta)
            }
            val nextByApp = current.byApp.toMutableMap().apply {
                put(appKey, (get(appKey) ?: AdMetricBucket()) + delta)
            }
            val nextAppFmtMap = current.byAppAndFormat.toMutableMap()
            val inner = (nextAppFmtMap[appKey] ?: emptyMap()).toMutableMap()
            inner[fmtKey] = (inner[fmtKey] ?: AdMetricBucket()) + delta
            nextAppFmtMap[appKey] = inner

            current.copy(
                overall = nextOverall,
                byFormat = nextByFormat,
                byNetwork = nextByNetwork,
                byApp = nextByApp,
                byAppAndFormat = nextAppFmtMap,
                lastUpdatedMs = System.currentTimeMillis()
            )
        }
        val snap = _analyticsSnapshot.value
        _totalImpressions.value = snap.overall.impressions.toInt()
        _totalClicks.value = snap.overall.clicks.toInt()
        _totalRevenueMicros.value = snap.overall.revenueMicros
        _estimatedTotalRevenue.value = snap.overall.revenueUsd
        _revenueByFormat.value = snap.byFormat.mapValues { it.value.revenueUsd }
        _revenueByNetwork.value = snap.byNetwork.mapValues { it.value.revenueUsd }
        _revenueByApp.value = snap.byApp.mapValues { it.value.revenueUsd }
    }

    /**
     * Records a genuine AdMob impression callback and advances frequency-capping counters.
     * Does NOT invent estimated revenue; revenue arrives exclusively via [recordPaidEvent].
     */
    fun recordAdImpression(
        format: AdFormat,
        placement: AdPlacement,
        networkName: String = "Google AdMob",
        appId: String = SampleData.currentActiveAppId.value,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        syncDailyCapRollover(appContext, nowMillis)
        if (format == AdFormat.INTERSTITIAL) {
            lastInterstitialShowTimestamp = nowMillis
        } else if (format == AdFormat.APP_OPEN) {
            lastAppOpenShowTimestamp = nowMillis
        }
        _sessionAdsShownCount.update { it + 1 }
        _dailyAdsShownCount.update { it + 1 }
        persistDailyCap(appContext)
        updateAnalytics(format, networkName, appId, AdMetricBucket(impressions = 1L))
    }

    fun recordAdClick(
        format: AdFormat,
        placement: AdPlacement,
        networkName: String = "Google AdMob",
        appId: String = SampleData.currentActiveAppId.value
    ) {
        updateAnalytics(format, networkName, appId, AdMetricBucket(clicks = 1L))
    }

    /**
     * Records a genuine Google Mobile Ads Impression-Level Revenue Data (ILRD) OnPaidEventListener event.
     */
    fun recordPaidEvent(
        format: AdFormat,
        placement: AdPlacement,
        networkName: String = "Google AdMob",
        valueMicros: Long,
        currencyCode: String = "USD",
        precisionType: Int = 0,
        appId: String = SampleData.currentActiveAppId.value
    ) {
        val safeMicros = valueMicros.coerceAtLeast(0L)
        updateAnalytics(
            format = format,
            networkName = networkName,
            appId = appId,
            delta = AdMetricBucket(
                revenueMicros = safeMicros,
                paidEventsCount = 1L,
                currencyCode = currencyCode.ifBlank { "USD" }
            )
        )
    }

    /**
     * Backward-compatible wrapper. Pass estRevenueUsd = 0.0 (default) to avoid fabricated estimates.
     */
    fun recordAdShown(
        format: AdFormat,
        placement: AdPlacement,
        networkName: String = "Google AdMob",
        estRevenueUsd: Double = 0.0,
        appId: String = SampleData.currentActiveAppId.value,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        recordAdImpression(format, placement, networkName, appId, nowMillis)
        if (estRevenueUsd > 0.0) {
            recordPaidEvent(
                format = format,
                placement = placement,
                networkName = networkName,
                valueMicros = (estRevenueUsd * 1_000_000.0).toLong(),
                currencyCode = "USD",
                appId = appId
            )
        }
    }

    fun updateGlobalAdConfig(
        newConfig: AdManagementConfig,
        context: Context? = appContext
    ) {
        val sanitized = newConfig.copy(targetAppScope = "GLOBAL")
        _globalAdConfig.value = sanitized
        val ctx = context?.applicationContext ?: appContext
        if (ctx != null) persistGlobalAdConfig(ctx, sanitized)

        val activeId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        if (!_appAdConfigs.value.containsKey(activeId)) {
            _adConfig.value = applyBuildScopedIds(sanitized)
            recalculateShouldShowAds()
            if (!sanitized.isAdsGloballyEnabledForFreeUsers || sanitized.adProvider == "DISABLED") {
                destroyAllLoadedAds()
            }
        }
    }

    fun updateAppAdConfig(
        appId: String,
        newConfig: AdManagementConfig,
        useCustomOverride: Boolean = true,
        context: Context? = appContext
    ) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        val ctx = context?.applicationContext ?: appContext
        val scoped = newConfig.copy(targetAppScope = cleanAppId)
        if (useCustomOverride) {
            _appAdConfigs.update { it + (cleanAppId to scoped) }
            if (ctx != null) persistAdConfig(ctx, scoped, cleanAppId)
        } else {
            _appAdConfigs.update { it - cleanAppId }
            if (ctx != null) clearPersistedAdConfig(ctx, cleanAppId)
        }

        val activeId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        if (cleanAppId == activeId) {
            _adConfig.value = if (useCustomOverride) scoped else applyBuildScopedIds(_globalAdConfig.value)
            recalculateShouldShowAds()
            if (!_adConfig.value.isAdsGloballyEnabledForFreeUsers || _adConfig.value.adProvider == "DISABLED") {
                destroyAllLoadedAds()
            }
        }
    }

    fun clearAppOverride(appId: String, context: Context? = appContext) {
        updateAppAdConfig(appId, _globalAdConfig.value, useCustomOverride = false, context = context)
    }

    fun updateAdConfig(newConfig: AdManagementConfig, context: Context? = appContext, appId: String = SampleData.currentActiveAppId.value) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        _appAdConfigs.update { it + (cleanAppId to newConfig.copy(targetAppScope = cleanAppId)) }
        _adConfig.value = newConfig
        recalculateShouldShowAds()

        if (!newConfig.isAdsGloballyEnabledForFreeUsers || newConfig.adProvider == "DISABLED") {
            destroyAllLoadedAds()
        }

        val ctx = context?.applicationContext ?: appContext
        if (ctx != null) {
            persistAdConfig(ctx, newConfig, cleanAppId)
        }
    }

    fun setPlacementEnabled(placement: AdPlacement, enabled: Boolean, context: Context? = appContext, appId: String = SampleData.currentActiveAppId.value) {
        val current = _adConfig.value
        val updatedPlacements = current.enabledPlacements.toMutableMap().apply {
            put(placement.key, enabled)
        }
        updateAdConfig(current.copy(enabledPlacements = updatedPlacements), context, appId)
        if (!enabled) {
            _loadedAds.value = _loadedAds.value - placement.key
        }
    }

    private fun serializeAdConfig(config: AdManagementConfig): String = JSONObject().apply {
        put("adProvider", config.adProvider)
        put("isAdsGloballyEnabledForFreeUsers", config.isAdsGloballyEnabledForFreeUsers)
        put("isAdMobEnabled", config.isAdMobEnabled)
        put("isThirdPartyAdsEnabled", config.isThirdPartyAdsEnabled)
        put("androidAppId", config.androidAppId)
        put("isTestMode", config.isTestMode)
        put("bonusXpAmount", config.bonusXpAmount)
        put("isMetaAudienceNetworkEnabled", config.isMetaAudienceNetworkEnabled)
        put("isAppLovinEnabled", config.isAppLovinEnabled)
        put("isUnityAdsEnabled", config.isUnityAdsEnabled)
        put("isInMobiEnabled", config.isInMobiEnabled)
        put("isMintegralEnabled", config.isMintegralEnabled)
        put("isPangleEnabled", config.isPangleEnabled)
        put("isIronSourceEnabled", config.isIronSourceEnabled)
        put("isLiftoffEnabled", config.isLiftoffEnabled)
        put("isDtExchangeEnabled", config.isDtExchangeEnabled)
        put("isChartboostEnabled", config.isChartboostEnabled)
        put("isBannerAdsEnabled", config.isBannerAdsEnabled)
        put("isInterstitialAdsEnabled", config.isInterstitialAdsEnabled)
        put("isRewardedAdsEnabled", config.isRewardedAdsEnabled)
        put("isNativeAdsEnabled", config.isNativeAdsEnabled)
        put("isAppOpenAdsEnabled", config.isAppOpenAdsEnabled)
        put("targetAppScope", config.targetAppScope)
        put("adMobBannerUnitId", config.adMobBannerUnitId)
        put("adMobInterstitialUnitId", config.adMobInterstitialUnitId)
        put("adMobRewardedUnitId", config.adMobRewardedUnitId)
        put("adMobNativeUnitId", config.adMobNativeUnitId)
        put("adMobAppOpenUnitId", config.adMobAppOpenUnitId)
        put("minInterstitialIntervalSeconds", config.minInterstitialIntervalSeconds)
        put("maxAdsPerSession", config.maxAdsPerSession)
        put("maxAdsPerDay", config.maxAdsPerDay)
        put("appOpenMinIntervalSeconds", config.appOpenMinIntervalSeconds)
        put("bannerRefreshIntervalSeconds", config.bannerRefreshIntervalSeconds)
        put("consentRequired", config.consentRequired)
        put("personalizedAdsConsentGranted", config.personalizedAdsConsentGranted)
        val placementsObj = JSONObject()
        config.enabledPlacements.forEach { (k, v) -> placementsObj.put(k, v) }
        put("enabledPlacements", placementsObj)
    }.toString()

    private fun deserializeAdConfig(raw: String): AdManagementConfig {
        val json = JSONObject(raw)
        val placementsMap = AdPlacement.entries.associate { it.key to true }.toMutableMap()
        val placementsObj = json.optJSONObject("enabledPlacements")
        if (placementsObj != null) {
            AdPlacement.entries.forEach { placement ->
                if (placementsObj.has(placement.key)) {
                    placementsMap[placement.key] = placementsObj.optBoolean(placement.key, true)
                }
            }
        }
        return AdManagementConfig(
            adProvider = json.optString("adProvider", "DISABLED"),
            isAdsGloballyEnabledForFreeUsers = json.optBoolean("isAdsGloballyEnabledForFreeUsers", false),
            isAdMobEnabled = json.optBoolean("isAdMobEnabled", false),
            isThirdPartyAdsEnabled = json.optBoolean("isThirdPartyAdsEnabled", false),
            androidAppId = json.optString("androidAppId", AdMobConfigProvider.buildDefaultAppId()),
            isTestMode = if (AdMobConfigProvider.isDebugBuild()) true else json.optBoolean("isTestMode", false),
            bonusXpAmount = json.optInt("bonusXpAmount", 50),
            isMetaAudienceNetworkEnabled = json.optBoolean("isMetaAudienceNetworkEnabled", false),
            isAppLovinEnabled = json.optBoolean("isAppLovinEnabled", false),
            isUnityAdsEnabled = json.optBoolean("isUnityAdsEnabled", false),
            isInMobiEnabled = json.optBoolean("isInMobiEnabled", false),
            isMintegralEnabled = json.optBoolean("isMintegralEnabled", false),
            isPangleEnabled = json.optBoolean("isPangleEnabled", false),
            isIronSourceEnabled = json.optBoolean("isIronSourceEnabled", false),
            isLiftoffEnabled = json.optBoolean("isLiftoffEnabled", false),
            isDtExchangeEnabled = json.optBoolean("isDtExchangeEnabled", false),
            isChartboostEnabled = json.optBoolean("isChartboostEnabled", false),
            isBannerAdsEnabled = json.optBoolean("isBannerAdsEnabled", true),
            isInterstitialAdsEnabled = json.optBoolean("isInterstitialAdsEnabled", true),
            isRewardedAdsEnabled = json.optBoolean("isRewardedAdsEnabled", true),
            isNativeAdsEnabled = json.optBoolean("isNativeAdsEnabled", true),
            isAppOpenAdsEnabled = json.optBoolean("isAppOpenAdsEnabled", true),
            targetAppScope = json.optString("targetAppScope", "ALL"),
            enabledPlacements = placementsMap,
            adMobBannerUnitId = json.optString("adMobBannerUnitId", AdMobConfigProvider.buildDefaultUnitId(AdFormat.BANNER)),
            adMobInterstitialUnitId = json.optString("adMobInterstitialUnitId", AdMobConfigProvider.buildDefaultUnitId(AdFormat.INTERSTITIAL)),
            adMobRewardedUnitId = json.optString("adMobRewardedUnitId", AdMobConfigProvider.buildDefaultUnitId(AdFormat.REWARDED)),
            adMobNativeUnitId = json.optString("adMobNativeUnitId", AdMobConfigProvider.buildDefaultUnitId(AdFormat.NATIVE)),
            adMobAppOpenUnitId = json.optString("adMobAppOpenUnitId", AdMobConfigProvider.buildDefaultUnitId(AdFormat.APP_OPEN)),
            minInterstitialIntervalSeconds = json.optInt("minInterstitialIntervalSeconds", 180),
            maxAdsPerSession = json.optInt("maxAdsPerSession", 10),
            maxAdsPerDay = json.optInt("maxAdsPerDay", 20),
            appOpenMinIntervalSeconds = json.optInt("appOpenMinIntervalSeconds", 300),
            bannerRefreshIntervalSeconds = json.optInt("bannerRefreshIntervalSeconds", 60),
            consentRequired = json.optBoolean("consentRequired", true),
            personalizedAdsConsentGranted = json.optBoolean("personalizedAdsConsentGranted", true)
        )
    }

    private fun persistGlobalAdConfig(context: Context, config: AdManagementConfig) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_GLOBAL_AD_CONFIG_JSON, serializeAdConfig(config))
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed persisting global AdManagementConfig: ${e.message}")
        }
    }

    private fun loadPersistedGlobalAdConfig(context: Context) {
        try {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_GLOBAL_AD_CONFIG_JSON, null) ?: return
            _globalAdConfig.value = deserializeAdConfig(raw)
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading global AdManagementConfig: ${e.message}")
        }
    }

    private fun clearPersistedAdConfig(context: Context, appId: String) {
        val prefsKey = "${KEY_AD_CONFIG_JSON}_${appId.ifBlank { "default" }}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(prefsKey)
            .apply()
    }

    private fun persistAdConfig(context: Context, config: AdManagementConfig, appId: String = SampleData.currentActiveAppId.value) {
        try {
            val prefsKey = "${KEY_AD_CONFIG_JSON}_${appId.ifBlank { "default" }}"
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(prefsKey, serializeAdConfig(config))
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed persisting AdManagementConfig for appId $appId: ${e.message}")
        }
    }

    private fun loadPersistedAdConfig(context: Context, appId: String = SampleData.currentActiveAppId.value) {
        try {
            val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val prefsKey = "${KEY_AD_CONFIG_JSON}_${normalizedAppId.ifBlank { "default" }}"
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(prefsKey, null)
            if (raw != null) {
                val parsed = deserializeAdConfig(raw)
                _appAdConfigs.update { it + (normalizedAppId to parsed) }
                _adConfig.value = parsed
            } else {
                _adConfig.value = applyBuildScopedIds(_globalAdConfig.value)
            }
            recalculateShouldShowAds()
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading persisted AdManagementConfig for appId $appId: ${e.message}")
        }
    }

    fun requestAdLoad(format: AdFormat, placement: AdPlacement): Boolean {
        _adLoadRequestsCount.update { it + 1 }
        if (_subscriptionStatus.value == AdSubscriptionStatus.PREMIUM_AD_FREE || SampleData.isUserPremium()) {
            _blockedPremiumAdRequestsCount.update { it + 1 }
            return false
        }
        if (!canLoadOrShowAd(format, placement)) return false
        val unitId = effectiveUnitIdFor(format)
        if (unitId.isBlank()) return false
        val key = placement.name
        val item = LoadedAdState(
            format = format,
            placement = placement,
            adUnitId = unitId,
            networkName = "Google AdMob",
            loadedAtTimestamp = System.currentTimeMillis()
        )
        _loadedAds.update { it + (key to item) }
        return true
    }

    fun resetForTesting() {
        expiryWatcherJob?.cancel()
        entitlementObserverJob?.cancel()
        loadedRewardedAd = null
        _isRewardedAdReady.value = false
        loadedInterstitialAd = null
        _isInterstitialAdReady.value = false
        loadedAppOpenAd = null
        loadedAppOpenTimestamp = 0L
        _isAppOpenAdReady.value = false
        isShowingAppOpenAd = false
        currentVerifiedEntitlement = null
        lastInterstitialShowTimestamp = 0L
        lastAppOpenShowTimestamp = 0L
        currentDailyDateKey = todayDateKey()
        _sessionAdsShownCount.value = 0
        _dailyAdsShownCount.value = 0
        claimedRewardIds.clear()
        _globalAdConfig.value = AdManagementConfig()
        _appAdConfigs.value = emptyMap()
        _adConfig.value = AdManagementConfig()
        _loadedAds.value = emptyMap()
        _adLoadRequestsCount.value = 0
        _blockedPremiumAdRequestsCount.value = 0
        _totalImpressions.value = 0
        _totalClicks.value = 0
        _totalRevenueMicros.value = 0L
        _estimatedTotalRevenue.value = 0.0
        _revenueByFormat.value = emptyMap()
        _revenueByNetwork.value = emptyMap()
        _revenueByApp.value = emptyMap()
        _analyticsSnapshot.value = AdAnalyticsSnapshot()
        _subscriptionStatus.value = AdSubscriptionStatus.VERIFYING
        _shouldShowAds.value = false
    }
}
