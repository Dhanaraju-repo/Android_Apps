package com.example.ui.screens

import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.example.data.SampleData
import com.example.util.BillingPaymentManager
import com.example.util.GooglePlayPlanPriceQuote
import com.example.util.GooglePlayPriceExpectation
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.luminance

private object SubscriptionPalette {
    val ScreenBackdropBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFD6EEFF), // Luminous Aqua Sky
            Color(0xFFEBE2FF), // Soft Lavender Mist
            Color(0xFFFFE4D6)  // Warm Peach Glow
        )
    )
    val HeroHeaderBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF2563EB), // Royal Blue
            Color(0xFF4F46E5), // Vibrant Royal Indigo
            Color(0xFF7C3AED)  // Luminous Lavender-Violet
        )
    )
    val QuotesCardBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFFD8BE), // Warm Peach
            Color(0xFFFFC4D0), // Soft Coral Blush
            Color(0xFFE2D4FF)  // Elegant Lavender
        )
    )
    val QuotesHeadlineBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFE11D48), // Vivid Coral Rose
            Color(0xFFEA580C)  // Warm Sunset Coral
        )
    )
    val VipPassCardBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0E7490), // Vibrant Turquoise
            Color(0xFF0284C7), // Bright Cerulean Aqua
            Color(0xFF2563EB)  // Royal Blue
        )
    )
    val VipPassBorderBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFFB085), // Warm Peach
            Color(0xFFFDE047), // Bright Sun Gold
            Color(0xFF5EEAD4)  // Glowing Aqua Mint
        )
    )
    val FreeTierBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFD1FAE5), // Fresh Mint
            Color(0xFFCCFBF1)  // Bright Aqua
        )
    )
    val BottomDockBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFD4ECFF), // Soft Aqua
            Color(0xFFE5DBFF), // Soft Lavender
            Color(0xFFFFE1D1)  // Soft Peach
        )
    )
    val LegalCardBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFD9EEFF), // Soft Aqua
            Color(0xFFE8DEFF)  // Soft Lavender
        )
    )

    fun planCardBaseColor(plan: ExactSubPlan): Color {
        return when (plan.id) {
            "1_month" -> Color(0xFFE9DDFF)
            "3_months" -> Color(0xFFFFDFCC)
            "6_months" -> Color(0xFFC8F7E3)
            "12_months" -> Color(0xFFFFE8B6)
            else -> {
                val lum = plan.cardBgColor.luminance()
                if (lum > 0.94f || lum < 0.28f) Color(0xFFDBEAFE) else plan.cardBgColor
            }
        }
    }

    fun planCardGradient(plan: ExactSubPlan): Brush {
        return when (plan.id) {
            "1_month" -> Brush.linearGradient(
                listOf(Color(0xFFE9DDFF), Color(0xFFDDD0FE)) // Lush Lavender
            )
            "3_months" -> Brush.linearGradient(
                listOf(Color(0xFFFFDFCC), Color(0xFFFFCCB8)) // Warm Peach-Coral
            )
            "6_months" -> Brush.linearGradient(
                listOf(Color(0xFFC8F7E3), Color(0xFFC2F3EE)) // Fresh Mint-Aqua
            )
            "12_months" -> Brush.linearGradient(
                listOf(Color(0xFFFFE8B6), Color(0xFFFFD7BA)) // Golden Peach-Apricot
            )
            else -> {
                val lum = plan.cardBgColor.luminance()
                val isPlainWhiteOrDark = lum > 0.94f || lum < 0.28f
                if (isPlainWhiteOrDark) {
                    Brush.linearGradient(listOf(Color(0xFFDBEAFE), Color(0xFFCFFAFE))) // Soft Royal Blue-Aqua
                } else {
                    Brush.linearGradient(
                        listOf(
                            plan.cardBgColor,
                            plan.buttonColor.copy(alpha = 0.16f)
                        )
                    )
                }
            }
        }
    }
}

