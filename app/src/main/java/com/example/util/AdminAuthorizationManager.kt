package com.example.util

import android.content.Context
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException

/**
 * Backend-agnostic authorization context derived strictly from a verified Firebase Authentication
 * session (UID + Identity Platform tenant + project). Never carries client-claimed admin flags
 * or hardcoded credentials.
 */
data class AdminAuthorizationRequest(
    val uid: String,
    val email: String,
    val displayName: String,
    val authAppId: String,
    val firebaseAuthTenantId: String,
    val firebaseProjectId: String,
    val authMethod: String,
    val sessionExpiresAtMs: Long,
    val tokenExpiryMillis: Long
)

/**
 * Backend-independent decision returned by [AdminAuthorizationManager] and [AdminAuthorizationBackend].
 */
sealed class AdminAuthorizationDecision {
    data class Authorized(
        val identity: AdminAuthVerificationResult.Authorized,
        val backendName: String,
        val tokenRefreshed: Boolean = false
    ) : AdminAuthorizationDecision()

    data class Denied(
        val result: AdminAuthVerificationResult,
        val shouldClearLocalSession: Boolean,
        val shouldSignOutFirebase: Boolean
    ) : AdminAuthorizationDecision()
}

/**
 * Pluggable authorization backend contract decoupling Android Admin UI and login flows from the
 * underlying Firebase billing plan or server enforcement mechanism.
 *
 * - Current Spark Plan implementation: [FirestoreRulesAdminAuthorizationBackend] enforces
 *   Single-Admin UID + tenant authorization via Firestore Security Rules (`firestore.rules`)
 *   with zero Cloud Functions.
 * - Future Blaze Plan migration (zero Android app update required): server-side Cloud Functions,
 *   Identity Platform blocking functions, or custom-claim policies can be deployed and enforced
 *   by the exact same protected Firestore Security Rules boundary without modifying the Android
 *   login UI or shipping a mandatory APK update.
 * - Future custom backend option: a future app release can optionally swap in another
 *   [AdminAuthorizationBackend] implementation here without touching login UI or Admin tabs.
 */
interface AdminAuthorizationBackend {
    val backendName: String

    suspend fun verifyLoginAccess(
        appContext: Context,
        request: AdminAuthorizationRequest,
        identity: AdminAuthVerificationResult.Authorized
    ): AdminAuthorizationDecision

    suspend fun verifyRestoredSessionAccess(
        appContext: Context,
        request: AdminAuthorizationRequest,
        identity: AdminAuthVerificationResult.Authorized
    ): AdminAuthorizationDecision

    suspend fun verifyCloudWriteAccess(
        appContext: Context,
        authAppId: String,
        identity: AdminAuthVerificationResult.Authorized
    ): Result<AdminAuthVerificationResult.Authorized>

    fun classifyFailure(
        throwable: Throwable?,
        uid: String,
        email: String,
        tenantId: String
    ): AdminAuthVerificationResult
}

/**
 * Default Spark-compatible authorization backend.
 *
 * Proves server-side authorization against the protected Firestore Security Rules boundary
 * (`/apps/{authAppId}/admin_auth_sessions/{uid}`) using an authenticated write + `Source.SERVER`
 * readback. Completely independent of Cloud Functions and compatible with future Blaze server-side
 * Security Rules / custom-claim enforcement without changing client login flows.
 */
object FirestoreRulesAdminAuthorizationBackend : AdminAuthorizationBackend {
    override val backendName: String = "FIREBASE_SECURITY_RULES"

