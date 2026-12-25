package com.example.util

import android.content.Context
import android.util.Log
import com.example.db.AppDatabase
import com.example.db.UserEntitlementEntity
import com.example.service.SubscriptionPaymentVerificationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Observes only entitlements persisted for the currently authenticated Firebase account.
 */
object PurchaseObserver {
    private const val TAG = "PurchaseObserver"
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _activeEntitlement = MutableStateFlow<UserEntitlementEntity?>(null)
    val activeEntitlement: StateFlow<UserEntitlementEntity?> = _activeEntitlement.asStateFlow()

    private val _allEntitlements = MutableStateFlow<List<UserEntitlementEntity>>(emptyList())
    val allEntitlements: StateFlow<List<UserEntitlementEntity>> = _allEntitlements.asStateFlow()

    fun initialize(context: Context, appId: String = AppConfigProvider.appId) {
        scope.launch {
            try {
                val identity = TenantAuthManager.currentAccountIdentity(appId, context)
                if (identity == null) {
                    _activeEntitlement.value = null
                    _allEntitlements.value = emptyList()
                    return@launch
                }

                SubscriptionPaymentVerificationService.getInstance(context)
                    .getActiveSubscriptionDirect(appId)
                val dao = AppDatabase.getDatabase(context).userEntitlementDao()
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
                    val activeIdentity = TenantAuthManager.currentAccountIdentity(appId, context)
                    if (activeIdentity == null ||
                        activeIdentity.uid != identity.uid ||
                        activeIdentity.firebaseProjectId != identity.firebaseProjectId ||
                        activeIdentity.firebaseAuthTenantId != identity.firebaseAuthTenantId ||
                        activeIdentity.appId != identity.appId
                    ) {
                        _activeEntitlement.value = null
                        _allEntitlements.value = emptyList()
                        return@collect
                    }
                    _activeEntitlement.value = entitlement?.takeIf {
                        it.isVerified && it.status == "ACTIVE"
                    }
                    _allEntitlements.value = dao.getScopedEntitlementsForUser(
                        firebaseProjectId = identity.firebaseProjectId,
                        firebaseAuthTenantId = identity.firebaseAuthTenantId,
                        appId = identity.appId,
                        userId = identity.uid
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error observing account-scoped entitlements", e)
                _activeEntitlement.value = null
                _allEntitlements.value = emptyList()
            }
        }
    }
}
