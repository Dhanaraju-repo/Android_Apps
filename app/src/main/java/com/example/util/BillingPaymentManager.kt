package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import com.android.billingclient.api.*
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.CFSession
import com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback
import com.cashfree.pg.core.api.utils.CFErrorResponse
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutPayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutTheme
import com.example.data.SampleData
import com.example.model.*
import com.example.service.SubscriptionPaymentVerificationService
import com.razorpay.Checkout
import kotlinx.coroutines.*
import org.json.JSONObject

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
 * Handles Google Play Billing Library & Razorpay Payment integrations.
 * Connected to Merchant Account: Learning Academy (MID: T89U1OXHFIQbHa / Account ID: acc_T89U1OXHFIQbHa)
 */
object BillingPaymentManager : CFCheckoutResponseCallback {
    private const val TAG = "BillingPaymentManager"

    // Connected Merchant Credentials - Injected securely via BuildConfig
    var merchantName: String = "Learning Academy"
    var merchantId: String = "T89U1OXHFIQbHa"
    var accountId: String = "acc_T89U1OXHFIQbHa"
    val configuredLiveKeyId: String get() = com.example.BuildConfig.RAZORPAY_KEY_ID
    var razorpayKeyId: String = com.example.BuildConfig.RAZORPAY_KEY_ID
    var isLiveMode: Boolean = true
    var currency: String = "INR"

    fun getMaskedKeyId(): String {
        val key = razorpayKeyId.ifBlank { configuredLiveKeyId }
        return if (key.length > 8) {
            "${key.take(8)}••••••${key.takeLast(4)}"
        } else {
            "rzp_live_••••"
        }
    }

    // Active PaymentResultListener for screens observing callbacks
    var activePaymentResultListener: com.razorpay.PaymentResultListener? = null

    // Active Pending Callback & Verification Context
    private var pendingPaymentSuccess: (() -> Unit)? = null
    private var pendingStatusCallback: ((PaymentCheckoutStatus) -> Unit)? = null
    private var pendingContext: Context? = null
    private var pendingPlanId: String = "12_months"
    private var pendingPlanTitle: String = ""
    private var pendingOrderId: String = ""
    private var pendingAmountRupees: Int = 0
    private var pendingPaymentMode: String = "Razorpay Gateway"
    private var pendingDurationHours: Long = 24L
    private var pendingAppId: String = ""
    private var pendingProductId: String = ""
    private var pendingBasePlanId: String = ""
    private var pendingPackageName: String = ""

    private const val PREFS_NAME = "razorpay_gateway_prefs"

    /**
     * Load saved merchant settings from SharedPreferences.
     * Always ensures the build-configured live key ID is preserved.
     */
    fun loadMerchantConfig(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        merchantName = prefs.getString("merchant_name", merchantName) ?: merchantName
        merchantId = prefs.getString("merchant_id", merchantId) ?: merchantId
        accountId = prefs.getString("account_id", accountId) ?: accountId
        // Always enforce BuildConfig live key ID to prevent tampering or corruption from local storage
        razorpayKeyId = configuredLiveKeyId
        isLiveMode = true
    }