    override suspend fun verifyLoginAccess(
        appContext: Context,
        request: AdminAuthorizationRequest,
        identity: AdminAuthVerificationResult.Authorized
    ): AdminAuthorizationDecision {
        val persistResult = persistProtectedSession(
            appContext = appContext,
            request = request,
            verifyFromServer = true
        )
        if (persistResult.isFailure) {
            val failureResult = classifyFailure(
                throwable = persistResult.exceptionOrNull(),
                uid = identity.uid,
                email = request.email,
                tenantId = identity.tenantId
            )
            // Fail closed: never grant Admin privileges locally when server-side
            // Firestore Security Rules verification could not complete.
            return AdminAuthorizationDecision.Denied(
                result = failureResult,
                shouldClearLocalSession = true,
                shouldSignOutFirebase = true
            )
        }

        val authorizedIdentity = identity.copy(
            email = request.email,
            appId = request.authAppId,
            isAdmin = true,
            tokenExpiryMillis = request.tokenExpiryMillis
        )
        return AdminAuthorizationDecision.Authorized(
            identity = authorizedIdentity,
            backendName = backendName
        )
    }

    override suspend fun verifyRestoredSessionAccess(
        appContext: Context,
        request: AdminAuthorizationRequest,
        identity: AdminAuthVerificationResult.Authorized
    ): AdminAuthorizationDecision {
        val remoteState = fetchProtectedSessionState(
            appContext = appContext,
            appId = request.authAppId,
            uid = identity.uid,
            source = Source.SERVER
        )
        return when (remoteState) {
            is FirestoreAuthStateResult.Active -> {
                AdminAuthorizationDecision.Authorized(
                    identity = identity,
                    backendName = backendName
                )
            }
            is FirestoreAuthStateResult.Unauthorized -> {
                AdminAuthorizationDecision.Denied(
                    result = AdminAuthVerificationResult.UnauthorizedAccount(
                        uid = identity.uid,
                        email = identity.email,
                        tenantId = identity.tenantId,
                        reason = "Unauthorized account: '${identity.email.ifBlank { identity.uid }}' is not authorized by Firebase Security Rules."
                    ),
                    shouldClearLocalSession = true,
                    shouldSignOutFirebase = true
                )
            }
            is FirestoreAuthStateResult.Revoked -> {
                AdminAuthorizationDecision.Denied(
                    result = AdminAuthVerificationResult.SessionExpired(remoteState.reason),
                    shouldClearLocalSession = true,
                    shouldSignOutFirebase = false
                )
            }
            is FirestoreAuthStateResult.Expired -> {
                AdminAuthorizationDecision.Denied(
                    result = AdminAuthVerificationResult.SessionExpired(remoteState.reason),
                    shouldClearLocalSession = true,
                    shouldSignOutFirebase = false
                )
            }
            is FirestoreAuthStateResult.Unavailable -> {
                AdminAuthorizationDecision.Denied(
                    result = AdminAuthVerificationResult.ConnectivityError(
                        message = "Unable to verify Admin session with Firebase (${remoteState.errorCode}). Check your connection and retry.",
                        errorCode = remoteState.errorCode
                    ),
                    shouldClearLocalSession = false,
                    shouldSignOutFirebase = false
                )
            }
            is FirestoreAuthStateResult.Missing -> {
                // Missing session record: prove protected write access directly against server rules.
                val persistResult = persistProtectedSession(
                    appContext = appContext,
                    request = request,
                    verifyFromServer = true
                )
                if (persistResult.isFailure) {
                    val failure = classifyFailure(
                        throwable = persistResult.exceptionOrNull(),
                        uid = identity.uid,
                        email = identity.email,
                        tenantId = identity.tenantId
                    )
                    val isUnauthorized = failure is AdminAuthVerificationResult.UnauthorizedAccount
                    AdminAuthorizationDecision.Denied(
                        result = failure,
                        shouldClearLocalSession = isUnauthorized,
                        shouldSignOutFirebase = isUnauthorized
                    )
                } else {
                    AdminAuthorizationDecision.Authorized(
                        identity = identity,
                        backendName = backendName
                    )
                }
            }
        }
    }

