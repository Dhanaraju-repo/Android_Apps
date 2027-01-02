package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.ui.theme.AdminPastelTokens
import com.example.util.AdFormat
import com.example.util.AdMetricBucket
import com.example.util.AdMobRegistrySnapshot
import com.example.util.SubscriptionAdManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tab 4: Ads Analytics Dashboard (Impressions, Clicks, CTR, eCPM, ILRD Revenue, CSV Export).
 * Displays genuine SDK callbacks only — zero fabricated metrics.
 */
@Composable
internal fun AdminAdsAnalyticsTab(
    registry: AdMobRegistrySnapshot
) {
    val context = LocalContext.current
    val snapshot by SubscriptionAdManager.analyticsSnapshot.collectAsState()
    var pendingCsv by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val csv = pendingCsv
        pendingCsv = null
        if (uri != null && csv != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(csv.toByteArray(Charsets.UTF_8))
                } ?: error("Output stream unavailable")
            }.isSuccess
            Toast.makeText(
                context,
                if (ok) "Ads Analytics CSV exported!" else "Failed to export CSV.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val overall = snapshot.overall

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // KPI Summary Row
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SkyBg),
            border = BorderStroke(1.dp, AdminPastelTokens.SkyBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ads Performance & Revenue Analytics",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            color = AdminPastelTokens.InkPrimary
                        )
                        Text(
                            text = if (snapshot.hasPaidRevenueData) {
                                "Source: Live Google Mobile Ads OnPaidEventListener (ILRD)"
                            } else {
                                "No paid ad events recorded in this session yet (real ILRD only)."
                            },
                            fontSize = 11.sp,
                            color = AdminPastelTokens.InkMuted
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            pendingCsv = snapshot.toCsv()
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportLauncher.launch("learning-academy-ads-analytics-$stamp.csv")
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CSV", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdsKpiTile(
                        label = "Impressions",
                        value = overall.impressions.toString(),
                        bg = AdminPastelTokens.SurfaceElevated,
                        accent = AdminPastelTokens.SkyAccent,
                        modifier = Modifier.weight(1f)
                    )
                    AdsKpiTile(
                        label = "Clicks",
                        value = overall.clicks.toString(),
                        bg = AdminPastelTokens.SurfaceElevated,
                        accent = AdminPastelTokens.LavenderAccent,
                        modifier = Modifier.weight(1f)
                    )
                    AdsKpiTile(
                        label = "CTR",
                        value = String.format(Locale.US, "%.2f%%", overall.ctrPercent),
                        bg = AdminPastelTokens.SurfaceElevated,
                        accent = AdminPastelTokens.MintAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdsKpiTile(
                        label = "eCPM (USD)",
                        value = String.format(Locale.US, "\$%.3f", overall.ecpmUsd),
                        bg = AdminPastelTokens.SurfaceElevated,
                        accent = AdminPastelTokens.PeachAccent,
                        modifier = Modifier.weight(1f)
                    )
                    AdsKpiTile(
                        label = "Est. Revenue (USD)",
                        value = String.format(Locale.US, "\$%.4f", overall.revenueUsd),
                        bg = AdminPastelTokens.SurfaceElevated,
                        accent = AdminPastelTokens.MintAccent,
                        modifier = Modifier.weight(1f)
                    )
                    AdsKpiTile(
                        label = "Paid Events",
                        value = overall.paidEventsCount.toString(),
                        bg = AdminPastelTokens.SurfaceElevated,
                        accent = AdminPastelTokens.InkSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AdminPastelTokens.ButterBg,
                    border = BorderStroke(1.dp, AdminPastelTokens.ButterBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Note: Device-level ILRD tracks real-time on-device events only. For finalized account-level earnings across all 264 apps, verify in the AdMob Console (Publisher ${registry.publisherId.ifBlank { "not configured" }}).",
                        fontSize = 10.5.sp,
                        color = AdminPastelTokens.ButterAccent,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }

        // Performance by Ad Format
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.SurfaceElevated),
            border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Performance by Ad Format",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AdminPastelTokens.InkPrimary
                )
                AdFormat.entries.forEach { format ->
                    val b = snapshot.byFormat[format.name] ?: AdMetricBucket()
                    MetricBreakdownRow(
                        title = format.name.replace('_', ' '),
                        subtitle = "CTR ${String.format(Locale.US, "%.2f%%", b.ctrPercent)} • eCPM \$${String.format(Locale.US, "%.3f", b.ecpmUsd)}",
                        bucket = b
                    )
                }
            }
        }

        // Performance by Network
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.MintBg),
            border = BorderStroke(1.dp, AdminPastelTokens.MintBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Performance by Mediation Network",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AdminPastelTokens.InkPrimary
                )
                if (snapshot.byNetwork.isEmpty()) {
                    Text(
                        text = "No network impressions recorded yet.",
                        fontSize = 12.sp,
                        color = AdminPastelTokens.InkMuted
                    )
                } else {
                    snapshot.byNetwork.entries.sortedByDescending { it.value.revenueMicros }.forEach { (net, b) ->
                        MetricBreakdownRow(
                            title = net,
                            subtitle = "Paid events: ${b.paidEventsCount} • eCPM \$${String.format(Locale.US, "%.3f", b.ecpmUsd)}",
                            bucket = b
                        )
                    }
                }
            }
        }

        // Performance by App
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.PeachBg),
            border = BorderStroke(1.dp, AdminPastelTokens.PeachBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Performance by App",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AdminPastelTokens.InkPrimary
                )
                if (snapshot.byApp.isEmpty()) {
                    Text(
                        text = "No per-app ad metrics recorded on this device yet.",
                        fontSize = 12.sp,
                        color = AdminPastelTokens.InkMuted
                    )
                } else {
                    snapshot.byApp.entries.sortedByDescending { it.value.impressions }.forEach { (appId, b) ->
                        val appName = registry.findByAppId(appId)?.name ?: appId
                        MetricBreakdownRow(
                            title = appName,
                            subtitle = "$appId • eCPM \$${String.format(Locale.US, "%.3f", b.ecpmUsd)}",
                            bucket = b
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdsKpiTile(
    label: String,
    value: String,
    bg: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = value, fontWeight = FontWeight.Black, fontSize = 15.sp, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = label, fontSize = 10.5.sp, color = AdminPastelTokens.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MetricBreakdownRow(
    title: String,
    subtitle: String,
    bucket: AdMetricBucket
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AdminPastelTokens.SurfaceElevated.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = AdminPastelTokens.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 11.sp, color = AdminPastelTokens.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = String.format(Locale.US, "\$%.4f", bucket.revenueUsd),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.5.sp,
                color = AdminPastelTokens.MintAccent
            )
            Text(
                text = "${bucket.impressions} imp • ${bucket.clicks} clk",
                fontSize = 10.5.sp,
                color = AdminPastelTokens.InkSecondary
            )
        }
    }
}

/**
 * Tab 5: Authoritative 264-App AdMob Registry Status & Quick App Selection.
 */
@Composable
internal fun AdminAdMobRegistryTab(
    registry: AdMobRegistrySnapshot,
    selectedAppId: String,
    onSelectAppForEditing: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var registrationFilter by remember { mutableStateOf("ALL") }
    var adsFilter by remember { mutableStateOf("ALL") }
    var projectFilter by remember { mutableStateOf("ALL") }
    var showCount by remember { mutableIntStateOf(30) }

    val customOverrides by SubscriptionAdManager.appAdConfigs.collectAsState()

    val registrationStatuses = remember(registry.apps, registry.publisherId) {
        registry.apps.associate { it.id to registry.registrationStatus(it) }
    }
    val configuredCount = remember(registrationStatuses) {
        registrationStatuses.values.count { it == "CONFIGURED" }
    }
    val partialCount = remember(registrationStatuses) {
        registrationStatuses.values.count { it == "PARTIAL" }
    }
    val adsEnabledCount = remember(registry.apps) {
        registry.apps.count { it.adsEnabled }
    }
    val adsDisabledCount = remember(registry.apps) {
        registry.apps.size - adsEnabledCount
    }
    val projects = remember(registry.apps) {
        listOf("ALL") + registry.apps.map { it.firebaseProjectId }.distinct().sorted()
    }

    val filtered = remember(registry.apps, search, registrationFilter, adsFilter, projectFilter, registrationStatuses) {
        val q = search.trim().lowercase(Locale.US)
        registry.apps.filter { entry ->
            val matchRegistration = when (registrationFilter) {
                "CONFIGURED" -> registrationStatuses[entry.id] == "CONFIGURED"
                "PARTIAL" -> registrationStatuses[entry.id] == "PARTIAL"
                else -> true
            }
            val matchAds = when (adsFilter) {
                "ADS_ENABLED" -> entry.adsEnabled
                "ADS_DISABLED" -> !entry.adsEnabled
                else -> true
            }
            val matchProject = projectFilter == "ALL" || entry.firebaseProjectId == projectFilter
            val matchQuery = q.isEmpty() ||
                entry.name.lowercase(Locale.US).contains(q) ||
                entry.id.lowercase(Locale.US).contains(q) ||
                entry.packageName.lowercase(Locale.US).contains(q)
            matchRegistration && matchAds && matchProject && matchQuery
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = AdminPastelTokens.LavenderBg),
            border = BorderStroke(1.dp, AdminPastelTokens.LavenderBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "264-App Central AdMob Registry",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.5.sp,
                    color = AdminPastelTokens.InkPrimary
                )
                Text(
                    text = "Publisher: ${registry.publisherId.ifBlank { "Not bundled in this app" }} • Total: ${registry.apps.size} • IDs configured: $configuredCount • IDs partial: $partialCount • Ads enabled: $adsEnabledCount • Ads disabled: $adsDisabledCount",
                    fontSize = 11.5.sp,
                    color = AdminPastelTokens.InkSecondary
                )

                if (registry.apps.isEmpty()) {
                    Text(
                        text = "The full 264-app AdMob registry asset is bundled exclusively in the APPSC Group 2 Super Admin app.",
                        fontSize = 12.sp,
                        color = AdminPastelTokens.PeachAccent
                    )
                } else {
                    OutlinedTextField(
                        value = search,
                        onValueChange = {
                            search = it
                            showCount = 30
                        },
                        placeholder = { Text("Search app name, ID, or package...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "ALL" to "All ID states (${registry.apps.size})",
                            "CONFIGURED" to "Configured ($configuredCount)",
                            "PARTIAL" to "Partial ($partialCount)"
                        )
                            .forEach { (key, label) ->
                                item {
                                    FilterChip(
                                        selected = registrationFilter == key,
                                        onClick = { registrationFilter = key; showCount = 30 },
                                        label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "ALL" to "All ad states",
                            "ADS_ENABLED" to "Ads enabled ($adsEnabledCount)",
                            "ADS_DISABLED" to "Ads disabled ($adsDisabledCount)"
                        ).forEach { (key, label) ->
                            item {
                                FilterChip(
                                    selected = adsFilter == key,
                                    onClick = { adsFilter = key; showCount = 30 },
                                    label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        projects.forEach { proj ->
                            item {
                                FilterChip(
                                    selected = projectFilter == proj,
                                    onClick = { projectFilter = proj; showCount = 30 },
                                    label = {
                                        Text(
                                            if (proj == "ALL") "All Projects" else proj.replace("android-apps-", "P"),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        val visible = filtered.take(showCount)
        visible.forEach { entry ->
            val hasOverride = customOverrides.containsKey(entry.id)
            val isSelected = entry.id == selectedAppId
            val registrationStatus = registrationStatuses[entry.id] ?: "PARTIAL"
            val registrationBadgeBg = when (registrationStatus) {
                "CONFIGURED" -> AdminPastelTokens.MintBg
                else -> AdminPastelTokens.ButterBg
            }
            val registrationBadgeFg = when (registrationStatus) {
                "CONFIGURED" -> AdminPastelTokens.MintAccent
                else -> AdminPastelTokens.ButterAccent
            }
            val adsBadgeBg = if (entry.adsEnabled) AdminPastelTokens.SkyBg else AdminPastelTokens.SurfaceSoftCard
            val adsBadgeFg = if (entry.adsEnabled) AdminPastelTokens.SkyAccent else AdminPastelTokens.InkMuted
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) AdminPastelTokens.SkyBg else AdminPastelTokens.SurfaceElevated
                ),
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) AdminPastelTokens.SkyAccent else AdminPastelTokens.LavenderBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectAppForEditing(entry.id) }
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AdminPastelTokens.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(shape = RoundedCornerShape(6.dp), color = registrationBadgeBg) {
                                Text(
                                    text = "IDs $registrationStatus",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = registrationBadgeFg,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Surface(shape = RoundedCornerShape(6.dp), color = adsBadgeBg) {
                                Text(
                                    text = entry.adsStatus,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adsBadgeFg,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Text(
                        text = "${entry.packageName} • ${entry.firebaseProjectId}",
                        fontSize = 10.5.sp,
                        color = AdminPastelTokens.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val formatsLabel = buildString {
                            append("B:${if (entry.bannerUnitId.isNotBlank()) "✓" else "–"} ")
                            append("I:${if (entry.interstitialUnitId.isNotBlank()) "✓" else "–"} ")
                            append("R:${if (entry.rewardedUnitId.isNotBlank()) "✓" else "–"} ")
                            append("N:${if (entry.nativeUnitId.isNotBlank()) "✓" else "–"} ")
                            append("O:${if (entry.appOpenUnitId.isNotBlank()) "✓" else "–"}")
                        }
                        Text(formatsLabel, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = AdminPastelTokens.InkSecondary)
                        Text(
                            text = if (hasOverride) "Custom Override" else "Global Default",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasOverride) AdminPastelTokens.LavenderAccent else AdminPastelTokens.InkMuted
                        )
                    }
                }
            }
        }

        if (filtered.size > showCount) {
            OutlinedButton(
                onClick = { showCount += 50 },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load More (${filtered.size - showCount} remaining)")
            }
        }
    }
}