    /**
     * Update merchant settings dynamically from Admin settings and persist to SharedPreferences.
     * Note: Razorpay Live Key ID is locked to BuildConfig and cannot be overwritten via UI.
     */
    fun updateMerchantConfig(
        name: String = merchantName,
        mid: String = merchantId,
        accId: String = accountId,
        keyId: String = configuredLiveKeyId,
        live: Boolean = true,
        context: Context? = null
    ) {
        merchantName = name.trim()
        merchantId = mid.trim()
        accountId = accId.trim()
        razorpayKeyId = configuredLiveKeyId
        isLiveMode = true

        val ctx = context ?: pendingContext
        ctx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putString("merchant_name", merchantName)
            putString("merchant_id", merchantId)
            putString("account_id", accountId)
            putString("razorpay_key_id", configuredLiveKeyId)
            putBoolean("is_live_mode", true)
            apply()
        }
    }

    // Google Play Subscription Product IDs mapped to app tenant plans
    fun getPlayStoreProductId(
        planId: String,
        appId: String = TenantAuthManager.resolveActiveTenantBinding().internalAppTenantId
    ): String {
        val cleanAppId = appId.replace("-", "_")
        return when (planId) {
            "1_month" -> "${cleanAppId}_sub_1month"
            "3_months" -> "${cleanAppId}_sub_3months"
            "6_months" -> "${cleanAppId}_sub_6months"
            "12_months" -> "${cleanAppId}_sub_12months"
            "1_day_pass" -> "${cleanAppId}_pass_1day"
            else -> "${cleanAppId}_sub_custom"
        }
    }

    fun getPlanIdForPlayStoreProductId(
        productId: String,
        appId: String = TenantAuthManager.resolveActiveTenantBinding().internalAppTenantId
    ): String {
        val cleanAppId = appId.replace("-", "_")
        val suffixes = listOf(
            "_sub_1month" to "1_month",
            "_sub_3months" to "3_months",
            "_sub_6months" to "6_months",
            "_sub_12months" to "12_months",
            "_pass_1day" to "1_day_pass"
        )
        return suffixes.firstOrNull { (suffix, _) ->
            productId == "$cleanAppId$suffix"
        }?.second.orEmpty()
    }

    private var billingClient: BillingClient? = null
    var isBillingClientReady: Boolean = false
        private set
    private var reconnectJob: Job? = null
    private var reconnectAttempts: Int = 0

    /**
     * Initializes Google Play BillingClient connection and preloads Razorpay.
     */
    fun initializePlayBilling(context: Context, onReady: (Boolean) -> Unit = {}) {
        loadMerchantConfig(context)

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
            if (billingClient == null) {
                val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
                    if (
                        billingResult.responseCode == BillingClient.BillingResponseCode.OK &&
                        purchases != null
                    ) {
                        purchases.forEach { handlePurchaseSuccess(context, it) }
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
                billingClient = BillingClient.newBuilder(context)
                    .setListener(purchasesUpdatedListener)
                    .enablePendingPurchases(
                        PendingPurchasesParams.newBuilder()
                            .enableOneTimeProducts()
                            .build()
                    )
                    .build()
            }

            billingClient?.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        isBillingClientReady = true
                        reconnectAttempts = 0
                        Log.d(TAG, "Google Play BillingClient setup successfully connected")
                        onReady(true)
                        restoreGooglePlayPurchases(context)
                    } else {
                        isBillingClientReady = false
                        Log.w(TAG, "Google Play Billing setup failed code: ${billingResult.responseCode}")
                        onReady(false)
                        scheduleReconnect(context)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    isBillingClientReady = false
                    Log.w(TAG, "Google Play Billing service disconnected")
                    scheduleReconnect(context)
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "Exception initializing Play Billing", e)
            isBillingClientReady = false
            onReady(false)
            scheduleReconnect(context)
        }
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
                clearPending()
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
        isRestore: Boolean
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
        val appId = pendingAppId.ifBlank {
            TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
        }
        val planId = pendingPlanId.takeIf { it.isNotBlank() }
            ?: getPlanIdForPlayStoreProductId(productId, appId)
        val basePlanId = pendingBasePlanId.takeIf { it.isNotBlank() }
            ?: GooglePlayBillingConfig.getBasePlanId(planId, appId)
        if (planId.isBlank() || basePlanId.isBlank()) {
            Log.e(TAG, "Google Play plan/base-plan configuration is missing")
            if (!isRestore) {
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed(
                        "Google Play plan configuration is incomplete. Please contact support."
                    )
                )
                clearPending()
            }
            return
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
        CoroutineScope(Dispatchers.IO).launch {
            val result = SubscriptionPaymentVerificationService.getInstance(context)
                .verifyAndActivateSubscription(
                    PaymentVerificationRequest(
                        userId = identity.uid,
                        planId = planId,
                        planTitle = pendingPlanTitle,
                        provider = PaymentProvider.GOOGLE_PLAY,
                        providerOrderId = "",
                        providerPaymentId = "",
                        purchaseToken = purchaseToken,
                        productId = productId,
                        basePlanId = basePlanId,
                        packageName = context.packageName,
                        amountRupees = pendingAmountRupees,
                        durationHours = pendingDurationHours,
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
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(result.userMessage))
                        clearPending()
                    }
                    is PaymentVerificationResult.Verifying -> {
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(result.userMessage))
                        clearPending()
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
                val planId = getPlanIdForPlayStoreProductId(productId, appId)
                val basePlanId = GooglePlayBillingConfig.getBasePlanId(planId, appId)
                if (planId.isBlank() || basePlanId.isBlank()) {
                    Log.w(TAG, "Skipping Play purchase without configured plan/base plan")
                    return@forEach
                }
                pendingAppId = appId
                pendingPlanId = planId
                pendingBasePlanId = basePlanId
                pendingProductId = productId
                pendingPackageName = context.packageName
                pendingContext = context
                verifyPlayPurchase(context, purchase, true)
            }
        }
    }

    /**
     * Triggers Google Play Billing subscription checkout flow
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
        val productId = getPlayStoreProductId(planId, appId)
        val basePlanId = GooglePlayBillingConfig.getBasePlanId(planId, appId)
        if (planId.isBlank() || basePlanId.isBlank()) {
            val message = "Google Play base-plan configuration is missing for this plan."
            Log.e(TAG, "$message ($productId)")
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onStatusChange?.invoke(PaymentCheckoutStatus.Failed(message))
            return
        }
        pendingContext = context
        pendingPaymentSuccess = onSuccess
        pendingStatusCallback = onStatusChange
        pendingPlanId = planId
        pendingPlanTitle = planTitle
        pendingAmountRupees = amountRupees
        pendingDurationHours = durationHours
        pendingAppId = appId
        pendingProductId = productId
        pendingBasePlanId = basePlanId
        pendingPackageName = context.packageName
        pendingPaymentMode = "Google Play Billing"

        initializePlayBilling(context) { ready ->
            if (!ready) {
                val message = "Google Play Billing is unavailable. Please try again."
                onStatusChange?.invoke(PaymentCheckoutStatus.Failed(message))
                clearPending()
                return@initializePlayBilling
            }
            queryPlayProductDetails(context, productId, basePlanId, retryAttempt = 0)
        }
    }

    private fun queryPlayProductDetails(
        context: Context,
        productId: String,
        basePlanId: String,
        retryAttempt: Int
    ) {
        val client = billingClient
        if (client == null || !isBillingClientReady) {
            if (retryAttempt < 3) {
                CoroutineScope(Dispatchers.Main).launch {
                    delay(500L * (retryAttempt + 1))
                    queryPlayProductDetails(context, productId, basePlanId, retryAttempt + 1)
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
                    BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE
                )
                if (transient && retryAttempt < 3) {
                    CoroutineScope(Dispatchers.Main).launch {
                        delay(500L * (retryAttempt + 1))
                        queryPlayProductDetails(context, productId, basePlanId, retryAttempt + 1)
                    }
                } else {
                    pendingStatusCallback?.invoke(
                        PaymentCheckoutStatus.Failed(
                            "Google Play product lookup failed (${billingResult.responseCode})."
                        )
                    )
                    clearPending()
                }
                return@queryProductDetailsAsync
            }
            val details = productDetailsResult.productDetailsList
                .firstOrNull { it.productId == productId }
            if (details == null) {
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed("Google Play subscription product is unavailable.")
                )
                clearPending()
                return@queryProductDetailsAsync
            }
            val offer = details.subscriptionOfferDetails
                ?.filter { it.basePlanId == basePlanId }
                ?.sortedWith(
                    compareByDescending<com.android.billingclient.api.ProductDetails.SubscriptionOfferDetails> {
                        it.offerId == null
                    }
                )
                ?.firstOrNull()
            if (offer == null || offer.offerToken.isBlank()) {
                pendingStatusCallback?.invoke(
                    PaymentCheckoutStatus.Failed(
                        "Google Play base plan or offer is unavailable."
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

    /**
     * Triggers Cashfree Payments Drop Checkout flow.
     */
    fun launchCashfreeCheckout(
        context: Context,
        planTitle: String,
        amountRupees: Int,
        durationHours: Long,
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId,
        planId: String = "12_months",
        onStatusChange: ((PaymentCheckoutStatus) -> Unit)? = null,
        onSuccess: () -> Unit
    ) {
        if (planId.isBlank() || amountRupees <= 0) {
            val msg = "Invalid subscription plan or amount. Please select a valid plan."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
            return
        }
        val identity = TenantAuthManager.currentAccountIdentity(appId, context)
        if (identity == null) {
            val msg = "Sign in to this app before purchasing a subscription."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
            return
        }
        val user = CentralIdentityAuthManager.currentUserOrNull()
            ?: FirebaseSyncManager.auth.currentUser
        val customerEmail = user?.email?.trim().orEmpty()
        val customerName = user?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: customerEmail.substringBefore("@").trim()
        val customerPhone = user?.phoneNumber?.trim().orEmpty()
        if (customerName.isBlank() || customerEmail.isBlank() || customerPhone.isBlank()) {
            val msg = "Add your name, email, and phone number to your account before paying with Cashfree."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
            return
        }
        pendingPaymentSuccess = onSuccess
        pendingStatusCallback = onStatusChange
        pendingContext = context
        pendingPlanId = planId
        pendingPlanTitle = planTitle
        pendingOrderId = ""
        pendingAmountRupees = amountRupees
        pendingDurationHours = durationHours
        pendingAppId = identity.appId
        onStatusChange?.invoke(PaymentCheckoutStatus.CreatingOrder)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val order = SubscriptionPaymentVerificationService.getInstance(context)
                    .createCashfreeOrderDetails(
                        planId = planId,
                        userId = identity.uid,
                        appId = identity.appId,
                        customerName = customerName,
                        customerEmail = customerEmail,
                        customerPhone = customerPhone
                    )
                if (
                    order.amountPaise.toLong() != amountRupees.toLong() * 100L ||
                    order.currency != currency ||
                    order.planId != planId ||
                    order.planTitle.isBlank()
                ) {
                    throw IllegalStateException("The Cashfree order does not match the selected plan.")
                }
                withContext(Dispatchers.Main) {
                    pendingOrderId = order.orderId
                    pendingPlanTitle = order.planTitle
                    pendingAmountRupees = order.amountPaise / 100
                    launchCashfreeSdk(context, order)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Cashfree order creation failed.", e)
                withContext(Dispatchers.Main) {
                    val msg = "Cashfree payment setup failed. No subscription was activated."
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(msg))
                    clearPending()
                }
            }
        }
    }

    private fun launchCashfreeSdk(context: Context, order: com.example.service.CashfreeOrderDetails) {
        val activity = findActivity(context)
        if (activity == null) {
            val msg = "Cashfree checkout requires an activity context."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(msg))
            clearPending()
            return
        }
        try {
            CFPaymentGatewayService.initialize(context.applicationContext)
            val environment = when (order.environment) {
                "SANDBOX" -> CFSession.Environment.SANDBOX
                "PRODUCTION" -> CFSession.Environment.PRODUCTION
                else -> throw IllegalStateException("Unsupported Cashfree environment.")
            }
            val session = CFSession.CFSessionBuilder()
                .setEnvironment(environment)
                .setPaymentSessionID(order.paymentSessionId)
                .setOrderId(order.orderId)
                .build()
            val theme = CFWebCheckoutTheme.CFWebCheckoutThemeBuilder()
                .setNavigationBarBackgroundColor("#263238")
                .setNavigationBarTextColor("#FFFFFF")
                .build()
            val payment = CFWebCheckoutPayment.CFWebCheckoutPaymentBuilder()
                .setSession(session)
                .setCFWebCheckoutUITheme(theme)
                .build()
            CFPaymentGatewayService.getInstance().apply {
                setCheckoutCallback(this@BillingPaymentManager)
                doPayment(activity, payment)
            }
            pendingStatusCallback?.invoke(PaymentCheckoutStatus.CheckoutLaunched)
        } catch (e: Exception) {
            Log.e(TAG, "Cashfree SDK setup failed.", e)
            val msg = "Cashfree checkout could not be opened. No subscription was activated."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(msg))
            clearPending()
        }
    }

    private var lastOrderTimestampMs: Long = 0L
    private var lastOrderKey: String = ""

    /**
     * Triggers official Razorpay Standard Checkout flow displaying Credit Card, Debit Card,
     * Net Banking, UPI, and Wallets in the original Razorpay Checkout interface.
     * Never automatically redirects to external UPI applications on launch.
     */
    fun launchRazorpayCheckout(
        context: Context,
        planTitle: String,
        amountRupees: Int,
        paymentMode: String = "all",
        upiId: String = "",
        durationHours: Long,
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId,
        planId: String = "12_months",
        razorpayOrderId: String? = null,
        serverKeyId: String? = null,
        onStatusChange: ((PaymentCheckoutStatus) -> Unit)? = null,
        onSuccess: () -> Unit
    ) {
        loadMerchantConfig(context)
        if (planId.isBlank() || amountRupees <= 0) {
            val msg = "Invalid subscription plan or amount. Please select a valid plan."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
            return
        }
        val now = System.currentTimeMillis()
        val currentOrderKey = "${appId}_${planId}_${amountRupees}"
        if (razorpayOrderId.isNullOrBlank()) {
            if (currentOrderKey == lastOrderKey && (now - lastOrderTimestampMs) < 2500L) {
                Log.w(TAG, "Duplicate order prevented for $currentOrderKey")
                onStatusChange?.invoke(
                    PaymentCheckoutStatus.Duplicate("A payment request for this plan is already being created. Please wait.")
                )
                return
            }
            lastOrderKey = currentOrderKey
            lastOrderTimestampMs = now
            val identity = TenantAuthManager.currentAccountIdentity(appId, context)
            if (identity == null) {
                val msg = "Sign in to this app before purchasing a subscription."
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
                return
            }
            onStatusChange?.invoke(PaymentCheckoutStatus.CreatingOrder)
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val order = SubscriptionPaymentVerificationService.getInstance(context)
                        .createRazorpayOrderDetails(
                            planId = planId,
                            amountRupees = amountRupees,
                            userId = identity.uid,
                            appId = identity.appId,
                            planTitle = planTitle
                        )
                    withContext(Dispatchers.Main) {
                        launchRazorpayCheckout(
                            context = context,
                            planTitle = order.planTitle,
                            amountRupees = order.amountRupees,
                            paymentMode = paymentMode,
                            upiId = upiId,
                            durationHours = durationHours,
                            appId = identity.appId,
                            planId = order.planId,
                            razorpayOrderId = order.orderId,
                            serverKeyId = order.keyId,
                            onStatusChange = onStatusChange,
                            onSuccess = onSuccess
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Cloud order creation failed: ${e.message}")
                    lastOrderKey = ""
                    withContext(Dispatchers.Main) {
                        val msg = "Unable to create a payment order. Please try again."
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
                    }
                }
            }
            return
        }

        Log.d(TAG, "Initiating Razorpay Checkout for Merchant: $merchantName ($merchantId) for ₹$amountRupees")

        val activity = findActivity(context)

        pendingContext = context
        pendingPaymentSuccess = onSuccess
        pendingStatusCallback = onStatusChange
        pendingPlanTitle = planTitle
        pendingPlanId = planId
        pendingAmountRupees = amountRupees
        pendingPaymentMode = "Razorpay Checkout"
        pendingDurationHours = durationHours
        pendingAppId = appId

        // Track unique order reference for verification ledger
        pendingOrderId = razorpayOrderId

        if (activity != null) {
            try {
                val resolvedKeyId = serverKeyId?.trim()?.takeIf { it.isNotBlank() }
                    ?: razorpayKeyId.trim()
                if (resolvedKeyId.isBlank()) {
                    val msg = "Razorpay Key ID is not configured. Please contact support."
                    Log.e(TAG, "Cannot launch Razorpay Checkout: RAZORPAY_KEY_ID is empty.")
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
                    return
                }
                val checkout = Checkout()
                checkout.setKeyID(resolvedKeyId)

                val options = JSONObject().apply {
                    put("name", merchantName)
                    put("description", "Subscription: $planTitle")
                    put("image", "https://img.icons8.com/color/512/education.png")
                    put("theme.color", "#1E3E62")
                    put("currency", currency)
                    put("amount", amountRupees * 100) // Amount in paise
                    put("order_id", razorpayOrderId)

                    val prefill = JSONObject().apply {
                        val user = SampleData.sampleUserProfile
                        if (user.email.isNotBlank()) put("email", user.email)
                        val contact = user.phone.trim().removePrefix("+91").replace(" ", "")
                        if (contact.isNotBlank()) put("contact", contact)
                        // Never pre-set method = "upi" so Razorpay never auto-redirects to UPI apps;
                        // always open the full Razorpay Standard Checkout screen showing all methods.
                    }
                    put("prefill", prefill)

                    // Ensure standard Razorpay payment methods are displayed in Checkout
                    val methodObj = JSONObject().apply {
                        put("card", true)
                        put("netbanking", true)
                        put("upi", true)
                        put("wallet", true)
                    }
                    put("method", methodObj)

                    val retryObj = JSONObject().apply {
                        put("enabled", true)
                        put("max_count", 3)
                    }
                    put("retry", retryObj)
                }

                checkout.open(activity, options)
                onStatusChange?.invoke(PaymentCheckoutStatus.CheckoutLaunched)
                return
            } catch (e: Throwable) {
                Log.e(TAG, "Exception opening Razorpay Checkout UI: ${e.message}", e)
                val msg = "Unable to open Razorpay Checkout: ${e.localizedMessage ?: "Check connection"}"
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
                clearPending()
                return
            }
        } else {
            val msg = "Unable to launch Razorpay Checkout: Activity context unavailable."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onStatusChange?.invoke(PaymentCheckoutStatus.Failed(msg))
            clearPending()
        }
    }

    /**
     * Called when Razorpay completes successfully via Activity callback.
     * Enforces server-side signature and transaction verification before granting entitlement.
     */
    fun onRazorpaySuccess(
        paymentId: String,
        orderId: String? = null,
        signature: String? = null
    ) {
        val listener = activePaymentResultListener
        val ctx = pendingContext ?: return
        val txnId = paymentId.trim()
        val resolvedOrderId = orderId?.takeIf { it.isNotBlank() } ?: pendingOrderId
        val resolvedSignature = signature?.takeIf { it.isNotBlank() }
        val identity = TenantAuthManager.currentAccountIdentity(pendingAppId, ctx)
        if (txnId.isBlank() || resolvedOrderId.isBlank() || resolvedSignature.isNullOrBlank() ||
            identity == null || identity.appId != pendingAppId
        ) {
            Log.e(TAG, "Razorpay callback is incomplete or does not match the active tenant account.")
            val msg = "Payment could not be securely verified. No subscription was activated."
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            listener?.onPaymentError(0, "Payment verification data or account scope is missing.")
            pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(msg))
            clearPending()
            return
        }
        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Verifying)
        val verificationService = SubscriptionPaymentVerificationService.getInstance(ctx)

        val req = PaymentVerificationRequest(
            userId = identity.uid,
            planId = pendingPlanId,
            planTitle = pendingPlanTitle,
            provider = PaymentProvider.RAZORPAY,
            providerOrderId = resolvedOrderId,
            providerPaymentId = txnId,
            providerSignature = resolvedSignature,
            amountRupees = pendingAmountRupees,
            durationHours = pendingDurationHours,
            appId = pendingAppId
        )

        CoroutineScope(Dispatchers.IO).launch {
            val result = verificationService.verifyAndActivateSubscription(req)
            withContext(Dispatchers.Main) {
                when (result) {
                    is PaymentVerificationResult.Success -> {
                        listener?.onPaymentSuccess(txnId)
                        val msg = "Payment Verified! Plan: $pendingPlanTitle (Txn: $txnId)"
                        Toast.makeText(
                            ctx,
                            "🎉 Payment Verified!\nPlan: ${pendingPlanTitle}\nTxn: $txnId",
                            Toast.LENGTH_LONG
                        ).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Success(txnId, msg))
                        pendingPaymentSuccess?.invoke()
                        clearPending()
                    }
                    is PaymentVerificationResult.Pending -> {
                        Toast.makeText(ctx, result.userMessage, Toast.LENGTH_LONG).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(result.userMessage))
                        clearPending()
                    }
                    is PaymentVerificationResult.Verifying -> {
                        Toast.makeText(ctx, result.userMessage, Toast.LENGTH_LONG).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(result.userMessage))
                        clearPending()
                    }
                    is PaymentVerificationResult.Failed -> {
                        listener?.onPaymentError(0, result.userMessage)
                        Toast.makeText(ctx, result.userMessage, Toast.LENGTH_LONG).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(result.userMessage))
                        clearPending()
                    }
                    is PaymentVerificationResult.Duplicate -> {
                        Toast.makeText(ctx, result.userMessage, Toast.LENGTH_SHORT).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Duplicate(result.userMessage))
                        pendingPaymentSuccess?.invoke()
                        clearPending()
                    }
                }
            }
        }
    }

    override fun onPaymentVerify(orderId: String) {
        val ctx = pendingContext ?: return
        if (orderId.isBlank() || orderId != pendingOrderId) {
            Log.e(TAG, "Cashfree callback order does not match the active checkout.")
            return
        }
        val identity = TenantAuthManager.currentAccountIdentity(pendingAppId, ctx)
        if (identity == null || identity.appId != pendingAppId) {
            val msg = "Payment could not be securely verified. No subscription was activated."
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(msg))
            clearPending()
            return
        }
        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Verifying)
        val req = PaymentVerificationRequest(
            userId = identity.uid,
            planId = pendingPlanId,
            planTitle = pendingPlanTitle,
            provider = PaymentProvider.CASHFREE,
            providerOrderId = orderId,
            providerPaymentId = "",
            providerSignature = null,
            amountRupees = pendingAmountRupees,
            durationHours = pendingDurationHours,
            appId = identity.appId
        )
        CoroutineScope(Dispatchers.IO).launch {
            val result = SubscriptionPaymentVerificationService.getInstance(ctx)
                .verifyAndActivateSubscription(req)
            withContext(Dispatchers.Main) {
                when (result) {
                    is PaymentVerificationResult.Success -> {
                        val msg = "Payment Verified! Plan: ${result.planTitle} (Txn: ${result.transactionId})"
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        pendingStatusCallback?.invoke(
                            PaymentCheckoutStatus.Success(result.transactionId, msg)
                        )
                        pendingPaymentSuccess?.invoke()
                        clearPending()
                    }
                    is PaymentVerificationResult.Pending -> {
                        val msg = result.userMessage
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(msg))
                        clearPending()
                    }
                    is PaymentVerificationResult.Verifying -> {
                        val msg = result.userMessage
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Pending(msg))
                        clearPending()
                    }
                    is PaymentVerificationResult.Failed -> {
                        Toast.makeText(ctx, result.userMessage, Toast.LENGTH_LONG).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Failed(result.userMessage))
                        clearPending()
                    }
                    is PaymentVerificationResult.Duplicate -> {
                        Toast.makeText(ctx, result.userMessage, Toast.LENGTH_SHORT).show()
                        pendingStatusCallback?.invoke(PaymentCheckoutStatus.Duplicate(result.userMessage))
                        pendingPaymentSuccess?.invoke()
                        clearPending()
                    }
                }
            }
        }
    }

    override fun onPaymentFailure(error: CFErrorResponse, orderId: String) {
        if (orderId.isBlank() || orderId != pendingOrderId) {
            Log.e(TAG, "Cashfree failure callback order does not match the active checkout.")
            return
        }
        val ctx = pendingContext ?: return
        val msg = error.message?.takeIf { it.isNotBlank() }
            ?: "Cashfree checkout did not complete."
        val isCancelled = error.code?.contains("cancel", ignoreCase = true) == true ||
            error.status?.contains("cancel", ignoreCase = true) == true
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        pendingStatusCallback?.invoke(
            if (isCancelled) PaymentCheckoutStatus.Cancelled(msg)
            else PaymentCheckoutStatus.Failed(msg)
        )
        clearPending()
    }

    /**
     * Called when Razorpay fails or is canceled by user
     */
    fun onRazorpayError(code: Int, response: String?) {
        val listener = activePaymentResultListener
        listener?.onPaymentError(code, response)

        val ctx = pendingContext
        Log.e(TAG, "Razorpay Payment Failed code: $code, response: $response")
        val isCancelled = code == Checkout.PAYMENT_CANCELED ||
            response?.contains("cancel", ignoreCase = true) == true
        val failedTxnId = pendingOrderId.ifBlank { "pay_failed_${System.currentTimeMillis().toString().takeLast(8)}" }
        val user = SampleData.userProfileState.value
        if (pendingPlanTitle.isNotBlank() && pendingAmountRupees > 0) {
            SampleData.transactionsState.add(
                0,
                com.example.model.TransactionModel(
                    id = failedTxnId,
                    userId = user.email.ifBlank { "candidate@gmail.com" },
                    userName = user.name.ifBlank { "Aspirant Candidate" },
                    planId = pendingPlanId.ifBlank { "12_months" },
                    planName = pendingPlanTitle,
                    amount = pendingAmountRupees.toDouble(),
                    discountAmount = 0.0,
                    paymentMethod = com.example.model.PaymentMethod.UPI,
                    status = com.example.model.PaymentStatus.FAILED,
                    timestamp = System.currentTimeMillis(),
                    appId = pendingAppId.ifBlank { SampleData.currentActiveAppId.value }
                )
            )
        }
        val userMessage = if (isCancelled) {
            "Payment was cancelled. No subscription has been activated."
        } else {
            "Payment was unsuccessful. No Premium subscription has been activated."
        }
        if (ctx != null) {
            Toast.makeText(ctx, userMessage, Toast.LENGTH_LONG).show()
        }
        pendingStatusCallback?.invoke(
            if (isCancelled) PaymentCheckoutStatus.Cancelled(userMessage)
            else PaymentCheckoutStatus.Failed(userMessage)
        )
        clearPending()
    }

    private fun clearPending() {
        pendingPaymentSuccess = null
        pendingStatusCallback = null
        pendingContext = null
        pendingPlanId = "12_months"
        pendingPlanTitle = ""
        pendingOrderId = ""
        pendingAmountRupees = 0
        pendingDurationHours = 24L
        pendingAppId = ""
        pendingProductId = ""
        pendingBasePlanId = ""
        pendingPackageName = ""
        pendingPaymentMode = "Razorpay Gateway"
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