    override suspend fun verifyCloudWriteAccess(
        appContext: Context,
        authAppId: String,
        identity: AdminAuthVerificationResult.Authorized
    ): Result<AdminAuthVerificationResult.Authorized> {
        val remoteState = fetchProtectedSessionState(
            appContext = appContext,
            appId = authAppId,
            uid = identity.uid,
            source = Source.DEFAULT
        )
        return when (remoteState) {
            is FirestoreAuthStateResult.Unauthorized -> {
                Result.failure(
                    SecurityException(
                        "Unauthorized account: '${identity.email.ifBlank { identity.uid }}' is denied by Firebase Security Rules."
                    )
                )
            }
            is FirestoreAuthStateResult.Revoked -> {
                Result.failure(SecurityException(remoteState.reason))
            }
            is FirestoreAuthStateResult.Expired -> {
                Result.failure(SecurityException(remoteState.reason))
            }
            else -> Result.success(identity)
        }
    }

    override fun classifyFailure(
        throwable: Throwable?,
        uid: String,
        email: String,
        tenantId: String
    ): AdminAuthVerificationResult {
        val firestoreEx = AdminAuthStateRepository.extractFirestoreException(throwable)
        val firestoreCode = firestoreEx?.code
        return when {
            firestoreCode == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                throwable is SecurityException -> {
                AdminAuthVerificationResult.UnauthorizedAccount(
                    uid = uid,
                    email = email,
                    tenantId = tenantId,
                    reason = "Unauthorized account: '${email.ifBlank { uid }}' (UID '$uid') is not permitted by Firebase Security Rules to access the Admin Portal in tenant '$tenantId'."
                )
            }
            throwable is TimeoutCancellationException ||
                firestoreCode == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> {
                AdminAuthVerificationResult.ConnectivityError(
                    message = "Admin authorization timed out while verifying protected access with Firebase. Check your internet connection and retry.",
                    errorCode = "DEADLINE_EXCEEDED",
                    cause = throwable as? Exception
                )
            }
            firestoreCode == FirebaseFirestoreException.Code.UNAVAILABLE ||
                firestoreCode == FirebaseFirestoreException.Code.ABORTED ||
                firestoreCode == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ||
                throwable is IOException -> {
                val codeName = firestoreCode?.name ?: "UNAVAILABLE"
                AdminAuthVerificationResult.ConnectivityError(
                    message = "Unable to verify Admin authorization with Firebase ($codeName). Check your internet connection and retry.",
                    errorCode = codeName,
                    cause = throwable as? Exception
                )
            }
            firestoreCode != null -> {
                AdminAuthVerificationResult.ConnectivityError(
                    message = "Protected Firebase authorization check failed (${firestoreCode.name}): ${firestoreEx.localizedMessage ?: firestoreEx.message ?: "Please check your connection and try again."}",
                    errorCode = firestoreCode.name,
                    cause = firestoreEx
                )
            }
            else -> {
                val msg = throwable?.localizedMessage ?: throwable?.message ?: "Unable to verify protected Admin access with Firebase."
                AdminAuthVerificationResult.Error(
                    message = msg,
                    errorCode = "ERROR_ADMIN_AUTHORIZATION",
                    cause = throwable as? Exception
                )
            }
        }
    }

    private suspend fun persistProtectedSession(
        appContext: Context,
        request: AdminAuthorizationRequest,
        verifyFromServer: Boolean
    ): Result<Unit> {
        val override = AdminFirebaseAuthManager.protectedSessionPersistOverride
        if (override != null) {
            return override(
                appContext,
                request.authAppId,
                request.uid,
                request.email,
                request.displayName,
                request.firebaseAuthTenantId,
                request.firebaseProjectId,
                request.authMethod,
                request.sessionExpiresAtMs,
                request.tokenExpiryMillis,
                verifyFromServer
            )
        }
        return AdminAuthStateRepository.persistActiveSession(
            context = appContext,
            appId = request.authAppId,
            uid = request.uid,
            email = request.email,
            displayName = request.displayName,
            firebaseAuthTenantId = request.firebaseAuthTenantId,
            firebaseProjectId = request.firebaseProjectId,
            authMethod = request.authMethod,
            sessionExpiresAtMs = request.sessionExpiresAtMs,
            tokenExpiryMs = request.tokenExpiryMillis,
            verifyFromServer = verifyFromServer
        )
    }

