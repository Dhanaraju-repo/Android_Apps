package com.example.ui.components

import android.app.Activity
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.SampleData
import com.example.util.AdFormat
import com.example.util.AdMobConsentManager
import com.example.util.AdPlacement
import com.example.util.AdSubscriptionStatus
import com.example.util.SubscriptionAdManager
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Genuine Google Mobile Ads SDK Adaptive Banner Component.
 *
 * STRICT BEHAVIOR:
 * 1. HIDES COMPLETELY (0dp height) when:
 *    - Ads are disabled or provider is NONE/DISABLED.
 *    - User is Premium or status is VERIFYING.
 *    - Ad unit ID is invalid.
 *    - Ad loading fails, no inventory, or error occurs.
 * 2. Displays ONLY when a genuine AdMob ad loads successfully.
 * 3. Never renders fake/placeholder sponsored cards, demo labels, or simulated buttons.
 */
@Composable
fun GoogleAdBanner(
    modifier: Modifier = Modifier,
    placement: AdPlacement = AdPlacement.HOME_BANNER,
    format: AdFormat = AdFormat.BANNER
) {
    val context = LocalContext.current
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val subscriptionStatus by SubscriptionAdManager.subscriptionStatus.collectAsState()
    val adConfig by SubscriptionAdManager.adConfig.collectAsState()
    val userProfile by SampleData.userProfileState

    val isEligible = remember(
        shouldShowAds,
        subscriptionStatus,
        adConfig,
        userProfile.isProSubscribed,
        placement,
        format
    ) {
        shouldShowAds &&
            subscriptionStatus == AdSubscriptionStatus.FREE_ADS_ENABLED &&
            !SampleData.isUserPremium() &&
            SubscriptionAdManager.canLoadOrShowAd(format, placement)
    }

    if (!isEligible) return

    val unitId = when (format) {
        AdFormat.BANNER, AdFormat.NATIVE -> adConfig.adMobBannerUnitId
        AdFormat.INTERSTITIAL -> adConfig.adMobInterstitialUnitId
        AdFormat.REWARDED -> adConfig.adMobRewardedUnitId
        AdFormat.APP_OPEN -> adConfig.adMobAppOpenUnitId
    }

    if (unitId.isBlank()) return

    var isAdLoadedSuccessfully by remember(unitId, placement) { mutableStateOf(false) }
    var isDismissedByUser by remember(placement) { mutableStateOf(false) }

    if (isDismissedByUser) return

    // Initialize Mobile Ads SDK if not already initialized
    LaunchedEffect(isEligible) {
        if (isEligible) {
            AdMobConsentManager.initializeMobileAdsIfEligible(context)
        }
    }

    // Wrap in Box so if the ad is not loaded, NO blank space is reserved
    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ad_banner_${placement.key}")
    ) {
        if (isAdLoadedSuccessfully) {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFF1F5F9)
                        ) {
                            Text(
                                text = "Ad",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF64748B),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        IconButton(
                            onClick = { isDismissedByUser = true },
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("close_ad_${placement.key}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Ad",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Genuine Google Mobile Ads AdView
                    AndroidView(
                        factory = { ctx ->
                            AdView(ctx).apply {
                                setAdSize(AdSize.BANNER)
                                setAdUnitId(unitId)
                                adListener = object : AdListener() {
                                    override fun onAdLoaded() {
                                        isAdLoadedSuccessfully = true
                                        SubscriptionAdManager.recordAdShown(format, placement, "Google AdMob", 0.02)
                                        Log.i("GoogleAdBanner", "Genuine AdMob Banner loaded for $unitId")
                                    }

                                    override fun onAdFailedToLoad(error: LoadAdError) {
                                        isAdLoadedSuccessfully = false
                                        Log.w("GoogleAdBanner", "AdMob Banner load failed for $unitId: ${error.message} (code ${error.code})")
                                    }

                                    override fun onAdClicked() {
                                        Log.i("GoogleAdBanner", "AdMob Banner clicked for $unitId")
                                    }
                                }
                                val adRequest = AdRequest.Builder().build()
                                loadAd(adRequest)
                            }
                        },
                        update = { adView ->
                            // Update ad view if needed
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Secretly trigger load offscreen without showing container until loaded
            AndroidView(
                factory = { ctx ->
                    AdView(ctx).apply {
                        setAdSize(AdSize.BANNER)
                        setAdUnitId(unitId)
                        adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                isAdLoadedSuccessfully = true
                                SubscriptionAdManager.recordAdShown(format, placement, "Google AdMob", 0.02)
                                Log.i("GoogleAdBanner", "Genuine AdMob Banner loaded for $unitId")
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                isAdLoadedSuccessfully = false
                                Log.w("GoogleAdBanner", "AdMob Banner load failed for $unitId: ${error.message} (code ${error.code})")
                            }
                        }
                        val adRequest = AdRequest.Builder().build()
                        loadAd(adRequest)
                    }
                },
                modifier = Modifier.size(1.dp) // Offscreen 1dp check
            )
        }
    }
}

