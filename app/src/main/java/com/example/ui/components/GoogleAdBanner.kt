package com.example.ui.components

import android.app.Activity
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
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
import androidx.compose.ui.draw.alpha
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
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * Genuine Google Mobile Ads SDK Banner Component.
 *
 * Strict behavior:
 * 1. Uses ONLY the Banner Ad Unit ID resolved via SubscriptionAdManager.effectiveUnitIdFor(AdFormat.BANNER).
 * 2. Renders a SINGLE AdView instance (no double-loading) and keeps height collapsed until loaded.
 * 3. Records impressions on onAdImpression() (not onAdLoaded()) and destroys AdView on dispose.
 * 4. Hides completely when Premium, VERIFYING, unconfigured, or on load failure.
 */
@Composable
fun GoogleAdBanner(
    modifier: Modifier = Modifier,
    placement: AdPlacement = AdPlacement.HOME_BANNER,
    format: AdFormat = AdFormat.BANNER
) {
    if (format == AdFormat.NATIVE) {
        GoogleAdNativeCard(modifier = modifier, placement = placement)
        return
    }

    val context = LocalContext.current
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val subscriptionStatus by SubscriptionAdManager.subscriptionStatus.collectAsState()
    val adConfig by SubscriptionAdManager.adConfig.collectAsState()
    val userProfile by SampleData.userProfileState
    val activeAppId by SampleData.currentActiveAppId

    val unitId = remember(
        adConfig,
        shouldShowAds,
        subscriptionStatus,
        activeAppId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) {
        if (shouldShowAds &&
            subscriptionStatus == AdSubscriptionStatus.FREE_ADS_ENABLED &&
            !SampleData.isUserPremium() &&
            SubscriptionAdManager.canLoadOrShowAd(AdFormat.BANNER, placement)
        ) {
            SubscriptionAdManager.effectiveUnitIdFor(AdFormat.BANNER)
        } else {
            ""
        }
    }

    if (unitId.isBlank()) return

    var isAdLoadedSuccessfully by remember(unitId, placement) { mutableStateOf(false) }
    var isDismissedByUser by remember(placement) { mutableStateOf(false) }

    if (isDismissedByUser) return

    LaunchedEffect(unitId) {
        AdMobConsentManager.initializeMobileAdsIfEligible(context)
    }

    val adView = remember(context, unitId, placement, adConfig.personalizedAdsConsentGranted) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = unitId
            setOnPaidEventListener { adValue ->
                SubscriptionAdManager.recordPaidEvent(
                    format = AdFormat.BANNER,
                    placement = placement,
                    networkName = responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob",
                    valueMicros = adValue.valueMicros,
                    currencyCode = adValue.currencyCode,
                    precisionType = adValue.precisionType,
                    appId = activeAppId
                )
            }
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    isAdLoadedSuccessfully = true
                    Log.i("GoogleAdBanner", "AdMob Banner loaded for ${placement.key}")
                }

                override fun onAdImpression() {
                    val source = responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                    SubscriptionAdManager.recordAdImpression(AdFormat.BANNER, placement, source, activeAppId)
                }

                override fun onAdClicked() {
                    val source = responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                    SubscriptionAdManager.recordAdClick(AdFormat.BANNER, placement, source, activeAppId)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isAdLoadedSuccessfully = false
                    Log.w("GoogleAdBanner", "AdMob Banner load failed for ${placement.key}: ${error.message} (code ${error.code})")
                }
            }
            loadAd(AdMobConsentManager.buildAdRequest(!adConfig.personalizedAdsConsentGranted))
        }
    }

    DisposableEffect(adView) {
        onDispose {
            adView.destroy()
        }
    }

    val containerHeightModifier = if (isAdLoadedSuccessfully) {
        Modifier.wrapContentHeight()
    } else {
        Modifier.height(0.dp)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(containerHeightModifier)
            .alpha(if (isAdLoadedSuccessfully) 1f else 0f)
            .testTag("ad_banner_${placement.key}")
    ) {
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
                    .padding(horizontal = 8.dp, vertical = 4.dp)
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
                            .minimumInteractiveComponentSize()
                            .testTag("close_ad_${placement.key}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Ad",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                AndroidView(
                    factory = {
                        (adView.parent as? ViewGroup)?.removeView(adView)
                        adView
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                )
            }
        }
    }
}

