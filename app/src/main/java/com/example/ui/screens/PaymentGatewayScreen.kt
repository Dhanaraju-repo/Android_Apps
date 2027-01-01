package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.data.SubscriptionRepository
import com.example.util.BillingPaymentManager
import com.example.util.GatewayConfig
import com.example.util.GooglePlayPlanPriceQuote
import com.example.util.GooglePlayPriceExpectation
import com.example.util.PaymentCheckoutStatus
import com.example.util.PaymentGatewayManagementManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentGatewayScreen(
    planId: String,
    isOneDayPass: Boolean = false,
    onBack: () -> Unit,
    onSuccess: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    // Dynamic subscription plans from repository (never hardcoded)
    val repoPlans by SubscriptionRepository.plans.collectAsState()

    // Admin-controlled gateway settings & tenant overrides
    val activeAppId = SampleData.currentActiveAppId.value
    val gatewayConfigs by PaymentGatewayManagementManager.gateways.collectAsState()
    val gatewayOverrides by PaymentGatewayManagementManager.appOverrides.collectAsState()
    val globalMaintenance by PaymentGatewayManagementManager.globalMaintenance.collectAsState()
    val activeOverrides = gatewayOverrides[activeAppId].orEmpty()

    fun effectiveGatewayConfig(gatewayId: String): GatewayConfig =
        activeOverrides[gatewayId]
            ?: gatewayConfigs.find { it.gatewayId == gatewayId }
            ?: PaymentGatewayManagementManager.getDefaultGatewayConfig(gatewayId)

    val playBillingConfig = effectiveGatewayConfig("google_play")

    val availableGateways = remember(globalMaintenance, playBillingConfig) {
        PaymentGatewayResolver.resolveAvailableGateways(
            globalMaintenance = globalMaintenance,
            playBillingConfig = playBillingConfig
        ).filter { it.selectionKey == "play_billing" }
    }

    var selectedGatewayKey by remember {
        mutableStateOf(availableGateways.firstOrNull()?.selectionKey)
    }

    // Keep selection valid if Admin dynamically toggles gateways or maintenance mode
    LaunchedEffect(availableGateways) {
        if (availableGateways.none { it.selectionKey == selectedGatewayKey }) {
            selectedGatewayKey = availableGateways.firstOrNull()?.selectionKey
        }
    }

    val selectedGatewayItem = availableGateways.find { it.selectionKey == selectedGatewayKey }
    val oneDayPassPrices by SubscriptionRepository.oneDayPassPriceByApp.collectAsState()
    val authoritativePlansForApp = remember(activeAppId, repoPlans, oneDayPassPrices, selectedGatewayItem) {
        SubscriptionRepository.getAuthoritativePlansForApp(
            appId = activeAppId,
            includeInactive = false,
            includeOneDayPass = false,
            gatewayConfig = selectedGatewayItem?.config
        )
    }

    val planSummary = remember(planId, isOneDayPass, authoritativePlansForApp, selectedGatewayItem, oneDayPassPrices) {
        PaymentGatewayResolver.resolvePlanSummary(
            planId = planId,
            isOneDayPass = isOneDayPass,
            plans = authoritativePlansForApp,
            activeGatewayConfig = selectedGatewayItem?.config
        )
    }

    var checkoutStatus by remember { mutableStateOf<PaymentCheckoutStatus>(PaymentCheckoutStatus.Idle) }
    var playPriceQuote by remember(activeAppId, planSummary.planId) {
        mutableStateOf<GooglePlayPlanPriceQuote?>(null)
    }
    var playPriceLoaded by remember(activeAppId, planSummary.planId) {
        mutableStateOf(false)
    }
    var priceRefreshToken by remember(activeAppId, planSummary.planId) {
        mutableStateOf(0)
    }
    var currentPriceRequestId by remember(activeAppId, planSummary.planId) {
        mutableStateOf(0)
    }

    LaunchedEffect(activeAppId, planSummary, authoritativePlansForApp, priceRefreshToken) {
        val requestId = ++currentPriceRequestId
        playPriceQuote = null
        playPriceLoaded = false
        if (!planSummary.isValid) {
            playPriceLoaded = true
            return@LaunchedEffect
        }
        if (planSummary.isOneDayPass) return@LaunchedEffect

        val selectedPlan = authoritativePlansForApp.firstOrNull { it.id == planSummary.planId }
        if (selectedPlan == null) {
            playPriceLoaded = true
            return@LaunchedEffect
        }
        BillingPaymentManager.queryPlayPlanPrices(
            context = context,
            appId = activeAppId,
            expectations = mapOf(
                planSummary.planId to GooglePlayPriceExpectation(
                    amountRupees = planSummary.payableAmount,
                    currencyCode = selectedPlan.currency
                )
            )
        ) { quotes ->
            if (requestId == currentPriceRequestId) {
                playPriceQuote = quotes[planSummary.planId]
                playPriceLoaded = true
            }
        }
    }

    val currentPlayPriceQuote = playPriceQuote
    val playPriceMatches = planSummary.isOneDayPass ||
        (currentPlayPriceQuote?.let {
            it.matchesConfiguredPrice && it.offerToken.isNotBlank()
        } == true)
    val playPriceMatchesConfigured = currentPlayPriceQuote?.matchesConfiguredPrice == true
    val playPriceLabel = if (planSummary.isOneDayPass) {
        null
    } else {
        currentPlayPriceQuote?.formattedPrice
            ?: if (playPriceLoaded) "Price unavailable" else "Loading price…"
    }
    val playPriceStatusMessage = when {
        planSummary.isOneDayPass -> null
        currentPlayPriceQuote != null && !playPriceMatchesConfigured ->
            "Google Play price differs from the configured amount. Checkout is disabled."
        currentPlayPriceQuote == null && playPriceLoaded ->
            "Google Play pricing could not be verified. Checkout is disabled."
        else -> null
    }

    val handleProceedPayment: () -> Unit = {
        val chosenGateway = selectedGatewayItem
        when {
            !planSummary.isValid || planSummary.payableAmount <= 0 -> {
                val msg = "The selected subscription plan is currently unavailable. Please choose a valid plan."
                checkoutStatus = PaymentCheckoutStatus.Failed(msg)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            !playPriceMatches -> {
                val msg = "Google Play pricing is unavailable or differs from the configured plan."
                checkoutStatus = PaymentCheckoutStatus.Failed(msg)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            chosenGateway == null -> {
                val msg = "Google Play Billing is currently unavailable. Please try again later."
                checkoutStatus = PaymentCheckoutStatus.Failed(msg)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            else -> {
                val effectivePlanId = if (planSummary.isOneDayPass) "1_day_pass" else planSummary.planId
                val onStatusUpdate: (PaymentCheckoutStatus) -> Unit = { status ->
                    checkoutStatus = status
                }
                when (chosenGateway.selectionKey) {
                    "play_billing" -> {
                        BillingPaymentManager.launchPlayBillingCheckout(
                            context = context,
                            planId = effectivePlanId,
                            planTitle = planSummary.displayName,
                            amountRupees = planSummary.payableAmount,
                            durationHours = planSummary.durationHours,
                            appId = activeAppId,
                            onStatusChange = onStatusUpdate,
                            onSuccess = {
                                checkoutStatus = PaymentCheckoutStatus.Success(
                                    transactionId = "play_verified",
                                    message = "Payment verified! Your ${planSummary.displayName} is now active."
                                )
                                Toast.makeText(
                                    context,
                                    "Payment Successful! Subscription activated.",
                                    Toast.LENGTH_LONG
                                ).show()
                                onSuccess()
                            }
                        )
                    }
                    else -> {
                        val msg = "Only Google Play Billing is supported for Android subscriptions."
                        checkoutStatus = PaymentCheckoutStatus.Failed(msg)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    PaymentGatewayScreenContent(
        planSummary = planSummary,
        availableGateways = availableGateways,
        selectedGatewayKey = selectedGatewayKey,
        checkoutStatus = checkoutStatus,
        googlePlayPriceLabel = playPriceLabel,
        googlePlayPriceStatusMessage = playPriceStatusMessage,
        isGooglePlayPriceConfirmed = playPriceMatches,
        isGooglePlayPriceLoading = !planSummary.isOneDayPass && !playPriceLoaded,
        onRetryGooglePlayPrice = if (
            planSummary.isValid &&
                !planSummary.isOneDayPass &&
                playPriceLoaded &&
                currentPlayPriceQuote == null
        ) {
            { priceRefreshToken += 1 }
        } else {
            null
        },
        onSelectGateway = { key ->
            selectedGatewayKey = key
            if (checkoutStatus is PaymentCheckoutStatus.Failed ||
                checkoutStatus is PaymentCheckoutStatus.Cancelled
            ) {
                checkoutStatus = PaymentCheckoutStatus.Idle
            }
        },
        onDismissStatus = { checkoutStatus = PaymentCheckoutStatus.Idle },
        onBack = onBack,
        onProceedClick = handleProceedPayment
    )
}

@Composable
fun PaymentGatewayScreenContent(
    planSummary: ResolvedPlanSummary,
    availableGateways: List<ResolvedGatewayItem>,
    selectedGatewayKey: String?,
    checkoutStatus: PaymentCheckoutStatus,
    googlePlayPriceLabel: String? = null,
    googlePlayPriceStatusMessage: String? = null,
    isGooglePlayPriceConfirmed: Boolean = true,
    onSelectGateway: (String) -> Unit,
    onDismissStatus: () -> Unit,
    onBack: () -> Unit,
    onProceedClick: () -> Unit,
    isGooglePlayPriceLoading: Boolean = false,
    onRetryGooglePlayPrice: (() -> Unit)? = null
) {
    val subscriptionGateways = remember(availableGateways) {
        availableGateways.filter { it.selectionKey == "play_billing" }
    }
    val isProcessing = checkoutStatus is PaymentCheckoutStatus.CreatingOrder ||
        checkoutStatus is PaymentCheckoutStatus.Verifying
    val processingLabel = when (checkoutStatus) {
        is PaymentCheckoutStatus.Verifying -> "Verifying Payment…"
        else -> "Preparing Secure Checkout…"
    }
    val canProceed = planSummary.isValid &&
        planSummary.payableAmount > 0 &&
        selectedGatewayKey != null &&
        subscriptionGateways.any { it.selectionKey == selectedGatewayKey } &&
        isGooglePlayPriceConfirmed &&
        !isProcessing

    val showStatusBanner = checkoutStatus != PaymentCheckoutStatus.Idle &&
        checkoutStatus != PaymentCheckoutStatus.CreatingOrder &&
        checkoutStatus != PaymentCheckoutStatus.CheckoutLaunched

    PaymentGatewayLuxuryBackdrop {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = Color.Transparent,
            bottomBar = {
                ProceedToPayBottomBar(
                    payableAmount = if (planSummary.isValid) planSummary.payableAmount else 0,
                    isEnabled = canProceed,
                    isProcessing = isProcessing,
                    processingLabel = processingLabel,
                    onProceedClick = onProceedClick,
                    priceLabel = when {
                        googlePlayPriceLabel == null -> null
                        isGooglePlayPriceConfirmed -> "Proceed to Pay $googlePlayPriceLabel"
                        googlePlayPriceLabel.startsWith("Loading") -> googlePlayPriceLabel
                        googlePlayPriceLabel == "Price unavailable" -> googlePlayPriceLabel
                        else -> "Price needs verification"
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .statusBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 560.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 10.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Header: Floating White Back Button + Security Shield & Laurel + Title/Subtitle
                    item(key = "header") {
                        PaymentGatewayHeader(onBack = onBack)
                    }

                    // 2. Security Benefits Pill Banner
                    item(key = "security_benefits") {
                        SecurityBenefitsBanner()
                    }

                    // 3. Dynamic Selected Plan Luxury Card
                    item(key = "selected_plan") {
                        SelectedPlanLuxuryCard(
                            plan = planSummary,
                            googlePlayPriceLabel = googlePlayPriceLabel,
                            priceStatusMessage = googlePlayPriceStatusMessage,
                            showConfiguredPriceDetails = googlePlayPriceLabel == null,
                            isPriceLoading = isGooglePlayPriceLoading,
                            onRetryPrice = onRetryGooglePlayPrice
                        )
                    }

                    // 4. Live Transaction Feedback (Verifying / Pending / Cancelled / Failed / Duplicate / Success)
                    item(key = "status_feedback") {
                        if (showStatusBanner) {
                            PaymentStatusFeedbackCard(
                                status = checkoutStatus,
                                onDismiss = onDismissStatus
                            )
                        }
                    }

                    // 5. "Select Payment Gateway" Section Heading with Fading Lines
                    item(key = "gateway_section_heading") {
                        SelectGatewaySectionDivider(
                            title = "Google Play Billing",
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    // 6. Enabled Payment Gateway Option Cards (Single Selection)
                    if (subscriptionGateways.isNotEmpty()) {
                        items(
                            items = subscriptionGateways,
                            key = { it.gatewayId }
                        ) { gateway ->
                            PaymentGatewayOptionCard(
                                item = gateway,
                                isSelected = selectedGatewayKey == gateway.selectionKey,
                                enabled = !isProcessing,
                                onSelect = { onSelectGateway(gateway.selectionKey) }
                            )
                        }
                    } else {
                        item(key = "no_gateways") {
                            GatewaysUnavailableCard()
                        }
                    }

                    // 7. Pay with Confidence Card + Supported Partner Logos
                    item(key = "pay_with_confidence") {
                        PayWithConfidenceCard(modifier = Modifier.padding(top = 2.dp))
                    }

                    // Extra breathing space above bottom CTA
                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentGatewayHeader(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Floating white circular back button (48dp touch target)
        Surface(
            shape = CircleShape,
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFF3E5F5)),
            modifier = Modifier
                .size(48.dp)
                .shadow(
                    elevation = 6.dp,
                    shape = CircleShape,
                    ambientColor = Color(0x284C1D95),
                    spotColor = Color(0x224C1D95)
                )
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("payment_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = PaymentGatewayPalette.DeepPlum,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Security Shield with Laurel Wreath + Heading + Subtitle
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            SecurityShieldLaurelBadge()
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Google Play Billing",
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PaymentGatewayPalette.DeepPlum,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("payment_gateway_heading")
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Your Android subscription is purchased through Google Play",
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = PaymentGatewayPalette.MutedPlum,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("payment_gateway_subtitle")
                )
            }
        }
    }
}

@Composable
private fun GatewaysUnavailableCard(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF5F7)),
        border = BorderStroke(1.2.dp, Color(0xFFFCA5A5)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("no_gateways_available_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = Color(0xFFDC2626),
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Google Play Billing Temporarily Unavailable",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = Color(0xFF991B1B),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Google Play Billing is currently unavailable for this app. Please try again later.",
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Color(0xFF7F1D1D),
                textAlign = TextAlign.Center
            )
        }
    }
}
