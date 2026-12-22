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
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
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

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var entitlementObserverJob: Job? = null
    private var expiryWatcherJob: Job? = null

    // Default to VERIFYING so ads NEVER flash before subscription verification completes
    private val _subscriptionStatus = MutableStateFlow(AdSubscriptionStatus.VERIFYING)
    val subscriptionStatus: StateFlow<AdSubscriptionStatus> = _subscriptionStatus.asStateFlow()

    private val _adConfig = MutableStateFlow(AdManagementConfig())
    val adConfig: StateFlow<AdManagementConfig> = _adConfig.asStateFlow()

    // Reactive boolean flow for Compose UI components: true ONLY when verified FREE and ads are configured & enabled
    private val _shouldShowAds = MutableStateFlow(false)
    val shouldShowAds: StateFlow<Boolean> = _shouldShowAds.asStateFlow()

    // Real Google Mobile Ads RewardedAd & InterstitialAd instances and ready states
    @Volatile
    private var loadedRewardedAd: RewardedAd? = null

    private val _isRewardedAdReady = MutableStateFlow(false)
    val isRewardedAdReady: StateFlow<Boolean> = _isRewardedAdReady.asStateFlow()

    @Volatile
    private var loadedInterstitialAd: InterstitialAd? = null

    private val _isInterstitialAdReady = MutableStateFlow(false)
    val isInterstitialAdReady: StateFlow<Boolean> = _isInterstitialAdReady.asStateFlow()

    // Tracks currently loaded ad instances per placement
    private val _loadedAds = MutableStateFlow<Map<String, LoadedAdState>>(emptyMap())
    val loadedAds: StateFlow<Map<String, LoadedAdState>> = _loadedAds.asStateFlow()

    // Audit counters
    private val _adLoadRequestsCount = MutableStateFlow(0)
    val adLoadRequestsCount: StateFlow<Int> = _adLoadRequestsCount.asStateFlow()

    private val _blockedPremiumAdRequestsCount = MutableStateFlow(0)
    val blockedPremiumAdRequestsCount: StateFlow<Int> = _blockedPremiumAdRequestsCount.asStateFlow()

    // Revenue Analytics Flows
    private val _totalImpressions = MutableStateFlow(0)
    val totalImpressions: StateFlow<Int> = _totalImpressions.asStateFlow()

    private val _estimatedTotalRevenue = MutableStateFlow(0.0)
    val estimatedTotalRevenue: StateFlow<Double> = _estimatedTotalRevenue.asStateFlow()

    private val _revenueByFormat = MutableStateFlow<Map<String, Double>>(emptyMap())
    val revenueByFormat: StateFlow<Map<String, Double>> = _revenueByFormat.asStateFlow()

    private val _revenueByNetwork = MutableStateFlow<Map<String, Double>>(emptyMap())
    val revenueByNetwork: StateFlow<Map<String, Double>> = _revenueByNetwork.asStateFlow()

    private val _revenueByApp = MutableStateFlow<Map<String, Double>>(emptyMap())
    val revenueByApp: StateFlow<Map<String, Double>> = _revenueByApp.asStateFlow()

    // Frequency Tracking Timestamps & Counters
    @Volatile private var lastInterstitialShowTimestamp: Long = 0L
    @Volatile private var lastAppOpenShowTimestamp: Long = 0L

    private val sessionAdsShownCount = MutableStateFlow(0)
    private val dailyAdsShownCount = MutableStateFlow(0)
    private val claimedRewardIds = ConcurrentHashMap.newKeySet<String>()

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
        loadPersistedAdConfig(ctx, appId)

        _subscriptionStatus.value = AdSubscriptionStatus.VERIFYING
        _shouldShowAds.value = false

        startRealTimeEntitlementObservation(ctx, appId)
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

    fun canShowInterstitialNow(): Boolean {
        if (!canLoadOrShowAd(AdFormat.INTERSTITIAL, AdPlacement.RESULT_INTERSTITIAL)) return false
        val cfg = _adConfig.value
        val now = System.currentTimeMillis()
        val intervalMs = cfg.minInterstitialIntervalSeconds * 1000L
        if (lastInterstitialShowTimestamp > 0 && (now - lastInterstitialShowTimestamp) < intervalMs) {
            return false
        }
        return true
    }

    fun destroyAllLoadedAds() {
        loadedRewardedAd = null
        _isRewardedAdReady.value = false
        loadedInterstitialAd = null
        _isInterstitialAdReady.value = false
        if (_loadedAds.value.isNotEmpty()) {
            safeLogI("Destroying all active/preloaded ad instances for Premium Ad-Free enforcement.")
            _loadedAds.value = emptyMap()
        }
    }

    /**
     * Checks if a specific AdFormat and AdPlacement is eligible to load or show right now.
     */
    fun canLoadOrShowAd(
        format: AdFormat,
        placement: AdPlacement? = null
    ): Boolean {
        if (_subscriptionStatus.value != AdSubscriptionStatus.FREE_ADS_ENABLED) {
            return false
        }
        if (SampleData.isUserPremium()) {
            transitionToPremiumAdFree(SampleData.userProfileState.value.expiresAt)
            return false
        }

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
                val adRequest = AdRequest.Builder().build()
                InterstitialAd.load(
                    context,
                    unitId,
                    adRequest,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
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
                recordAdShown(AdFormat.INTERSTITIAL, placement, "Google AdMob", 0.03)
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
                val adRequest = AdRequest.Builder().build()
                RewardedAd.load(
                    context,
                    unitId,
                    adRequest,
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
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
                recordAdShown(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED, "Google AdMob", 0.05)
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

    fun recordAdShown(format: AdFormat, placement: AdPlacement, networkName: String = "Google AdMob", estRevenueUsd: Double = 0.02) {
        val now = System.currentTimeMillis()
        if (format == AdFormat.INTERSTITIAL) {
            lastInterstitialShowTimestamp = now
        } else if (format == AdFormat.APP_OPEN) {
            lastAppOpenShowTimestamp = now
        }
        sessionAdsShownCount.update { it + 1 }
        dailyAdsShownCount.update { it + 1 }
        _totalImpressions.update { it + 1 }
        _estimatedTotalRevenue.update { (it + estRevenueUsd).coerceAtLeast(0.0) }
    }

    fun updateAdConfig(newConfig: AdManagementConfig, context: Context? = appContext, appId: String = SampleData.currentActiveAppId.value) {
        _adConfig.value = newConfig
        recalculateShouldShowAds()

        if (!newConfig.isAdsGloballyEnabledForFreeUsers || newConfig.adProvider == "DISABLED") {
            destroyAllLoadedAds()
        }

        val ctx = context?.applicationContext ?: appContext
        if (ctx != null) {
            persistAdConfig(ctx, newConfig, appId)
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

    private fun persistAdConfig(context: Context, config: AdManagementConfig, appId: String = SampleData.currentActiveAppId.value) {
        try {
            val json = JSONObject().apply {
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
            }
            val prefsKey = "${KEY_AD_CONFIG_JSON}_${appId.ifBlank { "default" }}"
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(prefsKey, json.toString())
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
                ?: return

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
            _adConfig.value = AdManagementConfig(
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
        currentVerifiedEntitlement = null
        lastInterstitialShowTimestamp = 0L
        lastAppOpenShowTimestamp = 0L
        sessionAdsShownCount.value = 0
        dailyAdsShownCount.value = 0
        claimedRewardIds.clear()
        _adConfig.value = AdManagementConfig()
        _loadedAds.value = emptyMap()
        _adLoadRequestsCount.value = 0
        _blockedPremiumAdRequestsCount.value = 0
        _subscriptionStatus.value = AdSubscriptionStatus.VERIFYING
        _shouldShowAds.value = false
    }
}