/**
 * Genuine Google Mobile Ads Native Ad Component using AdLoader and NativeAdView.
 *
 * Uses strictly AdFormat.NATIVE's own unit ID — never substitutes the Banner Unit ID.
 */
@Composable
fun GoogleAdNativeCard(
    modifier: Modifier = Modifier,
    placement: AdPlacement = AdPlacement.HOME_NATIVE
) {
    val context = LocalContext.current
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val subscriptionStatus by SubscriptionAdManager.subscriptionStatus.collectAsState()
    val adConfig by SubscriptionAdManager.adConfig.collectAsState()
    val userProfile by SampleData.userProfileState
    val activeAppId by SampleData.currentActiveAppId

    val unitId = remember(
        adConfig,
        shouldShowAds,
        subscriptionStatus,
        activeAppId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) {
        if (shouldShowAds &&
            subscriptionStatus == AdSubscriptionStatus.FREE_ADS_ENABLED &&
            !SampleData.isUserPremium() &&
            SubscriptionAdManager.canLoadOrShowAd(AdFormat.NATIVE, placement)
        ) {
            SubscriptionAdManager.effectiveUnitIdFor(AdFormat.NATIVE)
        } else {
            ""
        }
    }

    if (unitId.isBlank()) return

    var loadedNativeAd by remember(unitId, placement) { mutableStateOf<NativeAd?>(null) }
    var isDismissedByUser by remember(placement) { mutableStateOf(false) }

    DisposableEffect(context, unitId, placement, adConfig.personalizedAdsConsentGranted) {
        AdMobConsentManager.initializeMobileAdsIfEligible(context)
        var disposed = false
        val adLoader = AdLoader.Builder(context, unitId)
            .forNativeAd { nativeAd ->
                if (disposed) {
                    nativeAd.destroy()
                } else {
                    nativeAd.setOnPaidEventListener { adValue ->
                        SubscriptionAdManager.recordPaidEvent(
                            format = AdFormat.NATIVE,
                            placement = placement,
                            networkName = nativeAd.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob",
                            valueMicros = adValue.valueMicros,
                            currencyCode = adValue.currencyCode,
                            precisionType = adValue.precisionType,
                            appId = activeAppId
                        )
                    }
                    loadedNativeAd?.destroy()
                    loadedNativeAd = nativeAd
                }
            }
            .withAdListener(object : AdListener() {
                override fun onAdImpression() {
                    val source = loadedNativeAd?.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                    SubscriptionAdManager.recordAdImpression(AdFormat.NATIVE, placement, source, activeAppId)
                }

                override fun onAdClicked() {
                    val source = loadedNativeAd?.responseInfo?.loadedAdapterResponseInfo?.adSourceName ?: "Google AdMob"
                    SubscriptionAdManager.recordAdClick(AdFormat.NATIVE, placement, source, activeAppId)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w("GoogleAdNativeCard", "Native ad load failed for ${placement.key}: ${error.message} (code ${error.code})")
                }
            })
            .withNativeAdOptions(NativeAdOptions.Builder().build())
            .build()

        adLoader.loadAd(AdMobConsentManager.buildAdRequest(!adConfig.personalizedAdsConsentGranted))

        onDispose {
            disposed = true
            loadedNativeAd?.destroy()
            loadedNativeAd = null
        }
    }

    val nativeAd = loadedNativeAd ?: return
    if (isDismissedByUser) return

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("ad_native_${placement.key}")
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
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
                        .minimumInteractiveComponentSize()
                        .testTag("close_native_ad_${placement.key}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Ad",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            AndroidView(
                factory = { ctx ->
                    val adView = NativeAdView(ctx)
                    val root = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    }
                    val headerRow = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val iconView = ImageView(ctx).apply {
                        val sizePx = (40 * ctx.resources.displayMetrics.density).toInt()
                        layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                            marginEnd = (10 * ctx.resources.displayMetrics.density).toInt()
                        }
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }
                    val textCol = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    val headlineView = TextView(ctx).apply {
                        textSize = 14f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(android.graphics.Color.parseColor("#0F172A"))
                    }
                    val bodyView = TextView(ctx).apply {
                        textSize = 12f
                        setTextColor(android.graphics.Color.parseColor("#475569"))
                    }
                    val ctaButton = Button(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            topMargin = (8 * ctx.resources.displayMetrics.density).toInt()
                        }
                        isAllCaps = false
                    }

                    textCol.addView(headlineView)
                    textCol.addView(bodyView)
                    headerRow.addView(iconView)
                    headerRow.addView(textCol)
                    root.addView(headerRow)
                    root.addView(ctaButton)
                    adView.addView(root)

                    adView.iconView = iconView
                    adView.headlineView = headlineView
                    adView.bodyView = bodyView
                    adView.callToActionView = ctaButton
                    adView
                },
                update = { adView ->
                    (adView.headlineView as? TextView)?.text = nativeAd.headline.orEmpty()
                    (adView.bodyView as? TextView)?.apply {
                        text = nativeAd.body.orEmpty()
                        visibility = if (nativeAd.body.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
                    }
                    (adView.iconView as? ImageView)?.apply {
                        val iconDrawable = nativeAd.icon?.drawable
                        if (iconDrawable != null) {
                            setImageDrawable(iconDrawable)
                            visibility = android.view.View.VISIBLE
                        } else {
                            visibility = android.view.View.GONE
                        }
                    }
                    (adView.callToActionView as? Button)?.apply {
                        text = nativeAd.callToAction.orEmpty()
                        visibility = if (nativeAd.callToAction.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
                    }
                    adView.setNativeAd(nativeAd)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Genuine Voluntary Rewarded Video Ad Button.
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

    LaunchedEffect(isEligible, adConfig.adMobRewardedUnitId) {
        if (isEligible) {
            SubscriptionAdManager.preloadRewardedAd(context)
        }
    }

    if (!isEligible || !isRewardedAdReady) return

    val activity = context as? Activity ?: return
    val bonusAmount = adConfig.bonusXpAmount
    val displayTitle = "Watch Ad for +$bonusAmount Bonus XP"

    OutlinedButton(
        onClick = {
            SubscriptionAdManager.showRewardedAd(
                activity = activity,
                onRewardEarned = { amount, _ ->
                    Toast.makeText(context, "Reward Earned! +$amount XP added to your profile!", Toast.LENGTH_LONG).show()
                },
                onAdClosed = {}
            )
        },
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD97706)),
        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("rewarded_ad_button")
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
 * Loads and displays a genuine InterstitialAd when eligible & configured; otherwise
 * immediately calls onAdDismissed().
 */
@Composable
fun SubscriptionGatedFullScreenAdOverlay(
    format: AdFormat,
    placement: AdPlacement,
    onAdDismissed: () -> Unit,
    onRewardEarned: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val isEligible = shouldShowAds &&
        !SampleData.isUserPremium() &&
        SubscriptionAdManager.canLoadOrShowAd(format, placement)

    LaunchedEffect(isEligible, format, placement) {
        if (!isEligible || format != AdFormat.INTERSTITIAL) {
            onAdDismissed()
            return@LaunchedEffect
        }
        val activity = context as? Activity
        if (activity == null || !SubscriptionAdManager.canShowInterstitialNow()) {
            onAdDismissed()
            return@LaunchedEffect
        }
        SubscriptionAdManager.preloadInterstitialAd(context, placement) { loaded ->
            if (loaded && SubscriptionAdManager.canShowInterstitialNow()) {
                SubscriptionAdManager.showInterstitialAd(activity, placement, onAdDismissed)
            } else {
                onAdDismissed()
            }
        }
    }
}