    private suspend fun fetchProtectedSessionState(
        appContext: Context,
        appId: String,
        uid: String,
        source: Source
    ): FirestoreAuthStateResult {
        val override = AdminFirebaseAuthManager.protectedSessionFetchOverride
        if (override != null) {
            return override(appContext, appId, uid, source)
        }
        return AdminAuthStateRepository.fetchAndValidateRemoteSession(
            context = appContext,
            appId = appId,
            uid = uid,
            source = source
        )
    }
}

/**
 * Centralized, backend-independent Single-Admin Authorization Manager.
 *
 * Responsibilities:
 * 1. Single source of truth for local Admin session authorization checks (replacing scattered
 *    `AdminSessionManager.isSingleAdminSession && isFirebaseAdminVerified` checks).
 * 2. Centralized cloud authorization verification for login, session restore, and privileged
 *    Firestore/Storage writes via [AdminAuthorizationBackend].
 * 3. Seamless future Blaze migration readiness:
 *    - Works today on Firebase Spark Plan with zero Cloud Functions and UID-based Security Rules.
 *    - If a future Blaze backend introduces server-side custom claims or Cloud Function / Identity
 *      Platform authorization policies enforced by Security Rules, a single forced Firebase ID
 *      token refresh retry on `PERMISSION_DENIED` ensures newly minted server-side claims take
 *      effect automatically without changing Android login UI or requiring an APK update.
 *    - Strictly fail-closed: never assigns client-side privileges, never authorizes by email alone,
 *      and never introduces multiple Admin accounts or Super Admin roles.
 */
object AdminAuthorizationManager {

    @Volatile
    private var activeBackend: AdminAuthorizationBackend = FirestoreRulesAdminAuthorizationBackend

    fun getActiveBackendName(): String = activeBackend.backendName

    internal fun setBackendForTesting(backend: AdminAuthorizationBackend) {
        activeBackend = backend
    }

    internal fun resetBackendToDefault() {
        activeBackend = FirestoreRulesAdminAuthorizationBackend
    }

    /**
     * Single source of truth for whether the current local session represents the verified
     * Single Admin account. Requires an unexpired ADMIN session, verified Firebase authorization,
     * and a non-blank verified UID; always rejects logged-out users, Reviewers, and email-only
     * unverified states.
     */
    fun isAuthorizedAdminSession(
        context: Context?,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (context == null) return false
        if (!AdminSessionManager.isAdminLoggedIn(context, nowMs)) return false
        if (AdminSessionManager.isReviewerSession(context)) return false
        val verifiedUid = AdminSessionManager.getVerifiedFirebaseUid(context)
        val adminEmail = AdminSessionManager.getAdminEmail(context).trim().lowercase()
        val isAllowlisted = AdminSessionManager.ALLOWED_ADMIN_EMAILS.contains(adminEmail)
        val verifiedTenant = AdminSessionManager.getVerifiedFirebaseTenantId(context)
        val sessionApp = AdminSessionManager.getSessionAppId(context)
        val currentUser = try {
            FirebaseSyncManager.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (
            currentUser == null ||
            currentUser.isAnonymous ||
            currentUser.uid != verifiedUid ||
            verifiedTenant.isBlank() ||
            sessionApp.isBlank() ||
            !isAllowlisted
        ) return false
        val binding = TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = sessionApp,
            context = context
        )
        if (
            binding.firebaseAuthTenantId.isNotBlank() &&
            binding.firebaseAuthTenantId != verifiedTenant
        ) return false
        return AdminSessionManager.isSingleAdminSession(context) &&
            AdminSessionManager.isFirebaseAdminVerified(context) &&
            verifiedUid.isNotBlank()
    }

    /**
     * Strict runtime check matching the active signed-in Firebase Auth UID against the verified
     * local Single-Admin session. Safely returns false for null context or null/blank UID.
     */
    fun hasActiveVerifiedAdminSession(
        context: Context?,
        currentFirebaseUid: String?,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (context == null || currentFirebaseUid.isNullOrBlank()) return false
        return AdminSessionManager.hasActiveVerifiedAdminSession(
            context = context,
            currentFirebaseUid = currentFirebaseUid,
            nowMs = nowMs
        )
    }