data class ExactSubPlan(
    val id: String,
    val durationLabel: String,
    val subtitle: String,
    val price: Int,
    val originalPrice: Int,
    val effectiveMonthly: String,
    val discountText: String,
    val durationDays: Int = 30,
    val currency: String = "INR",
    val currencySymbol: String = "₹",
    val iconEmoji: String,
    val buttonColor: Color,
    val cardBgColor: Color,
    val borderColor: Color,
    val isBestValue: Boolean = false,
    val features: List<String>,
    val configurationStatus: String = "NOT_CONFIGURED",
    val billingPeriod: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToPayment: (String, Boolean) -> Unit = { _, _ -> }
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // State variables
    var selectedPlanId by remember { mutableStateOf("12_months") }
    var enableOneDayPass by remember { mutableStateOf(false) }


    // Payment Gateway & Mode State
    var selectedGateway by remember { mutableStateOf("play_billing") }
    var selectedPaymentMode by remember { mutableStateOf("upi") }
    var upiIdInput by remember { mutableStateOf("") }

    val activeAppId = SampleData.currentActiveAppId.value
    val userProfile by SampleData.userProfileState

    // Active verified entitlement & detected installed UPI apps
    val activeEntitlement by com.example.service.SubscriptionPaymentVerificationService.getInstance(context)
        .getActiveSubscriptionFlow(activeAppId)
        .collectAsState(initial = null)
    val observedActiveEntitlement by com.example.util.PurchaseObserver.activeEntitlement.collectAsState()
    val effectiveActiveEntitlement = remember(activeEntitlement, observedActiveEntitlement, activeAppId) {
        val now = System.currentTimeMillis()
        listOfNotNull(activeEntitlement, observedActiveEntitlement)
            .filter {
                it.appId == activeAppId &&
                    it.isVerified &&
                    it.status.equals("ACTIVE", ignoreCase = true) &&
                    it.expiryTimestamp > now
            }
            .maxByOrNull { it.expiryTimestamp }
    }
    val nowMs = System.currentTimeMillis()
    val isProfilePremiumActive = userProfile.isLoggedIn &&
        userProfile.isProSubscribed &&
        !userProfile.isSubscriptionCancelled &&
        userProfile.expiresAt > nowMs &&
        com.example.util.TenantAuthManager.normalizeInternalAppId(userProfile.targetAppId) ==
            com.example.util.TenantAuthManager.normalizeInternalAppId(activeAppId)
    val isPremiumActive = effectiveActiveEntitlement != null || isProfilePremiumActive

    val detectedUpiApps = remember(context) { com.example.model.UpiAppDetector.getInstalledUpiApps(context) }
    var showLegalDialog by remember { mutableStateOf<String?>(null) }
    var showSupportDialog by remember { mutableStateOf(false) }

    // Initialize Play Billing connection, real-time PurchaseObserver & fresh authoritative fetch
    LaunchedEffect(activeAppId, userProfile.isLoggedIn, userProfile.firebaseUid) {
        com.example.util.PurchaseObserver.initialize(context, activeAppId)
        runCatching {
            com.example.service.SubscriptionPaymentVerificationService.getInstance(context)
                .getActiveSubscriptionDirect(activeAppId)
        }
    }
    val repoPlans by com.example.data.SubscriptionRepository.plans.collectAsState()
    val oneDayPassPrices by com.example.data.SubscriptionRepository.oneDayPassPriceByApp.collectAsState()
    val gatewayConfigs by com.example.util.PaymentGatewayManagementManager.gateways.collectAsState()
    val gatewayOverrides by com.example.util.PaymentGatewayManagementManager.appOverrides.collectAsState()
    val activeGatewayConfig = remember(activeAppId, gatewayConfigs, gatewayOverrides) {
        val appOverrides = gatewayOverrides[activeAppId].orEmpty()
        appOverrides["google_play"]
            ?: gatewayConfigs.find { it.gatewayId == "google_play" }
            ?: com.example.util.PaymentGatewayManagementManager.getDefaultGatewayConfig("google_play")
    }
    val oneDayPassPlan = remember(activeAppId, repoPlans, oneDayPassPrices, activeGatewayConfig) {
        com.example.data.SubscriptionRepository.getOneDayPassPlan(activeAppId, activeGatewayConfig)
    }
    val repoBackgrounds by com.example.data.SubscriptionRepository.backgrounds.collectAsState()
    val quotes by com.example.data.SubscriptionRepository.quotes.collectAsState()
    val activeQuote = remember(quotes, activeAppId) {
        quotes.find { it.isEnabled && (it.mappedAppIds.contains("ALL") || it.mappedAppIds.contains(activeAppId)) }
            ?: com.example.model.SubscriptionQuoteModel(quote = "One Step for Yourself! One More Step for Your Family! One Giant Leap for Your State!")
    }
    
    val activeBg = repoBackgrounds
        .filter { it.isEnabled && (it.mappedAppIds.contains("ALL") || it.mappedAppIds.contains(activeAppId)) }
        .sortedBy { it.order }
        .firstOrNull()

    val plans = remember(activeAppId, repoPlans, activeGatewayConfig) {
        com.example.data.SubscriptionRepository.getAuthoritativePlansForApp(
            appId = activeAppId,
            includeInactive = false,
            includeOneDayPass = false,
            gatewayConfig = activeGatewayConfig
        )
            // Hide unconfigured Play Console plans (e.g. APPSC G2 12-month proposal) from user-facing UI.
            .filter { it.configurationStatus != "NOT_CONFIGURED" }
            .map { plan ->
            ExactSubPlan(
                id = plan.id,
                durationLabel = plan.name,
                subtitle = plan.subtitle,
                price = plan.price,
                originalPrice = plan.originalPrice,
                effectiveMonthly = plan.effectiveMonthly,
                discountText = plan.discountText,
                durationDays = plan.durationDays,
                currency = plan.currency,
                currencySymbol = plan.currencySymbol,
                iconEmoji = plan.iconEmoji,
                buttonColor = com.example.model.parseHexColor(plan.buttonColorHex, Color(0xFF7C3AED)),
                cardBgColor = com.example.model.parseHexColor(plan.cardBgColorHex, Color(0xFFFFF7ED)),
                borderColor = com.example.model.parseHexColor(plan.borderColorHex, Color(0xFF7C3AED)),
                isBestValue = plan.isBestValue,
                features = plan.features,
                configurationStatus = plan.configurationStatus,
                billingPeriod = plan.billingPeriod
            )
        }
    }

    var playPlanPrices by remember(activeAppId) {
        mutableStateOf<Map<String, GooglePlayPlanPriceQuote?>>(emptyMap())
    }
    var isLoadingPlayPrices by remember(activeAppId) { mutableStateOf(false) }
    var priceRefreshToken by remember(activeAppId) { mutableStateOf(0) }
    var currentPriceRequestId by remember(activeAppId) { mutableStateOf(0) }
    LaunchedEffect(activeAppId, plans, priceRefreshToken) {
        val requestId = ++currentPriceRequestId
        playPlanPrices = emptyMap()
        if (plans.isEmpty()) {
            isLoadingPlayPrices = false
            return@LaunchedEffect
        }
        isLoadingPlayPrices = true
        BillingPaymentManager.queryPlayPlanPrices(
            context = context,
            appId = activeAppId,
            expectations = plans.associate { plan ->
                plan.id to GooglePlayPriceExpectation(
                    amountRupees = plan.price,
                    currencyCode = plan.currency
                )
            }
        ) { quotes ->
            if (requestId == currentPriceRequestId) {
                playPlanPrices = quotes
                isLoadingPlayPrices = false
            }
        }
    }

    LaunchedEffect(plans, oneDayPassPlan.status) {
        if (plans.isNotEmpty() && plans.none { it.id == selectedPlanId }) {
            val preferred = plans.firstOrNull { it.isBestValue && it.configurationStatus != "NOT_CONFIGURED" }
                ?: plans.firstOrNull { it.configurationStatus != "NOT_CONFIGURED" }
                ?: plans.find { it.isBestValue }
                ?: plans.first()
            selectedPlanId = preferred.id
        } else if (plans.firstOrNull { it.id == selectedPlanId }?.configurationStatus == "NOT_CONFIGURED") {
            plans.firstOrNull { it.configurationStatus != "NOT_CONFIGURED" }?.let { configured ->
                selectedPlanId = configured.id
            }
        }
        if (oneDayPassPlan.status != com.example.model.PlanStatus.ACTIVE) {
            enableOneDayPass = false
        }
    }

    // Fallback if no active plans
    val currentPlan = plans.find { it.id == selectedPlanId } ?: plans.firstOrNull() ?: ExactSubPlan(
        id = "fallback",
        durationLabel = "No Active Plan",
        subtitle = "No active plans available for this exam",
        price = 0,
        originalPrice = 0,
        effectiveMonthly = "",
        discountText = "",
        durationDays = 0,
        iconEmoji = "❓",
        buttonColor = Color.Gray,
        cardBgColor = Color.LightGray,
        borderColor = Color.DarkGray,
        isBestValue = false,
        features = emptyList()
    )
    val finalPrice = if (enableOneDayPass) oneDayPassPlan.price else currentPlan.price

    val proceedWithPayment: (String) -> Unit = { _ ->
        val selectedPlan = plans.find { it.id == selectedPlanId }
        val planTitle = currentPlan.durationLabel
        val durationHours = (selectedPlan?.durationDays?.takeIf { it > 0 }?.toLong()?.times(24L))
            ?: com.example.data.SubscriptionRepository.calculateDurationHours(
                planId = selectedPlan?.id ?: selectedPlanId,
                planName = selectedPlan?.durationLabel ?: currentPlan.durationLabel,
                isOneDayPass = false
            )

        com.example.util.BillingPaymentManager.launchPlayBillingCheckout(
            context = context,
            planId = selectedPlanId,
            planTitle = planTitle,
            amountRupees = finalPrice,
            durationHours = durationHours,
            onSuccess = {
                onBack()
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SubscriptionPalette.ScreenBackdropBrush)
            .testTag("subscription_screen_root")
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            // Bottom Action Dock — vibrant soft Aqua/Lavender/Peach surface (no white/dark)
            Surface(
                color = Color(0xFFE5DBFF),
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SubscriptionPalette.BottomDockBrush)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val isSelectedPlanConfigured = currentPlan.configurationStatus != "NOT_CONFIGURED"
                    val selectedPlayPrice = playPlanPrices[currentPlan.id]
                    val selectedPlayPriceConfirmed =
                        enableOneDayPass ||
                            (selectedPlayPrice != null &&
                                selectedPlayPrice.matchesConfiguredPrice &&
                                selectedPlayPrice.offerToken.isNotBlank())
                    Button(
                        enabled = finalPrice > 0 &&
                            (enableOneDayPass || (currentPlan.id != "fallback" && isSelectedPlanConfigured)) &&
                            selectedPlayPriceConfirmed,
                        onClick = {
                            if (!enableOneDayPass && !isSelectedPlanConfigured) return@Button
                            val targetPlanId = currentPlan.id
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (enableOneDayPass) "✨ ${oneDayPassPlan.name} selected (${oneDayPassPlan.currencySymbol}${oneDayPassPlan.price})"
                                    else "Opening Google Play checkout for ${currentPlan.durationLabel} (${currentPlan.subtitle}) - ${selectedPlayPrice?.formattedPrice}"
                                )
                            }
                            onNavigateToPayment(targetPlanId, enableOneDayPass)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        contentPadding = PaddingValues(0.dp),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFF2563EB), // Vibrant Blue
                                        Color(0xFF4F46E5), // Indigo
                                        Color(0xFF9333EA), // Purple
                                        Color(0xFFDB2777)  // Magenta Pink
                                    )
                                ),
                                shape = RoundedCornerShape(14.dp)
                            )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        !enableOneDayPass && currentPlan.configurationStatus == "NOT_CONFIGURED" ->
                                            "Not Yet Configured in Play Console"
                                        !enableOneDayPass && isLoadingPlayPrices ->
                                            "Loading Google Play price…"
                                        !enableOneDayPass && selectedPlayPrice == null ->
                                            "Google Play price unavailable"
                                        !enableOneDayPass && !selectedPlayPriceConfirmed ->
                                            "Price verification pending"
                                        !enableOneDayPass ->
                                            "Continue · ${selectedPlayPrice?.formattedPrice.orEmpty()}"
                                        else -> "Continue with Google Play Billing"
                                    },
                                    color = Color.White,
                                    fontSize = if (
                                        !enableOneDayPass &&
                                        (currentPlan.configurationStatus == "NOT_CONFIGURED" ||
                                            !selectedPlayPriceConfirmed ||
                                            isLoadingPlayPrices)
                                    ) 13.5.sp else 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (
                            !enableOneDayPass &&
                            isSelectedPlanConfigured &&
                            !isLoadingPlayPrices &&
                            selectedPlayPrice == null
                        ) {
                            TextButton(
                                onClick = { priceRefreshToken += 1 },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("retry_google_play_price")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = Color(0xFF1D4ED8),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Retry price lookup",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1D4ED8)
                                )
                            }
                        }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Prepaid • No Auto-Renew • India Only (INR) • Google Play Billing",
                        fontSize = 10.5.sp,
                        color = Color(0xFF1E3A8A),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = paddingValues.calculateBottomPadding())
                .background(Color.Transparent)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {

            // =========================================================================
            // 1. TOP HERO BANNER (APPSC GROUP-2 & MOTIVATIONAL QUOTE CARD)
            // =========================================================================
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                        .background(SubscriptionPalette.HeroHeaderBrush)
                        .testTag("subscription_hero_banner")
                ) {
                    if (activeBg != null && activeBg.id != "bg-default" && activeBg.imageUrl.isNotBlank()) {
                        com.example.ui.components.AppFhdImage(
                            imageUrl = activeBg.imageUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer { alpha = 0.22f },
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            cacheBustKey = "sub_bg_${activeBg.id}_${activeBg.imageUrl.hashCode()}"
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp)
                    ) {
                        // Top Navigation Row: Back Arrow, Home, Title
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFCCFBF1), // Soft Aqua button
                                border = BorderStroke(1.dp, Color(0xFF5EEAD4)),
                                shadowElevation = 3.dp,
                                modifier = Modifier.size(44.dp)
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color(0xFF0F766E),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFFFEDD5), // Soft Peach button
                                border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                                shadowElevation = 3.dp,
                                modifier = Modifier.size(44.dp)
                            ) {
                                IconButton(
                                    onClick = onNavigateToHome,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = "Home",
                                        tint = Color(0xFFC2410C),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            val activeTenantApp = remember(activeAppId, SampleData.appsListState.size) {
                                SampleData.getActiveApp()
                            }
                            val resolvedPlanTitle = activeTenantApp.name.ifBlank { "Exam Prep Pro" }.uppercase()
                            val resolvedPlanSubtitle = "${activeTenantApp.examName.ifBlank { activeTenantApp.name }} • ${activeTenantApp.medium.ifBlank { "English" }} Medium"

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = resolvedPlanTitle,
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.4.sp,
                                    textAlign = TextAlign.Start,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = resolvedPlanSubtitle,
                                    color = Color(0xFFFEF08A),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Start,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Preparation • Practice • Perform",
                                    color = Color(0xFFCCFBF1),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Start,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 1. Quotes Section — Vibrant Peach → Coral → Lavender Gradient (Zero Dark/White)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFFD8BE),
                            border = BorderStroke(1.5.dp, Color(0xFFFB7185)),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_quotes_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SubscriptionPalette.QuotesCardBrush)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                // "One Movie Ticket Cost, Can Change Your Life" — Vivid Coral-Peach Ribbon
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SubscriptionPalette.QuotesHeadlineBrush)
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ConfirmationNumber,
                                            contentDescription = null,
                                            tint = Color(0xFFFEF08A),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "One Movie Ticket Cost, Can Change Your Life",
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.2.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Motivational Quote with dynamic height accent bar (no empty vertical space)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color(0xFF2563EB), // Royal Blue
                                                        Color(0xFF7C3AED), // Lavender
                                                        Color(0xFFE11D48)  // Coral
                                                    )
                                                )
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "“${activeQuote.quote}”",
                                        color = Color(0xFF2E1065), // Deep Royal Plum (>10:1 contrast on Peach/Lavender)
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 19.sp,
                                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                        letterSpacing = 0.25.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 2. ACTIVE PREMIUM CARD OR FREE ASPIRANT TIER CARD
            // =========================================================================
            if (isPremiumActive) {
                item {
                    CurrentSubscriptionStatusCard(
                        activeEntitlement = effectiveActiveEntitlement,
                        fallbackPlanTitle = userProfile.proPlanName,
                        fallbackActivatedAt = userProfile.activatedAt,
                        fallbackExpiresAt = userProfile.expiresAt,
                        onManageClick = { showSupportDialog = true }
                    )
                }
            } else {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFD1FAE5),
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.3.dp, Color(0xFF14B8A6)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .testTag("subscription_free_tier_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SubscriptionPalette.FreeTierBrush)
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(11.dp),
                                        color = Color(0xFF0D9488),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Lock,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Free Aspirant Tier",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 14.5.sp,
                                            color = Color(0xFF134E4A)
                                        )
                                        Text(
                                            text = "Basic access only",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF0F766E)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF0891B2)
                                ) {
                                    Text(
                                        text = "FREE",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.5.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Upgrade below to unlock full mock tests, all subject question banks, daily practice sets, and detailed performance rankings.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF115E59),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // 3. 1 DAY VIP PASS CARD (DYNAMIC AUTHORITATIVE PRICE & STATUS)
            // =========================================================================
            // ₹15 1-Day VIP Pass removed from all apps; historical records preserved.
            if (false && oneDayPassPlan.status == com.example.model.PlanStatus.ACTIVE) {
                item {
                val vipInteractionSource = remember { MutableInteractionSource() }
                val isVipHovered by vipInteractionSource.collectIsHoveredAsState()
                val isVipPressed by vipInteractionSource.collectIsPressedAsState()

                val vipScale by animateFloatAsState(
                    targetValue = when {
                        isVipPressed -> 0.985f
                        isVipHovered -> 1.016f
                        else -> 1f
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "vipCardScale"
                )
                val vipHoverOffset by animateDpAsState(
                    targetValue = if (isVipHovered && !isVipPressed) (-3).dp else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "vipCardHoverOffset"
                )
                val vipElevation by animateDpAsState(
                    targetValue = when {
                        isVipHovered -> 10.dp
                        enableOneDayPass -> 7.dp
                        else -> 5.dp
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "vipCardElevation"
                )
                val vipBorderWidth by animateDpAsState(
                    targetValue = if (isVipHovered || enableOneDayPass) 2.2.dp else 1.8.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "vipCardBorderWidth"
                )

                Surface(
                    onClick = { enableOneDayPass = !enableOneDayPass },
                    interactionSource = vipInteractionSource,
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0284C7),
                    border = BorderStroke(vipBorderWidth, SubscriptionPalette.VipPassBorderBrush),
                    shadowElevation = vipElevation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .graphicsLayer {
                            scaleX = vipScale
                            scaleY = vipScale
                            translationY = vipHoverOffset.toPx()
                        }
                        .hoverable(interactionSource = vipInteractionSource)
                        .testTag("subscription_vip_pass_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SubscriptionPalette.VipPassCardBrush)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFFDE68A), // Luminous Peach-Gold badge
                                border = BorderStroke(1.2.dp, Color(0xFFFFB085)),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = Color(0xFF1D4ED8), // Crisp Royal Blue bolt
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = oneDayPassPlan.name,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 15.5.sp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFDE047)
                                    ) {
                                        Text(
                                            text = "${oneDayPassPlan.currencySymbol}${oneDayPassPlan.price} ONLY",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF1E3A8A),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFA7F3D0),
                                        border = BorderStroke(1.dp, Color(0xFF34D399))
                                    ) {
                                        Text(
                                            text = "AD-FREE",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF065F46),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Full access for 24 hours • 100% Ad-Free Experience",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE0F2FE)
                                )
                            }
                        }

                        // Circular Radio Outline/Selected
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .border(
                                    2.dp,
                                    if (enableOneDayPass) Color(0xFFFDE047) else Color(0xFFBAE6FD),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (enableOneDayPass) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFDE047))
                                )
                            }
                        }
                    }
                }
                }
            }



            // =========================================================================
            // 5. SUBSCRIPTION PLAN CARDS (RESTORED PREVIOUS PLAN CARDS + AD-FREE LABEL)
            // =========================================================================
            items(plans, key = { it.id }) { plan ->
                val isSelected = selectedPlanId == plan.id && !enableOneDayPass
                val planPriceQuote = playPlanPrices[plan.id]
                val planPriceLoaded = playPlanPrices.containsKey(plan.id)
                val validityDays = plan.durationDays.takeIf { it > 0 }
                    ?: com.example.data.SubscriptionRepository.calculateValidityDays(plan.id, plan.durationLabel)
                val cardInteractionSource = remember(plan.id) { MutableInteractionSource() }
                val isHovered by cardInteractionSource.collectIsHoveredAsState()
                val isPressed by cardInteractionSource.collectIsPressedAsState()

                val cardScale by animateFloatAsState(
                    targetValue = when {
                        isPressed -> 0.985f
                        isHovered -> 1.018f
                        else -> 1f
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "planCardScale_${plan.id}"
                )
                val cardHoverOffset by animateDpAsState(
                    targetValue = if (isHovered && !isPressed) (-3).dp else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "planCardHoverOffset_${plan.id}"
                )
                val cardElevation by animateDpAsState(
                    targetValue = when {
                        isHovered && isSelected -> 10.dp
                        isHovered -> 7.dp
                        isSelected -> 5.dp
                        else -> 2.dp
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "planCardElevation_${plan.id}"
                )
                val cardBorderWidth by animateDpAsState(
                    targetValue = when {
                        isSelected || plan.isBestValue -> 2.dp
                        isHovered -> 1.8.dp
                        else -> 1.2.dp
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "planCardBorderWidth_${plan.id}"
                )
                val cardBorderColor by animateColorAsState(
                    targetValue = when {
                        isSelected -> plan.buttonColor
                        isHovered -> plan.buttonColor.copy(alpha = 0.85f)
                        else -> plan.borderColor
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "planCardBorderColor_${plan.id}"
                )

                val planBaseColor = remember(plan.id, plan.cardBgColor) {
                    SubscriptionPalette.planCardBaseColor(plan)
                }
                val planGradientBrush = remember(plan.id, plan.cardBgColor, plan.buttonColor) {
                    SubscriptionPalette.planCardGradient(plan)
                }

                Surface(
                    onClick = {
                        selectedPlanId = plan.id
                        enableOneDayPass = false
                    },
                    interactionSource = cardInteractionSource,
                    shape = RoundedCornerShape(16.dp),
                    color = planBaseColor,
                    border = BorderStroke(
                        width = cardBorderWidth,
                        color = cardBorderColor
                    ),
                    shadowElevation = cardElevation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .graphicsLayer {
                            scaleX = cardScale
                            scaleY = cardScale
                            translationY = cardHoverOffset.toPx()
                        }
                        .hoverable(interactionSource = cardInteractionSource)
                        .testTag("subscription_plan_card_${plan.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(planGradientBrush)
                            .padding(13.dp)
                    ) {
                        // Top Row: Best Value Ribbon & AD-FREE Badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (plan.isBestValue) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF59E0B)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.WorkspacePremium,
                                                contentDescription = null,
                                                tint = Color(0xFF1E3A8A),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "BEST VALUE",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color(0xFF1E3A8A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFBBF7D0),
                                    border = BorderStroke(1.dp, Color(0xFF16A34A))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = null,
                                            tint = Color(0xFF15803D),
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "AD-FREE",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF14532D),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (plan.discountText.isNotBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = plan.buttonColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, plan.buttonColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = plan.discountText,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = plan.buttonColor,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(7.dp))

                        // Main Plan Info Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = plan.buttonColor.copy(alpha = 0.16f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = plan.iconEmoji,
                                            fontSize = 19.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = plan.durationLabel,
                                            fontSize = 16.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF1E1B4B)
                                        )
                                        Spacer(modifier = Modifier.width(7.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = plan.buttonColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "$validityDays Days",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = plan.buttonColor,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(1.dp))
                                    Text(
                                        text = plan.subtitle,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF334155)
                                    )
                                }
                            }

                            // Circular Radio
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .border(
                                        2.dp,
                                        if (isSelected) plan.buttonColor else plan.borderColor.copy(alpha = 0.6f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(plan.buttonColor)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Price & Effective Monthly Breakdown Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when {
                                planPriceQuote != null -> {
                                    Text(
                                        text = planPriceQuote.formattedPrice,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF1E1B4B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                !planPriceLoaded -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = Color(0xFF4F46E5)
                                        )
                                        Text(
                                            text = "Loading price…",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF475569),
                                            maxLines = 1
                                        )
                                    }
                                }
                                else -> {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFFF1F2),
                                        border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Info,
                                                contentDescription = null,
                                                tint = Color(0xFFB91C1C),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Play price unavailable",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFFB91C1C),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            if (
                                planPriceQuote?.matchesConfiguredPrice == true &&
                                plan.effectiveMonthly.isNotBlank()
                            ) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = plan.effectiveMonthly,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF334155),
                                    maxLines = 1
                                )
                            }
                        }

                        if (
                            planPriceLoaded &&
                            planPriceQuote != null &&
                            !planPriceQuote.matchesConfiguredPrice
                        ) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Google Play price differs from configured plan. Checkout disabled.",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFB91C1C)
                            )
                        }

                        if (plan.configurationStatus == "NOT_CONFIGURED") {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = Color(0xFFFFF1F2),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                            ) {
                                Text(
                                    text = "NOT CONFIGURED • Coming soon on Google Play (Prepaid · No Auto-Renew)",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB91C1C),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Prepaid · No Auto-Renew · India Only${if (plan.billingPeriod.isNotBlank()) " · ${plan.billingPeriod}" else ""}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF047857)
                            )
                        }

                        // Plan Features List
                        if (plan.features.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(7.dp))
                            HorizontalDivider(color = plan.borderColor.copy(alpha = 0.28f))
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                plan.features.forEach { featureText ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF15803D),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = featureText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF1E293B)
                                        )
                                    }
                                }
                                // Explicit Ad-Free Experience line inside features
                                if (plan.features.none { it.contains("Ad-Free", ignoreCase = true) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF15803D),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "100% Ad-Free Uninterrupted Preparation",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF166534)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 6. PREMIUM FEATURES GRID (8 ICONS — VIBRANT PASTEL PALETTE, COMPACT)
            // =========================================================================
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = "Premium Features",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.5.sp,
                        color = Color(0xFF1E3A8A)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    data class FeatureTileStyle(
                        val label: String,
                        val icon: androidx.compose.ui.graphics.vector.ImageVector,
                        val bg: Color,
                        val border: Color,
                        val tint: Color
                    )

                    val featuresGrid = listOf(
                        FeatureTileStyle("All Subjects Unlocked", Icons.Default.LockOpen, Color(0xFFDBEAFE), Color(0xFF60A5FA), Color(0xFF1D4ED8)),
                        FeatureTileStyle("Unlimited MCQs", Icons.Default.Quiz, Color(0xFFFCE7F3), Color(0xFFF472B6), com.example.ui.theme.EntityColorScheme.Mcqs.border),
                        FeatureTileStyle("Mock Tests", Icons.Default.Assignment, Color(0xFFFFE4CC), Color(0xFFFB923C), Color(0xFFC2410C)),
                        FeatureTileStyle("Detailed Analysis", Icons.Default.BarChart, Color(0xFFFFDCE2), Color(0xFFFB7185), Color(0xFFBE123C)),
                        FeatureTileStyle("Daily Current Affairs", Icons.Default.Today, Color(0xFFE9DDFF), Color(0xFFA78BFA), Color(0xFF6D28D9)),
                        FeatureTileStyle("Study Material", Icons.Default.PictureAsPdf, Color(0xFFCFFAEA), Color(0xFF34D399), Color(0xFF047857)),
                        FeatureTileStyle("Strategy Videos", Icons.Default.PlayCircle, Color(0xFFCFFAFE), Color(0xFF22D3EE), Color(0xFF0E7490)),
                        FeatureTileStyle("Priority Support", Icons.Default.HeadsetMic, Color(0xFFE0E7FF), Color(0xFF818CF8), Color(0xFF3730A3))
                    )

                    // 4 columns grid using 2 rows of 4
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        featuresGrid.chunked(4).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { tile ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = tile.bg,
                                        border = BorderStroke(1.2.dp, tile.border),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(74.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            if (tile.label.contains("MCQ", ignoreCase = true)) {
                                                com.example.ui.components.PremiumMcqSheetIcon(
                                                    tint = tile.tint,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = tile.icon,
                                                    contentDescription = null,
                                                    tint = tile.tint,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = tile.label,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF1E1B4B),
                                                textAlign = TextAlign.Center,
                                                lineHeight = 11.5.sp,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 7B. MANDATORY LEGAL NOTICE & POLICY ACCESS
            // =========================================================================
            item {
                LegalNoticeAndLinksCard(
                    onTermsClick = { showLegalDialog = "terms" },
                    onPrivacyClick = { showLegalDialog = "privacy" },
                    onRefundClick = { showLegalDialog = "refund" }
                )
            }

            // =========================================================================
            // 8. FOOTER QUOTE
            // =========================================================================
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val sloganRegion = SampleData.getActiveApp().region.ifBlank { "Future" }
                    Text(
                        text = "“Better Citizens • Stronger $sloganRegion”",
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF3730A3),
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (showLegalDialog != null) {
            LegalPolicyModal(
                policyType = showLegalDialog!!,
                onDismiss = { showLegalDialog = null }
            )
        }

        if (showSupportDialog) {
            SmartSupportIssueDialog(
                issueCategory = "Subscription & Payment Issue",
                extraContext = "Subscription Screen • Selected Plan: ${currentPlan.durationLabel} (₹${currentPlan.price})",
                onDismiss = { showSupportDialog = false }
            )
        }
      }
    }
  }
}

