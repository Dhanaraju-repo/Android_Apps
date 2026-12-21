package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.data.SampleData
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

    private val isInitializing = AtomicBoolean(false)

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
            return
        }

        if (_isMobileAdsInitialized.value || isInitializing.getAndSet(true)) {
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
                Log.i(TAG, "Google Mobile Ads SDK initialized (${AdMobConfigProvider.statusSummary()}). Adapters: ${initStatus.adapterStatusMap.keys}")
            }
        } catch (e: Exception) {
            isInitializing.set(false)
            _isMobileAdsInitialized.value = false
            Log.w(TAG, "Mobile Ads SDK init exception: ${e.message}")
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
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        if (formError != null) {
                            Log.w(TAG, "Consent form error: ${formError.message}")
                        }
                        if (consentInformation.canRequestAds() || isTestMode) {
                            initializeMobileAdsIfEligible(activity)
                        }
                        onConsentCompleted(consentInformation.canRequestAds())
                    }
                },
                { requestError ->
                    Log.w(TAG, "Consent info update failed: ${requestError.message}")
                    if (isTestMode) {
                        initializeMobileAdsIfEligible(activity)
                    }
                    onConsentCompleted(false)
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "UMP consent request exception: ${e.message}")
            onConsentCompleted(false)
        }
    }

    fun canRequestAds(context: Context): Boolean {
        if (SampleData.isUserPremium()) return false
        return SubscriptionAdManager.shouldShowAds.value && SubscriptionAdManager.canInitializeMobileAds()
    }
}

