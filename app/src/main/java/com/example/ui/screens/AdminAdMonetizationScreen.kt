package com.example.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.BuildConfig
import com.example.data.SampleData
import com.example.ui.theme.AdminPastelTokens
import com.example.util.AdMobConfigProvider
import com.example.util.AdMobConsentManager
import com.example.util.AdMobRegistryAssetLoader
import com.example.util.AdMonetizationConfigRepository
import com.example.util.AdPlacement
import com.example.util.MediationNetworkRegistry
import com.example.util.SubscriptionAdManager
import com.example.util.TenantAuthManager
import kotlinx.coroutines.launch

/**
 * Centralized Admin Panel Module: Global & App-Wise Ads Monetization Control Center.
 *
 * Tabs:
 * 0. Provider & IDs      (Global vs App-Specific override + validated IDs + Firestore sync)
 * 1. Formats & Placements (Independent toggles for 5 formats + 13 placements)
 * 2. Mediation           (AdMob + AppLovin, Unity Ads, Meta, InMobi, etc. + live adapter status)
 * 3. Caps & Consent      (Session/daily/interval caps, UMP privacy options, policy guardrails)
 * 4. Analytics           (Real ILRD impressions, clicks, CTR, eCPM, revenue + CSV export)
 * 5. 264 Apps Registry   (Authoritative status overview across all 264 apps / 9 Firebase projects)
 */
