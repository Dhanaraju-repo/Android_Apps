package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.UserEntitlementEntity
import com.example.model.TenantAccountIdentity
import com.example.service.SubscriptionPaymentVerificationService
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Observes only entitlements persisted for the currently authenticated Firebase account,
 * backed by a real-time Firestore snapshot listener on the authoritative subscription doc.
 */
object PurchaseObserver {
    private const val TAG = "PurchaseObserver"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeEntitlement = MutableStateFlow<UserEntitlementEntity?>(null)
    val activeEntitlement: StateFlow<UserEntitlementEntity?> = _activeEntitlement.asStateFlow()

    private val _allEntitlements = MutableStateFlow<List<UserEntitlementEntity>>(emptyList())
    val allEntitlements: StateFlow<List<UserEntitlementEntity>> = _allEntitlements.asStateFlow()

    @Volatile
    private var observedIdentity: TenantAccountIdentity? = null
    @Volatile
    private var roomObserverJob: Job? = null
    @Volatile
    private var remoteListener: ListenerRegistration? = null

    fun clear() {
        observedIdentity = null
        roomObserverJob?.cancel()
        roomObserverJob = null
        remoteListener?.remove()
        remoteListener = null
        _activeEntitlement.value = null
        _allEntitlements.value = emptyList()
    }

    fun initialize(context: Context, appId: String = SampleData.currentActiveAppId.value.ifBlank { AppConfigProvider.appId }) {
        val appCtx = context.applicationContext ?: context
        val identity = TenantAuthManager.currentAccountIdentity(appId, appCtx)
        if (identity == null) {
            clear()
            return
        }

        val service = SubscriptionPaymentVerificationService.getInstance(appCtx)
        val sameIdentity = observedIdentity == identity &&
            roomObserverJob?.isActive == true &&
            remoteListener != null
        if (sameIdentity) {
            // Still perform a quick authoritative refresh on re-entry to catch any missed update.
            scope.launch {
                runCatching { service.getActiveSubscriptionDirect(identity.appId) }
                    .onFailure { Log.w(TAG, "Entitlement refresh note: ${it.message}") }
            }
            return
        }

        clear()
        observedIdentity = identity
        remoteListener = service.observeRemoteEntitlement(identity.appId)

        roomObserverJob = scope.launch {
            try {
                service.getActiveSubscriptionDirect(identity.appId)
                val dao = AppDatabase.getDatabase(appCtx).userEntitlementDao()
                _allEntitlements.value = dao.getScopedEntitlementsForUser(
                    firebaseProjectId = identity.firebaseProjectId,
                    firebaseAuthTenantId = identity.firebaseAuthTenantId,
                    appId = identity.appId,
                    userId = identity.uid
                )
                dao.getScopedActiveEntitlementFlow(
                    firebaseProjectId = identity.firebaseProjectId,
                    firebaseAuthTenantId = identity.firebaseAuthTenantId,
                    appId = identity.appId,
                    userId = identity.uid
                ).collect { entitlement ->
                    val activeIdentity = TenantAuthManager.currentAccountIdentity(identity.appId, appCtx)
                    if (activeIdentity != identity) {
                        _activeEntitlement.value = null
                        _allEntitlements.value = emptyList()
                        return@collect
                    }
                    val valid = entitlement?.takeIf {
                        it.isVerified &&
                            it.status == "ACTIVE" &&
                            it.expiryTimestamp > System.currentTimeMillis()
                    }
                    _activeEntitlement.value = valid
                    _allEntitlements.value = dao.getScopedEntitlementsForUser(
                        firebaseProjectId = identity.firebaseProjectId,
                        firebaseAuthTenantId = identity.firebaseAuthTenantId,
                        appId = identity.appId,
                        userId = identity.uid
                    )
                    SampleData.applyAuthoritativeEntitlement(identity, valid, appCtx)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error observing account-scoped entitlements", e)
            }
        }
    }
}
