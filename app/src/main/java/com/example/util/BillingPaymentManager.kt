package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import com.android.billingclient.api.*
import com.example.model.*
import com.example.service.SubscriptionPaymentVerificationService
import kotlinx.coroutines.*

sealed class PaymentCheckoutStatus {
    data object Idle : PaymentCheckoutStatus()
    data object CreatingOrder : PaymentCheckoutStatus()
    data object CheckoutLaunched : PaymentCheckoutStatus()
    data object Verifying : PaymentCheckoutStatus()
    data class Success(val transactionId: String, val message: String) : PaymentCheckoutStatus()
    data class Pending(val message: String) : PaymentCheckoutStatus()
    data class Cancelled(val message: String) : PaymentCheckoutStatus()
    data class Failed(val message: String) : PaymentCheckoutStatus()
    data class Duplicate(val message: String) : PaymentCheckoutStatus()
}

/**
 * Handles Google Play Billing Library subscription integrations exclusively.
 */
object BillingPaymentManager {
    private const val TAG = "BillingPaymentManager"

    // Merchant identity metadata retained for display
    var merchantName: String = "Learning Academy"
    var merchantId: String = ""
    var accountId: String = ""
    var isLiveMode: Boolean = true
    var currency: String = "INR"

    // Active Pending Callback & Verification Context
    private var pendingPaymentSuccess: (() -> Unit)? = null
    private var pendingStatusCallback: ((PaymentCheckoutStatus) -> Unit)? = null
    private var pendingContext: Context? = null
    private var pendingPlanId: String = ""
    private var pendingPlanTitle: String = ""
    private var pendingAmountRupees: Int = 0
    private var pendingDurationHours: Long = 24L
    private var pendingAppId: String = ""
    private var pendingPackageName: String = ""

    private var billingClient: BillingClient? = null
    var isBillingClientReady: Boolean = false
        private set
    private var isBillingClientConnecting = false
    private val connectionCallbacks = mutableListOf<(Boolean) -> Unit>()
    private var reconnectJob: Job? = null
    private var reconnectAttempts: Int = 0

    /**
     * Initializes Google Play BillingClient connection.
     */
    fun initializePlayBilling(context: Context, onReady: (Boolean) -> Unit = {}) {
        if (billingClient != null && isBillingClientReady) {
            onReady(true)
            return
        }

        connectBillingClient(context, onReady)
    }

