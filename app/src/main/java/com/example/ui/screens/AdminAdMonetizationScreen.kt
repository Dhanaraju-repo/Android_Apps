package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.SampleData
import com.example.ui.components.GoogleAdBanner
import com.example.util.AdMobConfigProvider
import com.example.util.AdMobConsentManager
import com.example.util.AdPlacement
import com.example.util.SubscriptionAdManager

/**
 * Production Admin Panel Module: Dedicated Ad Monetization & Revenue Analytics Management.
 */
@Composable
fun AdminAdMonetizationTabContent() {
    val context = LocalContext.current
    val adConfig by SubscriptionAdManager.adConfig.collectAsState()
    val subscriptionStatus by SubscriptionAdManager.subscriptionStatus.collectAsState()
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val isSdkInit by AdMobConsentManager.isMobileAdsInitialized.collectAsState()
    val isRewardedReady by SubscriptionAdManager.isRewardedAdReady.collectAsState()
    val activeAppId = SampleData.currentActiveAppId.value

    val totalImpressions by SubscriptionAdManager.totalImpressions.collectAsState()
    val estimatedRevenue by SubscriptionAdManager.estimatedTotalRevenue.collectAsState()

    var selectedAppScope by remember { mutableStateOf(activeAppId) }
    var selectedTabSection by remember { mutableStateOf(0) } // 0: Configuration & Provider, 1: Placements, 2: Mediation & Formats, 3: Frequency & Rewards

    // State bindings for Ad Configuration Text Fields
    var providerState by remember(adConfig.adProvider) { mutableStateOf(adConfig.adProvider) }
    var appIdText by remember(adConfig.androidAppId) { mutableStateOf(adConfig.androidAppId) }
    var bannerUnitText by remember(adConfig.adMobBannerUnitId) { mutableStateOf(adConfig.adMobBannerUnitId) }
    var interstitialUnitText by remember(adConfig.adMobInterstitialUnitId) { mutableStateOf(adConfig.adMobInterstitialUnitId) }
    var rewardedUnitText by remember(adConfig.adMobRewardedUnitId) { mutableStateOf(adConfig.adMobRewardedUnitId) }
    var nativeUnitText by remember(adConfig.adMobNativeUnitId) { mutableStateOf(adConfig.adMobNativeUnitId) }
    var appOpenUnitText by remember(adConfig.adMobAppOpenUnitId) { mutableStateOf(adConfig.adMobAppOpenUnitId) }
    var bonusXpText by remember(adConfig.bonusXpAmount) { mutableStateOf(adConfig.bonusXpAmount.toString()) }

    var minInterstitialSecondsText by remember(adConfig.minInterstitialIntervalSeconds) {
        mutableStateOf(adConfig.minInterstitialIntervalSeconds.toString())
    }
    var maxAdsSessionText by remember(adConfig.maxAdsPerSession) {
        mutableStateOf(adConfig.maxAdsPerSession.toString())
    }
    var maxAdsDayText by remember(adConfig.maxAdsPerDay) {
        mutableStateOf(adConfig.maxAdsPerDay.toString())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Real-Time Status & Guarantee Banner
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = if (shouldShowAds) Color(0xFFEFF6FF) else Color(0xFFF1F5F9)),
            border = BorderStroke(1.dp, if (shouldShowAds) Color(0xFF3B82F6) else Color(0xFFCBD5E1)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (shouldShowAds) Color(0xFF1D4ED8) else Color(0xFF475569),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ADMIN AD MONETIZATION CONTROL PANEL",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        color = if (shouldShowAds) Color(0xFF1E3A8A) else Color(0xFF334155)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "App: $selectedAppScope (${BuildConfig.APPLICATION_ID}) • Provider: ${adConfig.adProvider}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                Text(
                    text = "Build AdMob Mode: ${AdMobConfigProvider.statusSummary()}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (AdMobConfigProvider.isDebugBuild()) Color(0xFFB45309) else Color(0xFF1E40AF)
                )
                Text(
                    text = "SDK Initialized: $isSdkInit • Rewarded Ready: $isRewardedReady • Premium Guarantee: 100% Ad-Free",
                    fontSize = 11.sp,
                    color = Color(0xFF475569)
                )
            }
        }

        // Section Tabs Navigation
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
            border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Configuration Sections",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFF334155)
                )
                Spacer(modifier = Modifier.height(6.dp))
                ScrollableTabRow(
                    selectedTabIndex = selectedTabSection,
                    edgePadding = 4.dp,
                    containerColor = Color(0xFFF8FAFC),
                    contentColor = Color(0xFF2563EB)
                ) {
                    Tab(
                        selected = selectedTabSection == 0,
                        onClick = { selectedTabSection = 0 },
                        text = { Text("Provider & IDs", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    )
                    Tab(
                        selected = selectedTabSection == 1,
                        onClick = { selectedTabSection = 1 },
                        text = { Text("Placements", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    )
                    Tab(
                        selected = selectedTabSection == 2,
                        onClick = { selectedTabSection = 2 },
                        text = { Text("Mediation", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    )
                    Tab(
                        selected = selectedTabSection == 3,
                        onClick = { selectedTabSection = 3 },
                        text = { Text("Caps & Rewards", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }

        when (selectedTabSection) {
            0 -> {
                // Provider Selection & Credentials Configuration
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "A. Advertising Provider Setup",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = providerState == "DISABLED",
                                    onClick = {
                                        providerState = "DISABLED"
                                        SubscriptionAdManager.updateAdConfig(adConfig.copy(adProvider = "DISABLED", isAdsGloballyEnabledForFreeUsers = false, isAdMobEnabled = false), context, selectedAppScope)
                                    },
                                    label = { Text("No Ads / Disabled", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = providerState == "ADMOB",
                                    onClick = {
                                        providerState = "ADMOB"
                                        SubscriptionAdManager.updateAdConfig(adConfig.copy(adProvider = "ADMOB", isAdsGloballyEnabledForFreeUsers = true, isAdMobEnabled = true), context, selectedAppScope)
                                    },
                                    label = { Text("Google AdMob", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = providerState == "MEDIATION",
                                    onClick = {
                                        providerState = "MEDIATION"
                                        SubscriptionAdManager.updateAdConfig(adConfig.copy(adProvider = "MEDIATION", isAdsGloballyEnabledForFreeUsers = true, isAdMobEnabled = true, isThirdPartyAdsEnabled = true), context, selectedAppScope)
                                    },
                                    label = { Text("AdMob + Mediation", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        AdminAdToggleRow(
                            title = "Enable Ads for Free Users",
                            subtitle = "Master switch to turn ads on or off for Free tier users",
                            checked = adConfig.isAdsGloballyEnabledForFreeUsers,
                            onCheckedChange = { isEnabled ->
                                SubscriptionAdManager.updateAdConfig(adConfig.copy(isAdsGloballyEnabledForFreeUsers = isEnabled), context, selectedAppScope)
                            }
                        )

                        AdminAdToggleRow(
                            title = "Test Mode vs Production Mode",
                            subtitle = "Use official Google Mobile Ads test device config & test unit IDs",
                            checked = adConfig.isTestMode,
                            onCheckedChange = { isTest ->
                                SubscriptionAdManager.updateAdConfig(adConfig.copy(isTestMode = isTest), context, selectedAppScope)
                            }
                        )

                        Text(
                            text = "B. Application & Ad Unit Configuration",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.padding(top = 8.dp)
                        )

                        OutlinedTextField(
                            value = appIdText,
                            onValueChange = { appIdText = it },
                            label = { Text("Android Application ID (com.google.android.gms.ads.APPLICATION_ID)") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = bannerUnitText,
                            onValueChange = { bannerUnitText = it },
                            label = { Text("Banner Ad Unit ID") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = nativeUnitText,
                            onValueChange = { nativeUnitText = it },
                            label = { Text("Native Ad Unit ID") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = interstitialUnitText,
                            onValueChange = { interstitialUnitText = it },
                            label = { Text("Interstitial Ad Unit ID") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = rewardedUnitText,
                            onValueChange = { rewardedUnitText = it },
                            label = { Text("Rewarded Ad Unit ID") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = appOpenUnitText,
                            onValueChange = { appOpenUnitText = it },
                            label = { Text("App Open Ad Unit ID") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                val allowDemo = AdMobConfigProvider.isDebugBuild()
                                val expectedPub = AdMobConfigProvider.expectedPublisherId()
                                val trimmedAppId = appIdText.trim()
                                val trimmedBanner = bannerUnitText.trim()
                                val trimmedNative = nativeUnitText.trim()
                                val trimmedInterstitial = interstitialUnitText.trim()
                                val trimmedRewarded = rewardedUnitText.trim()
                                val trimmedAppOpen = appOpenUnitText.trim()

                                if (!allowDemo && trimmedAppId.isNotEmpty()) {
                                    val appCheck = AdMobConfigProvider.validateAppId(
                                        appId = trimmedAppId,
                                        allowDemo = false,
                                        expectedPublisherId = expectedPub
                                    )
                                    if (!appCheck.isValid) {
                                        Toast.makeText(context, "Invalid AdMob App ID: ${appCheck.reason}", Toast.LENGTH_LONG).show()
                                        return@Button
                                    }
                                    if (BuildConfig.ADMOB_APP_ID.isNotBlank() && trimmedAppId != BuildConfig.ADMOB_APP_ID) {
                                        Toast.makeText(context, "Release App ID must match AndroidManifest (${BuildConfig.ADMOB_APP_ID})", Toast.LENGTH_LONG).show()
                                        return@Button
                                    }
                                }

                                val unitEntries = listOf(
                                    "Banner" to trimmedBanner,
                                    "Native" to trimmedNative,
                                    "Interstitial" to trimmedInterstitial,
                                    "Rewarded" to trimmedRewarded,
                                    "App Open" to trimmedAppOpen
                                )
                                for ((label, value) in unitEntries) {
                                    if (value.isNotEmpty()) {
                                        val check = AdMobConfigProvider.validateUnitId(
                                            unitId = value,
                                            allowDemo = allowDemo,
                                            expectedPublisherId = expectedPub,
                                            expectedAppId = if (allowDemo) "" else BuildConfig.ADMOB_APP_ID
                                        )
                                        if (!check.isValid) {
                                            Toast.makeText(context, "Invalid $label Unit ID: ${check.reason}", Toast.LENGTH_LONG).show()
                                            return@Button
                                        }
                                    }
                                }

                                val updated = adConfig.copy(
                                    adProvider = providerState,
                                    androidAppId = trimmedAppId,
                                    adMobBannerUnitId = trimmedBanner,
                                    adMobNativeUnitId = trimmedNative,
                                    adMobInterstitialUnitId = trimmedInterstitial,
                                    adMobRewardedUnitId = trimmedRewarded,
                                    adMobAppOpenUnitId = trimmedAppOpen
                                )
                                SubscriptionAdManager.updateAdConfig(updated, context, selectedAppScope)
                                Toast.makeText(context, "Saved AdMob Configuration for $selectedAppScope!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Ad Credentials & Config", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            1 -> {
                // Placement Management
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Placement Location Controls",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Enable or disable advertisements independently per screen location for $selectedAppScope:",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )

                        AdPlacement.entries.forEach { placement ->
                            val enabled = adConfig.enabledPlacements[placement.key] ?: true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF8FAFC), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = placement.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF1E293B)
                                    )
                                    Text(
                                        text = "Key: ${placement.key}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { isEnabled ->
                                        SubscriptionAdManager.setPlacementEnabled(placement, isEnabled, context, selectedAppScope)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                // Mediation Networks & Formats Controls
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Ad Networks & Formats",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )

                        AdminAdToggleRow(
                            title = "Google AdMob Demand",
                            subtitle = "Enable Google Mobile Ads SDK demand source",
                            checked = adConfig.isAdMobEnabled,
                            onCheckedChange = { SubscriptionAdManager.updateAdConfig(adConfig.copy(isAdMobEnabled = it), context, selectedAppScope) }
                        )

                        AdminAdToggleRow(
                            title = "Third-Party Mediation Partners",
                            subtitle = "Enable waterfall & bidding mediation networks",
                            checked = adConfig.isThirdPartyAdsEnabled,
                            onCheckedChange = { SubscriptionAdManager.updateAdConfig(adConfig.copy(isThirdPartyAdsEnabled = it), context, selectedAppScope) }
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Ad Format Toggles",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = Color(0xFF0F172A)
                        )

                        AdminAdToggleRow("Banner Ads", "Adaptive top/bottom banner ads", adConfig.isBannerAdsEnabled) {
                            SubscriptionAdManager.updateAdConfig(adConfig.copy(isBannerAdsEnabled = it), context, selectedAppScope)
                        }
                        AdminAdToggleRow("Native Ads", "In-feed cards", adConfig.isNativeAdsEnabled) {
                            SubscriptionAdManager.updateAdConfig(adConfig.copy(isNativeAdsEnabled = it), context, selectedAppScope)
                        }
                        AdminAdToggleRow("Interstitial Ads", "Natural transition full-screen ads", adConfig.isInterstitialAdsEnabled) {
                            SubscriptionAdManager.updateAdConfig(adConfig.copy(isInterstitialAdsEnabled = it), context, selectedAppScope)
                        }
                        AdminAdToggleRow("Rewarded Ads", "Voluntary study bonus video ads", adConfig.isRewardedAdsEnabled) {
                            SubscriptionAdManager.updateAdConfig(adConfig.copy(isRewardedAdsEnabled = it), context, selectedAppScope)
                        }
                        AdminAdToggleRow("App Open Ads", "Cold start & warm resume ads", adConfig.isAppOpenAdsEnabled) {
                            SubscriptionAdManager.updateAdConfig(adConfig.copy(isAppOpenAdsEnabled = it), context, selectedAppScope)
                        }
                    }
                }
            }

            3 -> {
                // Frequency Caps & Rewarded Bonus Configuration
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Frequency Capping & Rewarded Bonus",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )

                        OutlinedTextField(
                            value = bonusXpText,
                            onValueChange = { bonusXpText = it },
                            label = { Text("Rewarded Ad Bonus XP Amount") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = minInterstitialSecondsText,
                            onValueChange = { minInterstitialSecondsText = it },
                            label = { Text("Minimum Interstitial Interval (Seconds)") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = maxAdsSessionText,
                            onValueChange = { maxAdsSessionText = it },
                            label = { Text("Maximum Ads Per Session") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = maxAdsDayText,
                            onValueChange = { maxAdsDayText = it },
                            label = { Text("Maximum Ads Per User Per Day") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                val minSec = minInterstitialSecondsText.toIntOrNull() ?: 180
                                val maxSession = maxAdsSessionText.toIntOrNull() ?: 10
                                val maxDay = maxAdsDayText.toIntOrNull() ?: 20
                                val bonus = bonusXpText.toIntOrNull() ?: 50

                                SubscriptionAdManager.updateAdConfig(
                                    adConfig.copy(
                                        minInterstitialIntervalSeconds = minSec,
                                        maxAdsPerSession = maxSession,
                                        maxAdsPerDay = maxDay,
                                        bonusXpAmount = bonus
                                    ),
                                    context,
                                    selectedAppScope
                                )
                                Toast.makeText(context, "Frequency capping & bonus settings saved!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Frequency Caps & Rewards", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAdToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Color(0xFF1E293B))
            Text(text = subtitle, fontSize = 11.5.sp, color = Color(0xFF64748B))
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
