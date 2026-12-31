package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.SubscriptionRepository
import com.example.model.PlanStatus
import com.example.model.SubscriptionPlan
import com.example.ui.components.AdminLightTheme
import com.example.ui.components.adminOutlinedTextFieldColors
import com.example.util.GatewayConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GatewayFullScreenPreviewDialog(
    gateways: List<GatewayConfig>,
    initialGatewayId: String = "google_play",
    globalMaintenance: Boolean = false,
    onDismiss: () -> Unit,
    onEditGateway: (GatewayConfig) -> Unit
) {
    val plans by SubscriptionRepository.plans.collectAsState()
    val activePlans = remember(plans) { plans.filter { !it.isSoftDeleted } }
    var selectedGatewayId by remember(initialGatewayId) { mutableStateOf(initialGatewayId) }
    var previewWidthDp by remember { mutableIntStateOf(360) }
    var selectedPreviewTab by remember { mutableIntStateOf(0) } // 0: Checkout Screen, 1: Plans & Pricing, 2: Config & Telemetry
    var selectedPlanId by remember { mutableStateOf(activePlans.firstOrNull { it.isBestValue }?.id ?: activePlans.firstOrNull()?.id ?: "12_months") }

    val activeGateway = gateways.find { it.gatewayId == selectedGatewayId } ?: gateways.firstOrNull()
    val selectedPlan = activePlans.find { it.id == selectedPlanId } ?: activePlans.firstOrNull()

    AdminLightTheme {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("gateway_fullscreen_preview_dialog"),
                color = Color(0xFFF8FAFC)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Full-screen Top Bar
                    Surface(
                        color = Color(0xFF1E1B4B),
                        tonalElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                ) {
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(Color.White.copy(alpha = 0.12f), CircleShape)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close Preview",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Live Gateway Preview",
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Interactive Checkout & Pricing Simulator",
                                            color = Color(0xFFC7D2FE),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (activeGateway != null) {
                                    Button(
                                        onClick = { onEditGateway(activeGateway) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFD97706),
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            // Responsive Preview Mode & Width Controls
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(
                                    listOf(
                                        0 to "Checkout UI",
                                        1 to "Plans & Pricing",
                                        2 to "Config Summary"
                                    )
                                ) { (idx, title) ->
                                    val sel = selectedPreviewTab == idx
                                    Surface(
                                        onClick = { selectedPreviewTab = idx },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (sel) Color(0xFF4F46E5) else Color.White.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, if (sel) Color(0xFF818CF8) else Color.White.copy(alpha = 0.2f))
                                    ) {
                                        Text(
                                            text = title,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                items(listOf(320 to "320dp", 360 to "360dp", 480 to "480dp")) { (w, lbl) ->
                                    val isW = previewWidthDp == w
                                    Surface(
                                        onClick = { previewWidthDp = w },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isW) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = lbl,
                                            color = if (isW) Color(0xFF0F172A) else Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Gateway Switcher Strip
                    Surface(
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(gateways, key = { it.gatewayId }) { gw ->
                                val isSel = gw.gatewayId == selectedGatewayId
                                FilterChip(
                                    selected = isSel,
                                    onClick = { selectedGatewayId = gw.gatewayId },
                                    label = {
                                        Text(
                                            text = "${gw.displayName} (${if (gw.isSandbox) "TEST" else "LIVE"})",
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(
                                                    if (gw.isEnabled && !gw.maintenanceMode) Color(0xFF16A34A) else Color(0xFFDC2626),
                                                    CircleShape
                                                )
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Main Simulated Viewport
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (globalMaintenance) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                                    border = BorderStroke(1.dp, Color(0xFFD97706)),
                                    modifier = Modifier.widthIn(max = previewWidthDp.dp).fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFD97706))
                                        Text(
                                            text = "Global Payment Maintenance Mode is currently ACTIVE. All checkout gateways are paused for candidates.",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF92400E)
                                        )
                                    }
                                }
                            }
                        }

                        when (selectedPreviewTab) {
                            0 -> {
                                // Simulated Candidate Checkout Screen
                                item {
                                    Card(
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                                        border = BorderStroke(1.5.dp, Color(0xFFE8C98A)),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                                        modifier = Modifier.widthIn(max = previewWidthDp.dp).fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            // Order Summary Header
                                            val basePrice = if (activeGateway != null && selectedPlan != null) {
                                                activeGateway.planPriceOverrides[selectedPlan.id] ?: selectedPlan.price
                                            } else {
                                                selectedPlan?.price ?: 499
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Color(0xFF45216B),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(
                                                            text = selectedPlan?.name ?: "12 Months Mastery",
                                                            color = Color.White,
                                                            fontWeight = FontWeight.Black,
                                                            fontSize = 15.sp
                                                        )
                                                        Text(
                                                            text = "${selectedPlan?.subtitle ?: "Complete Plan"} • ${if (activeGateway?.taxInclusivePricing == true) "GST Inclusive (${activeGateway.gstPercentage}%)" else "+ ${activeGateway?.gstPercentage ?: 18.0}% GST"}",
                                                            color = Color(0xFFE9D5FF),
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                    Text(
                                                        text = "₹$basePrice",
                                                        color = Color(0xFFFDE68A),
                                                        fontWeight = FontWeight.Black,
                                                        fontSize = 20.sp
                                                    )
                                                }
                                            }

                                            Text(
                                                text = "Select Payment Gateway",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 13.5.sp,
                                                color = Color(0xFF1E293B)
                                            )

                                            // Render each gateway card as it appears on Checkout
                                            gateways.forEach { gw ->
                                                GatewayLiveCardPreviewItem(
                                                    gateway = gw,
                                                    isSelected = gw.gatewayId == selectedGatewayId,
                                                    onClick = { selectedGatewayId = gw.gatewayId }
                                                )
                                            }

                                            if (activeGateway != null) {
                                                Divider(color = Color(0xFFE2E8F0))
                                                Text(
                                                    text = "Enabled Payment Instruments (${activeGateway.supportedMethods.size})",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF475569)
                                                )
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    items(activeGateway.supportedMethods) { method ->
                                                        Surface(
                                                            shape = RoundedCornerShape(50.dp),
                                                            color = Color.White,
                                                            border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                                                        ) {
                                                            Text(
                                                                text = "✓ $method",
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFF1E293B),
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                // Simulated Proceed Button
                                                val btnColor = try {
                                                    Color(android.graphics.Color.parseColor(activeGateway.checkoutThemeColorHex))
                                                } catch (_: Exception) {
                                                    Color(0xFF581C87)
                                                }
                                                Button(
                                                    onClick = {},
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = btnColor,
                                                        contentColor = Color.White
                                                    ),
                                                    shape = RoundedCornerShape(50.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(50.dp)
                                                ) {
                                                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFFDE68A), modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = "Proceed via ${activeGateway.displayName} • ₹$basePrice",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            1 -> {
                                // Subscription Plans & Gateway Pricing Preview
                                if (activeGateway != null) {
                                    item {
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color.White),
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier.widthIn(max = previewWidthDp.dp).fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = "${activeGateway.displayName} — Enabled Subscription Plans",
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 14.sp,
                                                    color = Color(0xFF45216B)
                                                )
                                                activePlans.forEach { plan ->
                                                    val isPlanEnabled = activeGateway.enabledPlanIds.contains(plan.id)
                                                    val effectivePrice = activeGateway.planPriceOverrides[plan.id] ?: plan.price
                                                    val sku = activeGateway.planProductSkus[plan.id] ?: "default_${plan.id}"
                                                    val isSel = plan.id == selectedPlanId
                                                    Surface(
                                                        onClick = { selectedPlanId = plan.id },
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = if (!isPlanEnabled) Color(0xFFF1F5F9) else if (isSel) Color(0xFFFFFBEB) else Color.White,
                                                        border = BorderStroke(
                                                            width = if (isSel) 2.dp else 1.dp,
                                                            color = if (!isPlanEnabled) Color(0xFFCBD5E1) else if (isSel) Color(0xFFD97706) else Color(0xFFE2E8F0)
                                                        ),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(12.dp),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                                    Text(
                                                                        text = "${plan.iconEmoji} ${plan.name} — ${plan.subtitle}",
                                                                        fontWeight = FontWeight.Bold,
                                                                        fontSize = 13.sp,
                                                                        color = Color(0xFF0F172A)
                                                                    )
                                                                    if (!isPlanEnabled) {
                                                                        Spacer(modifier = Modifier.width(6.dp))
                                                                        Text(
                                                                            text = "(DISABLED)",
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = Color(0xFFDC2626)
                                                                        )
                                                                    }
                                                                }
                                                                Text(
                                                                    text = "SKU: $sku • ${plan.discountText}",
                                                                    fontSize = 10.5.sp,
                                                                    color = Color(0xFF64748B)
                                                                )
                                                            }
                                                            Column(horizontalAlignment = Alignment.End) {
                                                                Text(
                                                                    text = "₹$effectivePrice",
                                                                    fontWeight = FontWeight.Black,
                                                                    fontSize = 16.sp,
                                                                    color = Color(0xFF047857)
                                                                )
                                                                Text(
                                                                    text = "₹${plan.originalPrice}",
                                                                    fontSize = 10.sp,
                                                                    color = Color(0xFF94A3B8),
                                                                    textDecoration = TextDecoration.LineThrough
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                if (false && activeGateway.oneDayPassEnabled) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color(0xFFF0FDF4),
                                                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(12.dp),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column {
                                                                Text(
                                                                    text = "🎟 1-Day VIP Pass (24 Hours)",
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontSize = 12.5.sp,
                                                                    color = Color(0xFF166534)
                                                                )
                                                                Text(
                                                                    text = "SKU: ${activeGateway.planProductSkus["1_day_pass"] ?: "appsc_pass_1day"}",
                                                                    fontSize = 10.5.sp,
                                                                    color = Color(0xFF15803D)
                                                                )
                                                            }
                                                            Text(
                                                                text = "₹${activeGateway.oneDayPassPriceInr}",
                                                                fontWeight = FontWeight.Black,
                                                                fontSize = 16.sp,
                                                                color = Color(0xFF166534)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                // Technical & Security Configuration Summary
                                if (activeGateway != null) {
                                    item {
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color.White),
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier.widthIn(max = previewWidthDp.dp).fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "${activeGateway.displayName} — Configuration & Telemetry",
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 14.sp,
                                                    color = Color(0xFF45216B)
                                                )
                                                PreviewKeyValueRow("Gateway ID", activeGateway.gatewayId)
                                                PreviewKeyValueRow("Environment", if (activeGateway.isSandbox) "Sandbox / Test Mode" else "Production / Live Mode")
                                                PreviewKeyValueRow("Merchant Name", activeGateway.merchantName)
                                                PreviewKeyValueRow("Merchant ID", activeGateway.merchantId)
                                                PreviewKeyValueRow("Account ID", activeGateway.accountId)
                                                PreviewKeyValueRow("Masked API Key", activeGateway.getMaskedApiKey())
                                                PreviewKeyValueRow("Secret Key Status", if (activeGateway.apiSecretConfigured) "Configured & Encrypted" else "Missing")
                                                PreviewKeyValueRow("Webhook Status", "${activeGateway.webhookStatus} (${activeGateway.webhookUrl.take(36)}...)")
                                                PreviewKeyValueRow("Billing & Tax", "${activeGateway.currency} • ${activeGateway.gstPercentage}% GST (${if (activeGateway.taxInclusivePricing) "Inclusive" else "Exclusive"})")
                                                PreviewKeyValueRow("Checkout Policy", "Auto-Capture: ${activeGateway.autoCapturePayments} • Retries: ${activeGateway.maxRetryCount} • Timeout: ${activeGateway.checkoutTimeoutSeconds}s")
                                                PreviewKeyValueRow("Health Telemetry", "${activeGateway.healthStatus} • ${activeGateway.uptimePercentage}% Uptime • ${activeGateway.avgLatencyMs}ms")
                                                if (activeGateway.gatewaySpecificSettings.isNotEmpty()) {
                                                    Divider(color = Color(0xFFE2E8F0))
                                                    Text(
                                                        text = "Gateway-Specific Parameters",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = Color(0xFF334155)
                                                    )
                                                    activeGateway.gatewaySpecificSettings.forEach { (k, v) ->
                                                        PreviewKeyValueRow(k, v)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color(0xFF64748B),
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 11.sp,
            color = Color(0xFF0F172A),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
fun GatewayLiveCardPreviewItem(
    gateway: GatewayConfig,
    isSelected: Boolean,
    onClick: () -> Unit = {}
) {
    val containerBg = try {
        Color(android.graphics.Color.parseColor(if (isSelected) gateway.selectedBgColorHex else gateway.bgColorHex))
    } catch (_: Exception) {
        Color.White
    }
    val borderCol = try {
        Color(android.graphics.Color.parseColor(gateway.borderColorHex))
    } catch (_: Exception) {
        Color(0xFFD97706)
    }
    val textCol = try {
        Color(android.graphics.Color.parseColor(gateway.textColorHex))
    } catch (_: Exception) {
        Color(0xFF1F2937)
    }
    val subTextCol = try {
        Color(android.graphics.Color.parseColor(gateway.subTextColorHex))
    } catch (_: Exception) {
        Color(0xFFB45309)
    }
    val iconTint = try {
        Color(android.graphics.Color.parseColor(gateway.iconTintHex))
    } catch (_: Exception) {
        borderCol
    }
    val iconBg = try {
        Color(android.graphics.Color.parseColor(gateway.iconBgColorHex))
    } catch (_: Exception) {
        Color(0xFFFEF3C7)
    }
    val iconBorder = try {
        Color(android.graphics.Color.parseColor(gateway.iconBorderColorHex))
    } catch (_: Exception) {
        borderCol
    }
    val parsedFontWeight = when (gateway.titleFontWeight) {
        "Normal" -> FontWeight.Normal
        "Medium" -> FontWeight.Medium
        "SemiBold" -> FontWeight.SemiBold
        "Bold" -> FontWeight.Bold
        else -> FontWeight.Black
    }

    Card(
        shape = RoundedCornerShape(gateway.cornerRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = containerBg),
        border = if (gateway.borderWidthDp > 0) {
            BorderStroke(
                width = if (isSelected) (gateway.borderWidthDp + 1).dp else gateway.borderWidthDp.dp,
                color = if (isSelected) borderCol else borderCol.copy(alpha = 0.55f)
            )
        } else null,
        elevation = CardDefaults.cardElevation(defaultElevation = gateway.shadowElevationDp.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (gateway.cardHeightDp > 0) Modifier.height(gateway.cardHeightDp.dp) else Modifier)
            .clickable { onClick() }
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (!gateway.bgImageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = gateway.bgImageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = gateway.bgImageOpacity.coerceIn(0.05f, 1.0f),
                    modifier = Modifier.matchParentSize()
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(gateway.cardPaddingDp.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            color = iconBg,
                            border = BorderStroke(1.dp, iconBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Payment,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = gateway.displayName,
                                    fontWeight = parsedFontWeight,
                                    fontSize = gateway.titleFontSize.sp,
                                    color = textCol,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (gateway.badgeText.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = borderCol,
                                        shape = RoundedCornerShape(50.dp)
                                    ) {
                                        Text(
                                            text = gateway.badgeText,
                                            color = Color.White,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = gateway.subtitle,
                                fontSize = gateway.subtitleFontSize.sp,
                                color = subTextCol,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    RadioButton(
                        selected = isSelected,
                        onClick = onClick,
                        colors = RadioButtonDefaults.colors(selectedColor = borderCol)
                    )
                }
                if (gateway.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = gateway.description,
                        fontSize = 10.sp,
                        color = textCol.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SubscriptionPlanQuickEditorDialog(
    initialPlan: SubscriptionPlan?,
    lockedAppId: String? = null,
    onDismiss: () -> Unit,
    onSavePlan: (SubscriptionPlan) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialPlan?.name ?: "6 Months") }
    var subtitle by remember { mutableStateOf(initialPlan?.subtitle ?: "Achiever Plan") }
    var priceText by remember { mutableStateOf((initialPlan?.price ?: 499).toString()) }
    var originalPriceText by remember { mutableStateOf((initialPlan?.originalPrice ?: 999).toString()) }
    var durationDaysText by remember {
        mutableStateOf(
            (initialPlan?.durationDays?.takeIf { it > 0 }
                ?: SubscriptionRepository.calculateValidityDays(initialPlan?.id ?: "", initialPlan?.name ?: "6 Months")).toString()
        )
    }
    var customDurationEdited by remember { mutableStateOf(false) }
    var customDiscountEdited by remember { mutableStateOf(false) }
    var customMonthlyEdited by remember { mutableStateOf(false) }
    var effectiveMonthly by remember { mutableStateOf(initialPlan?.effectiveMonthly ?: "₹83 / month") }
    var discountText by remember { mutableStateOf(initialPlan?.discountText ?: "50% OFF") }
    var iconEmoji by remember { mutableStateOf(initialPlan?.iconEmoji ?: "🎯") }
    var featuresText by remember {
        mutableStateOf(
            initialPlan?.features?.joinToString("\n")
                ?: "All Subjects Unlocked\nFull Length Mock Tests\nOffline Downloads & Reading"
        )
    }
    var isBestValue by remember { mutableStateOf(initialPlan?.isBestValue ?: false) }
    var isActive by remember { mutableStateOf((initialPlan?.status ?: PlanStatus.ACTIVE) == PlanStatus.ACTIVE) }
    var buttonColorHex by remember { mutableStateOf(initialPlan?.buttonColorHex ?: "#2563EB") }

    val resolvedPlanId = remember(initialPlan?.id, name) {
        SubscriptionRepository.resolveCanonicalPlanId(initialPlan?.id ?: "", name)
    }

    LaunchedEffect(name, priceText, originalPriceText, durationDaysText) {
        if (!customDurationEdited) {
            durationDaysText = SubscriptionRepository.calculateValidityDays(resolvedPlanId, name).toString()
        }
        val p = priceText.toIntOrNull() ?: 0
        val o = (originalPriceText.toIntOrNull() ?: p).coerceAtLeast(p)
        val d = durationDaysText.toIntOrNull()?.coerceAtLeast(1) ?: 30
        if (!customDiscountEdited) {
            discountText = SubscriptionRepository.computeDiscountText(p, o)
        }
        if (!customMonthlyEdited) {
            effectiveMonthly = SubscriptionRepository.computeEffectiveMonthly(p, d, "₹")
        }
    }

    AdminLightTheme {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .heightIn(max = 700.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (initialPlan == null) "Create Subscription Plan" else "Edit Plan: ${initialPlan.name}",
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp,
                                color = Color(0xFF45216B)
                            )
                            Text(
                                text = "Authoritative ID: $resolvedPlanId",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF475569))
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text("Plan Duration / Name") },
                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = iconEmoji,
                                    onValueChange = { iconEmoji = it },
                                    label = { Text("Emoji") },
                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                    modifier = Modifier.width(88.dp),
                                    singleLine = true
                                )
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = subtitle,
                                onValueChange = { subtitle = it },
                                label = { Text("Plan Subtitle (e.g. Complete Mastery)") },
                                colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = priceText,
                                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Offer Price (₹)") },
                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = originalPriceText,
                                    onValueChange = { originalPriceText = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("MRP Price (₹)") },
                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = durationDaysText,
                                    onValueChange = {
                                        customDurationEdited = true
                                        durationDaysText = it.filter { ch -> ch.isDigit() }
                                    },
                                    label = { Text("Days") },
                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                    modifier = Modifier.width(88.dp),
                                    singleLine = true
                                )
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = discountText,
                                    onValueChange = {
                                        customDiscountEdited = true
                                        discountText = it
                                    },
                                    label = { Text("Discount Tag") },
                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = effectiveMonthly,
                                    onValueChange = {
                                        customMonthlyEdited = true
                                        effectiveMonthly = it
                                    },
                                    label = { Text("Effective Monthly") },
                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = featuresText,
                                onValueChange = { featuresText = it },
                                label = { Text("Plan Features (one per line)") },
                                colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                                maxLines = 5
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = isActive, onCheckedChange = { isActive = it })
                                    Text("Active for Checkout", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = isBestValue, onCheckedChange = { isBestValue = it })
                                    Text("Best Value Badge", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = onDismiss) {
                            Text("Cancel", color = Color(0xFF334155))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val priceVal = priceText.toIntOrNull() ?: 0
                                val origVal = (originalPriceText.toIntOrNull() ?: priceVal).coerceAtLeast(priceVal)
                                val daysVal = durationDaysText.toIntOrNull() ?: 0
                                if (name.isBlank() || priceVal <= 0 || daysVal <= 0) {
                                    Toast.makeText(context, "Please enter a valid plan name, positive price, and validity days.", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val resolvedTargetApps = if (!lockedAppId.isNullOrBlank()) {
                                    listOf(
                                        com.example.util.TenantAuthManager.normalizeInternalAppId(lockedAppId)
                                            .ifBlank { lockedAppId.trim() }
                                    )
                                } else {
                                    initialPlan?.targetAppIds ?: listOf("ALL")
                                }
                                val updatedPlan = (initialPlan ?: SubscriptionPlan(
                                    id = resolvedPlanId,
                                    name = name.trim(),
                                    subtitle = subtitle.trim(),
                                    price = priceVal,
                                    originalPrice = origVal,
                                    effectiveMonthly = effectiveMonthly.trim(),
                                    discountText = discountText.trim(),
                                    durationDays = daysVal,
                                    iconEmoji = iconEmoji.trim().ifBlank { "🎯" },
                                    features = featuresText.lines().map { it.trim() }.filter { it.isNotBlank() },
                                    buttonColorHex = buttonColorHex,
                                    targetAppIds = resolvedTargetApps
                                )).copy(
                                    id = resolvedPlanId,
                                    name = name.trim(),
                                    subtitle = subtitle.trim(),
                                    price = priceVal,
                                    originalPrice = origVal,
                                    effectiveMonthly = effectiveMonthly.trim(),
                                    discountText = discountText.trim(),
                                    durationDays = daysVal,
                                    iconEmoji = iconEmoji.trim().ifBlank { "🎯" },
                                    features = featuresText.lines().map { it.trim() }.filter { it.isNotBlank() },
                                    targetAppIds = resolvedTargetApps,
                                    isBestValue = isBestValue,
                                    status = if (isActive) PlanStatus.ACTIVE else PlanStatus.INACTIVE
                                )
                                onSavePlan(updatedPlan)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF45216B),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save Plan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