@Composable
fun AdminAdMonetizationTabContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val registry = remember(context) { AdMobRegistryAssetLoader.loadFromAssets(context) }

    val globalConfig by SubscriptionAdManager.globalAdConfig.collectAsState()
    val appOverrides by SubscriptionAdManager.appAdConfigs.collectAsState()
    val shouldShowAds by SubscriptionAdManager.shouldShowAds.collectAsState()
    val isSdkInit by AdMobConsentManager.isMobileAdsInitialized.collectAsState()
    val isRewardedReady by SubscriptionAdManager.isRewardedAdReady.collectAsState()
    val isAppOpenReady by SubscriptionAdManager.isAppOpenAdReady.collectAsState()
    val isPrivacyRequired by AdMobConsentManager.isPrivacyOptionsRequired.collectAsState()
    val adapterStatuses by AdMobConsentManager.adapterStatuses.collectAsState()
    val sessionAdsShown by SubscriptionAdManager.sessionAdsShownCount.collectAsState()
    val dailyAdsShown by SubscriptionAdManager.dailyAdsShownCount.collectAsState()

    val activeAppId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        .ifBlank { SampleData.currentActiveAppId.value }

    // Scope can be "GLOBAL" or a specific immutable appId across all 264 apps
    var selectedScope by remember { mutableStateOf("GLOBAL") }
    var isSyncingCloud by remember { mutableStateOf(false) }
    var showAppPickerDialog by remember { mutableStateOf(false) }
    var selectedTabSection by remember { mutableIntStateOf(0) }

    val isGlobalScope = selectedScope == "GLOBAL"
    val hasAppOverride = !isGlobalScope && appOverrides.containsKey(selectedScope)
    val selectedRegistryEntry = remember(selectedScope, registry) {
        if (isGlobalScope) null else registry.findByAppId(selectedScope)
    }
    val selectedAppDisplayName = remember(selectedScope, selectedRegistryEntry) {
        if (isGlobalScope) {
            "Global Default (All 264 Apps)"
        } else {
            selectedRegistryEntry?.name
                ?: SampleData.appsListState.firstOrNull { it.id == selectedScope }?.name
                ?: selectedScope
        }
    }

    val editingConfig = remember(selectedScope, globalConfig, appOverrides) {
        if (isGlobalScope) globalConfig else SubscriptionAdManager.getConfigForApp(selectedScope)
    }

    // Editable fields bound strictly to the currently selected scope
    var providerState by remember(selectedScope, editingConfig.adProvider) { mutableStateOf(editingConfig.adProvider) }
    var appIdText by remember(selectedScope, editingConfig.androidAppId, selectedRegistryEntry) {
        mutableStateOf(
            if (isGlobalScope) "" else editingConfig.androidAppId.ifBlank { selectedRegistryEntry?.admobAppId.orEmpty() }
        )
    }
    var bannerUnitText by remember(selectedScope, editingConfig.adMobBannerUnitId, selectedRegistryEntry) {
        mutableStateOf(
            if (isGlobalScope) "" else editingConfig.adMobBannerUnitId.ifBlank { selectedRegistryEntry?.bannerUnitId.orEmpty() }
        )
    }
    var interstitialUnitText by remember(selectedScope, editingConfig.adMobInterstitialUnitId, selectedRegistryEntry) {
        mutableStateOf(
            if (isGlobalScope) "" else editingConfig.adMobInterstitialUnitId.ifBlank { selectedRegistryEntry?.interstitialUnitId.orEmpty() }
        )
    }
    var rewardedUnitText by remember(selectedScope, editingConfig.adMobRewardedUnitId, selectedRegistryEntry) {
        mutableStateOf(
            if (isGlobalScope) "" else editingConfig.adMobRewardedUnitId.ifBlank { selectedRegistryEntry?.rewardedUnitId.orEmpty() }
        )
    }
    var nativeUnitText by remember(selectedScope, editingConfig.adMobNativeUnitId, selectedRegistryEntry) {
        mutableStateOf(
            if (isGlobalScope) "" else editingConfig.adMobNativeUnitId.ifBlank { selectedRegistryEntry?.nativeUnitId.orEmpty() }
        )
    }
    var appOpenUnitText by remember(selectedScope, editingConfig.adMobAppOpenUnitId, selectedRegistryEntry) {
        mutableStateOf(
            if (isGlobalScope) "" else editingConfig.adMobAppOpenUnitId.ifBlank { selectedRegistryEntry?.appOpenUnitId.orEmpty() }
        )
    }
    var bonusXpText by remember(selectedScope, editingConfig.bonusXpAmount) { mutableStateOf(editingConfig.bonusXpAmount.toString()) }
    var minInterstitialSecondsText by remember(selectedScope, editingConfig.minInterstitialIntervalSeconds) {
        mutableStateOf(editingConfig.minInterstitialIntervalSeconds.toString())
    }
    var appOpenMinSecondsText by remember(selectedScope, editingConfig.appOpenMinIntervalSeconds) {
        mutableStateOf(editingConfig.appOpenMinIntervalSeconds.toString())
    }
    var bannerRefreshSecondsText by remember(selectedScope, editingConfig.bannerRefreshIntervalSeconds) {
        mutableStateOf(editingConfig.bannerRefreshIntervalSeconds.toString())
    }
    var maxAdsSessionText by remember(selectedScope, editingConfig.maxAdsPerSession) {
        mutableStateOf(editingConfig.maxAdsPerSession.toString())
    }
    var maxAdsDayText by remember(selectedScope, editingConfig.maxAdsPerDay) {
        mutableStateOf(editingConfig.maxAdsPerDay.toString())
    }

    fun applyImmediateScopeConfig(next: com.example.util.AdManagementConfig) {
        if (isGlobalScope) {
            SubscriptionAdManager.updateGlobalAdConfig(next, context)
        } else {
            SubscriptionAdManager.updateAppAdConfig(selectedScope, next, useCustomOverride = true, context = context)
        }
    }

    fun syncSelectedScopeToCloud(configToSave: com.example.util.AdManagementConfig, useOverride: Boolean) {
        scope.launch {
            isSyncingCloud = true
            val adminEmail = SampleData.userProfileState.value.email.ifBlank { "super-admin" }
            val result = if (isGlobalScope) {
                AdMonetizationConfigRepository.saveGlobalConfig(configToSave, adminEmail)
            } else {
                AdMonetizationConfigRepository.saveAppOverrideConfig(selectedScope, configToSave, useOverride, adminEmail)
            }
            isSyncingCloud = false
            Toast.makeText(
                context,
                if (result.isSuccess) {
                    if (isGlobalScope) "Global Ads config synced to Firestore!" else "Saved $selectedScope override to Firestore!"
                } else {
                    "Local save OK; cloud sync error: ${result.exceptionOrNull()?.message ?: "permission/network"}"
                },
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Load remote config whenever Admin switches scope
    LaunchedEffect(selectedScope) {
        if (isGlobalScope) {
            AdMonetizationConfigRepository.fetchGlobalConfig().getOrNull()?.let {
                SubscriptionAdManager.updateGlobalAdConfig(it, context)
            }
        } else {
            AdMonetizationConfigRepository.fetchAppOverrideConfig(selectedScope, globalConfig)
                .getOrNull()
                ?.let { (useOverride, cfg) ->
                    SubscriptionAdManager.updateAppAdConfig(selectedScope, cfg, useOverride, context)
                }
        }
    }

    val tabTitles = listOf("Provider & IDs", "Placements", "Mediation", "Caps & Consent", "Analytics", "264 Apps")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AdminPastelTokens.CanvasWarm)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Status Card (Pastel Gradient — no dark background)
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AdminPastelTokens.HeaderPastelGradient)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = AdminPastelTokens.LavenderAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ADS MONETIZATION CONTROL CENTER",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            color = AdminPastelTokens.InkPrimary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (shouldShowAds) AdminPastelTokens.MintBg else AdminPastelTokens.SurfaceElevated,
                        border = BorderStroke(1.dp, if (shouldShowAds) AdminPastelTokens.MintBorder else AdminPastelTokens.LavenderBorder)
                    ) {
                        Text(
                            text = if (shouldShowAds) "FREE ADS ON" else "ADS GATED",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = if (shouldShowAds) AdminPastelTokens.MintAccent else AdminPastelTokens.InkSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Text(
                    text = "Build Mode: ${AdMobConfigProvider.statusSummary()}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (AdMobConfigProvider.isDebugBuild()) AdminPastelTokens.ButterAccent else AdminPastelTokens.SkyAccent
                )
                Text(
                    text = "SDK Init: $isSdkInit • Rewarded: $isRewardedReady • App Open: $isAppOpenReady • VIP: 100% Ad-Free",
                    fontSize = 11.sp,
                    color = AdminPastelTokens.InkSecondary
                )
                if (registry.publisherId.isNotBlank()) {
                    Text(
                        text = "Publisher: ${registry.publisherId} • ${registry.apps.size} Registered Apps • Active App: $activeAppId",
                        fontSize = 10.5.sp,
                        color = AdminPastelTokens.InkMuted
                    )
                }
            }
        }

        // Scope Selector: Global Default vs App-Specific Override across 264 apps
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.MintBg),
            border = BorderStroke(1.dp, AdminPastelTokens.MintBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Target Scope (Strict App-Wise Isolation)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = AdminPastelTokens.InkPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = isGlobalScope,
                            onClick = { selectedScope = "GLOBAL" },
                            label = { Text("Global (All 264)", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedScope == activeAppId,
                            onClick = { selectedScope = activeAppId },
                            label = { Text("This App", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { showAppPickerDialog = true },
                            label = { Text("Select Any App (264)", fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
                            leadingIcon = { Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Text(
                            text = selectedAppDisplayName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = AdminPastelTokens.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isGlobalScope) {
                                "Applies to every app without a custom override (never shares App/Unit IDs)."
                            } else if (hasAppOverride) {
                                "Custom app override ACTIVE (${selectedRegistryEntry?.status ?: "CUSTOM"})"
                            } else {
                                "Inheriting Global defaults (${selectedRegistryEntry?.status ?: "AWAITING_REGISTRATION"})"
                            },
                            fontSize = 10.5.sp,
                            color = AdminPastelTokens.InkMuted
                        )
                    }
                    if (!isGlobalScope && hasAppOverride) {
                        TextButton(
                            onClick = {
                                SubscriptionAdManager.clearAppOverride(selectedScope, context)
                                scope.launch {
                                    AdMonetizationConfigRepository.deleteAppOverrideConfig(selectedScope)
                                }
                                Toast.makeText(context, "Reset $selectedScope to Global defaults.", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("Reset", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Section Tabs
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.LavenderBg),
            border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabSection,
                edgePadding = 4.dp,
                containerColor = Color.Transparent,
                contentColor = AdminPastelTokens.LavenderAccent
            ) {
                tabTitles.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTabSection == idx,
                        onClick = { selectedTabSection = idx },
                        text = {
                            Text(
                                text = title,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        when (selectedTabSection) {
            0 -> {
                // Provider & IDs
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                    border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "A. Advertising Provider Setup",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = AdminPastelTokens.InkPrimary
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "DISABLED" to "Disabled",
                                "ADMOB" to "Google AdMob",
                                "MEDIATION" to "AdMob + Mediation"
                            ).forEach { (key, label) ->
                                item {
                                    FilterChip(
                                        selected = providerState == key,
                                        onClick = {
                                            providerState = key
                                            val updated = editingConfig.copy(
                                                adProvider = key,
                                                isAdsGloballyEnabledForFreeUsers = key != "DISABLED",
                                                isAdMobEnabled = key != "DISABLED",
                                                isThirdPartyAdsEnabled = key == "MEDIATION"
                                            )
                                            applyImmediateScopeConfig(updated)
                                        },
                                        label = { Text(label, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                        }

                        AdminAdToggleRow(
                            title = "Enable Ads for Free Users",
                            subtitle = "Master switch for free tier; VIP subscribers always stay 100% ad-free",
                            checked = editingConfig.isAdsGloballyEnabledForFreeUsers,
                            onCheckedChange = { applyImmediateScopeConfig(editingConfig.copy(isAdsGloballyEnabledForFreeUsers = it)) }
                        )

                        AdminAdToggleRow(
                            title = "Test Mode Indicator",
                            subtitle = "DEBUG builds ALWAYS enforce official Google demo IDs; Release rejects demo IDs",
                            checked = if (AdMobConfigProvider.isDebugBuild()) true else editingConfig.isTestMode,
                            onCheckedChange = {
                                if (!AdMobConfigProvider.isDebugBuild()) {
                                    applyImmediateScopeConfig(editingConfig.copy(isTestMode = it))
                                } else {
                                    Toast.makeText(context, "Debug builds always enforce Google test ads.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )

                        if (isGlobalScope) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AdminPastelTokens.SkyBg,
                                border = BorderStroke(1.dp, AdminPastelTokens.SkyBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Global Scope intentionally hides AdMob App ID & Unit ID fields so one app's IDs can never leak to the other 263 apps. Select a specific app above or edit app/admob-configs/admob_registry.json to configure IDs.",
                                    fontSize = 11.5.sp,
                                    color = AdminPastelTokens.SkyAccent,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else {
                            Text(
                                text = "B. App-Specific AdMob IDs ($selectedScope)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = AdminPastelTokens.InkPrimary,
                                modifier = Modifier.padding(top = 4.dp)
                            )

                            OutlinedTextField(
                                value = appIdText,
                                onValueChange = { appIdText = it },
                                label = { Text("AdMob App ID (~)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = bannerUnitText,
                                onValueChange = { bannerUnitText = it },
                                label = { Text("Banner Ad Unit ID (/)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = nativeUnitText,
                                onValueChange = { nativeUnitText = it },
                                label = { Text("Native Ad Unit ID (/)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = interstitialUnitText,
                                onValueChange = { interstitialUnitText = it },
                                label = { Text("Interstitial Ad Unit ID (/)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = rewardedUnitText,
                                onValueChange = { rewardedUnitText = it },
                                label = { Text("Rewarded Ad Unit ID (/)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = appOpenUnitText,
                                onValueChange = { appOpenUnitText = it },
                                label = { Text("App Open Ad Unit ID (/)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                val updated = if (isGlobalScope) {
                                    editingConfig.copy(adProvider = providerState)
                                } else {
                                    val allowDemo = AdMobConfigProvider.isDebugBuild()
                                    val expectedPub = registry.publisherId.ifBlank { AdMobConfigProvider.expectedPublisherId() }
                                    val tAppId = appIdText.trim()
                                    val tBanner = bannerUnitText.trim()
                                    val tNative = nativeUnitText.trim()
                                    val tInt = interstitialUnitText.trim()
                                    val tRew = rewardedUnitText.trim()
                                    val tOpen = appOpenUnitText.trim()

                                    if (!allowDemo && tAppId.isNotEmpty()) {
                                        val check = AdMobConfigProvider.validateAppId(tAppId, false, expectedPub)
                                        if (!check.isValid) {
                                            Toast.makeText(context, "Invalid AdMob App ID: ${check.reason}", Toast.LENGTH_LONG).show()
                                            return@Button
                                        }
                                        if (selectedScope == activeAppId &&
                                            BuildConfig.ADMOB_APP_ID.isNotBlank() &&
                                            tAppId != BuildConfig.ADMOB_APP_ID
                                        ) {
                                            Toast.makeText(context, "Release App ID must match manifest (${BuildConfig.ADMOB_APP_ID})", Toast.LENGTH_LONG).show()
                                            return@Button
                                        }
                                    }
                                    val pairs = listOf(
                                        "Banner" to tBanner,
                                        "Native" to tNative,
                                        "Interstitial" to tInt,
                                        "Rewarded" to tRew,
                                        "App Open" to tOpen
                                    )
                                    for ((label, value) in pairs) {
                                        if (value.isNotEmpty()) {
                                            val check = AdMobConfigProvider.validateUnitId(
                                                unitId = value,
                                                allowDemo = allowDemo,
                                                expectedPublisherId = expectedPub,
                                                expectedAppId = if (allowDemo) "" else tAppId
                                            )
                                            if (!check.isValid) {
                                                Toast.makeText(context, "Invalid $label Unit ID: ${check.reason}", Toast.LENGTH_LONG).show()
                                                return@Button
                                            }
                                        }
                                    }
                                    editingConfig.copy(
                                        adProvider = providerState,
                                        androidAppId = tAppId,
                                        adMobBannerUnitId = tBanner,
                                        adMobNativeUnitId = tNative,
                                        adMobInterstitialUnitId = tInt,
                                        adMobRewardedUnitId = tRew,
                                        adMobAppOpenUnitId = tOpen
                                    )
                                }
                                applyImmediateScopeConfig(updated)
                                syncSelectedScopeToCloud(updated, useOverride = !isGlobalScope)
                            },
                            enabled = !isSyncingCloud,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.LavenderAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSyncingCloud) "Syncing..." else if (isGlobalScope) "Save & Sync Global Ads Config" else "Save & Sync App Override",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            1 -> {
                // Independent Formats + Placements
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                    border = BorderStroke(1.dp, AdminPastelTokens.MintBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Independent Ad Format Controls",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = AdminPastelTokens.InkPrimary
                        )
                        AdminAdToggleRow("Banner Ads", "Adaptive bottom/inline banner ads", editingConfig.isBannerAdsEnabled) {
                            applyImmediateScopeConfig(editingConfig.copy(isBannerAdsEnabled = it))
                        }
                        AdminAdToggleRow("Native Ads", "In-feed native study cards", editingConfig.isNativeAdsEnabled) {
                            applyImmediateScopeConfig(editingConfig.copy(isNativeAdsEnabled = it))
                        }
                        AdminAdToggleRow("Interstitial Ads", "Natural transition full-screen ads (interval-capped)", editingConfig.isInterstitialAdsEnabled) {
                            applyImmediateScopeConfig(editingConfig.copy(isInterstitialAdsEnabled = it))
                        }
                        AdminAdToggleRow("Rewarded Ads", "Voluntary study bonus XP video ads", editingConfig.isRewardedAdsEnabled) {
                            applyImmediateScopeConfig(editingConfig.copy(isRewardedAdsEnabled = it))
                        }
                        AdminAdToggleRow("App Open Ads", "Warm-resume ads (4h freshness + interval-capped)", editingConfig.isAppOpenAdsEnabled) {
                            applyImmediateScopeConfig(editingConfig.copy(isAppOpenAdsEnabled = it))
                        }

                        HorizontalDivider(color = AdminPastelTokens.LavenderBorder)

                        Text(
                            text = "Screen Placement Controls ($selectedAppDisplayName)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AdminPastelTokens.InkPrimary
                        )
                        AdPlacement.entries.forEach { placement ->
                            val enabled = editingConfig.enabledPlacements[placement.key] ?: true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AdminPastelTokens.SurfaceSoftCard, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(placement.displayName, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = AdminPastelTokens.InkPrimary)
                                    Text("Key: ${placement.key}", fontSize = 10.5.sp, color = AdminPastelTokens.InkMuted)
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { isEnabled ->
                                        val updatedPlacements = editingConfig.enabledPlacements.toMutableMap().apply {
                                            put(placement.key, isEnabled)
                                        }
                                        applyImmediateScopeConfig(editingConfig.copy(enabledPlacements = updatedPlacements))
                                    }
                                )
                            }
                        }

                        Button(
                            onClick = { syncSelectedScopeToCloud(editingConfig, useOverride = !isGlobalScope) },
                            enabled = !isSyncingCloud,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.MintAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sync Format & Placement Changes to Cloud", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            2 -> {
                // Mediation Networks & Adapter Inspection
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                    border = BorderStroke(1.dp, AdminPastelTokens.SkyBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "AdMob Mediation Partners (Future-Ready)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = AdminPastelTokens.InkPrimary
                        )
                        AdminAdToggleRow(
                            title = "Enable Third-Party Mediation",
                            subtitle = "Allows AdMob mediation groups (AppLovin, Unity Ads, Meta, etc.)",
                            checked = editingConfig.isThirdPartyAdsEnabled,
                            onCheckedChange = {
                                applyImmediateScopeConfig(
                                    editingConfig.copy(
                                        isThirdPartyAdsEnabled = it,
                                        adProvider = if (it) "MEDIATION" else if (editingConfig.isAdMobEnabled) "ADMOB" else "DISABLED"
                                    )
                                )
                            }
                        )

                        MediationNetworkRegistry.supportedNetworks.forEach { spec ->
                            val enabled = MediationNetworkRegistry.isNetworkEnabled(editingConfig, spec.id)
                            val installed = remember(spec.adapterClassName) { spec.isAdapterInstalledOnClasspath() }
                            val runtimeStatus = adapterStatuses[spec.adapterClassName]
                            val statusLabel = when {
                                runtimeStatus != null -> runtimeStatus.state
                                installed && isSdkInit -> "INSTALLED"
                                installed -> "BUNDLED"
                                else -> "ADAPTER NOT ADDED"
                            }
                            val statusBg = if (installed) AdminPastelTokens.MintBg else AdminPastelTokens.PeachBg
                            val statusFg = if (installed) AdminPastelTokens.MintAccent else AdminPastelTokens.PeachAccent

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AdminPastelTokens.SurfaceSoftCard, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Text(spec.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AdminPastelTokens.InkPrimary)
                                        Text(spec.description, fontSize = 11.sp, color = AdminPastelTokens.InkMuted)
                                    }
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { nextEnabled ->
                                            val updated = MediationNetworkRegistry.setNetworkEnabled(editingConfig, spec.id, nextEnabled)
                                            applyImmediateScopeConfig(updated)
                                        }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = statusBg) {
                                        Text(
                                            text = statusLabel,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = statusFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    if (runtimeStatus != null && runtimeStatus.latencyMs > 0) {
                                        Text("${runtimeStatus.latencyMs}ms", fontSize = 10.sp, color = AdminPastelTokens.InkMuted)
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = { syncSelectedScopeToCloud(editingConfig, useOverride = !isGlobalScope) },
                            enabled = !isSyncingCloud,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.SkyAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sync Mediation Preferences to Cloud", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            3 -> {
                // Frequency Caps, Rewards & UMP Privacy Compliance
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
                    border = BorderStroke(1.dp, AdminPastelTokens.PeachBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Frequency Capping & Policy Compliance",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = AdminPastelTokens.InkPrimary
                        )

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AdminPastelTokens.PeachBg,
                            border = BorderStroke(1.dp, AdminPastelTokens.PeachBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Device usage: $sessionAdsShown/${editingConfig.maxAdsPerSession} session • $dailyAdsShown/${editingConfig.maxAdsPerDay} today",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AdminPastelTokens.PeachAccent,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    SubscriptionAdManager.resetFrequencyCounters(context)
                                    Toast.makeText(context, "Frequency counters reset.", Toast.LENGTH_SHORT).show()
                                }) {
                                    Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = bonusXpText,
                            onValueChange = { bonusXpText = it },
                            label = { Text("Rewarded Ad Bonus XP Amount") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = minInterstitialSecondsText,
                            onValueChange = { minInterstitialSecondsText = it },
                            label = { Text("Min Interstitial Interval (Seconds, >= 30)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = appOpenMinSecondsText,
                            onValueChange = { appOpenMinSecondsText = it },
                            label = { Text("Min App Open Interval (Seconds, >= 60)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = bannerRefreshSecondsText,
                            onValueChange = { bannerRefreshSecondsText = it },
                            label = { Text("Banner Refresh Interval (Seconds, >= 30)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = maxAdsSessionText,
                            onValueChange = { maxAdsSessionText = it },
                            label = { Text("Maximum Ads Per Session") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = maxAdsDayText,
                            onValueChange = { maxAdsDayText = it },
                            label = { Text("Maximum Ads Per User Per Day") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider(color = AdminPastelTokens.LavenderBorder)

                        AdminAdToggleRow(
                            title = "Require UMP Consent (GDPR / CCPA)",
                            subtitle = "Checks Google User Messaging Platform consent before live ad requests",
                            checked = editingConfig.consentRequired,
                            onCheckedChange = { applyImmediateScopeConfig(editingConfig.copy(consentRequired = it)) }
                        )
                        AdminAdToggleRow(
                            title = "Allow Personalized Ads When Consented",
                            subtitle = "When OFF, passes npa=1 non-personalized ad bundle to AdMob requests",
                            checked = editingConfig.personalizedAdsConsentGranted,
                            onCheckedChange = { applyImmediateScopeConfig(editingConfig.copy(personalizedAdsConsentGranted = it)) }
                        )

                        if (isPrivacyRequired) {
                            OutlinedButton(
                                onClick = {
                                    (context as? Activity)?.let { act ->
                                        AdMobConsentManager.showPrivacyOptionsForm(act) { err ->
                                            Toast.makeText(context, err ?: "Privacy preferences updated.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open UMP Privacy Options Form")
                            }
                        }

                        Button(
                            onClick = {
                                val updated = editingConfig.copy(
                                    bonusXpAmount = (bonusXpText.toIntOrNull() ?: 50).coerceIn(1, 1000),
                                    minInterstitialIntervalSeconds = (minInterstitialSecondsText.toIntOrNull() ?: 180).coerceIn(30, 3600),
                                    appOpenMinIntervalSeconds = (appOpenMinSecondsText.toIntOrNull() ?: 300).coerceIn(60, 86400),
                                    bannerRefreshIntervalSeconds = (bannerRefreshSecondsText.toIntOrNull() ?: 60).coerceIn(30, 600),
                                    maxAdsPerSession = (maxAdsSessionText.toIntOrNull() ?: 10).coerceIn(1, 200),
                                    maxAdsPerDay = (maxAdsDayText.toIntOrNull() ?: 20).coerceIn(1, 500)
                                )
                                applyImmediateScopeConfig(updated)
                                syncSelectedScopeToCloud(updated, useOverride = !isGlobalScope)
                            },
                            enabled = !isSyncingCloud,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminPastelTokens.PeachAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save & Sync Caps & Consent Policy", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            4 -> AdminAdsAnalyticsTab(registry = registry)

            5 -> AdminAdMobRegistryTab(
                registry = registry,
                selectedAppId = selectedScope,
                onSelectAppForEditing = { appId ->
                    selectedScope = appId
                    selectedTabSection = 0
                }
            )
        }
    }

    if (showAppPickerDialog) {
        AdScopeAppPickerDialog(
            registry = registry,
            onDismiss = { showAppPickerDialog = false },
            onSelectApp = { appId ->
                selectedScope = appId
                showAppPickerDialog = false
            }
        )
    }
}

@Composable
private fun AdScopeAppPickerDialog(
    registry: com.example.util.AdMobRegistrySnapshot,
    onDismiss: () -> Unit,
    onSelectApp: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val appOptions = remember(registry) {
        if (registry.apps.isNotEmpty()) {
            registry.apps.map { Triple(it.id, it.name, "${it.packageName} • ${it.status}") }
        } else {
            SampleData.appsListState.map { Triple(it.id, it.name, it.packageName) }
        }
    }
    val filtered = remember(appOptions, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) appOptions else appOptions.filter {
            it.first.lowercase().contains(q) ||
                it.second.lowercase().contains(q) ||
                it.third.lowercase().contains(q)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
            border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select Target App (${appOptions.size})", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = AdminPastelTokens.InkPrimary)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name, app ID, or package...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered, key = { it.first }) { (id, name, sub) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AdminPastelTokens.SurfaceSoftCard,
                            modifier = Modifier.fillMaxWidth().clickable { onSelectApp(id) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = AdminPastelTokens.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sub, fontSize = 10.5.sp, color = AdminPastelTokens.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Close")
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
            Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AdminPastelTokens.InkPrimary)
            Text(text = subtitle, fontSize = 11.sp, color = AdminPastelTokens.InkMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