@Composable
private fun PaymentLogoBadge(name: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Text(
            text = name,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PaymentMethodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color(0xFF2563EB) else Color(0xFFF1F5F9),
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else Color(0xFF334155),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ExactCrownBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(52.dp)
            .shadow(6.dp, CircleShape)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFD700), // Gold
                        Color(0xFFF59E0B),
                        Color(0xFFB45309)
                    )
                ),
                shape = CircleShape
            )
            .padding(3.dp)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2563EB), // Royal Blue
                        Color(0xFF1E3A8A),
                        Color(0xFF0F172A)
                    )
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = Color(0xFFFDE047),
            modifier = Modifier
                .size(14.dp)
                .align(Alignment.TopStart)
                .offset(x = 4.dp, y = 6.dp)
        )
        Icon(
            imageVector = Icons.Default.Star,
            contentDescription = null,
            tint = Color(0xFFFDE047),
            modifier = Modifier
                .size(10.dp)
                .align(Alignment.BottomEnd)
                .offset(x = (-4).dp, y = (-6).dp)
        )

        Text(
            text = "👑",
            fontSize = 24.sp,
            textAlign = TextAlign.Center
        )
    }
}

// =============================================================================
// UNIFIED SUBSCRIPTION STATUS & EXPIRY CARD
// =============================================================================
@Composable
private fun CurrentSubscriptionStatusCard(
    activeEntitlement: com.example.db.UserEntitlementEntity?,
    fallbackPlanTitle: String = "",
    fallbackActivatedAt: Long = 0L,
    fallbackExpiresAt: Long = 0L,
    onManageClick: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val expiryMs = activeEntitlement?.expiryTimestamp?.takeIf { it > 0L } ?: fallbackExpiresAt
    val activatedMs = activeEntitlement?.startDate?.takeIf { it > 0L }
        ?: activeEntitlement?.purchaseTimestamp?.takeIf { it > 0L }
        ?: fallbackActivatedAt
    val planTitle = activeEntitlement?.planTitle?.takeIf { it.isNotBlank() }
        ?: fallbackPlanTitle.ifBlank { "Premium Aspirant Pass" }
    val isPremium = (activeEntitlement != null &&
        activeEntitlement.status.equals("ACTIVE", ignoreCase = true) &&
        activeEntitlement.expiryTimestamp > nowMs) ||
        (expiryMs > nowMs && planTitle.isNotBlank())

    val goldBorderBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFFDE68A), Color(0xFFD4AF37), Color(0xFFF59E0B), Color(0xFFFEF08A))
    )
    val premiumGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF0B1F4B), Color(0xFF241C5E), Color(0xFF4C1D6E))
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isPremium) Color(0xFF0B1F4B) else Color(0xFFD1FAE5),
        border = BorderStroke(
            width = if (isPremium) 1.6.dp else 1.5.dp,
            color = if (isPremium) Color(0xFFD4AF37) else Color(0xFF38BDF8)
        ),
        shadowElevation = if (isPremium) 6.dp else 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag(if (isPremium) "subscription_active_premium_card" else "subscription_free_tier_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isPremium) premiumGradient
                    else SubscriptionPalette.FreeTierBrush
                )
                .border(
                    width = if (isPremium) 0.5.dp else 0.dp,
                    brush = if (isPremium) goldBorderBrush else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isPremium) Brush.linearGradient(listOf(Color(0xFFFEF08A), Color(0xFFD4AF37)))
                                else Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF0891B2)))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPremium) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (isPremium) Color(0xFF1E1B4B) else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isPremium) planTitle else "Free Aspirant Tier",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = if (isPremium) Color.White else Color(0xFF134E4A)
                        )
                        Text(
                            text = if (isPremium) "Gold VIP • Verified Premium Membership" else "Basic access only",
                            fontSize = 11.sp,
                            color = if (isPremium) Color(0xFFFDE68A) else Color(0xFF0F766E)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isPremium) Color(0xFF065F46) else Color(0xFF0891B2),
                    border = if (isPremium) BorderStroke(1.dp, Color(0xFF34D399)) else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isPremium) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399))
                            )
                        }
                        Text(
                            text = if (isPremium) "ACTIVE" else "FREE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }

            if (isPremium) {
                HorizontalDivider(color = Color(0xFFFDE68A).copy(alpha = 0.25f))

                val dateFormat = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
                val activatedFormatted = if (activatedMs > 0L) dateFormat.format(java.util.Date(activatedMs)) else "Active"
                val expiryFormatted = if (expiryMs > 0L) dateFormat.format(java.util.Date(expiryMs)) else "—"
                val remainingText = com.example.ui.components.formatRemainingValidity(expiryMs, nowMs)
                val providerLabel = when (activeEntitlement?.provider) {
                    "GOOGLE_PLAY" -> "Google Play Billing"
                    "CASHFREE", "RAZORPAY" -> "Legacy verified subscription"
                    "ADMIN_GRANTED" -> "Admin Granted Subscription"
                    else -> "Verified Subscription"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ACTIVATED", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1), letterSpacing = 0.6.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(activatedFormatted, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("VALID UNTIL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1), letterSpacing = 0.6.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(expiryFormatted, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("REMAINING", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A), letterSpacing = 0.6.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(remainingText, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFDE68A))
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Subscription source:", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                        Text(providerLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6EE7B7))
                    }
                    if (activeEntitlement != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Renewal Status:", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                            Text(
                                if (activeEntitlement.autoRenew) "Auto-Renew Active" else "Prepaid Validity Pass",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Reference ID:", fontSize = 10.5.sp, color = Color(0xFF94A3B8))
                            Text(activeEntitlement.transactionId.take(22), fontSize = 10.5.sp, color = Color(0xFFCBD5E1))
                        }
                    }
                }
            } else {
                Text(
                    text = "Upgrade below to unlock full mock tests, all subject question banks, daily practice sets, and detailed performance rankings.",
                    fontSize = 12.sp,
                    color = Color(0xFF475569),
                    lineHeight = 17.sp
                )
            }
        }
    }
}

