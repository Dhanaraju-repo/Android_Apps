package com.example.util

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.example.data.SampleData
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Google User Messaging Platform (UMP) Consent Flow & Mobile Ads SDK Initializer.
 *
 * Strict Compliance Rules:
 * 1. PREMIUM USERS:
 *    - Never initializes MobileAds SDK or requests consent dialogs.
 *    - Preserves 100% ad-free experience with zero background SDK overhead.
 * 2. FREE USERS:
 *    - Gathers Privacy & GDPR/CCPA consent via Google UMP.
 *    - Initializes MobileAds SDK with test/production configurations.
 *    - Serves ads strictly according to Admin configuration.
 */
object AdMobConsentManager {
    private const val TAG = "AdMobConsentManager"

    private val _isMobileAdsInitialized = MutableStateFlow(false)
    val isMobileAdsInitialized: StateFlow<Boolean> = _isMobileAdsInitialized.asStateFlow()

    private val _consentStatus = MutableStateFlow(ConsentInformation.ConsentStatus.UNKNOWN)
    val consentStatus: StateFlow<Int> = _consentStatus.asStateFlow()

    private val _isPrivacyOptionsRequired = MutableStateFlow(false)
    val isPrivacyOptionsRequired: StateFlow<Boolean> = _isPrivacyOptionsRequired.asStateFlow()

    private val _umpCanRequestAds = MutableStateFlow(false)
    val umpCanRequestAds: StateFlow<Boolean> = _umpCanRequestAds.asStateFlow()

    private val _adapterStatuses = MutableStateFlow<Map<String, MediationAdapterStatusSnapshot>>(emptyMap())
    val adapterStatuses: StateFlow<Map<String, MediationAdapterStatusSnapshot>> = _adapterStatuses.asStateFlow()

    private val isInitializing = AtomicBoolean(false)
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val pendingInitCallbacks = mutableListOf<(Boolean) -> Unit>()

    private fun dispatchInitCallbacks(success: Boolean) {
        val callbacks = synchronized(pendingInitCallbacks) {
            val copy = pendingInitCallbacks.toList()
            pendingInitCallbacks.clear()
            copy
        }
        mainHandler.post {
            callbacks.forEach { it(success) }
        }
    }

    /**
     * Initializes Google Mobile Ads SDK if eligible and runs [onComplete] on the main thread
     * once initialization finishes (or immediately with `false` if blocked/unconfigured).
     */
    fun ensureInitializedAndRun(context: Context, onComplete: (Boolean) -> Unit) {
        if (SampleData.isUserPremium() ||
            !SubscriptionAdManager.shouldShowAds.value ||
            !SubscriptionAdManager.canInitializeMobileAds()
        ) {
            mainHandler.post { onComplete(false) }
            return
        }
        if (_isMobileAdsInitialized.value) {
            mainHandler.post { onComplete(true) }
            return
        }
        synchronized(pendingInitCallbacks) {
            pendingInitCallbacks.add(onComplete)
        }
        initializeMobileAdsIfEligible(context)
    }

    /**
     * Initializes Google Mobile Ads SDK if eligible (Free user with ads enabled & provider configured).
     * Strictly blocks initialization for Premium subscribers or disabled ad settings.
     */
    fun initializeMobileAdsIfEligible(context: Context) {
        val applicationContext = context.applicationContext

        // Strictly block initialization for Premium users, disabled settings, or unregistered apps
        if (SampleData.isUserPremium() ||
            !SubscriptionAdManager.shouldShowAds.value ||
            !SubscriptionAdManager.canInitializeMobileAds()
        ) {
            Log.d(TAG, "Mobile Ads initialization skipped: User is Premium, ads disabled, or app awaiting AdMob registration.")
            dispatchInitCallbacks(false)
            return
        }

        if (_isMobileAdsInitialized.value) {
            dispatchInitCallbacks(true)
            return
        }
        if (isInitializing.getAndSet(true)) {
            return
        }

        try {
            val testDeviceIds = AdMobConfigProvider.testDeviceIds()
            if (AdMobConfigProvider.isDebugBuild() || testDeviceIds.isNotEmpty()) {
                val reqConfig = RequestConfiguration.Builder()
                    .setTestDeviceIds(testDeviceIds)
                    .build()
                MobileAds.setRequestConfiguration(reqConfig)
            }

            MobileAds.initialize(applicationContext) { initStatus ->
                _isMobileAdsInitialized.value = true
                isInitializing.set(false)
                val snapshots = initStatus.adapterStatusMap.mapValues { (className, status) ->
                    MediationAdapterStatusSnapshot(
                        adapterClassName = className,
                        state = status.initializationState.name,
                        description = status.description.orEmpty(),
                        latencyMs = status.latency
                    )
                }
                _adapterStatuses.value = snapshots
                Log.i(TAG, "Google Mobile Ads SDK initialized (${AdMobConfigProvider.statusSummary()}). Adapters: ${snapshots.keys}")
                dispatchInitCallbacks(true)
            }
        } catch (t: Throwable) {
            isInitializing.set(false)
            _isMobileAdsInitialized.value = false
            Log.w(TAG, "Mobile Ads SDK init error: ${t.message}")
            dispatchInitCallbacks(false)
        }
    }