    private fun connectBillingClient(
        context: Context,
        onReady: (Boolean) -> Unit = {}
    ) {
        try {
            if (isBillingClientReady) {
                onReady(true)
                return
            }
            connectionCallbacks += onReady
            if (isBillingClientConnecting) return

            if (billingClient == null) {
                val appContext = context.applicationContext ?: context
                val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
                    if (
                        billingResult.responseCode == BillingClient.BillingResponseCode.OK &&
                        purchases != null
                    ) {
                        purchases.forEach { handlePurchaseSuccess(appContext, it) }
                    } else if (billingResult.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
                        Log.i(TAG, "User canceled Google Play purchase flow")
                        pendingStatusCallback?.invoke(
                            PaymentCheckoutStatus.Cancelled("Google Play purchase was cancelled.")
                        )
                        clearPending()
                    } else {
                        Log.e(TAG, "Google Play purchase error: ${billingResult.debugMessage}")
                        pendingStatusCallback?.invoke(
                            PaymentCheckoutStatus.Failed(
                                getPurchaseFailureMessage(billingResult)
                            )
                        )
                        clearPending()
                    }
                }
                billingClient = BillingClient.newBuilder(appContext)
                    .setListener(purchasesUpdatedListener)
                    .enablePendingPurchases(
                        PendingPurchasesParams.newBuilder()
                            .enableOneTimeProducts()
                            .enablePrepaidPlans()
                            .build()
                    )
                    .build()
            }

            isBillingClientConnecting = true
            billingClient?.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    isBillingClientConnecting = false
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        isBillingClientReady = true
                        reconnectAttempts = 0
                        Log.d(TAG, "Google Play BillingClient setup successfully connected")
                        notifyConnectionCallbacks(true)
                        restoreGooglePlayPurchases(context)
                    } else {
                        isBillingClientReady = false
                        Log.e(
                            TAG,
                            "Google Play Billing setup failed " +
                                "(${billingResult.responseCode}): ${billingResult.debugMessage}"
                        )
                        notifyConnectionCallbacks(false)
                        scheduleReconnect(context)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    isBillingClientConnecting = false
                    isBillingClientReady = false
                    Log.w(TAG, "Google Play Billing service disconnected")
                    notifyConnectionCallbacks(false)
                    scheduleReconnect(context)
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "Exception initializing Play Billing", e)
            isBillingClientConnecting = false
            isBillingClientReady = false
            notifyConnectionCallbacks(false)
            scheduleReconnect(context)
        }
    }

    private fun notifyConnectionCallbacks(ready: Boolean) {
        val callbacks = connectionCallbacks.toList()
        connectionCallbacks.clear()
        callbacks.forEach { it(ready) }
    }

    private fun getPurchaseFailureMessage(billingResult: BillingResult): String {
        return when (billingResult.onPurchasesUpdatedSubResponseCode) {
            BillingClient.OnPurchasesUpdatedSubResponseCode.PAYMENT_DECLINED_DUE_TO_INSUFFICIENT_FUNDS ->
                "Payment declined because there are insufficient funds."
            BillingClient.OnPurchasesUpdatedSubResponseCode.USER_INELIGIBLE ->
                "This account is not eligible for the selected subscription offer."
            else -> when (billingResult.responseCode) {
                BillingClient.BillingResponseCode.BILLING_UNAVAILABLE ->
                    "Google Play Billing is unavailable on this device."
                else -> "Google Play checkout failed (${billingResult.responseCode})."
            }
        }
    }

    private fun scheduleReconnect(context: Context) {
        reconnectJob?.cancel()
        val delayMs = (1000L * (1L shl reconnectAttempts.coerceAtMost(3))).coerceAtMost(10_000L)
        reconnectAttempts = (reconnectAttempts + 1).coerceAtMost(4)
        reconnectJob = CoroutineScope(Dispatchers.Main).launch {
            delay(delayMs)
            if (!isBillingClientReady) {
                connectBillingClient(context)
            }
        }
    }

    private fun handlePurchaseSuccess(context: Context, purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> verifyPlayPurchase(context, purchase, false)
            Purchase.PurchaseState.PENDING -> {
                Log.i(TAG, "Google Play purchase is pending")
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Pending(
                        "Your Google Play purchase is pending. Premium access will activate after payment completes."
                    )
                )
            }
            else -> {
                Log.w(TAG, "Google Play purchase has an unsupported state")
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed("Google Play purchase state is not supported.")
                )
                clearPending()
            }
        }
    }

    private fun verifyPlayPurchase(
        context: Context,
        purchase: Purchase,
        isRestore: Boolean,
        restoredAppId: String? = null,
        restoredPlanId: String? = null
    ) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                Log.i(TAG, "Skipping pending Google Play purchase during restoration")
            }
            return
        }
        val purchaseToken = purchase.purchaseToken.trim()
        val productId = purchase.products.firstOrNull()?.trim().orEmpty()
        if (purchaseToken.isBlank() || productId.isBlank()) {
            Log.e(TAG, "Google Play purchase data is incomplete")
            if (!isRestore) {
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed("Google Play purchase data is incomplete.")
                )
                clearPending()
            }
            return
        }
        val appId = restoredAppId ?: pendingAppId.ifBlank {
            TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
        }
        val identity = TenantAuthManager.currentAccountIdentity(appId, context)
        if (identity == null || identity.appId != appId) {
            Log.e(TAG, "Google Play purchase account scope is unavailable")
            if (!isRestore) {
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed("Sign in to this app before verifying a purchase.")
                )
                clearPending()
            }
            return
        }
        if (!isRestore) {
            pendingStatusCallback?.invoke(PaymentCheckoutStatus.Verifying)
        }
        val requestedPlanId = restoredPlanId ?: pendingPlanId.trim()
        CoroutineScope(Dispatchers.IO).launch {
            val planId = if (requestedPlanId.isNotBlank()) {
                Result.success(requestedPlanId)
            } else {
                GooglePlayBillingConfig.getPublishedPlanIdForProductId(productId, appId)
            }.getOrNull()
            if (planId == null) {
                val error = IllegalStateException(
                    "Google Play product '$productId' is not part of this app's published billing configuration."
                )
                Log.e(TAG, error.message.orEmpty(), error)
                withContext(Dispatchers.Main) {
                    if (!isRestore) {
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(error.message.orEmpty()))
                        clearPending()
                    }
                }
                return@launch
            }
            val planConfigResult = GooglePlayBillingConfig.getPublishedPlanConfiguration(planId, appId)
            val planConfig = planConfigResult.getOrNull()
            if (planConfig == null) {
                val error = planConfigResult.exceptionOrNull()
                    ?: IllegalStateException("Google Play plan configuration is unavailable.")
                Log.e(TAG, error.message.orEmpty(), error)
                withContext(Dispatchers.Main) {
                    if (!isRestore) {
                        pendingStatusCallback?.invoke(
                            PaymentCheckoutStatus.Failed(
                                error.message ?: "Google Play plan configuration is unavailable."
                            )
                        )
                        clearPending()
                    }
                }
                return@launch
            }
            if (planConfig.productId != productId) {
                val message = "Google Play Product ID does not match the published app plan."
                Log.e(TAG, message)
                withContext(Dispatchers.Main) {
                    if (!isRestore) {
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(message))
                        clearPending()
                    }
                }
                return@launch
            }
            val result = SubscriptionPaymentVerificationService.getInstance(context)
                .verifyAndActivateSubscription(
                    PaymentVerificationRequest(
                        userId = identity.uid,
                        planId = planId,
                        planTitle = pendingPlanTitle.takeUnless { isRestore }.orEmpty(),
                        provider = PaymentProvider.GOOGLE_PLAY,
                        providerOrderId = "",
                        providerPaymentId = "",
                        purchaseToken = purchaseToken,
                        productId = productId,
                        basePlanId = planConfig.basePlanId,
                        packageName = context.packageName,
                        amountRupees = pendingAmountRupees.takeUnless { isRestore } ?: 0,
                        durationHours = pendingDurationHours.takeUnless { isRestore } ?: 0,
                        appId = identity.appId
                    )
                )
            withContext(Dispatchers.Main) {
                when (result) {
                    is PaymentVerificationResult.Success -> {
                        if (!isRestore) {
                            pendingPaymentSuccess?.invoke()
                            pendingStatusCallback?.invoke(
                                PaymentCheckoutStatus.Success(
                                    result.transactionId,
                                    "Google Play purchase verified."
                                )
                            )
                            clearPending()
                        }
                    }
                    is PaymentVerificationResult.Pending -> {
                        if (!isRestore) {
                            pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(result.userMessage))
                            clearPending()
                        }
                    }
                    is PaymentVerificationResult.Verifying -> {
                        if (!isRestore) {
                            pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(result.userMessage))
                            clearPending()
                        }
                    }
                    is PaymentVerificationResult.Duplicate -> {
                        if (!isRestore) {
                            pendingStatusCallback?.invoke(
                                PaymentCheckoutStatus.Duplicate(result.userMessage)
                            )
                            pendingPaymentSuccess?.invoke()
                            clearPending()
                        }
                    }
                    is PaymentVerificationResult.Failed -> {
                        if (!isRestore) {
                            pendingStatusCallback?.invoke(
                                PaymentCheckoutStatus.Failed(result.userMessage)
                            )
                            clearPending()
                        }
                    }
                }
            }
        }
    }

    fun restoreGooglePlayPurchases(context: Context) {
        if (!isBillingClientReady) {
            initializePlayBilling(context) { ready ->
                if (ready) restoreGooglePlayPurchases(context)
            }
            return
        }
        val appId = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient?.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "Google Play purchase restoration failed: ${billingResult.debugMessage}")
                return@queryPurchasesAsync
            }
            purchases.forEach { purchase ->
                val productId = purchase.products.firstOrNull()?.trim().orEmpty()
                CoroutineScope(Dispatchers.IO).launch {
                    val planIdResult =
                        GooglePlayBillingConfig.getPublishedPlanIdForProductId(productId, appId)
                    val planId = planIdResult.getOrNull()
                    if (planId == null) {
                        val error = planIdResult.exceptionOrNull()
                        Log.w(TAG, error?.message ?: "Skipping unmapped Play product ID.", error)
                        return@launch
                    }
                    val planResult =
                        GooglePlayBillingConfig.getPublishedPlanConfiguration(planId, appId)
                    val planConfig = planResult.getOrNull()
                    if (planConfig == null) {
                        val error = planResult.exceptionOrNull()
                        Log.w(TAG, error?.message ?: "Skipping Play purchase with incomplete plan config.", error)
                        return@launch
                    }
                    if (planConfig.productId != productId) {
                        Log.w(TAG, "Skipping Play purchase with a product ID outside the app-scoped plan mapping.")
                        return@launch
                    }
                    withContext(Dispatchers.Main) {
                        verifyPlayPurchase(
                            context = context,
                            purchase = purchase,
                            isRestore = true,
                            restoredAppId = appId,
                            restoredPlanId = planId
                        )
                    }
                }
            }
        }
    }

    fun queryPlayPlanPrices(
        context: Context,
        appId: String,
        expectations: Map<String, GooglePlayPriceExpectation>,
        onComplete: (Map<String, GooglePlayPlanPriceQuote?>) -> Unit
    ) {
        if (expectations.isEmpty()) {
            onComplete(emptyMap())
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val configurationsResult =
                GooglePlayBillingConfig.getPublishedPlanConfigurations(appId)
            val configurations = configurationsResult.getOrElse {
                Log.e(TAG, "Unable to load Google Play plan pricing configuration.", it)
                withContext(Dispatchers.Main) {
                    onComplete(expectations.keys.associateWith { null })
                }
                return@launch
            }
            val planConfigurations = expectations.keys.mapNotNull { planId ->
                configurations[planId]?.let { planId to it }
            }.toMap()
            val productDetailsPlans = planConfigurations.values.distinctBy { it.productId }
            if (productDetailsPlans.isEmpty()) {
                Log.w(TAG, "No published Google Play plans are available for price lookup.")
                withContext(Dispatchers.Main) {
                    onComplete(expectations.keys.associateWith { null })
                }
                return@launch
            }
            Log.d(
                TAG,
                "Querying subscription ProductDetails for ${context.packageName}: " +
                    productDetailsPlans.joinToString { "${it.productId}/${it.basePlanId}" }
            )

            withContext(Dispatchers.Main) {
                initializePlayBilling(context) { ready ->
                    val client = billingClient
                    if (!ready || client == null) {
                        Log.w(TAG, "Google Play Billing is unavailable for plan price lookup.")
                        onComplete(expectations.keys.associateWith { null })
                        return@initializePlayBilling
                    }
                    queryPlayProductDetailsForPrices(
                        context = context,
                        plans = productDetailsPlans,
                        planConfigurations = planConfigurations,
                        expectations = expectations,
                        retryAttempt = 0,
                        onComplete = onComplete
                    )
                }
            }
        }
    }

    private fun queryPlayProductDetailsForPrices(
        context: Context,
        plans: List<GooglePlayPlanConfiguration>,
        planConfigurations: Map<String, GooglePlayPlanConfiguration>,
        expectations: Map<String, GooglePlayPriceExpectation>,
        retryAttempt: Int,
        onComplete: (Map<String, GooglePlayPlanPriceQuote?>) -> Unit
    ) {
        val client = billingClient
        if (client == null || !isBillingClientReady) {
            if (retryAttempt < 2) {
                CoroutineScope(Dispatchers.Main).launch {
                    delay(500L * (retryAttempt + 1))
                    initializePlayBilling(context) { ready ->
                        if (ready) {
                            queryPlayProductDetailsForPrices(
                                context,
                                plans,
                                planConfigurations,
                                expectations,
                                retryAttempt + 1,
                                onComplete
                            )
                        } else {
                            onComplete(expectations.keys.associateWith { null })
                        }
                    }
                }
            } else {
                CoroutineScope(Dispatchers.Main).launch {
                    onComplete(expectations.keys.associateWith { null })
                }
            }
            return
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                plans.map { plan ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(plan.productId)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                }
            )
            .build()
        client.queryProductDetailsAsync(params) { billingResult, productDetailsResult ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.e(
                    TAG,
                    "Google Play price lookup failed " +
                        "(${billingResult.responseCode}): ${billingResult.debugMessage}"
                )
                val retryable = billingResult.responseCode in setOf(
                    BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
                    BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
                    BillingClient.BillingResponseCode.NETWORK_ERROR
                )
                if (retryable && retryAttempt < 2) {
                    CoroutineScope(Dispatchers.Main).launch {
                        delay(500L * (retryAttempt + 1))
                        initializePlayBilling(context) { ready ->
                            if (ready) {
                                queryPlayProductDetailsForPrices(
                                    context,
                                    plans,
                                    planConfigurations,
                                    expectations,
                                    retryAttempt + 1,
                                    onComplete
                                )
                            } else {
                                onComplete(expectations.keys.associateWith { null })
                            }
                        }
                    }
                } else {
                    CoroutineScope(Dispatchers.Main).launch {
                        onComplete(expectations.keys.associateWith { null })
                    }
                }
                return@queryProductDetailsAsync
            }

            val productsById = productDetailsResult.productDetailsList
                .associateBy { it.productId }
            val missingProducts = productDetailsResult.unfetchedProductList
            if (missingProducts.isNotEmpty()) {
                Log.w(
                    TAG,
                    "Google Play did not return ProductDetails for: " +
                        missingProducts.joinToString { "${it.productId} (status ${it.statusCode})" }
                )
            }
            val quotes = expectations.mapValues { (planId, expectation) ->
                val plan = planConfigurations[planId]
                val details = plan?.let { productsById[it.productId] }
                if (plan == null || details == null) {
                    Log.w(TAG, "Google Play ProductDetails are unavailable for plan '$planId'.")
                    null
                } else {
                    val candidates = details.subscriptionOfferDetails.orEmpty()
                        .mapNotNull { offer ->
                            val phase = offer.pricingPhases.pricingPhaseList.lastOrNull()
                                ?: return@mapNotNull null
                            GooglePlayOfferPriceCandidate(
                                basePlanId = offer.basePlanId,
                                offerId = offer.offerId.orEmpty(),
                                offerToken = offer.offerToken,
                                formattedPrice = phase.formattedPrice,
                                priceAmountMicros = phase.priceAmountMicros,
                                currencyCode = phase.priceCurrencyCode
                            )
                        }
                    resolveGooglePlayPlanPrice(
                        expectedProductId = plan.productId,
                        actualProductId = details.productId,
                        expectedBasePlanId = plan.basePlanId,
                        expectedOfferId = plan.offerId,
                        expectation = expectation,
                        offers = candidates
                    ).also { quote ->
                        if (quote == null) {
                            Log.w(
                                TAG,
                                "No applicable Google Play offer for plan '$planId'. " +
                                    "Returned offers: " +
                                    details.subscriptionOfferDetails.orEmpty().joinToString {
                                        "basePlan=${it.basePlanId}, offer=${it.offerId.orEmpty()}"
                                    }
                            )
                        } else if (!quote.matchesConfiguredPrice) {
                            Log.w(
                                TAG,
                                "Google Play price differs from the configured amount for '$planId': " +
                                    "${quote.formattedPrice} (${quote.currencyCode})."
                            )
                        } else {
                            Log.d(
                                TAG,
                                "Resolved Google Play price for '$planId' (${plan.productId}/${plan.basePlanId}): " +
                                    "${quote.formattedPrice} (${quote.currencyCode})"
                            )
                        }
                    }
                }
            }
            CoroutineScope(Dispatchers.Main).launch {
                onComplete(quotes)
            }
        }
    }

    /**
     * Triggers Google Play Billing subscription checkout flow.
     */
    fun launchPlayBillingCheckout(
        context: Context,
        planId: String,
        planTitle: String,
        amountRupees: Int,
        durationHours: Long,
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId,
        onStatusChange: ((PaymentCheckoutStatus) -> Unit)? = null,
        onSuccess: () -> Unit
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            val result = GooglePlayBillingConfig.getPublishedPlanConfiguration(planId, appId)
            val planConfig = result.getOrNull()
            withContext(Dispatchers.Main) {
                if (planConfig == null) {
                    val error = result.exceptionOrNull()
                    val message = error?.message ?: "Google Play plan configuration is unavailable."
                    Log.e(TAG, message, error)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    onStatusChange?.invoke(PaymentCheckoutStatus.Failed(message))
                    return@withContext
                }
                if (amountRupees <= 0) {
                    val message = "The configured Google Play plan price is invalid."
                    onStatusChange?.invoke(PaymentCheckoutStatus.Failed(message))
                    return@withContext
                }
                pendingContext = context
                pendingPaymentSuccess = onSuccess
                pendingStatusCallback = onStatusChange
                pendingPlanId = planId
                pendingPlanTitle = planTitle
                pendingAmountRupees = amountRupees
                pendingDurationHours = durationHours
                pendingAppId = appId
                pendingPackageName = context.packageName

                initializePlayBilling(context) { ready ->
                    if (!ready) {
                        val message = "Google Play Billing is unavailable. Please try again."
                        onStatusChange?.invoke(PaymentCheckoutStatus.Failed(message))
                        clearPending()
                        return@initializePlayBilling
                    }
                    queryPlayProductDetails(
                        context = context,
                        productId = planConfig.productId,
                        basePlanId = planConfig.basePlanId,
                        offerId = planConfig.offerId,
                        expectedPriceRupees = amountRupees,
                        expectedCurrencyCode = planConfig.currency,
                        retryAttempt = 0
                    )
                }
            }
        }
    }

    private fun queryPlayProductDetails(
        context: Context,
        productId: String,
        basePlanId: String,
        offerId: String,
        expectedPriceRupees: Int,
        expectedCurrencyCode: String,
        retryAttempt: Int
    ) {
        val client = billingClient
        if (client == null || !isBillingClientReady) {
            if (retryAttempt < 3) {
                CoroutineScope(Dispatchers.Main).launch {
                    delay(500L * (retryAttempt + 1))
                    queryPlayProductDetails(
                        context,
                        productId,
                        basePlanId,
                        offerId,
                        expectedPriceRupees,
                        expectedCurrencyCode,
                        retryAttempt + 1
                    )
                }
            } else {
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed("Google Play Billing is not ready.")
                )
                clearPending()
            }
            return
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(productId)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            )
            .build()
        client.queryProductDetailsAsync(params) { billingResult, productDetailsResult ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                val transient = billingResult.responseCode in setOf(
                    BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
                    BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
                    BillingClient.BillingResponseCode.NETWORK_ERROR
                )
                if (transient && retryAttempt < 3) {
                    CoroutineScope(Dispatchers.Main).launch {
                        delay(500L * (retryAttempt + 1))
                        queryPlayProductDetails(
                            context,
                            productId,
                            basePlanId,
                            offerId,
                            expectedPriceRupees,
                            expectedCurrencyCode,
                            retryAttempt + 1
                        )
                    }
                } else {
                    Log.e(
                        TAG,
                        "Google Play checkout ProductDetails query failed " +
                            "(${billingResult.responseCode}): ${billingResult.debugMessage}"
                    )
                    pendingStatusCallback?.invoke(
                        PaymentCheckoutStatus.Failed(
                            "Google Play product lookup failed (${billingResult.responseCode}): " +
                                billingResult.debugMessage
                        )
                    )
                    clearPending()
                }
                return@queryProductDetailsAsync
            }
            val details = productDetailsResult.productDetailsList
                .firstOrNull { it.productId == productId }
            if (details == null) {
                Log.e(
                    TAG,
                    "Google Play returned no ProductDetails for '$productId' " +
                        "in package '${context.packageName}'. Unfetched: " +
                        productDetailsResult.unfetchedProductList.joinToString {
                            "${it.productId} (status ${it.statusCode})"
                        }
                )
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed("Google Play subscription product is unavailable.")
                )
                clearPending()
                return@queryProductDetailsAsync
            }
            val offer = details.subscriptionOfferDetails
                ?.filter { it.basePlanId == basePlanId }
                ?.filter { it.offerId.orEmpty() == offerId }
                ?.firstOrNull()
            if (offer == null || offer.offerToken.isBlank()) {
                Log.e(
                    TAG,
                    "No applicable Google Play offer for '$productId/$basePlanId' " +
                        "(offerId='$offerId'). Returned offers: " +
                        details.subscriptionOfferDetails.orEmpty().joinToString {
                            "basePlan=${it.basePlanId}, offer=${it.offerId.orEmpty()}"
                        }
                )
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed(
                        "Google Play base plan or offer is unavailable."
                    )
                )
                clearPending()
                return@queryProductDetailsAsync
            }
            val phase = offer.pricingPhases.pricingPhaseList.lastOrNull()
            val quote = phase?.let {
                resolveGooglePlayPlanPrice(
                    expectedProductId = productId,
                    actualProductId = details.productId,
                    expectedBasePlanId = basePlanId,
                    expectedOfferId = offerId,
                    expectation = GooglePlayPriceExpectation(
                        amountRupees = expectedPriceRupees,
                        currencyCode = expectedCurrencyCode
                    ),
                    offers = listOf(
                        GooglePlayOfferPriceCandidate(
                            basePlanId = offer.basePlanId,
                            offerId = offer.offerId.orEmpty(),
                            offerToken = offer.offerToken,
                            formattedPrice = it.formattedPrice,
                            priceAmountMicros = it.priceAmountMicros,
                            currencyCode = it.priceCurrencyCode
                        )
                    )
                )
            }
            if (quote == null || !quote.matchesConfiguredPrice) {
                Log.e(
                    TAG,
                    "Selected Google Play offer price validation failed for " +
                        "'$productId/$basePlanId': actual=${quote?.formattedPrice} " +
                        "(${quote?.currencyCode}), expected=$expectedPriceRupees $expectedCurrencyCode"
                )
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed(
                        if (quote == null) {
                            "Google Play pricing for the selected Base Plan is unavailable."
                        } else {
                            "Google Play price differs from the configured plan. Refresh pricing before checkout."
                        }
                    )
                )
                clearPending()
                return@queryProductDetailsAsync
            }
            launchPlayBillingFlow(context, details, offer.offerToken)
        }
    }

    private fun launchPlayBillingFlow(
        context: Context,
        details: ProductDetails,
        offerToken: String
    ) {
        val activity = findActivity(context)
        if (activity == null) {
            pendingStatusCallback?.invoke(
                PaymentCheckoutStatus.Failed("Google Play checkout requires an activity context.")
            )
            clearPending()
            return
        }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        val result = billingClient?.launchBillingFlow(activity, flowParams)
        if (result?.responseCode == BillingClient.BillingResponseCode.OK) {
            pendingStatusCallback?.invoke(PaymentCheckoutStatus.CheckoutLaunched)
        } else {
            val code = result?.responseCode ?: BillingClient.BillingResponseCode.ERROR
            pendingStatusCallback?.invoke(
                PaymentCheckoutStatus.Failed("Google Play checkout failed ($code).")
            )
            clearPending()
        }
    }

    private fun clearPending() {
        pendingPaymentSuccess = null
        pendingStatusCallback = null
        pendingContext = null
        pendingPlanId = ""
        pendingPlanTitle = ""
        pendingAmountRupees = 0
        pendingDurationHours = 24L
        pendingAppId = ""
        pendingPackageName = ""
    }

    private fun findActivity(context: Context): Activity? {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}
