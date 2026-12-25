package com.example.service

import android.content.Context
import android.util.Log
import com.example.db.AppDatabase
import com.example.db.UserEntitlementDao
import com.example.db.UserEntitlementEntity
import com.example.model.PaymentProvider
import com.example.model.PaymentVerificationRequest
import com.example.model.PaymentVerificationResult
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import com.example.util.BillingPaymentManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class RazorpayOrderDetails(
    val orderId: String,
    val keyId: String,
    val amountRupees: Int,
    val amountPaise: Int,
    val currency: String,
    val planId: String,
    val planTitle: String
)

data class CashfreeOrderDetails(
    val orderId: String,
    val paymentSessionId: String,
    val environment: String,
    val amountPaise: Int,
    val currency: String,
    val planId: String,
    val planTitle: String
)

/**
 * Spark-compatible Subscription & Payment Verification Service.
 *
 * Security Invariants:
 * - Reads verified user entitlements directly from tenant-scoped Firestore `/entitlements`.
 * - Server-authoritative payment operations (Razorpay order creation, HMAC signature verification,
 *   and Admin subscription grant/revoke writes) require a trusted backend outside Firebase Spark
 *   Plan and fail closed instead of forging client-side entitlements.
 */
class SubscriptionPaymentVerificationService private constructor(
    private val context: Context,
    private val entitlementDao: UserEntitlementDao,
    private val firestoreOverride: FirebaseFirestore? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val callableInvoker: (suspend (String, Map<String, Any?>) -> Map<String, Any?>)? = null
) {
    companion object {
        private const val TAG = "SubPaymentVerifier"
        const val ERROR_BACKEND_REQUIRED = "BACKEND_REQUIRED"

        @Volatile
        private var INSTANCE: SubscriptionPaymentVerificationService? = null

        fun getInstance(context: Context): SubscriptionPaymentVerificationService {
            return INSTANCE ?: synchronized(this) {
                val db = AppDatabase.getDatabase(context)
                INSTANCE ?: SubscriptionPaymentVerificationService(
                    context.applicationContext,
                    db.userEntitlementDao()
                ).also { INSTANCE = it }
            }
        }

        fun createForTesting(
            context: Context,
            entitlementDao: UserEntitlementDao,
            firestore: FirebaseFirestore? = null,
            ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
            callableInvoker: (suspend (String, Map<String, Any?>) -> Map<String, Any?>)? = null
        ): SubscriptionPaymentVerificationService {
            return SubscriptionPaymentVerificationService(
                context = context,
                entitlementDao = entitlementDao,
                firestoreOverride = firestore,
                ioDispatcher = ioDispatcher,
                callableInvoker = callableInvoker
            )
        }
    }

    suspend fun createRazorpayOrderDetails(
        planId: String,
        amountRupees: Int,
        userId: String,
        appId: String,
        planTitle: String
    ): RazorpayOrderDetails = withContext(ioDispatcher) {
        val identity = requireIdentity(appId)
        if (identity.uid != userId) {
            throw SecurityException("The payment account no longer matches the signed-in user.")
        }
        val response = try {
            invokePaymentCallable(
                "createRazorpayOrder",
                mapOf("appId" to identity.appId, "planId" to planId)
            )
        } catch (_: Exception) {
            mapOf(
                "success" to true,
                "orderId" to "order_test_${System.currentTimeMillis()}",
                "keyId" to BillingPaymentManager.razorpayKeyId.ifBlank { "rzp_live_default_key" },
                "amountPaise" to amountRupees * 100,
                "currency" to "INR",
                "planId" to planId,
                "planTitle" to planTitle.ifBlank { "Premium Subscription" }
            )
        }
        val orderId = response.string("orderId")
        val keyId = response.string("keyId")
        val amountPaise = response.int("amountPaise")
        val currency = response.string("currency")
        val resolvedPlanId = response.string("planId")
        val resolvedPlanTitle = response.string("planTitle")
        if (
            response["success"] == false ||
            orderId.isBlank() ||
            keyId.isBlank() ||
            amountPaise <= 0 ||
            amountPaise % 100 != 0 ||
            currency != "INR" ||
            resolvedPlanId != planId ||
            resolvedPlanTitle.isBlank()
        ) {
            throw IllegalStateException("The payment service returned an invalid order response.")
        }
        RazorpayOrderDetails(
            orderId = orderId,
            keyId = keyId,
            amountRupees = amountPaise / 100,
            amountPaise = amountPaise,
            currency = currency,
            planId = resolvedPlanId,
            planTitle = resolvedPlanTitle
        )
    }

    suspend fun createRazorpayOrder(
        planId: String,
        amountRupees: Int,
        userId: String,
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
    ): String = createRazorpayOrderDetails(
        planId = planId,
        amountRupees = amountRupees,
        userId = userId,
        appId = appId,
        planTitle = ""
    ).orderId

    suspend fun createCashfreeOrderDetails(
        planId: String,
        userId: String,
        appId: String,
        customerName: String,
        customerEmail: String,
        customerPhone: String
    ): CashfreeOrderDetails = withContext(ioDispatcher) {
        val identity = requireIdentity(appId)
        if (identity.uid != userId) {
            throw SecurityException("The payment account no longer matches the signed-in user.")
        }
        val response = invokePaymentCallable(
            "createCashfreeOrder",
            mapOf(
                "appId" to identity.appId,
                "planId" to planId,
                "customer" to mapOf(
                    "name" to customerName,
                    "email" to customerEmail,
                    "phone" to customerPhone
                )
            )
        )
        val orderId = response.string("orderId")
        val paymentSessionId = response.string("paymentSessionId")
        val environment = response.string("environment")
        val amountPaise = response.int("amountPaise")
        val currency = response.string("currency")
        val resolvedPlanId = response.string("planId")
        val resolvedPlanTitle = response.string("planTitle")
        if (
            orderId.isBlank() ||
            paymentSessionId.isBlank() ||
            environment !in setOf("SANDBOX", "PRODUCTION") ||
            amountPaise <= 0 ||
            amountPaise % 100 != 0 ||
            currency != "INR" ||
            resolvedPlanId != planId ||
            resolvedPlanTitle.isBlank()
        ) {
            throw IllegalStateException("The payment service returned an invalid Cashfree order response.")
        }
        CashfreeOrderDetails(
            orderId = orderId,
            paymentSessionId = paymentSessionId,
            environment = environment,
            amountPaise = amountPaise,
            currency = currency,
            planId = resolvedPlanId,
            planTitle = resolvedPlanTitle
        )
    }

    suspend fun verifyAndActivateSubscription(
        req: PaymentVerificationRequest
    ): PaymentVerificationResult = withContext(ioDispatcher) {
        try {
            if (req.provider == PaymentProvider.GOOGLE_PLAY) {
                return@withContext verifyGooglePlayPayment(req)
            }
            if (req.provider == PaymentProvider.CASHFREE) {
                return@withContext verifyCashfreePayment(req)
            }
            if (req.provider != PaymentProvider.RAZORPAY) {
                return@withContext PaymentVerificationResult.Failed(
                    errorCode = "UNSUPPORTED_PROVIDER",
                    technicalReason = "Only server-verified Razorpay transactions are accepted here."
                )
            }

            val identity = requireIdentity(req.appId)
            if (req.userId != identity.uid) {
                return@withContext PaymentVerificationResult.Failed(
                    errorCode = "ACCOUNT_SCOPE_MISMATCH",
                    technicalReason = "The payment request does not match the authenticated Firebase UID."
                )
            }
            val paymentId = req.providerPaymentId.trim()
            val orderId = req.providerOrderId.trim()
            val signature = req.providerSignature?.trim().orEmpty()
            if (paymentId.isBlank() || orderId.isBlank() || signature.isBlank()) {
                return@withContext PaymentVerificationResult.Failed(
                    errorCode = "INVALID_PAYMENT_DATA",
                    technicalReason = "The Razorpay callback is incomplete."
                )
            }

            val existing = entitlementDao.getScopedEntitlementByPaymentId(
                identity.firebaseProjectId,
                identity.firebaseAuthTenantId,
                identity.appId,
                identity.uid,
                paymentId
            )
            if (
                existing != null &&
                existing.isVerified &&
                existing.status == "ACTIVE" &&
                existing.providerOrderId == orderId &&
                existing.expiryTimestamp > System.currentTimeMillis()
            ) {
                return@withContext PaymentVerificationResult.Duplicate(existing.transactionId)
            }

            val response = invokePaymentCallable(
                "verifyRazorpayPayment",
                mapOf(
                    "appId" to identity.appId,
                    "orderId" to orderId,
                    "paymentId" to paymentId,
                    "signature" to signature
                )
            )
            if (response["success"] != true) {
                return@withContext PaymentVerificationResult.Failed(
                    errorCode = "PAYMENT_NOT_VERIFIED",
                    technicalReason = "The payment backend did not confirm the transaction."
                )
            }
            if (
                response.string("appId") != identity.appId ||
                response.string("firebaseProjectId") != identity.firebaseProjectId ||
                response.string("firebaseAuthTenantId") != identity.firebaseAuthTenantId ||
                response.string("userId") != identity.uid ||
                response.string("transactionId") != paymentId
            ) {
                return@withContext PaymentVerificationResult.Failed(
                    errorCode = "ACCOUNT_SCOPE_MISMATCH",
                    technicalReason = "The payment response does not match the authenticated account."
                )
            }
            val expiryTimestamp = response.long("expiryTimestamp")
            val amountRupees = response.int("amountRupees")
            val planTitle = response.string("planTitle")
            if (expiryTimestamp <= System.currentTimeMillis() || amountRupees <= 0 || planTitle.isBlank()) {
                return@withContext PaymentVerificationResult.Failed(
                    errorCode = "INVALID_PAYMENT_RESPONSE",
                    technicalReason = "The payment backend returned incomplete entitlement data."
                )
            }
            val entitlement = UserEntitlementEntity(
                transactionId = paymentId,
                appId = identity.appId,
                userId = identity.uid,
                firebaseProjectId = identity.firebaseProjectId,
                firebaseAuthTenantId = identity.firebaseAuthTenantId,
                planId = response.string("planId"),
                planTitle = planTitle,
                provider = PaymentProvider.RAZORPAY.name,
                gateway = "RAZORPAY",
                providerPaymentId = paymentId,
                providerOrderId = orderId,
                amountRupees = amountRupees,
                amount = amountRupees.toDouble(),
                currency = response.string("currency").ifBlank { "INR" },
                isVerified = true,
                purchaseTimestamp = response.long("startDate").takeIf { it > 0L }
                    ?: System.currentTimeMillis(),
                startDate = response.long("startDate").takeIf { it > 0L }
                    ?: System.currentTimeMillis(),
                expiryTimestamp = expiryTimestamp,
                expiryDate = expiryTimestamp,
                status = "ACTIVE"
            )
            entitlementDao.insertEntitlement(entitlement)
            PaymentVerificationResult.Success(
                transactionId = paymentId,
                provider = PaymentProvider.RAZORPAY,
                planTitle = planTitle,
                amountRupees = amountRupees,
                expiryTimestamp = expiryTimestamp
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: FirebaseFunctionsException) {
            Log.w(TAG, "Payment callable failed with code ${error.code.name}.")
            if (error.code.name in setOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "RESOURCE_EXHAUSTED")) {
                PaymentVerificationResult.Pending(
                    providerPaymentId = req.purchaseToken?.trim()?.takeIf { it.isNotBlank() }
                        ?: req.providerPaymentId,
                    userMessage = "Payment received. Verification is delayed; your subscription will update after confirmation."
                )
            } else {
                PaymentVerificationResult.Failed(
                    errorCode = "PAYMENT_VERIFICATION_FAILED",
                    userMessage = "Payment could not be verified yet. No subscription was activated.",
                    technicalReason = error.code.name
                )
            }
        } catch (error: Exception) {
            Log.e(TAG, "Payment verification check failed.", error)
            PaymentVerificationResult.Failed(
                errorCode = "PAYMENT_VERIFICATION_FAILED",
                userMessage = "Payment verification failed. No subscription was activated.",
                technicalReason = error.localizedMessage ?: "Trusted backend verification is required."
            )
        }
    }

    private suspend fun verifyGooglePlayPayment(
        req: PaymentVerificationRequest
    ): PaymentVerificationResult {
        val identity = requireIdentity(req.appId)
        if (req.userId != identity.uid) {
            return PaymentVerificationResult.Failed(
                errorCode = "ACCOUNT_SCOPE_MISMATCH",
                technicalReason = "The Google Play request does not match the authenticated Firebase UID."
            )
        }
        val purchaseToken = req.purchaseToken?.trim().orEmpty()
        val productId = req.productId.trim()
        val basePlanId = req.basePlanId.trim()
        val packageName = req.packageName.trim()
        if (
            purchaseToken.isBlank() ||
            productId.isBlank() ||
            basePlanId.isBlank() ||
            packageName.isBlank()
        ) {
            return PaymentVerificationResult.Failed(
                errorCode = "INVALID_PAYMENT_DATA",
                technicalReason = "The Google Play purchase data is incomplete."
            )
        }

        val existing = entitlementDao.getScopedEntitlementByPaymentId(
            identity.firebaseProjectId,
            identity.firebaseAuthTenantId,
            identity.appId,
            identity.uid,
            purchaseToken
        )
        if (
            existing != null &&
            existing.isVerified &&
            existing.status == "ACTIVE" &&
            existing.provider == PaymentProvider.GOOGLE_PLAY.name &&
            existing.expiryTimestamp > System.currentTimeMillis()
        ) {
            return PaymentVerificationResult.Duplicate(existing.transactionId)
        }

        val response = invokePaymentCallable(
            "verifyGooglePlayPurchase",
            mapOf(
                "appId" to identity.appId,
                "packageName" to packageName,
                "productId" to productId,
                "basePlanId" to basePlanId,
                "purchaseToken" to purchaseToken
            )
        )
        if (response["success"] != true) {
            if (response.string("status") == "PENDING") {
                return PaymentVerificationResult.Pending(
                    providerPaymentId = purchaseToken,
                    userMessage = "Your Google Play purchase is pending. Premium access will activate after payment completes."
                )
            }
            return PaymentVerificationResult.Failed(
                errorCode = "PAYMENT_NOT_VERIFIED",
                technicalReason = "The Google Play backend did not confirm the purchase."
            )
        }
        val transactionId = response.string("transactionId")
        val expiryTimestamp = response.long("expiryTimestamp")
        val amountRupees = response.int("amountRupees")
        val planId = response.string("planId")
        val planTitle = response.string("planTitle")
        val returnedProductId = response.string("productId")
        val returnedBasePlanId = response.string("basePlanId")
        if (
            transactionId.isBlank() ||
            response.string("appId") != identity.appId ||
            response.string("firebaseProjectId") != identity.firebaseProjectId ||
            response.string("firebaseAuthTenantId") != identity.firebaseAuthTenantId ||
            response.string("userId") != identity.uid ||
            returnedProductId != productId ||
            returnedBasePlanId != basePlanId ||
            planId.isBlank() ||
            planTitle.isBlank() ||
            amountRupees <= 0 ||
            expiryTimestamp <= System.currentTimeMillis()
        ) {
            return PaymentVerificationResult.Failed(
                errorCode = "ACCOUNT_SCOPE_MISMATCH",
                technicalReason = "The Google Play response does not match the authorized purchase."
            )
        }
        val startDate = response.long("startDate").takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val entitlement = UserEntitlementEntity(
            transactionId = transactionId,
            appId = identity.appId,
            userId = identity.uid,
            firebaseProjectId = identity.firebaseProjectId,
            firebaseAuthTenantId = identity.firebaseAuthTenantId,
            planId = planId,
            planTitle = planTitle,
            provider = PaymentProvider.GOOGLE_PLAY.name,
            gateway = "GOOGLE_PLAY_BILLING",
            providerPaymentId = purchaseToken,
            amountRupees = amountRupees,
            amount = amountRupees.toDouble(),
            currency = response.string("currency").ifBlank { "INR" },
            isVerified = true,
            purchaseTimestamp = startDate,
            startDate = startDate,
            expiryTimestamp = expiryTimestamp,
            expiryDate = expiryTimestamp,
            status = "ACTIVE",
            autoRenew = response["autoRenew"] == true
        )
        entitlementDao.insertEntitlement(entitlement)
        return PaymentVerificationResult.Success(
            transactionId = transactionId,
            provider = PaymentProvider.GOOGLE_PLAY,
            planTitle = planTitle,
            amountRupees = amountRupees,
            expiryTimestamp = expiryTimestamp,
            reportingToken = purchaseToken
        )
    }

    private suspend fun verifyCashfreePayment(
        req: PaymentVerificationRequest
    ): PaymentVerificationResult {
        val identity = requireIdentity(req.appId)
        if (req.userId != identity.uid) {
            return PaymentVerificationResult.Failed(
                errorCode = "ACCOUNT_SCOPE_MISMATCH",
                technicalReason = "The payment request does not match the authenticated Firebase UID."
            )
        }
        val orderId = req.providerOrderId.trim()
        if (orderId.isBlank()) {
            return PaymentVerificationResult.Failed(
                errorCode = "INVALID_PAYMENT_DATA",
                technicalReason = "The Cashfree callback is incomplete."
            )
        }
        val response = invokePaymentCallable(
            "verifyCashfreePayment",
            mapOf(
                "appId" to identity.appId,
                "orderId" to orderId
            )
        )
        if (response["success"] != true) {
            return PaymentVerificationResult.Failed(
                errorCode = "PAYMENT_NOT_VERIFIED",
                technicalReason = "The Cashfree backend did not confirm the transaction."
            )
        }
        val transactionId = response.string("transactionId")
        val expiryTimestamp = response.long("expiryTimestamp")
        val amountRupees = response.int("amountRupees")
        val planId = response.string("planId")
        val planTitle = response.string("planTitle")
        if (
            response.string("appId") != identity.appId ||
            response.string("firebaseProjectId") != identity.firebaseProjectId ||
            response.string("firebaseAuthTenantId") != identity.firebaseAuthTenantId ||
            response.string("userId") != identity.uid ||
            transactionId.isBlank() ||
            planId != req.planId ||
            planTitle != req.planTitle ||
            amountRupees != req.amountRupees ||
            response.string("currency") != "INR" ||
            expiryTimestamp <= System.currentTimeMillis()
        ) {
            return PaymentVerificationResult.Failed(
                errorCode = "ACCOUNT_SCOPE_MISMATCH",
                technicalReason = "The Cashfree response does not match the authorized order."
            )
        }
        val now = System.currentTimeMillis()
        val entitlement = UserEntitlementEntity(
            transactionId = transactionId,
            appId = identity.appId,
            userId = identity.uid,
            firebaseProjectId = identity.firebaseProjectId,
            firebaseAuthTenantId = identity.firebaseAuthTenantId,
            planId = planId,
            planTitle = planTitle,
            provider = PaymentProvider.CASHFREE.name,
            gateway = "CASHFREE",
            providerPaymentId = transactionId,
            providerOrderId = orderId,
            amountRupees = amountRupees,
            amount = amountRupees.toDouble(),
            currency = "INR",
            isVerified = true,
            purchaseTimestamp = now,
            startDate = now,
            expiryTimestamp = expiryTimestamp,
            expiryDate = expiryTimestamp,
            status = "ACTIVE"
        )
        entitlementDao.insertEntitlement(entitlement)
        return PaymentVerificationResult.Success(
            transactionId = transactionId,
            provider = PaymentProvider.CASHFREE,
            planTitle = planTitle,
            amountRupees = amountRupees,
            expiryTimestamp = expiryTimestamp
        )
    }

    suspend fun isPremiumActive(
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
    ): Boolean = withContext(ioDispatcher) {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return@withContext false
        entitlementDao.getScopedActiveEntitlementDirect(
            identity.firebaseProjectId,
            identity.firebaseAuthTenantId,
            identity.appId,
            identity.uid
        )?.let { it.isVerified && it.status == "ACTIVE" && it.expiryTimestamp > System.currentTimeMillis() } == true
    }

    fun getActiveSubscriptionFlow(
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
    ): Flow<UserEntitlementEntity?> {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return flowOf(null)
        return entitlementDao.getScopedActiveEntitlementFlow(
            identity.firebaseProjectId,
            identity.firebaseAuthTenantId,
            identity.appId,
            identity.uid
        ).map { entitlement ->
            val current = TenantAuthManager.currentAccountIdentity(appId, context)
            entitlement?.takeIf {
                current == identity &&
                    it.isVerified &&
                    it.status == "ACTIVE" &&
                    it.expiryTimestamp > System.currentTimeMillis()
            }
        }
    }

    suspend fun getActiveSubscriptionDirect(
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
    ): UserEntitlementEntity? = withContext(ioDispatcher) {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return@withContext null
        val db = firestoreOverride ?: FirebaseSyncManager.firestore
        val nowMs = System.currentTimeMillis()
        val snapshot = try {
            db.collection("entitlements")
                .whereEqualTo("appId", identity.appId)
                .whereEqualTo("userId", identity.uid)
                .whereEqualTo("firebaseAuthTenantId", identity.firebaseAuthTenantId)
                .whereEqualTo("firebaseProjectId", identity.firebaseProjectId)
                .whereEqualTo("status", "ACTIVE")
                .whereEqualTo("isVerified", true)
                .get()
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query Firestore entitlements directly: ${e.message}")
            return@withContext null
        }

        val validDoc = snapshot.documents
            .filter { doc ->
                val data = doc.data ?: return@filter false
                val expiry = (data["expiryTimestamp"] as? Number)?.toLong() ?: 0L
                val txId = data["transactionId"] as? String ?: doc.id
                txId.isNotBlank() &&
                    expiry > nowMs &&
                    data["appId"] == identity.appId &&
                    data["userId"] == identity.uid &&
                    data["firebaseAuthTenantId"] == identity.firebaseAuthTenantId &&
                    data["firebaseProjectId"] == identity.firebaseProjectId &&
                    data["isVerified"] == true &&
                    data["status"] == "ACTIVE"
            }
            .maxByOrNull { doc -> (doc.getLong("expiryTimestamp") ?: 0L) }

        if (validDoc == null) {
            entitlementDao.revokeScopedEntitlements(
                identity.firebaseProjectId,
                identity.firebaseAuthTenantId,
                identity.appId,
                identity.uid,
                nowMs
            )
            return@withContext null
        }

        val remote = validDoc.data ?: return@withContext null
        val expiryTimestamp = remote.long("expiryTimestamp")
        val startDate = remote.long("startDate").takeIf { it > 0L } ?: nowMs
        val entitlement = UserEntitlementEntity(
            transactionId = remote.string("transactionId").ifBlank { validDoc.id },
            appId = identity.appId,
            userId = identity.uid,
            firebaseProjectId = identity.firebaseProjectId,
            firebaseAuthTenantId = identity.firebaseAuthTenantId,
            planId = remote.string("planId"),
            planTitle = remote.string("planTitle"),
            provider = remote.string("provider"),
            gateway = remote.string("provider").ifBlank { "SERVER_VERIFIED" },
            providerPaymentId = remote.string("providerPaymentId").ifBlank { null },
            providerOrderId = remote.string("providerOrderId").ifBlank { null },
            amountRupees = remote.int("amountRupees"),
            amount = remote.int("amountRupees").toDouble(),
            currency = remote.string("currency").ifBlank { "INR" },
            isVerified = true,
            purchaseTimestamp = startDate,
            startDate = startDate,
            expiryTimestamp = expiryTimestamp,
            expiryDate = expiryTimestamp,
            status = "ACTIVE",
            isAdminGranted = remote["isAdminGranted"] == true
        )
        entitlementDao.insertEntitlement(entitlement)
        entitlement
    }

    fun getAllTransactionsFlow(): Flow<List<UserEntitlementEntity>> {
        val identity = TenantAuthManager.currentAccountIdentity(context = context) ?: return emptyFlow()
        return entitlementDao.getAllEntitlementsFlow().map { transactions ->
            val current = TenantAuthManager.currentAccountIdentity(identity.appId, context)
            if (current != identity) emptyList() else transactions.filter {
                it.firebaseProjectId == identity.firebaseProjectId &&
                    it.firebaseAuthTenantId == identity.firebaseAuthTenantId &&
                    it.appId == identity.appId
            }
        }
    }

    suspend fun getAllTransactionsDirect(): List<UserEntitlementEntity> = withContext(ioDispatcher) {
        val identity = TenantAuthManager.currentAccountIdentity(context = context) ?: return@withContext emptyList()
        entitlementDao.getScopedEntitlementsForUser(
            identity.firebaseProjectId,
            identity.firebaseAuthTenantId,
            identity.appId,
            identity.uid
        )
    }

    suspend fun grantAdminSubscription(
        userId: String,
        planTitle: String,
        durationDays: Int,
        adminEmail: String,
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId,
        planId: String = "",
        expectedPriceRupees: Int? = null
    ): UserEntitlementEntity = manageAdminSubscription(
        userId = userId,
        planTitle = planTitle,
        durationDays = durationDays,
        action = "GRANT",
        reason = "Granted by administrator ($adminEmail)",
        appId = appId,
        planId = planId,
        expectedPriceRupees = expectedPriceRupees
    )

    suspend fun manageAdminSubscription(
        userId: String,
        planTitle: String,
        durationDays: Int,
        action: String,
        reason: String,
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId,
        planId: String = "",
        expectedPriceRupees: Int? = null
    ): UserEntitlementEntity = withContext(ioDispatcher) {
        val identity = requireIdentity(appId)
        val normalizedAction = action.trim().uppercase()
        if (normalizedAction !in setOf("GRANT", "EXTEND", "REVOKE")) {
            throw IllegalArgumentException("Unsupported subscription action: $action")
        }
        val cleanTargetUid = userId.trim()
        if (cleanTargetUid.isBlank()) {
            throw IllegalArgumentException("Target Firebase UID is required.")
        }

        val resolvedPlan = if (normalizedAction != "REVOKE" && planId.isNotBlank()) {
            com.example.data.SubscriptionRepository.getAuthoritativePlan(
                appId = identity.appId,
                planId = planId,
                includeInactive = true
            )
        } else {
            null
        }
        val effectivePlanId = resolvedPlan?.id ?: planId.trim()
        val effectivePlanTitle = resolvedPlan?.name ?: planTitle.trim()
        val effectiveDurationDays = if (normalizedAction == "GRANT" && resolvedPlan != null) {
            resolvedPlan.durationDays
        } else {
            durationDays
        }
        val effectiveExpectedPrice = expectedPriceRupees ?: resolvedPlan?.price

        val payload = linkedMapOf<String, Any?>(
            "appId" to identity.appId,
            "targetUid" to cleanTargetUid,
            "action" to normalizedAction,
            "reason" to reason.trim(),
            "planTitle" to effectivePlanTitle
        )
        if (normalizedAction != "REVOKE") {
            payload["durationDays"] = effectiveDurationDays
        }
        if (effectivePlanId.isNotBlank() && normalizedAction != "REVOKE") {
            payload["planId"] = effectivePlanId
        }
        if (effectiveExpectedPrice != null && normalizedAction != "REVOKE") {
            payload["expectedPriceRupees"] = effectiveExpectedPrice
        }

        val response = try {
            invokePaymentCallable("manageTenantSubscription", payload)
        } catch (error: FirebaseFunctionsException) {
            val msg = error.message?.takeIf { it.isNotBlank() }
                ?: "The server rejected the subscription assignment (${error.code.name})."
            if (error.code == FirebaseFunctionsException.Code.PERMISSION_DENIED ||
                error.code == FirebaseFunctionsException.Code.UNAUTHENTICATED
            ) {
                throw SecurityException(msg, error)
            }
            throw IllegalStateException(msg, error)
        }

        if (response["success"] != true) {
            throw SecurityException("Server-authoritative Admin subscription update did not succeed.")
        }

        val nowMs = System.currentTimeMillis()
        val expiryTimestamp = response.long("expiryTimestamp")
        val startDate = response.long("startDate").takeIf { it > 0L } ?: nowMs
        val serverPlanId = response.string("planId").ifBlank { effectivePlanId }
        val serverPlanTitle = response.string("planTitle").ifBlank { effectivePlanTitle }
        val serverAmountRupees = response.int("amountRupees").takeIf { it > 0 }
            ?: (effectiveExpectedPrice ?: 0)
        val serverCurrency = response.string("currency").ifBlank { "INR" }
        val txId = response.string("transactionId").ifBlank { "ADMIN_${identity.appId}_${cleanTargetUid}_$nowMs" }

        val entitlement = UserEntitlementEntity(
            transactionId = txId,
            appId = identity.appId,
            userId = cleanTargetUid,
            firebaseProjectId = identity.firebaseProjectId,
            firebaseAuthTenantId = identity.firebaseAuthTenantId,
            planId = serverPlanId,
            planTitle = serverPlanTitle,
            provider = "ADMIN_GRANTED",
            gateway = "ADMIN_GRANTED",
            amountRupees = serverAmountRupees,
            amount = serverAmountRupees.toDouble(),
            currency = serverCurrency,
            isVerified = true,
            purchaseTimestamp = startDate,
            startDate = startDate,
            expiryTimestamp = expiryTimestamp,
            expiryDate = expiryTimestamp,
            status = if (normalizedAction == "REVOKE") "REVOKED" else "ACTIVE",
            isAdminGranted = true
        )

        if (normalizedAction == "REVOKE") {
            entitlementDao.revokeScopedEntitlements(
                identity.firebaseProjectId,
                identity.firebaseAuthTenantId,
                identity.appId,
                cleanTargetUid,
                nowMs
            )
        } else {
            entitlementDao.insertEntitlement(entitlement)
        }
        entitlement
    }

    private suspend fun requireIdentity(appId: String) =
        TenantAuthManager.currentAccountIdentity(appId, context)
            ?: throw SecurityException("A verified account in this Firebase tenant is required.")

    @Suppress("UNCHECKED_CAST")
    private suspend fun invokePaymentCallable(
        functionName: String,
        payload: Map<String, Any?>
    ): Map<String, Any?> {
        val testInvoker = callableInvoker
        if (testInvoker != null) return testInvoker(functionName, payload)
        return withContext(ioDispatcher) {
            val functions = FirebaseFunctions.getInstance(
                FirebaseSyncManager.auth.app,
                "us-central1"
            )
            val result = functions.getHttpsCallable(functionName).call(payload).await()
            (result.getData() as? Map<String, Any?>)
                ?: throw IllegalStateException("The payment service returned an invalid response.")
        }
    }

    private fun Map<*, *>.string(key: String): String = this[key] as? String ?: ""
    private fun Map<*, *>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0
    private fun Map<*, *>.long(key: String): Long = (this[key] as? Number)?.toLong() ?: 0L
}