/**
 * Native Ad Component for In-Feed Cards.
 */
@Composable
fun GoogleAdNativeCard(
    modifier: Modifier = Modifier,
    placement: AdPlacement = AdPlacement.HOME_NATIVE
) {
    GoogleAdBanner(
        modifier = modifier,
        placement = placement,
        format = AdFormat.NATIVE
    )
}

/**
 * Genuine Voluntary Rewarded Video Ad Button.
 *
 * STRICT REQUIREMENTS:
 * - Displayed ONLY when Rewarded Ads are enabled, configured, and a genuine RewardedAd is loaded and ready.
 * - Hides COMPLETELY when no ad is available.
 * - Grants configured XP ONLY upon verified completion callback from Google Mobile Ads SDK.
 */
@Composable
fun VoluntaryRewardedAdButton(
    modifier: Modifier = Modifier,
    rewardTitle: String = "Watch Ad for +50 Bonus XP",
    rewardType: String = "BONUS_XP"
) {
    val context = LocalContext.current
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val isRewardedAdReady by SubscriptionAdManager.isRewardedAdReady.collectAsState()
    val adConfig by SubscriptionAdManager.adConfig.collectAsState()

    val isEligible = shouldShowAds &&
        !SampleData.isUserPremium() &&
        SubscriptionAdManager.canLoadOrShowAd(AdFormat.REWARDED, AdPlacement.DAILY_REWARDED)

    // Preload rewarded ad if eligible
    LaunchedEffect(isEligible) {
        if (isEligible) {
            SubscriptionAdManager.preloadRewardedAd(context)
        }
    }

    // Hide completely if not eligible or no ad is ready
    if (!isEligible || !isRewardedAdReady) return

    val activity = context as? Activity ?: return
    val bonusAmount = adConfig.bonusXpAmount
    val displayTitle = "🎁 Watch Ad for +$bonusAmount Bonus XP"

    OutlinedButton(
        onClick = {
            SubscriptionAdManager.showRewardedAd(
                activity = activity,
                onRewardEarned = { amount, _ ->
                    Toast.makeText(context, "🎉 Reward Earned! +$amount XP added to your profile!", Toast.LENGTH_LONG).show()
                },
                onAdClosed = {
                    // Ad finished or closed
                }
            )
        },
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD97706)),
        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.PlayCircle,
                contentDescription = null,
                tint = Color(0xFFD97706),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(displayTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Subscription-Aware Full Screen Interstitial Overlay.
 * Immediately invokes onAdDismissed() if ads are disabled or ineligible.
 */
@Composable
fun SubscriptionGatedFullScreenAdOverlay(
    format: AdFormat,
    placement: AdPlacement,
    onAdDismissed: () -> Unit,
    onRewardEarned: (() -> Unit)? = null
) {
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val isEligible = shouldShowAds &&
        !SampleData.isUserPremium() &&
        SubscriptionAdManager.canLoadOrShowAd(format, placement)

    LaunchedEffect(isEligible) {
        if (!isEligible) {
            onAdDismissed()
        }
    }

    if (!isEligible) return
}