    /**
     * Gathers Privacy & GDPR/CCPA Consent via Google UMP SDK for Free Users.
     */
    fun gatherConsent(
        activity: Activity,
        isTestMode: Boolean = AdMobConfigProvider.isDebugBuild(),
        onConsentCompleted: (Boolean) -> Unit = {}
    ) {
        if (SampleData.isUserPremium() || !SubscriptionAdManager.canInitializeMobileAds()) {
            onConsentCompleted(false)
            return
        }

        try {
            val paramsBuilder = ConsentRequestParameters.Builder()
                .setTagForUnderAgeOfConsent(false)

            val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
            consentInformation.requestConsentInfoUpdate(
                activity,
                paramsBuilder.build(),
                {
                    _consentStatus.value = consentInformation.consentStatus
                    _isPrivacyOptionsRequired.value =
                        consentInformation.privacyOptionsRequirementStatus ==
                            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        if (formError != null) {
                            Log.w(TAG, "Consent form error: ${formError.message}")
                        }
                        val allowed = consentInformation.canRequestAds()
                        _umpCanRequestAds.value = allowed
                        _consentStatus.value = consentInformation.consentStatus
                        _isPrivacyOptionsRequired.value =
                            consentInformation.privacyOptionsRequirementStatus ==
                                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                        if (allowed || isTestMode) {
                            initializeMobileAdsIfEligible(activity)
                        }
                        onConsentCompleted(allowed)
                    }
                },
                { requestError ->
                    Log.w(TAG, "Consent info update failed: ${requestError.message}")
                    val allowed = runCatching { consentInformation.canRequestAds() }.getOrDefault(false)
                    _umpCanRequestAds.value = allowed
                    if (isTestMode || allowed) {
                        initializeMobileAdsIfEligible(activity)
                    }
                    onConsentCompleted(allowed)
                }
            )
        } catch (t: Throwable) {
            Log.w(TAG, "UMP consent request error: ${t.message}")
            onConsentCompleted(false)
        }
    }

    /**
     * Presents Google UMP privacy options form so users in GDPR/regulated regions
     * can review or withdraw ad personalization consent.
     */
    fun showPrivacyOptionsForm(activity: Activity, onDismissed: (String?) -> Unit = {}) {
        try {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                val info = runCatching { UserMessagingPlatform.getConsentInformation(activity) }.getOrNull()
                if (info != null) {
                    _consentStatus.value = info.consentStatus
                    _umpCanRequestAds.value = info.canRequestAds()
                    _isPrivacyOptionsRequired.value =
                        info.privacyOptionsRequirementStatus ==
                            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                }
                onDismissed(formError?.message)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to show privacy options form: ${t.message}")
            onDismissed(t.message)
        }
    }

    /**
     * Builds an AdRequest honoring non-personalized ad preferences (`npa=1`) when required.
     */
    fun buildAdRequest(
        nonPersonalizedOnly: Boolean = !SubscriptionAdManager.adConfig.value.personalizedAdsConsentGranted
    ): AdRequest {
        val builder = AdRequest.Builder()
        if (nonPersonalizedOnly) {
            val extras = Bundle().apply { putString("npa", "1") }
            builder.addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
        }
        return builder.build()
    }

    fun canRequestAds(context: Context): Boolean {
        if (SampleData.isUserPremium()) return false
        if (!SubscriptionAdManager.shouldShowAds.value || !SubscriptionAdManager.canInitializeMobileAds()) {
            return false
        }
        val cfg = SubscriptionAdManager.adConfig.value
        if (!cfg.consentRequired || AdMobConfigProvider.isDebugBuild()) {
            return true
        }
        val umpAllowed = runCatching {
            UserMessagingPlatform.getConsentInformation(context).canRequestAds()
        }.getOrDefault(_umpCanRequestAds.value)
        return umpAllowed
    }
}