    /**
     * Null-safe check verifying whether a [FirebaseUser] represents the currently verified
     * Single Admin session. Safely returns false when [context] or [user] is null, anonymous,
     * or has a UID that does not match the verified Admin session.
     */
    fun isAuthorizedUser(
        context: Context?,
        user: FirebaseUser?,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (context == null || user == null) return false
        if (user.isAnonymous) return false
        return hasActiveVerifiedAdminSession(
            context = context,
            currentFirebaseUid = user.uid,
            nowMs = nowMs
        )
    }

    fun canModifyProductionData(context: Context?): Boolean = isAuthorizedAdminSession(context)

    fun canAccessAdminTab(context: Context?, tabIndex: Int): Boolean {
        if (context == null) return false
        if (!AdminSessionManager.isAdminLoggedIn(context)) return false
        if (tabIndex in AdminSessionManager.ADMIN_ONLY_TABS) {
            return isAuthorizedAdminSession(context)
        }
        return AdminSessionManager.canAccessAdminTab(context, tabIndex)
    }

    fun canSwitchToApp(
        context: Context?,
        targetAppId: String,
        targetTenantId: String = ""
    ): Boolean {
        if (context == null) return false
        return AdminSessionManager.canSwitchToApp(context, targetAppId, targetTenantId)
    }

    fun classifyAuthorizationFailure(
        throwable: Throwable?,
        uid: String,
        email: String,
        tenantId: String
    ): AdminAuthVerificationResult {
        return activeBackend.classifyFailure(
            throwable = throwable,
            uid = uid,
            email = email,
            tenantId = tenantId
        )
    }

    /**
     * Verifies Admin authorization right after Firebase Authentication sign-in.
     *
     * If the backend denies access with [AdminAuthVerificationResult.UnauthorizedAccount] and
     * [refreshIdToken] is provided, performs at most one forced Firebase ID token refresh and
     * re-checks server authorization. This allows future Blaze server-side custom claims to
     * propagate cleanly without requiring an Android app update, while remaining strictly
     * fail-closed for unauthorized accounts on both Spark and Blaze.
     */
    suspend fun verifyLoginAuthorization(
        appContext: Context,
        request: AdminAuthorizationRequest,
        identity: AdminAuthVerificationResult.Authorized,
        refreshIdToken: (suspend () -> Result<Long>)? = null
    ): AdminAuthorizationDecision {
        val cleanRequestUid = request.uid.trim()
        val cleanIdentityUid = identity.uid.trim()
        if (cleanRequestUid.isBlank() || cleanIdentityUid.isBlank() || cleanRequestUid != cleanIdentityUid) {
            return AdminAuthorizationDecision.Denied(
                result = AdminAuthVerificationResult.Unauthenticated(
                    "Missing or mismatched Firebase UID; cannot authorize Admin login."
                ),
                shouldClearLocalSession = true,
                shouldSignOutFirebase = false
            )
        }
        val backend = activeBackend
        val initialDecision = backend.verifyLoginAccess(appContext, request, identity)
        if (initialDecision is AdminAuthorizationDecision.Authorized) {
            return initialDecision
        }
        val denied = initialDecision as AdminAuthorizationDecision.Denied
        if (denied.result !is AdminAuthVerificationResult.UnauthorizedAccount || refreshIdToken == null) {
            return denied
        }

        val refreshResult = runCatching { refreshIdToken() }.getOrElse { Result.failure(it) }
        if (refreshResult.isFailure) {
            return denied
        }
        val updatedExpiry = refreshResult.getOrDefault(request.tokenExpiryMillis)
            .takeIf { it > 0L } ?: request.tokenExpiryMillis
        val refreshedRequest = request.copy(tokenExpiryMillis = updatedExpiry)
        val refreshedIdentity = identity.copy(tokenExpiryMillis = updatedExpiry)

        return when (val retryDecision = backend.verifyLoginAccess(appContext, refreshedRequest, refreshedIdentity)) {
            is AdminAuthorizationDecision.Authorized -> retryDecision.copy(tokenRefreshed = true)
            is AdminAuthorizationDecision.Denied -> retryDecision
        }
    }

