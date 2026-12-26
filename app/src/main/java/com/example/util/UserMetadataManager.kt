package com.example.util

import android.util.Log
import com.example.AppApplication
import com.example.data.SampleData
import com.example.data.UserMetadataDataStoreRepository
import com.example.db.UserEntitlementEntity
import com.example.model.UserProfileModel
import com.example.service.SubscriptionPaymentVerificationService
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

sealed class UserAuthSyncResult {
    object Idle : UserAuthSyncResult()
    object Syncing : UserAuthSyncResult()
    data class Success(val profile: UserProfileModel) : UserAuthSyncResult()
    data class Error(val message: String) : UserAuthSyncResult()
}

/**
 * Orchestrates FirebaseAuth authentication results and parallel Firestore user metadata & subscription
 * status fetches using Flow operators to guarantee bounded completion and zero UI hangs.
 */
object UserMetadataManager {

    private val _syncResultState = MutableStateFlow<UserAuthSyncResult>(UserAuthSyncResult.Idle)
    val syncResultState: StateFlow<UserAuthSyncResult> = _syncResultState.asStateFlow()

    // SupervisorJob guarantees one failed sync never permanently cancels the shared scope.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun resetSyncState() {
        _syncResultState.value = UserAuthSyncResult.Idle
    }

    /**
     * Converts a Firestore user profile fetch into a cold Flow that emits the remote profile or null if not found.
     */
    fun fetchFirestoreProfileFlow(
        email: String,
        appIdOverride: String? = null
    ): Flow<UserProfileModel?> = callbackFlow {
        FirebaseSyncManager.fetchUserProfileFromFirestore(
            email = email,
            onSuccess = { profile ->
                trySend(profile)
                close()
            },
            onFailure = { error ->
                Log.w("UserMetadataManager", "Firestore profile fetch notice: ${error.message}")
                trySend(null)
                close()
            },
            appIdOverride = appIdOverride
        )
        awaitClose { }
    }

    /**
     * Orchestrates the FirebaseAuth user session result and parallel Firestore subscription status fetch
     * with bounded timeouts and guaranteed main-thread completion callbacks.
     */
    fun orchestrateAuthAndFirestoreSync(
        firebaseUser: FirebaseUser?,
        fallbackEmail: String,
        fallbackName: String,
        appId: String,
        appName: String,
        onComplete: (UserProfileModel) -> Unit,
        onTenantValidationFailed: (String) -> Unit = {}
    ) {
        _syncResultState.value = UserAuthSyncResult.Syncing

        val expectedBinding = TenantAuthManager.resolveActiveTenantBinding(appIdOverride = appId)
        val validation = TenantAuthManager.verifyAuthenticatedUserTenant(firebaseUser, expectedBinding)
        val validatedUser = validation as? com.example.model.TenantAuthValidationResult.Valid
        val accountIdentity = TenantAuthManager.currentAccountIdentity(
            appIdOverride = expectedBinding.internalAppTenantId,
            context = SampleData.getAppContext()
        )
        if (validatedUser == null ||
            accountIdentity == null ||
            accountIdentity.uid != validatedUser.uid
        ) {
            val reason = (validation as? com.example.model.TenantAuthValidationResult.TenantMismatch)?.reason
                ?: "The Firebase project, tenant, app, and UID could not be validated."
            Log.e("UserMetadataManager", "Rejecting login due to invalid tenant identity: $reason")
            _syncResultState.value = UserAuthSyncResult.Error(reason)
            scope.launch(Dispatchers.Main) {
                SampleData.logout()
                try {
                    CentralIdentityAuthManager.signOutIfInitialized()
                    FirebaseSyncManager.auth.signOut()
                    if (!CentralIdentityAuthManager.isCentralAuth(FirebaseSyncManager.auth) && expectedBinding.firebaseAuthTenantId.isNotBlank()) {
                        FirebaseSyncManager.auth.setTenantId(expectedBinding.firebaseAuthTenantId)
                    }
                } catch (_: Exception) {}
                onTenantValidationFailed(reason)
            }
            return
        }

        val resolvedUid = firebaseUser?.uid?.takeIf { it.isNotBlank() }
        val resolvedEmail = firebaseUser?.email?.takeIf { it.isNotBlank() } ?: fallbackEmail.trim()
        if (resolvedUid.isNullOrBlank() || resolvedEmail.isBlank()) {
            val errMsg = "Authentication session is incomplete. Please sign in again."
            _syncResultState.value = UserAuthSyncResult.Error(errMsg)
            scope.launch(Dispatchers.Main) {
                SampleData.logout()
                try {
                    CentralIdentityAuthManager.signOutIfInitialized()
                    FirebaseSyncManager.auth.signOut()
                    if (!CentralIdentityAuthManager.isCentralAuth(FirebaseSyncManager.auth) && expectedBinding.firebaseAuthTenantId.isNotBlank()) {
                        FirebaseSyncManager.auth.setTenantId(expectedBinding.firebaseAuthTenantId)
                    }
                } catch (_: Exception) {}
                onTenantValidationFailed(errMsg)
            }
            return
        }

        val resolvedDisplayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
            ?: fallbackName.trim().takeIf { it.isNotBlank() }
            ?: resolvedEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
        val photoUrl = firebaseUser.photoUrl?.toString()
        val emailVerified = firebaseUser.isEmailVerified

        val authData = AuthDataHolder(
            uid = resolvedUid,
            email = resolvedEmail,
            displayName = resolvedDisplayName,
            photoUrl = photoUrl,
            isEmailVerified = emailVerified,
            firebaseUser = firebaseUser
        )

        val authResultFlow: Flow<AuthDataHolder> = flow { emit(authData) }

        val firestoreFetchFlow: Flow<UserProfileModel?> = fetchFirestoreProfileFlow(
            email = resolvedEmail,
            appIdOverride = expectedBinding.internalAppTenantId
        )
            .timeout(2200.milliseconds)
            .catch { emit(null) }

        fun buildMergedProfile(
            remoteProfile: UserProfileModel?,
            entitlement: UserEntitlementEntity?,
            adminDefaultUrl: String
        ): UserProfileModel {
            val latestMem = SampleData.sampleUserProfile
            val isSameMemUser = latestMem.firebaseUid == accountIdentity.uid &&
                latestMem.firebaseAuthTenantId == accountIdentity.firebaseAuthTenantId &&
                latestMem.firebaseProjectId == accountIdentity.firebaseProjectId &&
                TenantAuthManager.normalizeInternalAppId(latestMem.targetAppId) == accountIdentity.appId
            val trustedRemoteProfile = remoteProfile?.takeIf {
                it.firebaseUid == accountIdentity.uid &&
                    it.firebaseAuthTenantId == accountIdentity.firebaseAuthTenantId &&
                    it.firebaseProjectId == accountIdentity.firebaseProjectId &&
                    TenantAuthManager.normalizeInternalAppId(it.targetAppId) == accountIdentity.appId
            }
            val resolvedCustomUrl = trustedRemoteProfile?.customProfileImageUrl?.takeIf { it.isNotBlank() }
                ?: (if (isSameMemUser) latestMem.customProfileImageUrl?.takeIf { it.isNotBlank() } else null)
            val resolvedHasReset = trustedRemoteProfile?.hasResetToAdminDefault
                ?: (if (isSameMemUser) latestMem.hasResetToAdminDefault else false)
            val resolvedAdminDefault = adminDefaultUrl.trim().takeIf { it.isNotBlank() }
            val resolvedEffectiveUrl = when {
                resolvedCustomUrl != null -> resolvedCustomUrl
                resolvedAdminDefault != null -> resolvedAdminDefault
                resolvedHasReset -> null
                else -> trustedRemoteProfile?.profileImageUrl?.takeIf { it.isNotBlank() }
                    ?: authData.photoUrl?.takeIf { it.isNotBlank() }
                    ?: (if (isSameMemUser) latestMem.profileImageUrl?.takeIf { it.isNotBlank() } else null)
            }
            val isSubscribed = entitlement != null &&
                entitlement.isVerified &&
                entitlement.status == "ACTIVE" &&
                entitlement.expiryTimestamp > System.currentTimeMillis()
            val resolvedExamName = appName.ifBlank { expectedBinding.appName }
            return UserProfileModel(
                name = trustedRemoteProfile?.name?.ifBlank { null } ?: authData.displayName,
                email = authData.email,
                phone = trustedRemoteProfile?.phone?.takeIf { it.isNotBlank() } ?: if (isSameMemUser) latestMem.phone else "",
                district = trustedRemoteProfile?.district?.takeIf { it.isNotBlank() } ?: if (isSameMemUser) latestMem.district else "Visakhapatnam",
                targetExam = resolvedExamName,
                targetAppId = accountIdentity.appId,
                preferredLanguage = trustedRemoteProfile?.preferredLanguage?.takeIf { it.isNotBlank() }
                    ?: expectedBinding.medium,
                dailyGoalQuestions = trustedRemoteProfile?.dailyGoalQuestions ?: if (isSameMemUser) latestMem.dailyGoalQuestions else 30,
                streakDays = trustedRemoteProfile?.streakDays ?: if (isSameMemUser) latestMem.streakDays else 0,
                isProSubscribed = isSubscribed,
                proPlanName = entitlement?.planTitle?.takeIf { isSubscribed }.orEmpty(),
                activatedAt = entitlement?.startDate?.takeIf { isSubscribed } ?: 0L,
                expiresAt = entitlement?.expiryTimestamp?.takeIf { isSubscribed } ?: 0L,
                isLoggedIn = true,
                profileImageUrl = resolvedEffectiveUrl,
                customProfileImageUrl = resolvedCustomUrl,
                hasResetToAdminDefault = resolvedHasReset && resolvedCustomUrl == null,
                activeSessionId = authData.uid,
                isEmailVerified = authData.isEmailVerified || (trustedRemoteProfile?.isEmailVerified == true),
                firebaseUid = accountIdentity.uid,
                firebaseAuthTenantId = accountIdentity.firebaseAuthTenantId,
                firebaseProjectId = accountIdentity.firebaseProjectId
            )
        }

        scope.launch {
            try {
                val context = SampleData.getAppContext() ?: AppApplication.instance
                TenantLocalDataIsolation.prepareForIdentity(
                    context = context,
                    appId = accountIdentity.appId,
                    identity = accountIdentity
                )
                // Fetch verified entitlement, remote Firestore profile, and app Admin default picture concurrently
                val (entitlement, remoteProfile, adminDefaultUrl) = coroutineScope {
                    val entitlementDeferred = async {
                        withTimeoutOrNull(2500.milliseconds) {
                            try {
                                SubscriptionPaymentVerificationService.getInstance(context)
                                    .getActiveSubscriptionDirect(accountIdentity.appId)
                            } catch (e: Exception) {
                                Log.w("UserMetadataManager", "Verified entitlement lookup failed: ${e.message}")
                                null
                            }
                        }
                    }
                    val remoteProfileDeferred = async {
                        withTimeoutOrNull(2500.milliseconds) {
                            authResultFlow.combine(firestoreFetchFlow) { _, fetched -> fetched }.first()
                        }
                    }
                    val adminDefaultDeferred = async {
                        withTimeoutOrNull(1800.milliseconds) {
                            AppProfilePictureManager.fetchAppDefaultUrlOnce(accountIdentity.appId, context)
                        }.orEmpty()
                    }
                    Triple(entitlementDeferred.await(), remoteProfileDeferred.await(), adminDefaultDeferred.await())
                }
                val synchronizedProfile = buildMergedProfile(remoteProfile, entitlement, adminDefaultUrl)

                SampleData.sampleUserProfile = synchronizedProfile
                try {
                    SubscriptionAdManager.onUserSessionChanged()
                } catch (e: Exception) {
                    Log.w("UserMetadataManager", "SubscriptionAdManager refresh note: ${e.message}")
                }

                try {
                    UserMetadataDataStoreRepository(context).saveUserProfile(
                        profile = synchronizedProfile,
                        firebaseAuthTenantId = expectedBinding.firebaseAuthTenantId
                    )
                } catch (e: Exception) {
                    Log.e("UserMetadataManager", "DataStore save error: ${e.message}")
                }

                // Dispatch non-blocking remote profile sync on IO without delaying navigation into the app
                scope.launch {
                    try {
                        FirebaseSyncManager.syncUserProfileToFirestore(synchronizedProfile)
                    } catch (e: Exception) {
                        Log.w("UserMetadataManager", "Remote profile sync note: ${e.message}")
                    }
                }

                _syncResultState.value = UserAuthSyncResult.Success(synchronizedProfile)

                withContext(Dispatchers.Main) {
                    onComplete(synchronizedProfile)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to finalize sign-in session."
                Log.e("UserMetadataManager", "Auth sync failed unexpectedly: $msg", e)
                _syncResultState.value = UserAuthSyncResult.Error(msg)
                try {
                    CentralIdentityAuthManager.signOutIfInitialized()
                    FirebaseSyncManager.auth.signOut()
                    if (!CentralIdentityAuthManager.isCentralAuth(FirebaseSyncManager.auth) && expectedBinding.firebaseAuthTenantId.isNotBlank()) {
                        FirebaseSyncManager.auth.setTenantId(expectedBinding.firebaseAuthTenantId)
                    }
                } catch (signOutError: Exception) {
                    Log.e("UserMetadataManager", "Unable to clear failed authentication session.", signOutError)
                }
                SampleData.logout()
                withContext(Dispatchers.Main) {
                    onTenantValidationFailed(msg)
                }
            }
        }
    }

    private data class AuthDataHolder(
        val uid: String,
        val email: String,
        val displayName: String,
        val photoUrl: String?,
        val isEmailVerified: Boolean,
        val firebaseUser: FirebaseUser?
    )
}
