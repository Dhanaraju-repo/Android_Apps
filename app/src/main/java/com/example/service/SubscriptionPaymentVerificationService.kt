package com.example.service

import android.content.Context
import android.util.Log
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.UserEntitlementDao
import com.example.db.UserEntitlementEntity
import com.example.model.PaymentProvider
import com.example.model.PaymentVerificationRequest
import com.example.model.PaymentVerificationResult
import com.example.model.TenantAccountIdentity
import com.example.util.CentralIdentityAuthManager
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal fun isActiveGooglePlayEntitlement(status: String): Boolean =
    status == "ACTIVE"

/**
 * Subscription & Payment Verification Service.
 *
 * Security Invariants:
 * - Google Play Billing is the exclusive subscription payment method for Android apps.
 * - Reads verified user entitlements directly from tenant-scoped Firestore `/entitlements`.
 * - Server-authoritative payment verification and Admin subscription grant/revoke writes
 *   execute through Firebase Cloud Functions and fail closed instead of forging client-side entitlements.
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

    suspend fun verifyAndActivateSubscription(
        req: PaymentVerificationRequest
    ): PaymentVerificationResult = withContext(ioDispatcher) {
        try {
            if (req.provider != PaymentProvider.GOOGLE_PLAY) {
                return@withContext PaymentVerificationResult.Failed(
                    errorCode = "UNSUPPORTED_PROVIDER",
                    userMessage = "Only Google Play Billing subscriptions are supported on Android.",
                    technicalReason = "Only server-verified Google Play Billing transactions are accepted."
                )
            }
            verifyGooglePlayPayment(req)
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
        val entitlementStatus = response.string("status")
        if (!isActiveGooglePlayEntitlement(entitlementStatus)) {
            return PaymentVerificationResult.Failed(
                errorCode = "SUBSCRIPTION_NOT_ACTIVE",
                userMessage = "Google Play did not confirm an active subscription. No Premium access was granted.",
                technicalReason = "Google Play returned subscription status '$entitlementStatus'."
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

    private val serviceScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private fun isCentralIdentityActive(): Boolean =
        CentralIdentityAuthManager.currentUserOrNull() != null

    private fun resolveFirestore(): FirebaseFirestore {
        firestoreOverride?.let { return it }
        return if (isCentralIdentityActive()) {
            CentralIdentityAuthManager.getFirestore(context)
        } else {
            FirebaseSyncManager.firestore
        }
    }

    private fun canonicalEntitlementDocRef(identity: TenantAccountIdentity): DocumentReference {
        val db = resolveFirestore()
        return if (isCentralIdentityActive()) {
            db.collection("examApps").document(identity.appId)
                .collection("users").document(identity.uid)
                .collection("subscription").document("current")
        } else {
            val scopedDocId = "${identity.appId}__${identity.firebaseAuthTenantId}__${identity.uid}"
            db.collection("entitlements").document(scopedDocId)
        }
    }

    internal fun parseAuthoritativeEntitlementMap(
        docId: String,
        remote: Map<String, Any?>,
        identity: TenantAccountIdentity,
        isCentralDoc: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): UserEntitlementEntity? {
        val docAppId = (remote["appId"] as? String)?.trim().orEmpty()
        val docUid = (remote["userId"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (remote["uid"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (remote["firebaseUid"] as? String)?.trim().orEmpty()
        val docTenantId = (remote["firebaseAuthTenantId"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (remote["tenantId"] as? String)?.trim().orEmpty()
        val docProjectId = (remote["firebaseProjectId"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (remote["projectId"] as? String)?.trim().orEmpty()

        if (docAppId != identity.appId ||
            docUid != identity.uid ||
            docTenantId != identity.firebaseAuthTenantId ||
            docProjectId != identity.firebaseProjectId
        ) {
            return null
        }

        val expiryTimestamp = (remote["expiryTimestamp"] as? Number)?.toLong()?.takeIf { it > 0L }
            ?: (remote["expiresAt"] as? Number)?.toLong()
            ?: 0L
        if (expiryTimestamp <= nowMs) return null

        val isCancelled = remote["isSubscriptionCancelled"] == true
        if (isCancelled) return null

        val rawStatus = ((remote["status"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (remote["subscriptionStatus"] as? String)?.trim())
            ?.uppercase()
            .orEmpty()
        if (rawStatus !in setOf("ACTIVE", "TRIALING")) return null

        if (isCentralDoc) {
            if (remote["isProSubscribed"] != true) return null
            if (remote.containsKey("isVerified") && remote["isVerified"] == false) return null
        } else {
            if (remote["isVerified"] != true) return null
        }

        val txId = (remote["transactionId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: docId
        if (txId.isBlank()) return null

        val startDate = (remote["startDate"] as? Number)?.toLong()?.takeIf { it > 0L }
            ?: (remote["activatedAt"] as? Number)?.toLong()?.takeIf { it > 0L }
            ?: nowMs
        val provider = (remote["provider"] as? String)?.trim().orEmpty()
        val gateway = (remote["gateway"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: provider.takeIf { it.isNotEmpty() }
            ?: "SERVER_VERIFIED"
        val planTitle = (remote["planTitle"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (remote["proPlanName"] as? String)?.trim().orEmpty()
        val amountRupees = (remote["amountRupees"] as? Number)?.toInt() ?: 0
        val currency = (remote["currency"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "INR"

        return UserEntitlementEntity(
            transactionId = txId,
            appId = identity.appId,
            userId = identity.uid,
            firebaseProjectId = identity.firebaseProjectId,
            firebaseAuthTenantId = identity.firebaseAuthTenantId,
            planId = (remote["planId"] as? String)?.trim().orEmpty(),
            planTitle = planTitle,
            provider = provider,
            gateway = gateway,
            providerPaymentId = (remote["providerPaymentId"] as? String)?.trim()?.ifBlank { null },
            providerOrderId = (remote["providerOrderId"] as? String)?.trim()?.ifBlank { null },
            amountRupees = amountRupees,
            amount = amountRupees.toDouble(),
            currency = currency,
            isVerified = true,
            purchaseTimestamp = startDate,
            startDate = startDate,
            expiryTimestamp = expiryTimestamp,
            expiryDate = expiryTimestamp,
            status = "ACTIVE",
            autoRenew = remote["autoRenew"] == true,
            isAdminGranted = remote["isAdminGranted"] == true || provider == "ADMIN_GRANTED"
        )
    }

    private suspend fun fetchActiveEntitlementViaCallableFallback(
        identity: TenantAccountIdentity,
        nowMs: Long
    ): UserEntitlementEntity? {
        return try {
            val response = invokePaymentCallable(
                "getCurrentTenantEntitlement",
                mapOf("appId" to identity.appId)
            )
            if (response["isActive"] != true) return null
            @Suppress("UNCHECKED_CAST")
            val remote = response["entitlement"] as? Map<String, Any?> ?: return null
            parseAuthoritativeEntitlementMap(
                docId = remote.string("transactionId").ifBlank { "callable_${identity.appId}_${identity.uid}" },
                remote = remote,
                identity = identity,
                isCentralDoc = false,
                nowMs = nowMs
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "getCurrentTenantEntitlement fallback failed: ${e.message}")
            null
        }
    }

    /**
     * Subscribes in real time to the authenticated user's authoritative Firestore subscription doc
     * (`examApps/{appId}/users/{uid}/subscription/current` for Central Identity, or
     * `entitlements/{appId}__{tenantId}__{uid}` for legacy tenant sessions).
     */
    fun observeRemoteEntitlement(
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
    ): ListenerRegistration? {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return null
        val isCentral = isCentralIdentityActive()
        val docRef = try {
            canonicalEntitlementDocRef(identity)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to attach entitlement listener: ${e.message}")
            return null
        }
        return docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Entitlement snapshot listener error for ${identity.appId}: ${error.message}")
                return@addSnapshotListener
            }
            serviceScope.launch {
                val activeIdentity = TenantAuthManager.currentAccountIdentity(appId, context)
                if (activeIdentity != identity) return@launch
                val nowMs = System.currentTimeMillis()
                val remoteData = snapshot?.takeIf { it.exists() }?.data
                val parsed = remoteData?.let {
                    parseAuthoritativeEntitlementMap(
                        docId = snapshot.id,
                        remote = it,
                        identity = identity,
                        isCentralDoc = isCentral,
                        nowMs = nowMs
                    )
                }
                if (parsed != null) {
                    entitlementDao.insertEntitlement(parsed)
                    SampleData.applyAuthoritativeEntitlement(identity, parsed, context)
                    return@launch
                }
                // Check server callable fallback before clearing state if central doc hasn't been mirrored yet
                val callableFallback = if (isCentral && (snapshot == null || !snapshot.exists())) {
                    fetchActiveEntitlementViaCallableFallback(identity, nowMs)
                } else {
                    null
                }
                if (callableFallback != null) {
                    entitlementDao.insertEntitlement(callableFallback)
                    SampleData.applyAuthoritativeEntitlement(identity, callableFallback, context)
                } else {
                    entitlementDao.revokeScopedEntitlements(
                        identity.firebaseProjectId,
                        identity.firebaseAuthTenantId,
                        identity.appId,
                        identity.uid,
                        nowMs
                    )
                    SampleData.applyAuthoritativeEntitlement(identity, null, context)
                }
            }
        }
    }

    suspend fun getActiveSubscriptionDirect(
        appId: String = TenantAuthManager.resolveActiveTenantBinding(context = context).internalAppTenantId
    ): UserEntitlementEntity? = withContext(ioDispatcher) {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return@withContext null
        val isCentral = isCentralIdentityActive()
        val nowMs = System.currentTimeMillis()
        val db = resolveFirestore()
        var authoritativeReadSucceeded = false

        val resolvedEntitlement: UserEntitlementEntity? = try {
            val canonicalDoc = canonicalEntitlementDocRef(identity).get().await()
            authoritativeReadSucceeded = true
            val fromCanonical = canonicalDoc.takeIf { it.exists() }?.data?.let { data ->
                parseAuthoritativeEntitlementMap(
                    docId = canonicalDoc.id,
                    remote = data,
                    identity = identity,
                    isCentralDoc = isCentral,
                    nowMs = nowMs
                )
            }
            if (fromCanonical != null) {
                fromCanonical
            } else if (isCentral) {
                // Backward-compatible bridge for legacy Admin grants issued before
                // examApps/{appId}/users/{uid}/subscription/current mirroring was deployed.
                fetchActiveEntitlementViaCallableFallback(identity, nowMs)
            } else {
                // Legacy tenant fallback for historical random ADMIN_* doc IDs.
                val snapshot = db.collection("entitlements")
                    .whereEqualTo("appId", identity.appId)
                    .whereEqualTo("userId", identity.uid)
                    .whereEqualTo("firebaseAuthTenantId", identity.firebaseAuthTenantId)
                    .whereEqualTo("firebaseProjectId", identity.firebaseProjectId)
                    .whereEqualTo("status", "ACTIVE")
                    .whereEqualTo("isVerified", true)
                    .get()
                    .await()
                snapshot.documents.mapNotNull { doc ->
                    doc.data?.let { data ->
                        parseAuthoritativeEntitlementMap(
                            docId = doc.id,
                            remote = data,
                            identity = identity,
                            isCentralDoc = false,
                            nowMs = nowMs
                        )
                    }
                }.maxByOrNull { it.expiryTimestamp }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query authoritative Firestore entitlement: ${e.message}")
            if (isCentral) {
                fetchActiveEntitlementViaCallableFallback(identity, nowMs)?.also {
                    authoritativeReadSucceeded = true
                }
            } else {
                null
            }
        }

        if (resolvedEntitlement != null) {
            entitlementDao.insertEntitlement(resolvedEntitlement)
            SampleData.applyAuthoritativeEntitlement(identity, resolvedEntitlement, context)
            return@withContext resolvedEntitlement
        }

        if (authoritativeReadSucceeded) {
            entitlementDao.revokeScopedEntitlements(
                identity.firebaseProjectId,
                identity.firebaseAuthTenantId,
                identity.appId,
                identity.uid,
                nowMs
            )
            SampleData.applyAuthoritativeEntitlement(identity, null, context)
            return@withContext null
        }

        // Offline/transient failure: preserve verified unexpired local Room cache without revoking.
        entitlementDao.getScopedActiveEntitlementDirect(
            identity.firebaseProjectId,
            identity.firebaseAuthTenantId,
            identity.appId,
            identity.uid,
            nowMs
        )?.takeIf { it.isVerified && it.status == "ACTIVE" && it.expiryTimestamp > nowMs }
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
            if (cleanTargetUid == identity.uid) {
                SampleData.applyAuthoritativeEntitlement(identity, null, context)
            }
        } else {
            entitlementDao.insertEntitlement(entitlement)
            if (cleanTargetUid == identity.uid) {
                SampleData.applyAuthoritativeEntitlement(identity, entitlement, context)
            }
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
            val activeApp = if (CentralIdentityAuthManager.currentUserOrNull() != null) {
                CentralIdentityAuthManager.getAuth(context).app
            } else {
                FirebaseSyncManager.auth.app
            }
            val functions = FirebaseFunctions.getInstance(
                activeApp,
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