// =============================================================================
// MANDATORY LEGAL NOTICE & POLICY LINKS CARD
// =============================================================================
@Composable
private fun LegalNoticeAndLinksCard(
    onTermsClick: () -> Unit,
    onPrivacyClick: () -> Unit,
    onRefundClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFD9EEFF),
        border = BorderStroke(1.dp, Color(0xFF93C5FD)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubscriptionPalette.LegalCardBrush)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "By purchasing, you agree to our Terms & Conditions and Refund & Cancellation Policy.",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF1E3A8A),
                textAlign = TextAlign.Center,
                lineHeight = 15.5.sp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Terms & Conditions",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D4ED8),
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { onTermsClick() }
                )
                Text("•", color = Color(0xFF6366F1), fontSize = 12.sp)
                Text(
                    text = "Privacy Policy",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D4ED8),
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { onPrivacyClick() }
                )
                Text("•", color = Color(0xFF6366F1), fontSize = 12.sp)
                Text(
                    text = "Refund & Cancellation",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D4ED8),
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { onRefundClick() }
                )
            }
        }
    }
}

// =============================================================================
// LEGAL POLICY VIEWER MODAL
// =============================================================================
@Composable
private fun LegalPolicyModal(
    policyType: String,
    onDismiss: () -> Unit
) {
    val title = when (policyType) {
        "terms" -> "Terms & Conditions"
        "privacy" -> "Privacy Policy"
        else -> "Refund & Cancellation Policy"
    }

    val activeApp = remember { com.example.data.SampleData.getActiveApp() }
    val appTitle = activeApp.name.ifBlank { "Exam Prep Portal" }
    val examName = activeApp.examName.ifBlank { "Competitive Exams" }

    val content = when (policyType) {
        "terms" -> """
            $appTitle - Subscription Terms & Conditions
            
            1. Entitlement & Access:
            Premium subscriptions grant non-transferable, instant digital access to comprehensive syllabus MCQs, full-length mock tests, current affairs test series, and performance analytics for $examName.
            
            2. Payment Processor:
            Android subscriptions are purchased through Google Play Billing. A verified purchase grants Premium access across devices logged into the user's account.
            
            3. Verification & Activation:
            Premium features are activated only after server-side verification with Google Play. Client-side payment callbacks without backend validation do not grant entitlement.
            
            4. Renewals & Cancellation:
            Manage or cancel your subscription in Google Play under Payments & subscriptions > Subscriptions. Google Play policies and procedures apply to subscription renewals and cancellations.
        """.trimIndent()
        "privacy" -> """
            $appTitle - Privacy Policy & Data Safety
            
            1. Information Collection:
            We collect basic contact details for authentication and account synchronization. Android subscription purchases use Google Play Billing; Google Play handles payment credentials under its applicable privacy policies. We receive purchase verification information needed to validate and manage subscription access.
            
            2. Data Retention:
            Verified payment transaction identifiers and entitlement periods are retained securely to fulfill subscription renewals, receipt lookup, and customer support inquiries.
        """.trimIndent()
        else -> """
            $appTitle - Refund & Cancellation Policy
            
            1. Digital Content Policy:
            Subscriptions provide immediate access to digital study materials, test series, and analytical tools. 
            
            2. Google Play Purchases:
            Refund requests and eligibility for Android subscriptions follow applicable Google Play policies and procedures. Use Google Play's order history or subscription management interface to review available options.
            
            3. Support Inquiries:
            For refund queries, reach out to official candidate support at sobhadhanaraju1@gmail.com or WhatsApp +91 94935 12768 with your verified Transaction ID.
        """.trimIndent()
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFE6F4FF), // Soft Aqua Dialog (no white/dark)
            border = BorderStroke(1.5.dp, Color(0xFF60A5FA)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.80f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = Color(0xFF0F172A)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = content,
                        fontSize = 13.sp,
                        color = Color(0xFF334155),
                        lineHeight = 20.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