    /**
     * Verifies Admin authorization when restoring a persisted session on app restart or resume.
     * Supports the same single forced ID token refresh retry on `PERMISSION_DENIED` for future
     * Blaze claim updates, failing closed whenever the server denies access.
     */
    suspend fun verifyRestoredSessionAuthorization(
        appContext: Context,
        request: AdminAuthorizationRequest,
        identity: AdminAuthVerificationResult.Authorized,
        refreshIdToken: (suspend () -> Result<Long>)? = null
    ): AdminAuthorizationDecision {
        val cleanRequestUid = request.uid.trim()
        val cleanIdentityUid = identity.uid.trim()
        if (cleanRequestUid.isBlank() || cleanIdentityUid.isBlank() || cleanRequestUid != cleanIdentityUid) {
            return AdminAuthorizationDecision.Denied(
                result = AdminAuthVerificationResult.Unauthenticated(
                    "Missing or mismatched Firebase UID; cannot restore Admin session."
                ),
                shouldClearLocalSession = true,
                shouldSignOutFirebase = false
            )
        }
        val backend = activeBackend
        val initialDecision = backend.verifyRestoredSessionAccess(appContext, request, identity)
        if (initialDecision is AdminAuthorizationDecision.Authorized) {
            return initialDecision
        }
        val denied = initialDecision as AdminAuthorizationDecision.Denied
        if (denied.result !is AdminAuthVerificationResult.UnauthorizedAccount || refreshIdToken == null) {
            return denied
        }

        val refreshResult = runCatching { refreshIdToken() }.getOrElse { Result.failure(it) }
        if (refreshResult.isFailure) {
            return denied
        }
        val updatedExpiry = refreshResult.getOrDefault(request.tokenExpiryMillis)
            .takeIf { it > 0L } ?: request.tokenExpiryMillis
        val refreshedRequest = request.copy(tokenExpiryMillis = updatedExpiry)
        val refreshedIdentity = identity.copy(tokenExpiryMillis = updatedExpiry)

        return when (val retryDecision = backend.verifyRestoredSessionAccess(appContext, refreshedRequest, refreshedIdentity)) {
            is AdminAuthorizationDecision.Authorized -> retryDecision.copy(tokenRefreshed = true)
            is AdminAuthorizationDecision.Denied -> retryDecision
        }
    }

    /**
     * Verifies Admin cloud authorization before executing privileged Firestore/Storage writes.
     * Supports a single forced ID token refresh retry when the server returns a permission denial,
     * failing closed if still denied.
     */
    suspend fun verifyCloudWriteAuthorization(
        appContext: Context,
        authAppId: String,
        identity: AdminAuthVerificationResult.Authorized,
        refreshIdToken: (suspend () -> Result<Long>)? = null
    ): Result<AdminAuthVerificationResult.Authorized> {
        if (identity.uid.isBlank()) {
            return Result.failure(
                SecurityException("Missing Firebase UID; Admin cloud write denied.")
            )
        }
        val backend = activeBackend
        val initialResult = backend.verifyCloudWriteAccess(appContext, authAppId, identity)
        if (initialResult.isSuccess || refreshIdToken == null) {
            return initialResult
        }
        val errorMsg = initialResult.exceptionOrNull()?.message.orEmpty()
        val isPermissionDenial = errorMsg.contains("Unauthorized", ignoreCase = true) ||
            errorMsg.contains("denied", ignoreCase = true)
        if (!isPermissionDenial) {
            return initialResult
        }

        val refreshResult = runCatching { refreshIdToken() }.getOrElse { Result.failure(it) }
        if (refreshResult.isFailure) {
            return initialResult
        }
        val updatedExpiry = refreshResult.getOrDefault(identity.tokenExpiryMillis)
            .takeIf { it > 0L } ?: identity.tokenExpiryMillis
        val refreshedIdentity = identity.copy(tokenExpiryMillis = updatedExpiry)
        return backend.verifyCloudWriteAccess(appContext, authAppId, refreshedIdentity)
    }
}
