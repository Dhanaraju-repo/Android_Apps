package com.example.util

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.SampleData
import com.example.model.TenantAccountIdentity
import com.example.model.TenantAuthBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

sealed class AdminAuthVerificationResult {
    data class Authorized(
        val uid: String,
        val email: String,
        val tenantId: String,
        val appId: String,
        val isAdmin: Boolean = true,
        val tokenExpiryMillis: Long = 0L
    ) : AdminAuthVerificationResult()

    data class Unauthenticated(val reason: String) : AdminAuthVerificationResult()

    data class SessionExpired(val reason: String) : AdminAuthVerificationResult()

    data class UnauthorizedAccount(
        val uid: String = "",
        val email: String = "",
        val tenantId: String = "",
        val reason: String
    ) : AdminAuthVerificationResult()

    data class ConnectivityError(
        val message: String,
        val errorCode: String = "UNAVAILABLE",
        val cause: Exception? = null
    ) : AdminAuthVerificationResult()

    data class TenantMismatch(
        val expectedTenantId: String,
        val actualTenantId: String?,
        val reason: String
    ) : AdminAuthVerificationResult()

    data class ProjectMismatch(
        val expectedProjectId: String,
        val actualProjectId: String?,
        val reason: String
    ) : AdminAuthVerificationResult()

    data class Error(
        val message: String,
        val errorCode: String = "",
        val cause: Exception? = null
    ) : AdminAuthVerificationResult()
}

sealed class AdminPasswordResetResult {
    data class EmailSent(
        val maskedEmail: String,
        val tenantId: String,
        val appId: String,
        val message: String
    ) : AdminPasswordResetResult()

    data class InvalidEmail(
        val message: String,
        val errorCode: String = "ERROR_INVALID_EMAIL"
    ) : AdminPasswordResetResult()

    data class UnauthorizedEmail(
        val message: String,
        val errorCode: String = "ERROR_UNAUTHORIZED_ADMIN_EMAIL"
    ) : AdminPasswordResetResult()

    data class ProjectMismatch(
        val expectedProjectId: String,
        val actualProjectId: String?,
        val message: String
    ) : AdminPasswordResetResult()

    data class Error(
        val message: String,
        val errorCode: String = "",
        val cause: Exception? = null
    ) : AdminPasswordResetResult()
}

/**
 * Single-Admin Firebase Spark Authentication & Authorization Manager.
 *
 * Security & Architecture invariants:
 * - Zero Cloud Functions (`syncSuperAdminClaims`, `setTenantAdminRole`) or custom claim checks.
 * - Verifies Firebase Authentication identity (non-anonymous UID, unexpired ID token, exact
 *   Identity Platform tenant `firebase.tenant`, matching Firebase project), then proves
 *   authorization through an actual protected Firestore Security Rules write + `Source.SERVER`
 *   readback at `/apps/{authAppId}/admin_auth_sessions/{uid}`.
 * - Fails closed on `PERMISSION_DENIED` ([AdminAuthVerificationResult.UnauthorizedAccount]) and
 *   surfaces network/timeout failures clearly ([AdminAuthVerificationResult.ConnectivityError]).
 */
object AdminFirebaseAuthManager {
    private const val TAG = "AdminFirebaseAuth"
    private const val AUTH_OPERATION_TIMEOUT_MS = 15_000L
    private const val FIRESTORE_CONFIG_TIMEOUT_MS = 500L
    private const val VERIFIED_SESSION_CACHE_TTL_MS = 120_000L

    private data class VerifiedAdminSessionCacheEntry(
        val uid: String,
        val email: String,
        val tenantId: String,
        val authAppId: String,
        val tokenExpiryMillis: Long,
        val verifiedAtMs: Long
    )

    private val authFlowInProgress = AtomicBoolean(false)
    private val restoreCoalesceLock = Any()
    private val restoreMutex = Mutex()

    @Volatile
    private var verifiedSessionCache: VerifiedAdminSessionCacheEntry? = null

    @Volatile
    private var inFlightRestoreKey: String? = null

    @Volatile
    private var inFlightRestoreDeferred: CompletableDeferred<AdminAuthVerificationResult>? = null

    /**
     * Clears the in-memory verified Admin session cache (called on explicit logout, remote revocation,
     * unauthorized account detection, or test resets).
     */
    fun invalidateVerifiedSessionCache(reason: String = "") {
        verifiedSessionCache = null
        if (reason.isNotBlank()) {
            try {
                Log.d(TAG, "Invalidated verified Admin session cache ($reason)")
            } catch (_: Throwable) {}
        }
    }

    private fun cacheVerifiedAdminSession(
        uid: String,
        email: String,
        tenantId: String,
        authAppId: String,
        tokenExpiryMillis: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (uid.isBlank() || tenantId.isBlank() || authAppId.isBlank()) return
        verifiedSessionCache = VerifiedAdminSessionCacheEntry(
            uid = uid.trim(),
            email = email.trim().lowercase(),
            tenantId = tenantId.trim(),
            authAppId = TenantAuthManager.normalizeInternalAppId(authAppId),
            tokenExpiryMillis = tokenExpiryMillis,
            verifiedAtMs = nowMs
        )
    }

    private fun getValidCachedAdminSession(
        appContext: Context,
        expectedUid: String,
        expectedTenantId: String?,
        expectedAuthAppId: String,
        nowMs: Long = System.currentTimeMillis()
    ): VerifiedAdminSessionCacheEntry? {
        val entry = verifiedSessionCache ?: return null
        val normalizedAuthApp = TenantAuthManager.normalizeInternalAppId(expectedAuthAppId)
        val withinCacheTtl = (nowMs - entry.verifiedAtMs) in 0L until VERIFIED_SESSION_CACHE_TTL_MS
        val tokenNotImminentExpiry = entry.tokenExpiryMillis <= 0L || (nowMs + 60_000L) < entry.tokenExpiryMillis
        val matchesUid = entry.uid == expectedUid.trim()
        val matchesTenant = expectedTenantId.isNullOrBlank() || entry.tenantId == expectedTenantId.trim()
        val matchesAuthApp = entry.authAppId == normalizedAuthApp
        if (withinCacheTtl &&
            tokenNotImminentExpiry &&
            matchesUid &&
            matchesTenant &&
            matchesAuthApp &&
            AdminSessionManager.isAdminLoggedIn(appContext, nowMs)
        ) {
            return entry
        }
        return null
    }

    /**
     * Strict server-backed check determining whether [user] is the currently authenticated,
     * unexpired, allowlisted Single-Admin user bound to the primary Identity Platform Admin tenant.
     *
     * Used across navigation transitions (e.g., Admin Panel -> Home or switching exam apps) so
     * student per-app tenant enforcement never accidentally signs out the verified Admin session.
     * Never grants access based on frontend state alone; requires live non-anonymous FirebaseUser
     * UID, allowlisted Admin email, verified local Admin session, and exact Admin tenantId.
     */
    fun isActiveVerifiedSingleAdminUser(
        context: Context,
        user: FirebaseUser?
    ): Boolean {
        if (user == null || user.isAnonymous) return false
        val appContext = context.applicationContext ?: context
        if (!AdminSessionManager.hasActiveVerifiedAdminSession(appContext, user.uid)) return false
        val normalizedEmail = user.email?.trim()?.lowercase().orEmpty()
        if (normalizedEmail.isBlank() || normalizedEmail !in AdminSessionManager.ALLOWED_ADMIN_EMAILS) return false
        val actualTenant = user.tenantId?.trim().orEmpty()
        if (actualTenant.isBlank()) return false
        val sessionAppId = AdminSessionManager.getSessionAppId(appContext)
            .ifBlank { TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID }
        val expectedAdminTenant = try {
            resolveAdminAuthBinding(sessionAppId, null, appContext).firebaseAuthTenantId
        } catch (_: Throwable) {
            TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID
        }
        return actualTenant == expectedAdminTenant ||
            actualTenant == TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID
    }

    internal fun isTransientConnectivityFailure(error: Throwable?): Boolean {
        if (error == null) return false
        if (error is TimeoutCancellationException || error is IOException) return true
        val firestoreErr = AdminAuthStateRepository.extractFirestoreException(error)
        if (firestoreErr != null) {
            return firestoreErr.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                firestoreErr.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
                firestoreErr.code == FirebaseFirestoreException.Code.ABORTED ||
                firestoreErr.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
        }
        val msg = error.message.orEmpty().lowercase()
        val isConnectivityMsg = msg.contains("network") ||
            msg.contains("timed out") ||
            msg.contains("timeout") ||
            msg.contains("unavailable") ||
            msg.contains("offline") ||
            msg.contains("unable to resolve host") ||
            msg.contains("failed to connect")
        return isConnectivityMsg && error !is SecurityException
    }

    /**
     * Deterministic test hooks so unit/Robolectric tests can exercise protected Firestore
     * authorization (Authorized / PERMISSION_DENIED / UNAVAILABLE) without live Firebase calls.
     */
    internal var protectedSessionPersistOverride: (suspend (
        context: Context,
        appId: String,
        uid: String,
        email: String,
        displayName: String,
        firebaseAuthTenantId: String,
        firebaseProjectId: String,
        authMethod: String,
        sessionExpiresAtMs: Long,
        tokenExpiryMs: Long,
        verifyFromServer: Boolean
    ) -> Result<Unit>)? = null

    internal var protectedSessionFetchOverride: (suspend (
        context: Context,
        appId: String,
        uid: String,
        source: Source
    ) -> FirestoreAuthStateResult)? = null

    fun isAuthFlowInProgress(): Boolean = authFlowInProgress.get()

    private fun isProvisionedAdminBinding(binding: TenantAuthBinding): Boolean =
        binding.identityPlatformProvisioned ||
            binding.firebaseAuthTenantId == TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID ||
            binding.firebaseAuthTenantId == TenantAuthBinding.AP_DSC_EN_FIREBASE_TENANT_ID

    /**
     * Resolves the Firebase Identity Platform tenant binding used for Admin authentication.
     * Under multi-tenancy, if the UI selects an app whose tenant is unprovisioned or mapped to a
     * different Firebase project flavor, Admin authentication runs against this APK's own
     * provisioned home tenant (`BuildConfig.TENANT_ID` / `BuildConfig.APPLICATION_ID`).
     */
    internal fun resolveAdminAuthBinding(
        requestedAppId: String,
        actualProjectId: String?,
        context: Context? = null
    ): TenantAuthBinding {
        // "ALL" is a virtual selector meaning "all apps" — it has no Firebase project of its own.
        // Resolve to the primary/admin home binding so project validation passes correctly.
        val effectiveAppId = if (requestedAppId.equals("ALL", ignoreCase = true)) {
            TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID
        } else {
            requestedAppId
        }

        val candidate = TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = effectiveAppId,
            context = context
        )
        val candidateProjectMatches = actualProjectId.isNullOrBlank() || candidate.firebaseProjectId == actualProjectId
        if (isProvisionedAdminBinding(candidate) && candidateProjectMatches) {
            return candidate
        }

        val buildTenantId = try { BuildConfig.TENANT_ID } catch (_: Exception) { "" }
        val buildAppId = try { BuildConfig.APP_ID } catch (_: Exception) { "" }
        val homeInternalId = when {
            buildTenantId.isNotBlank() && buildTenantId != "tenant_default" ->
                TenantAuthManager.normalizeInternalAppId(buildTenantId)
            buildAppId.isNotBlank() && buildAppId != "com.aistudio.syllabus.groups" && buildAppId != "appsc-group2" ->
                TenantAuthManager.normalizeInternalAppId(buildAppId)
            else -> TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID
        }
        val homeBinding = TenantAuthManager.resolveBindingForAppId(homeInternalId)
        val homeProjectMatches = actualProjectId.isNullOrBlank() || homeBinding.firebaseProjectId == actualProjectId
        return if (isProvisionedAdminBinding(homeBinding) && homeProjectMatches) {
            homeBinding
        } else {
            candidate
        }
    }

    /** Checks a refreshed Firebase Google identity against the verified Admin email allowlist. */
    internal fun isAuthorizedGoogleAdminIdentity(email: String?, emailVerified: Boolean): Boolean {
        val normalizedEmail = email?.trim()?.lowercase().orEmpty()
        return emailVerified && normalizedEmail in AdminSessionManager.ALLOWED_ADMIN_EMAILS
    }

    /**
     * Evaluates Firebase Authentication identity and tenant isolation claims without requiring
     * Cloud Function custom claims (`admin`/`superAdmin`) or trusting email addresses.
     * Admin authorization is enforced server-side by Firestore & Storage Security Rules.
     */
    fun evaluateTokenIdentity(
        uid: String?,
        email: String?,
        userTenantId: String?,
        claims: Map<String, Any?>,
        expectedAppId: String,
        expectedTenantId: String,
        allowSingleAdminCrossApp: Boolean = false,
        tokenExpiryMillis: Long = 0L,
        isAnonymous: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): AdminAuthVerificationResult {
        val cleanUid = uid?.trim().orEmpty()
        if (cleanUid.isBlank() || isAnonymous) {
            return AdminAuthVerificationResult.Unauthenticated(
                "No signed-in non-anonymous Firebase user session."
            )
        }

        if (tokenExpiryMillis > 0L && nowMs >= tokenExpiryMillis) {
            return AdminAuthVerificationResult.SessionExpired(
                "Firebase Admin authentication token has expired. Please sign in again."
            )
        }

        val firebaseClaimMap = claims["firebase"] as? Map<*, *>
        val claimTenantId = firebaseClaimMap?.get("tenant")?.toString()?.trim().orEmpty()
        val resolvedTenantId = claimTenantId.ifBlank { userTenantId?.trim().orEmpty() }
        val normalizedExpectedTenant = expectedTenantId.trim()
        val normalizedExpectedApp = expectedAppId.trim()

        if (normalizedExpectedTenant.isBlank() || resolvedTenantId.isBlank()) {
            return AdminAuthVerificationResult.TenantMismatch(
                expectedTenantId = normalizedExpectedTenant,
                actualTenantId = resolvedTenantId.ifBlank { null },
                reason = "Signed-in Firebase tenant '${resolvedTenantId.ifBlank { "none" }}' does not match required tenant '$normalizedExpectedTenant' for app '$normalizedExpectedApp'."
            )
        }

        val tenantMatchesExactly = resolvedTenantId == normalizedExpectedTenant
        val permittedViaPrimarySingleAdminTenant =
            allowSingleAdminCrossApp && resolvedTenantId == TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID

        if (!tenantMatchesExactly && !permittedViaPrimarySingleAdminTenant) {
            return AdminAuthVerificationResult.TenantMismatch(
                expectedTenantId = normalizedExpectedTenant,
                actualTenantId = resolvedTenantId,
                reason = "Signed-in Firebase tenant '$resolvedTenantId' does not match required tenant '$normalizedExpectedTenant' for app '$normalizedExpectedApp'."
            )
        }

        return AdminAuthVerificationResult.Authorized(
            uid = cleanUid,
            email = email.orEmpty(),
            tenantId = resolvedTenantId,
            appId = normalizedExpectedApp,
            isAdmin = true,
            tokenExpiryMillis = tokenExpiryMillis
        )
    }

    /**
     * Refreshes `tenant_auth_configs/{appId}` from Firestore with a bounded timeout so login
     * verifies live Firestore mapping without blocking indefinitely when offline.
     */
    private suspend fun refreshTenantConfigBestEffort(appId: String, context: Context) {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val configPath = "tenant_auth_configs/$normalizedAppId"
        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.FIRESTORE_TENANT_SYNC,
            status = AdminAuthStepStatus.STARTED,
            summary = "Syncing tenant auth config from Firestore",
            details = mapOf(
                "firestorePath" to configPath,
                "databaseId" to FirebaseSyncManager.FIRESTORE_DATABASE_ID
            ),
            context = context
        )
        try {
            withTimeout(FIRESTORE_CONFIG_TIMEOUT_MS) {
                val doc = FirebaseSyncManager.firestore
                    .collection("tenant_auth_configs")
                    .document(normalizedAppId)
                    .get()
                    .await()
                if (doc.exists()) {
                    val fbTenantId = doc.getString("firebaseAuthTenantId")?.trim().orEmpty()
                    val fbProjectId = doc.getString("firebaseProjectId")?.trim().orEmpty()
                    if (fbTenantId.isNotBlank()) {
                        val base = TenantAuthManager.resolveBindingForAppId(normalizedAppId)
                        val updated = base.copy(
                            firebaseAuthTenantId = fbTenantId,
                            firebaseProjectId = fbProjectId.takeIf { it.isNotBlank() } ?: base.firebaseProjectId,
                            isTenantAuthEnabled = doc.getBoolean("isTenantAuthEnabled") ?: base.isTenantAuthEnabled,
                            isIdentityPlatformEnabled = doc.getBoolean("isIdentityPlatformEnabled") ?: base.isIdentityPlatformEnabled,
                            identityPlatformProvisioned = base.identityPlatformProvisioned || (doc.getBoolean("identityPlatformProvisioned") ?: false)
                        )
                        TenantAuthManager.updateAdminOverride(updated, isRemoteSync = true)
                        AdminAuthDebugLogger.logStep(
                            stage = AdminAuthStage.FIRESTORE_TENANT_SYNC,
                            status = AdminAuthStepStatus.SUCCESS,
                            summary = "Loaded live tenant config from Firestore",
                            details = mapOf(
                                "firestorePath" to configPath,
                                "firebaseAuthTenantId" to fbTenantId,
                                "firebaseProjectId" to updated.firebaseProjectId
                            ),
                            context = context
                        )
                    } else {
                        AdminAuthDebugLogger.logStep(
                            stage = AdminAuthStage.FIRESTORE_TENANT_SYNC,
                            status = AdminAuthStepStatus.WARNING,
                            summary = "Firestore tenant_auth_configs doc missing firebaseAuthTenantId; using bundled mapping",
                            details = mapOf("firestorePath" to configPath),
                            context = context
                        )
                    }
                } else {
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.FIRESTORE_TENANT_SYNC,
                        status = AdminAuthStepStatus.WARNING,
                        summary = "No live tenant_auth_configs doc in Firestore; using bundled mapping",
                        details = mapOf("firestorePath" to configPath),
                        context = context
                    )
                }
            }
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            Log.w(TAG, "Timed out refreshing $configPath; using verified bundled tenant mapping.")
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIRESTORE_TENANT_SYNC,
                status = AdminAuthStepStatus.WARNING,
                summary = "Timed out (${FIRESTORE_CONFIG_TIMEOUT_MS}ms) reading Firestore tenant config; falling back to bundled mapping",
                errorCode = "DEADLINE_EXCEEDED",
                details = mapOf("firestorePath" to configPath),
                context = context
            )
        } catch (e: Exception) {
            Log.w(TAG, "Skipping live $configPath refresh (${e.message}); using verified bundled mapping.")
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIRESTORE_TENANT_SYNC,
                status = AdminAuthStepStatus.WARNING,
                summary = "Firestore tenant config sync skipped (${e.message ?: e::class.java.simpleName}); using bundled mapping",
                errorCode = e::class.java.simpleName,
                details = mapOf("firestorePath" to configPath),
                context = context
            )
        }
    }

    private suspend fun refreshCurrentUserTokenExpiry(auth: FirebaseAuth): Result<Long> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("No signed-in Firebase user for token refresh."))
        return try {
            val tokenResult = withTimeout(AUTH_OPERATION_TIMEOUT_MS) {
                currentUser.getIdToken(true).await()
            }
            Result.success(tokenResult.expirationTimestamp * 1_000L)
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun classifyProtectedVerificationFailure(
        throwable: Throwable?,
        uid: String,
        email: String,
        tenantId: String
    ): AdminAuthVerificationResult = AdminAuthorizationManager.classifyAuthorizationFailure(
        throwable = throwable,
        uid = uid,
        email = email,
        tenantId = tenantId
    )

    private suspend fun establishLocalVerifiedAdminSession(
        appContext: Context,
        result: AdminAuthVerificationResult.Authorized,
        authBinding: TenantAuthBinding,
        fallbackEmail: String,
        displayName: String?,
        nowMs: Long,
        sessionExpiresAtMs: Long
    ) {
        val resolvedEmail = result.email.ifBlank { fallbackEmail.trim() }
        val homeAppId = authBinding.internalAppTenantId

        AdminSessionManager.setAdminLoggedIn(
            context = appContext,
            loggedIn = true,
            email = resolvedEmail,
            role = AdminRole.ADMIN,
            displayName = displayName,
            sessionAppId = homeAppId,
            sessionTtlMs = (sessionExpiresAtMs - nowMs).coerceAtLeast(1_000L),
            nowMs = nowMs
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = appContext,
            verified = true,
            uid = result.uid,
            tenantId = result.tenantId,
            appId = homeAppId,
            tokenExpiryMillis = result.tokenExpiryMillis
        )
        cacheVerifiedAdminSession(
            uid = result.uid,
            email = resolvedEmail,
            tenantId = result.tenantId,
            authAppId = homeAppId,
            tokenExpiryMillis = result.tokenExpiryMillis,
            nowMs = nowMs
        )
        val identity = TenantAccountIdentity(
            firebaseProjectId = authBinding.firebaseProjectId,
            firebaseAuthTenantId = result.tenantId,
            appId = homeAppId,
            uid = result.uid
        )
        try {
            TenantLocalDataIsolation.prepareForIdentity(
                context = appContext,
                appId = homeAppId,
                identity = identity,
                forceClear = false
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to sync local isolation scope for admin session: ${e.message}")
        }
        SampleData.syncAuthenticatedAdminProfile(
            context = appContext,
            uid = result.uid,
            email = resolvedEmail,
            displayName = displayName,
            appId = homeAppId,
            firebaseAuthTenantId = result.tenantId,
            firebaseProjectId = authBinding.firebaseProjectId
        )
        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.LOCAL_SESSION_PERSIST,
            status = AdminAuthStepStatus.SUCCESS,
            summary = "Persisted local Single-Admin session & tenant isolation scope",
            details = mapOf(
                "role" to AdminRole.ADMIN.name,
                "appId" to homeAppId,
                "tenantId" to result.tenantId,
                "uid" to result.uid
            ),
            context = appContext
        )
    }

    private suspend fun verifyProtectedAccessAndEstablishSession(
        appContext: Context,
        auth: FirebaseAuth,
        authBinding: TenantAuthBinding,
        identityResult: AdminAuthVerificationResult.Authorized,
        fallbackEmail: String,
        displayName: String?,
        authMethod: String
    ): AdminAuthVerificationResult {
        val resolvedEmail = identityResult.email.ifBlank { fallbackEmail.trim() }
        val resolvedDisplayName = displayName?.takeIf { it.isNotBlank() }
            ?: AdminSessionManager.ADMIN_NAME
        val nowMs = System.currentTimeMillis()
        val sessionExpiresAtMs = nowMs + AdminSessionManager.DEFAULT_SESSION_TTL_MS

        val authRequest = AdminAuthorizationRequest(
            uid = identityResult.uid,
            email = resolvedEmail,
            displayName = resolvedDisplayName,
            authAppId = authBinding.internalAppTenantId,
            firebaseAuthTenantId = identityResult.tenantId,
            firebaseProjectId = authBinding.firebaseProjectId,
            authMethod = authMethod,
            sessionExpiresAtMs = sessionExpiresAtMs,
            tokenExpiryMillis = identityResult.tokenExpiryMillis
        )

        val decision = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = appContext,
            request = authRequest,
            identity = identityResult,
            refreshIdToken = { refreshCurrentUserTokenExpiry(auth) }
        )

        if (decision is AdminAuthorizationDecision.Denied) {
            val failureResult = decision.result
            val errCode = when (failureResult) {
                is AdminAuthVerificationResult.UnauthorizedAccount -> "PERMISSION_DENIED"
                is AdminAuthVerificationResult.ConnectivityError -> failureResult.errorCode
                is AdminAuthVerificationResult.Error -> failureResult.errorCode
                else -> "ERROR_ADMIN_AUTHORIZATION"
            }
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.ROLE_CLAIM_EVALUATION,
                status = AdminAuthStepStatus.FAILURE,
                summary = formatUserFriendlyAuthError(
                    result = failureResult,
                    targetAppId = authBinding.internalAppTenantId,
                    targetTenantId = authBinding.firebaseAuthTenantId
                ),
                errorCode = errCode,
                details = mapOf(
                    "uid" to identityResult.uid,
                    "email" to AdminAuthDebugLogger.maskEmail(resolvedEmail),
                    "tenantId" to identityResult.tenantId,
                    "authBackend" to AdminAuthorizationManager.getActiveBackendName()
                ),
                context = appContext
            )
            if (decision.shouldSignOutFirebase) {
                clearSignedInTenantSession(auth, authBinding.internalAppTenantId, appContext)
            }
            if (decision.shouldClearLocalSession) {
                AdminSessionManager.setAdminLoggedIn(appContext, false)
            }
            return failureResult
        }

        val authorizedDecision = decision as AdminAuthorizationDecision.Authorized
        val authorizedResult = authorizedDecision.identity
        establishLocalVerifiedAdminSession(
            appContext = appContext,
            result = authorizedResult,
            authBinding = authBinding,
            fallbackEmail = resolvedEmail,
            displayName = resolvedDisplayName,
            nowMs = nowMs,
            sessionExpiresAtMs = sessionExpiresAtMs
        )
        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.ROLE_CLAIM_EVALUATION,
            status = AdminAuthStepStatus.SUCCESS,
            summary = "Single-Admin UID authorization confirmed (${authorizedDecision.backendName})",
            details = mapOf(
                "uid" to authorizedResult.uid,
                "tenantId" to authorizedResult.tenantId,
                "appId" to authorizedResult.appId,
                "authBackend" to authorizedDecision.backendName,
                "tokenRefreshed" to authorizedDecision.tokenRefreshed.toString()
            ),
            context = appContext
        )
        return authorizedResult
    }

    suspend fun signInAdminWithEmailPassword(
        context: Context,
        appId: String = SampleData.currentActiveAppId.value,
        email: String,
        password: String
    ): AdminAuthVerificationResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val normalizedEmail = email.trim()
        AdminAuthDebugLogger.startAttempt(
            flowName = "EMAIL_PASSWORD_LOGIN",
            appId = appId,
            email = normalizedEmail,
            context = appContext
        )

        if (normalizedEmail.isBlank() || password.isEmpty()) {
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.INPUT_VALIDATION,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Admin email or password is empty",
                errorCode = "ERROR_EMPTY_CREDENTIALS",
                context = appContext
            )
            return@withContext AdminAuthVerificationResult.Error(
                message = "Admin email and password are required.",
                errorCode = "ERROR_EMPTY_CREDENTIALS"
            )
        }
        if (!normalizedEmail.contains("@") || !normalizedEmail.contains(".")) {
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.INPUT_VALIDATION,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Admin email failed syntax check",
                errorCode = "ERROR_INVALID_EMAIL",
                details = mapOf("email" to AdminAuthDebugLogger.maskEmail(normalizedEmail)),
                context = appContext
            )
            return@withContext AdminAuthVerificationResult.Error(
                message = "Please enter a valid admin email address.",
                errorCode = "ERROR_INVALID_EMAIL"
            )
        }
        val normalizedLowerEmail = normalizedEmail.lowercase()
        if (normalizedLowerEmail !in AdminSessionManager.ALLOWED_ADMIN_EMAILS) {
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.INPUT_VALIDATION,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Admin email is not in authorized admin allowlist",
                errorCode = "ERROR_UNAUTHORIZED_ADMIN_EMAIL",
                details = mapOf("email" to AdminAuthDebugLogger.maskEmail(normalizedEmail)),
                context = appContext
            )
            return@withContext AdminAuthVerificationResult.UnauthorizedAccount(
                email = normalizedEmail,
                reason = "Access denied. Only ${AdminSessionManager.ALLOWED_ADMIN_EMAILS.first()} is authorized to access the Admin Panel."
            )
        }
        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.INPUT_VALIDATION,
            status = AdminAuthStepStatus.SUCCESS,
            summary = "Credentials format validated",
            details = mapOf("email" to AdminAuthDebugLogger.maskEmail(normalizedEmail)),
            context = appContext
        )

        authFlowInProgress.set(true)
        try {
            TenantAuthManager.ensureInitialized(appContext)
            refreshTenantConfigBestEffort(appId, appContext)

            val auth = FirebaseSyncManager.auth
            val actualProjectId = auth.app.options.projectId
            val binding = resolveAdminAuthBinding(
                requestedAppId = appId,
                actualProjectId = actualProjectId,
                context = appContext
            )
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.TENANT_CONFIG_RESOLVE,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Resolved Admin auth tenant binding for app '${binding.internalAppTenantId}'",
                details = mapOf(
                    "requestedAppId" to appId,
                    "appId" to binding.internalAppTenantId,
                    "expectedTenantId" to binding.firebaseAuthTenantId,
                    "expectedProjectId" to binding.firebaseProjectId
                ),
                context = appContext
            )
            if (!actualProjectId.isNullOrBlank() && actualProjectId != binding.firebaseProjectId) {
                val reason = "Firebase project mismatch: app '${binding.internalAppTenantId}' requires project '${binding.firebaseProjectId}', but APK is configured for '$actualProjectId'."
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.FIREBASE_PROJECT_CHECK,
                    status = AdminAuthStepStatus.FAILURE,
                    summary = reason,
                    errorCode = "ERROR_PROJECT_MISMATCH",
                    details = mapOf(
                        "expectedProjectId" to binding.firebaseProjectId,
                        "actualProjectId" to actualProjectId
                    ),
                    context = appContext
                )
                return@withContext AdminAuthVerificationResult.ProjectMismatch(
                    expectedProjectId = binding.firebaseProjectId,
                    actualProjectId = actualProjectId,
                    reason = reason
                )
            }
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_PROJECT_CHECK,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Firebase project matches '${binding.firebaseProjectId}'",
                details = mapOf("projectId" to (actualProjectId ?: binding.firebaseProjectId)),
                context = appContext
            )

            TenantAuthManager.configureAuthForTenant(
                auth = auth,
                appIdOverride = binding.internalAppTenantId,
                context = appContext
            )
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_TENANT_BIND,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Bound FirebaseAuth to tenant '${auth.tenantId ?: binding.firebaseAuthTenantId}'",
                details = mapOf("boundTenantId" to (auth.tenantId ?: "null")),
                context = appContext
            )

            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.STARTED,
                summary = "Calling FirebaseAuth.signInWithEmailAndPassword",
                details = mapOf(
                    "email" to AdminAuthDebugLogger.maskEmail(normalizedEmail),
                    "tenantId" to (auth.tenantId ?: binding.firebaseAuthTenantId)
                ),
                context = appContext
            )
            val authResult = withTimeout(AUTH_OPERATION_TIMEOUT_MS) {
                auth.signInWithEmailAndPassword(normalizedEmail, password).await()
            }
            val signedInUser = authResult.user ?: auth.currentUser
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Firebase Auth sign-in succeeded",
                details = mapOf(
                    "uid" to (signedInUser?.uid ?: "null"),
                    "userTenantId" to (signedInUser?.tenantId ?: "null")
                ),
                context = appContext
            )

            val identityResult = verifyAdminIdentity(
                context = appContext,
                appId = binding.internalAppTenantId,
                forceRefresh = true,
                signOutOnFailure = true,
                allowSingleAdminCrossApp = false
            )
            if (identityResult !is AdminAuthVerificationResult.Authorized) {
                AdminSessionManager.setAdminLoggedIn(appContext, false)
                return@withContext identityResult
            }

            verifyProtectedAccessAndEstablishSession(
                appContext = appContext,
                auth = auth,
                authBinding = binding,
                identityResult = identityResult,
                fallbackEmail = normalizedEmail,
                displayName = signedInUser?.displayName,
                authMethod = AdminAuthSessionRecord.AUTH_METHOD_EMAIL_PASSWORD
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Firebase Admin email sign-in timed out for $normalizedEmail")
            AdminSessionManager.clearFirebaseAdminClaims(appContext)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.FAILURE,
                summary = "FirebaseAuth.signInWithEmailAndPassword timed out after ${AUTH_OPERATION_TIMEOUT_MS}ms",
                errorCode = "ERROR_AUTH_TIMEOUT",
                context = appContext
            )
            AdminAuthVerificationResult.ConnectivityError(
                message = "Admin login timed out while contacting Firebase Authentication. Check your internet connection and try again.",
                errorCode = "ERROR_AUTH_TIMEOUT",
                cause = e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            val normalizedCode = FirebaseAuthErrorHandler.extractErrorCode(e)
            Log.w(TAG, "Firebase Admin email sign-in error ($normalizedCode / ${e.errorCode}): ${e.message}")
            AdminSessionManager.clearFirebaseAdminClaims(appContext)
            val mappedMessage = mapFirebaseAuthError(e, normalizedCode)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.FAILURE,
                summary = mappedMessage,
                errorCode = normalizedCode,
                details = mapOf(
                    "rawFirebaseCode" to e.errorCode,
                    "exceptionType" to e::class.java.simpleName
                ),
                context = appContext
            )
            if (normalizedCode == "ERROR_NETWORK_REQUEST_FAILED") {
                AdminAuthVerificationResult.ConnectivityError(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            } else {
                AdminAuthVerificationResult.Error(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            }
        } catch (e: Exception) {
            val normalizedCode = FirebaseAuthErrorHandler.extractErrorCode(e)
            Log.e(TAG, "Firebase Admin email sign-in exception ($normalizedCode): ${e.message}", e)
            AdminSessionManager.clearFirebaseAdminClaims(appContext)
            val mappedMessage = mapGenericAuthError(e, normalizedCode)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.FAILURE,
                summary = mappedMessage,
                errorCode = normalizedCode,
                details = mapOf("exceptionType" to e::class.java.simpleName),
                context = appContext
            )
            if (normalizedCode == "ERROR_NETWORK_REQUEST_FAILED" || e is java.io.IOException) {
                AdminAuthVerificationResult.ConnectivityError(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            } else {
                AdminAuthVerificationResult.Error(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            }
        } finally {
            authFlowInProgress.set(false)
        }
    }

    suspend fun signInAdminWithGoogleIdToken(
        context: Context,
        appId: String = SampleData.currentActiveAppId.value,
        idToken: String
    ): AdminAuthVerificationResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (AdminAuthDebugLogger.activeAttemptId.value.isBlank()) {
            AdminAuthDebugLogger.startAttempt(
                flowName = "GOOGLE_ADMIN_LOGIN",
                appId = appId,
                context = appContext
            )
        }
        if (idToken.isBlank()) {
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.GOOGLE_CREDENTIAL_MANAGER,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Google ID token was blank",
                errorCode = "EMPTY_GOOGLE_ID_TOKEN",
                context = appContext
            )
            return@withContext AdminAuthVerificationResult.Error(
                message = "Google ID token is empty. Please try Google Sign-In again.",
                errorCode = "EMPTY_GOOGLE_ID_TOKEN"
            )
        }

        authFlowInProgress.set(true)
        try {
            TenantAuthManager.ensureInitialized(appContext)
            refreshTenantConfigBestEffort(appId, appContext)

            val auth = FirebaseSyncManager.auth
            val actualProjectId = auth.app.options.projectId
            val binding = resolveAdminAuthBinding(
                requestedAppId = appId,
                actualProjectId = actualProjectId,
                context = appContext
            )
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.TENANT_CONFIG_RESOLVE,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Resolved Admin auth tenant binding for Google login",
                details = mapOf(
                    "requestedAppId" to appId,
                    "appId" to binding.internalAppTenantId,
                    "expectedTenantId" to binding.firebaseAuthTenantId,
                    "expectedProjectId" to binding.firebaseProjectId
                ),
                context = appContext
            )
            if (!actualProjectId.isNullOrBlank() && actualProjectId != binding.firebaseProjectId) {
                val reason = "Firebase project mismatch: app '${binding.internalAppTenantId}' requires project '${binding.firebaseProjectId}', but APK is configured for '$actualProjectId'."
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.FIREBASE_PROJECT_CHECK,
                    status = AdminAuthStepStatus.FAILURE,
                    summary = reason,
                    errorCode = "ERROR_PROJECT_MISMATCH",
                    details = mapOf(
                        "expectedProjectId" to binding.firebaseProjectId,
                        "actualProjectId" to actualProjectId
                    ),
                    context = appContext
                )
                return@withContext AdminAuthVerificationResult.ProjectMismatch(
                    expectedProjectId = binding.firebaseProjectId,
                    actualProjectId = actualProjectId,
                    reason = reason
                )
            }

            TenantAuthManager.configureAuthForTenant(
                auth = auth,
                appIdOverride = binding.internalAppTenantId,
                context = appContext
            )
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_TENANT_BIND,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Bound FirebaseAuth to tenant '${auth.tenantId ?: binding.firebaseAuthTenantId}'",
                details = mapOf("boundTenantId" to (auth.tenantId ?: "null")),
                context = appContext
            )

            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.STARTED,
                summary = "Exchanging Google ID token with FirebaseAuth.signInWithCredential",
                details = mapOf("tenantId" to (auth.tenantId ?: binding.firebaseAuthTenantId)),
                context = appContext
            )
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = withTimeout(AUTH_OPERATION_TIMEOUT_MS) {
                auth.signInWithCredential(credential).await()
            }
            val signedInUser = authResult.user ?: auth.currentUser
                ?: return@withContext AdminAuthVerificationResult.Unauthenticated(
                    "Firebase did not return a signed-in user for Google Sign-In."
                )
            try {
                withTimeout(AUTH_OPERATION_TIMEOUT_MS) {
                    signedInUser.reload().await()
                }
            } catch (e: CancellationException) {
                clearSignedInTenantSession(auth, binding.internalAppTenantId, appContext)
                throw e
            } catch (e: Exception) {
                clearSignedInTenantSession(auth, binding.internalAppTenantId, appContext)
                throw e
            }
            val refreshedUser = auth.currentUser ?: signedInUser
            val normalizedEmail = refreshedUser.email?.trim()?.lowercase().orEmpty()
            if (!isAuthorizedGoogleAdminIdentity(refreshedUser.email, refreshedUser.isEmailVerified)) {
                val reason = when {
                    normalizedEmail.isBlank() ->
                        "Google Sign-In did not return an email address. Only verified Admin accounts may continue."
                    !refreshedUser.isEmailVerified ->
                        "This Google account email is not verified. Verify it and try again."
                    else ->
                        "This Google account is not on the Admin allowlist."
                }
                clearSignedInTenantSession(auth, binding.internalAppTenantId, appContext)
                AdminSessionManager.setAdminLoggedIn(appContext, false)
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.ROLE_CLAIM_EVALUATION,
                    status = AdminAuthStepStatus.FAILURE,
                    summary = reason,
                    errorCode = if (!refreshedUser.isEmailVerified) "UNVERIFIED_GOOGLE_EMAIL" else "UNAUTHORIZED_GOOGLE_EMAIL",
                    details = mapOf("email" to AdminAuthDebugLogger.maskEmail(normalizedEmail)),
                    context = appContext
                )
                return@withContext AdminAuthVerificationResult.UnauthorizedAccount(
                    uid = refreshedUser.uid,
                    email = normalizedEmail,
                    tenantId = refreshedUser.tenantId.orEmpty(),
                    reason = reason
                )
            }
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Firebase Google credential sign-in succeeded",
                details = mapOf(
                    "uid" to signedInUser.uid,
                    "email" to AdminAuthDebugLogger.maskEmail(normalizedEmail),
                    "userTenantId" to (refreshedUser.tenantId ?: "null")
                ),
                context = appContext
            )

            val identityResult = verifyAdminIdentity(
                context = appContext,
                appId = binding.internalAppTenantId,
                forceRefresh = true,
                signOutOnFailure = true,
                allowSingleAdminCrossApp = false
            )
            if (identityResult !is AdminAuthVerificationResult.Authorized) {
                AdminSessionManager.setAdminLoggedIn(appContext, false)
                return@withContext identityResult
            }

            verifyProtectedAccessAndEstablishSession(
                appContext = appContext,
                auth = auth,
                authBinding = binding,
                identityResult = identityResult,
                fallbackEmail = normalizedEmail,
                displayName = refreshedUser.displayName,
                authMethod = AdminAuthSessionRecord.AUTH_METHOD_GOOGLE
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Firebase Admin Google sign-in timed out")
            AdminSessionManager.clearFirebaseAdminClaims(appContext)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Firebase Google credential sign-in timed out after ${AUTH_OPERATION_TIMEOUT_MS}ms",
                errorCode = "ERROR_AUTH_TIMEOUT",
                context = appContext
            )
            AdminAuthVerificationResult.ConnectivityError(
                message = "Google Admin sign-in timed out while contacting Firebase. Check your connection and try again.",
                errorCode = "ERROR_AUTH_TIMEOUT",
                cause = e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            val normalizedCode = FirebaseAuthErrorHandler.extractErrorCode(e)
            Log.w(TAG, "Firebase Admin Google sign-in error ($normalizedCode / ${e.errorCode}): ${e.message}")
            AdminSessionManager.clearFirebaseAdminClaims(appContext)
            val mappedMessage = mapFirebaseAuthError(e, normalizedCode, isGoogleSignInFlow = true)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.FAILURE,
                summary = mappedMessage,
                errorCode = normalizedCode,
                details = mapOf("rawFirebaseCode" to e.errorCode),
                context = appContext
            )
            if (normalizedCode == "ERROR_NETWORK_REQUEST_FAILED") {
                AdminAuthVerificationResult.ConnectivityError(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            } else {
                AdminAuthVerificationResult.Error(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            }
        } catch (e: Exception) {
            val normalizedCode = FirebaseAuthErrorHandler.extractErrorCode(e)
            Log.e(TAG, "Firebase Admin Google sign-in exception ($normalizedCode): ${e.message}", e)
            AdminSessionManager.clearFirebaseAdminClaims(appContext)
            val mappedMessage = mapGenericAuthError(e, normalizedCode, isGoogleSignInFlow = true)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                status = AdminAuthStepStatus.FAILURE,
                summary = mappedMessage,
                errorCode = normalizedCode,
                details = mapOf("exceptionType" to e::class.java.simpleName),
                context = appContext
            )
            if (normalizedCode == "ERROR_NETWORK_REQUEST_FAILED" || e is java.io.IOException) {
                AdminAuthVerificationResult.ConnectivityError(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            } else {
                AdminAuthVerificationResult.Error(
                    message = mappedMessage,
                    errorCode = normalizedCode,
                    cause = e
                )
            }
        } finally {
            authFlowInProgress.set(false)
        }
    }

    private fun clearSignedInTenantSession(
        auth: FirebaseAuth,
        appId: String,
        appContext: Context
    ) {
        AdminSessionManager.clearFirebaseAdminClaims(appContext)
        try {
            auth.signOut()
            TenantAuthManager.configureAuthForTenant(auth, appId, appContext)
        } catch (_: Exception) {}
    }

    /**
     * Verifies the currently signed-in Firebase user's UID, non-anonymous status, unexpired ID token,
     * Firebase project mapping, and Identity Platform tenant. Never checks Cloud Function custom claims.
     */
    suspend fun verifyAdminIdentity(
        context: Context,
        appId: String = SampleData.currentActiveAppId.value,
        forceRefresh: Boolean = true,
        signOutOnFailure: Boolean = false,
        allowSingleAdminCrossApp: Boolean = true,
        enforceSessionTtl: Boolean = false
    ): AdminAuthVerificationResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        try {
            if (enforceSessionTtl && AdminSessionManager.isSessionExpired(appContext)) {
                AdminSessionManager.setAdminLoggedIn(appContext, false)
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.SESSION_RESTORE,
                    status = AdminAuthStepStatus.FAILURE,
                    summary = "Local Admin session TTL expired",
                    errorCode = "SESSION_TTL_EXPIRED",
                    context = appContext
                )
                return@withContext AdminAuthVerificationResult.SessionExpired(
                    "Your Admin session has expired. Please sign in again."
                )
            }

            TenantAuthManager.ensureInitialized(appContext)
            val targetBinding = TenantAuthManager.resolveActiveTenantBinding(appIdOverride = appId, context = appContext)
            val auth = FirebaseSyncManager.auth
            val actualProjectId = auth.app.options.projectId
            val sessionAppId = AdminSessionManager.getSessionAppId(appContext).ifBlank { appId }
            val homeAuthBinding = resolveAdminAuthBinding(
                requestedAppId = if (allowSingleAdminCrossApp) sessionAppId else appId,
                actualProjectId = actualProjectId,
                context = appContext
            )

            val expectedProjectForVerification = if (allowSingleAdminCrossApp) {
                if (!actualProjectId.isNullOrBlank() && targetBinding.firebaseProjectId != actualProjectId) {
                    targetBinding.firebaseProjectId
                } else {
                    homeAuthBinding.firebaseProjectId
                }
            } else {
                targetBinding.firebaseProjectId
            }
            if (!actualProjectId.isNullOrBlank() && actualProjectId != expectedProjectForVerification) {
                val reason = "App '${targetBinding.internalAppTenantId}' belongs to Firebase project '$expectedProjectForVerification', but this build is bound to '$actualProjectId'."
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.FIREBASE_PROJECT_CHECK,
                    status = AdminAuthStepStatus.FAILURE,
                    summary = reason,
                    errorCode = "ERROR_PROJECT_MISMATCH",
                    details = mapOf(
                        "expectedProjectId" to expectedProjectForVerification,
                        "actualProjectId" to actualProjectId
                    ),
                    context = appContext
                )
                return@withContext AdminAuthVerificationResult.ProjectMismatch(
                    expectedProjectId = expectedProjectForVerification,
                    actualProjectId = actualProjectId,
                    reason = reason
                )
            }

            val user = auth.currentUser
            if (user == null || user.isAnonymous) {
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.ID_TOKEN_CLAIM_FETCH,
                    status = AdminAuthStepStatus.FAILURE,
                    summary = "FirebaseAuth.currentUser is null or anonymous for tenant '${homeAuthBinding.firebaseAuthTenantId}'",
                    errorCode = "UNAUTHENTICATED",
                    context = appContext
                )
                return@withContext AdminAuthVerificationResult.Unauthenticated(
                    "Not signed in to Firebase Authentication for tenant '${homeAuthBinding.firebaseAuthTenantId}'."
                )
            }

            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.ID_TOKEN_CLAIM_FETCH,
                status = AdminAuthStepStatus.STARTED,
                summary = "Fetching Firebase ID token identity (forceRefresh=$forceRefresh)",
                details = mapOf("uid" to user.uid, "userTenantId" to (user.tenantId ?: "null")),
                context = appContext
            )
            val tokenResult = withTimeout(AUTH_OPERATION_TIMEOUT_MS) {
                user.getIdToken(forceRefresh).await()
            }
            val tokenExpiryMs = tokenResult.expirationTimestamp.let { expSec ->
                if (expSec > 0L) expSec * 1000L else 0L
            }
            val fbMap = tokenResult.claims["firebase"] as? Map<*, *>
            val claimTenant = fbMap?.get("tenant")?.toString().orEmpty().ifBlank { "none" }
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.ID_TOKEN_CLAIM_FETCH,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Retrieved Firebase ID token identity",
                details = mapOf(
                    "uid" to user.uid,
                    "claimTenantId" to claimTenant,
                    "expectedTenantId" to targetBinding.firebaseAuthTenantId
                ),
                context = appContext
            )

            val evaluation = evaluateTokenIdentity(
                uid = user.uid,
                email = user.email,
                userTenantId = user.tenantId,
                claims = tokenResult.claims,
                expectedAppId = targetBinding.internalAppTenantId,
                expectedTenantId = targetBinding.firebaseAuthTenantId,
                allowSingleAdminCrossApp = allowSingleAdminCrossApp,
                tokenExpiryMillis = tokenExpiryMs,
                isAnonymous = user.isAnonymous
            )

            when (evaluation) {
                is AdminAuthVerificationResult.Authorized -> {
                    // Always pin cached Admin home session appId to the APK's home auth binding
                    // so cross-app publishing never overwrites KEY_SESSION_APP_ID.
                    if (AdminSessionManager.isAdminLoggedIn(appContext)) {
                        AdminSessionManager.setFirebaseAdminClaims(
                            context = appContext,
                            verified = true,
                            uid = evaluation.uid,
                            tenantId = evaluation.tenantId,
                            appId = homeAuthBinding.internalAppTenantId,
                            tokenExpiryMillis = evaluation.tokenExpiryMillis
                        )
                    }
                }
                is AdminAuthVerificationResult.TenantMismatch -> {
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.ROLE_CLAIM_EVALUATION,
                        status = AdminAuthStepStatus.FAILURE,
                        summary = evaluation.reason,
                        errorCode = "TENANT_MISMATCH",
                        details = mapOf(
                            "expectedTenantId" to evaluation.expectedTenantId,
                            "actualTenantId" to (evaluation.actualTenantId ?: "none")
                        ),
                        context = appContext
                    )
                    AdminSessionManager.clearFirebaseAdminClaims(appContext)
                    if (signOutOnFailure) {
                        clearSignedInTenantSession(auth, homeAuthBinding.internalAppTenantId, appContext)
                    }
                }
                is AdminAuthVerificationResult.ProjectMismatch,
                is AdminAuthVerificationResult.SessionExpired,
                is AdminAuthVerificationResult.Unauthenticated,
                is AdminAuthVerificationResult.UnauthorizedAccount -> {
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.ROLE_CLAIM_EVALUATION,
                        status = AdminAuthStepStatus.FAILURE,
                        summary = formatUserFriendlyAuthError(evaluation, targetBinding.internalAppTenantId, targetBinding.firebaseAuthTenantId),
                        errorCode = evaluation::class.java.simpleName.uppercase(),
                        context = appContext
                    )
                    AdminSessionManager.clearFirebaseAdminClaims(appContext)
                    if (signOutOnFailure) {
                        clearSignedInTenantSession(auth, homeAuthBinding.internalAppTenantId, appContext)
                    }
                }
                is AdminAuthVerificationResult.ConnectivityError,
                is AdminAuthVerificationResult.Error -> Unit
            }
            evaluation
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Timed out verifying Firebase admin token identity")
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.ID_TOKEN_CLAIM_FETCH,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Timed out fetching Firebase Admin ID token (${AUTH_OPERATION_TIMEOUT_MS}ms)",
                errorCode = "ERROR_AUTH_TIMEOUT",
                context = appContext
            )
            AdminAuthVerificationResult.ConnectivityError(
                message = "Timed out verifying Firebase Admin token. Check your connection and retry.",
                errorCode = "ERROR_AUTH_TIMEOUT",
                cause = e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val normalizedCode = FirebaseAuthErrorHandler.extractErrorCode(e)
            Log.w(TAG, "Error verifying Firebase admin token identity ($normalizedCode): ${e.message}")
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.ID_TOKEN_CLAIM_FETCH,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Failed verifying Firebase Admin token identity: ${e.localizedMessage ?: e.message}",
                errorCode = normalizedCode,
                context = appContext
            )
            if (normalizedCode == "ERROR_NETWORK_REQUEST_FAILED" || e is java.io.IOException) {
                AdminAuthVerificationResult.ConnectivityError(
                    message = "Network error verifying Firebase Admin session. Check your connection and retry.",
                    errorCode = normalizedCode,
                    cause = e
                )
            } else {
                AdminAuthVerificationResult.Error(
                    message = "Unable to verify Firebase Admin session: ${e.localizedMessage ?: e.message}",
                    errorCode = normalizedCode,
                    cause = e
                )
            }
        }
    }

    /**
     * Restores and validates a persisted Admin session on App Restart or Screen Resume against
     * BOTH Firebase Authentication identity AND protected Firestore auth state
     * (`/apps/{authAppId}/admin_auth_sessions/{uid}` read via `Source.SERVER`).
     *
     * Deduplicates concurrent calls and reuses recently verified session state within
     * [VERIFIED_SESSION_CACHE_TTL_MS] to prevent repeated `SESSION_RESTORE` and
     * `ID_TOKEN_CLAIM_FETCH` loops on navigation, recomposition, or app switching.
     *
     * Fails closed on expiration, UID mismatch, revocation, or `PERMISSION_DENIED`.
     * Preserves local session flags cleanly if `ConnectivityError` is returned offline.
     */
    suspend fun restoreAndValidatePersistedAdminSession(
        context: Context,
        appId: String = SampleData.currentActiveAppId.value,
        forceRefresh: Boolean = false
    ): AdminAuthVerificationResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val rawSessionAppId = AdminSessionManager.getSessionAppId(appContext).ifBlank { appId }
        if (!AdminSessionManager.isAdminLoggedIn(appContext)) {
            invalidateVerifiedSessionCache("local session not active")
            return@withContext AdminAuthVerificationResult.SessionExpired(
                "No active Admin session found or session has expired."
            )
        }

        val currentUser = try {
            FirebaseSyncManager.auth.currentUser
        } catch (_: Exception) {
            null
        }
        val expectedUid = AdminSessionManager.getVerifiedFirebaseUid(appContext)
        if (currentUser == null || currentUser.isAnonymous || (expectedUid.isNotBlank() && currentUser.uid != expectedUid)) {
            invalidateVerifiedSessionCache("FirebaseAuth UID mismatch or signed out")
            AdminSessionManager.setAdminLoggedIn(appContext, false)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.SESSION_RESTORE,
                status = AdminAuthStepStatus.FAILURE,
                summary = "Persisted Admin session UID mismatch or FirebaseAuth signed out",
                errorCode = "SESSION_UID_MISMATCH",
                details = mapOf(
                    "expectedUid" to expectedUid.ifBlank { "none" },
                    "actualUid" to (currentUser?.uid ?: "null")
                ),
                context = appContext
            )
            return@withContext AdminAuthVerificationResult.Unauthenticated(
                "Persisted Admin session no longer matches the signed-in Firebase account. Please sign in again."
            )
        }

        val actualProjectId = try { FirebaseSyncManager.auth.app.options.projectId } catch (_: Exception) { null }
        val authBinding = resolveAdminAuthBinding(rawSessionAppId, actualProjectId, appContext)
        val authAppId = authBinding.internalAppTenantId
        val selectedBinding = TenantAuthManager.resolveActiveTenantBinding(appIdOverride = appId, context = appContext)

        // Fast-path: reuse recently verified session within TTL to avoid redundant ID token & Firestore reads
        if (!forceRefresh) {
            val cached = getValidCachedAdminSession(
                appContext = appContext,
                expectedUid = currentUser.uid,
                expectedTenantId = currentUser.tenantId,
                expectedAuthAppId = authAppId
            )
            if (cached != null) {
                return@withContext AdminAuthVerificationResult.Authorized(
                    uid = cached.uid,
                    email = cached.email,
                    tenantId = cached.tenantId,
                    appId = selectedBinding.internalAppTenantId,
                    isAdmin = true,
                    tokenExpiryMillis = cached.tokenExpiryMillis
                )
            }
        }

        // Coalesce concurrent restoration calls for the same Admin UID + authAppId
        val coalesceKey = "${currentUser.uid}|$authAppId"
        var ownsDeferred = false
        val sharedDeferred: CompletableDeferred<AdminAuthVerificationResult> = synchronized(restoreCoalesceLock) {
            val existing = inFlightRestoreDeferred
            if (!forceRefresh && existing != null && !existing.isCompleted && inFlightRestoreKey == coalesceKey) {
                existing
            } else {
                val created = CompletableDeferred<AdminAuthVerificationResult>()
                inFlightRestoreKey = coalesceKey
                inFlightRestoreDeferred = created
                ownsDeferred = true
                created
            }
        }
        if (!ownsDeferred) {
            val sharedResult = sharedDeferred.await()
            return@withContext if (sharedResult is AdminAuthVerificationResult.Authorized) {
                sharedResult.copy(appId = selectedBinding.internalAppTenantId)
            } else {
                sharedResult
            }
        }

        val finalResult: AdminAuthVerificationResult = try {
            restoreMutex.withLock {
                // Re-check cache after acquiring lock in case an adjacent call just verified it
                if (!forceRefresh) {
                    val cachedAfterLock = getValidCachedAdminSession(
                        appContext = appContext,
                        expectedUid = currentUser.uid,
                        expectedTenantId = currentUser.tenantId,
                        expectedAuthAppId = authAppId
                    )
                    if (cachedAfterLock != null) {
                        return@withLock AdminAuthVerificationResult.Authorized(
                            uid = cachedAfterLock.uid,
                            email = cachedAfterLock.email,
                            tenantId = cachedAfterLock.tenantId,
                            appId = selectedBinding.internalAppTenantId,
                            isAdmin = true,
                            tokenExpiryMillis = cachedAfterLock.tokenExpiryMillis
                        )
                    }
                }

                var verification = verifyAdminIdentity(
                    context = appContext,
                    appId = appId,
                    forceRefresh = forceRefresh,
                    signOutOnFailure = false,
                    allowSingleAdminCrossApp = true,
                    enforceSessionTtl = true
                )
                if (verification is AdminAuthVerificationResult.SessionExpired) {
                    verification = verifyAdminIdentity(
                        context = appContext,
                        appId = appId,
                        forceRefresh = true,
                        signOutOnFailure = false,
                        allowSingleAdminCrossApp = true,
                        enforceSessionTtl = true
                    )
                }
                if (verification !is AdminAuthVerificationResult.Authorized) {
                    if (verification !is AdminAuthVerificationResult.ConnectivityError &&
                        verification !is AdminAuthVerificationResult.Error
                    ) {
                        invalidateVerifiedSessionCache("identity verification failed: ${verification::class.java.simpleName}")
                        AdminSessionManager.setAdminLoggedIn(appContext, false)
                    }
                    return@withLock verification
                }

                // Verify live authorization via centralized AdminAuthorizationManager (Source.SERVER)
                val displayName = currentUser.displayName?.takeIf { it.isNotBlank() }
                    ?: AdminSessionManager.getAdminName(appContext)
                val sessionExpiry = AdminSessionManager.getSessionExpiryMillis(appContext)
                    .takeIf { it > 0L } ?: (System.currentTimeMillis() + AdminSessionManager.DEFAULT_SESSION_TTL_MS)
                val restoreRequest = AdminAuthorizationRequest(
                    uid = verification.uid,
                    email = verification.email,
                    displayName = displayName,
                    authAppId = authAppId,
                    firebaseAuthTenantId = verification.tenantId,
                    firebaseProjectId = authBinding.firebaseProjectId,
                    authMethod = AdminAuthSessionRecord.AUTH_METHOD_SESSION_RESTORE,
                    sessionExpiresAtMs = sessionExpiry,
                    tokenExpiryMillis = verification.tokenExpiryMillis
                )
                val restoreDecision = AdminAuthorizationManager.verifyRestoredSessionAuthorization(
                    appContext = appContext,
                    request = restoreRequest,
                    identity = verification,
                    refreshIdToken = { refreshCurrentUserTokenExpiry(FirebaseSyncManager.auth) }
                )
                if (restoreDecision is AdminAuthorizationDecision.Denied) {
                    if (restoreDecision.shouldSignOutFirebase) {
                        clearSignedInTenantSession(FirebaseSyncManager.auth, authAppId, appContext)
                    }
                    if (restoreDecision.shouldClearLocalSession) {
                        invalidateVerifiedSessionCache("restore denied: ${restoreDecision.result::class.java.simpleName}")
                        AdminSessionManager.setAdminLoggedIn(appContext, false)
                    }
                    return@withLock restoreDecision.result
                }
                val authorizedIdentity = (restoreDecision as AdminAuthorizationDecision.Authorized).identity
                cacheVerifiedAdminSession(
                    uid = authorizedIdentity.uid,
                    email = authorizedIdentity.email,
                    tenantId = authorizedIdentity.tenantId,
                    authAppId = authAppId,
                    tokenExpiryMillis = authorizedIdentity.tokenExpiryMillis
                )

                SampleData.syncAuthenticatedAdminProfile(
                    context = appContext,
                    uid = authorizedIdentity.uid,
                    email = authorizedIdentity.email,
                    displayName = currentUser.displayName,
                    appId = selectedBinding.internalAppTenantId,
                    firebaseAuthTenantId = authorizedIdentity.tenantId,
                    firebaseProjectId = authBinding.firebaseProjectId
                )
                authorizedIdentity.copy(appId = selectedBinding.internalAppTenantId)
            }
        } catch (e: CancellationException) {
            synchronized(restoreCoalesceLock) {
                if (inFlightRestoreDeferred === sharedDeferred) {
                    inFlightRestoreDeferred = null
                    inFlightRestoreKey = null
                }
            }
            sharedDeferred.cancel(e)
            throw e
        } catch (e: Exception) {
            val errResult = if (isTransientConnectivityFailure(e)) {
                AdminAuthVerificationResult.ConnectivityError(
                    message = e.message ?: "Temporary network error while verifying Admin session.",
                    cause = e
                )
            } else {
                AdminAuthVerificationResult.Error(
                    message = e.message ?: "Admin session restoration failed.",
                    cause = e
                )
            }
            synchronized(restoreCoalesceLock) {
                if (inFlightRestoreDeferred === sharedDeferred) {
                    inFlightRestoreDeferred = null
                    inFlightRestoreKey = null
                }
            }
            sharedDeferred.complete(errResult)
            return@withContext errResult
        }

        synchronized(restoreCoalesceLock) {
            if (inFlightRestoreDeferred === sharedDeferred) {
                inFlightRestoreDeferred = null
                inFlightRestoreKey = null
            }
        }
        sharedDeferred.complete(finalResult)
        finalResult
    }

    /**
     * Marks the Firestore Admin auth session document as `SIGNED_OUT` BEFORE revoking the
     * Firebase Auth token so security rules authorize the cloud audit write, then clears local state.
     */
    suspend fun signOutAdminSession(
        context: Context,
        reason: String = "Admin initiated logout"
    ) = withContext(NonCancellable + Dispatchers.IO) {
        val appContext = context.applicationContext
        invalidateVerifiedSessionCache("explicit signOut: $reason")
        val uid = AdminSessionManager.getVerifiedFirebaseUid(appContext)
            .ifBlank { try { FirebaseSyncManager.auth.currentUser?.uid.orEmpty() } catch (_: Throwable) { "" } }
        val appId = AdminSessionManager.getSessionAppId(appContext)
            .ifBlank { SampleData.currentActiveAppId.value }

        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.SESSION_LOGOUT,
            status = AdminAuthStepStatus.STARTED,
            summary = "Signing out Admin session ($reason)",
            details = mapOf("appId" to appId, "uid" to uid.ifBlank { "none" }),
            context = appContext
        )

        if (uid.isNotBlank() && appId.isNotBlank()) {
            AdminAuthStateRepository.markSessionStatus(
                context = appContext,
                appId = appId,
                uid = uid,
                targetStatus = AdminAuthSessionRecord.STATUS_SIGNED_OUT
            )
        }
        AdminSessionManager.logout(appContext)
        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.SESSION_LOGOUT,
            status = AdminAuthStepStatus.SUCCESS,
            summary = "Admin session cleared locally and signed out of FirebaseAuth",
            context = appContext
        )
    }

    /**
     * Enforces Single-Admin authorization before executing any protected Firestore/Storage write.
     * Blocks Reviewer Mode, expired sessions, tenant/project mismatches, and unauthorized UIDs.
     * Reuses valid recent server-verified session cache to avoid redundant Firestore reads, and
     * preserves local Admin session during transient network failures.
     */
    suspend fun requireAuthorizedCloudAdmin(
        context: Context,
        appId: String = SampleData.currentActiveAppId.value
    ): Result<AdminAuthVerificationResult.Authorized> {
        val appContext = context.applicationContext
        if (AdminSessionManager.isReviewerSession(appContext)) {
            return Result.failure(
                SecurityException("Reviewer Mode is read-only. Sign in with the authorized Firebase Admin account to upload or publish.")
            )
        }
        if (AdminSessionManager.isSessionExpired(appContext)) {
            invalidateVerifiedSessionCache("Admin session expired")
            AdminSessionManager.setAdminLoggedIn(appContext, false)
            return Result.failure(
                SecurityException("Your Admin session has expired. Please sign in again.")
            )
        }
        val binding = TenantAuthManager.resolveActiveTenantBinding(appIdOverride = appId, context = appContext)
        val sessionAppId = AdminSessionManager.getSessionAppId(appContext).ifBlank { binding.internalAppTenantId }
        val actualProjectId = try { FirebaseSyncManager.auth.app.options.projectId } catch (_: Exception) { null }
        val authBinding = resolveAdminAuthBinding(sessionAppId, actualProjectId, appContext)
        val liveUser = try { FirebaseSyncManager.auth.currentUser } catch (_: Exception) { null }

        if (liveUser != null && !liveUser.isAnonymous) {
            val cached = getValidCachedAdminSession(
                appContext = appContext,
                expectedUid = liveUser.uid,
                expectedTenantId = liveUser.tenantId,
                expectedAuthAppId = authBinding.internalAppTenantId
            )
            if (cached != null) {
                return Result.success(
                    AdminAuthVerificationResult.Authorized(
                        uid = cached.uid,
                        email = cached.email,
                        tenantId = cached.tenantId,
                        appId = binding.internalAppTenantId,
                        isAdmin = true,
                        tokenExpiryMillis = cached.tokenExpiryMillis
                    )
                )
            }
        }

        var verification = verifyAdminIdentity(
            context = appContext,
            appId = binding.internalAppTenantId,
            forceRefresh = false,
            signOutOnFailure = false,
            allowSingleAdminCrossApp = true,
            enforceSessionTtl = true
        )
        if (verification is AdminAuthVerificationResult.SessionExpired) {
            verification = verifyAdminIdentity(
                context = appContext,
                appId = binding.internalAppTenantId,
                forceRefresh = true,
                signOutOnFailure = false,
                allowSingleAdminCrossApp = true,
                enforceSessionTtl = true
            )
        }
        if (verification !is AdminAuthVerificationResult.Authorized) {
            return Result.failure(
                SecurityException(
                    formatUserFriendlyAuthError(
                        result = verification,
                        targetAppId = binding.internalAppTenantId,
                        targetTenantId = binding.firebaseAuthTenantId
                    )
                )
            )
        }

        val cloudAuthResult = AdminAuthorizationManager.verifyCloudWriteAuthorization(
            appContext = appContext,
            authAppId = authBinding.internalAppTenantId,
            identity = verification,
            refreshIdToken = { refreshCurrentUserTokenExpiry(FirebaseSyncManager.auth) }
        )
        if (cloudAuthResult.isSuccess) {
            val verifiedAuth = cloudAuthResult.getOrThrow()
            cacheVerifiedAdminSession(
                uid = verifiedAuth.uid,
                email = verifiedAuth.email,
                tenantId = verifiedAuth.tenantId,
                authAppId = authBinding.internalAppTenantId,
                tokenExpiryMillis = verifiedAuth.tokenExpiryMillis
            )
        } else {
            val err = cloudAuthResult.exceptionOrNull()
            // Preserve local session on temporary network failures; only clear on confirmed auth/revocation errors
            if (err != null && !isTransientConnectivityFailure(err)) {
                invalidateVerifiedSessionCache("cloud write authorization denied: ${err.message}")
                AdminSessionManager.setAdminLoggedIn(appContext, false)
            } else {
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.SESSION_RESTORE,
                    status = AdminAuthStepStatus.WARNING,
                    summary = "Preserved Admin session during temporary network error on cloud check",
                    errorCode = "TRANSIENT_CONNECTIVITY_ERROR",
                    details = mapOf("message" to (err?.message ?: "network unavailable")),
                    context = appContext
                )
            }
        }
        return cloudAuthResult
    }

    fun formatUserFriendlyAuthError(
        result: AdminAuthVerificationResult,
        targetAppId: String,
        targetTenantId: String
    ): String = when (result) {
        is AdminAuthVerificationResult.Authorized -> "Authorized for $targetAppId ($targetTenantId)"
        is AdminAuthVerificationResult.SessionExpired -> result.reason
        is AdminAuthVerificationResult.Unauthenticated ->
            "Firebase Admin sign-in is required for app '$targetAppId' (tenant '$targetTenantId'). Sign in with the authorized Firebase Admin account."
        is AdminAuthVerificationResult.TenantMismatch ->
            "Tenant access denied: signed-in Firebase tenant '${result.actualTenantId ?: "none"}' is not authorized for '$targetTenantId' (app '$targetAppId')."
        is AdminAuthVerificationResult.ProjectMismatch -> result.reason
        is AdminAuthVerificationResult.UnauthorizedAccount -> result.reason
        is AdminAuthVerificationResult.ConnectivityError -> result.message
        is AdminAuthVerificationResult.Error -> result.message
    }

    fun mapFirebaseAuthError(
        e: FirebaseAuthException,
        normalizedCode: String = FirebaseAuthErrorHandler.extractErrorCode(e),
        isGoogleSignInFlow: Boolean = false
    ): String {
        return mapNormalizedAuthErrorCode(normalizedCode, e.localizedMessage, isGoogleSignInFlow)
    }

    internal fun mapNormalizedAuthErrorCode(
        normalizedCode: String,
        fallbackMessage: String? = null,
        isGoogleSignInFlow: Boolean = false
    ): String = when (normalizedCode) {
        "ERROR_INVALID_LOGIN_CREDENTIALS",
        "ERROR_INVALID_CREDENTIAL",
        "ERROR_WRONG_PASSWORD",
        "ERROR_USER_NOT_FOUND" ->
            "Incorrect email or password for this app tenant. Verify your credentials or use Google Admin Sign-In."
        "ERROR_INVALID_EMAIL" ->
            "The email address format is invalid. Please check and try again."
        "ERROR_USER_DISABLED" ->
            "This Firebase Admin account has been disabled in Identity Platform."
        "ERROR_OPERATION_NOT_ALLOWED" ->
            if (isGoogleSignInFlow) {
                "Google Sign-In (google.com) is not enabled for this Firebase Identity Platform tenant. Enable the Google provider on this tenant in Firebase Console / Identity Platform and verify your Web Client ID, or use Email/Password."
            } else {
                "Email/Password sign-in is not enabled for this Firebase Authentication tenant. Use Google Sign-In or enable Email/Password in Identity Platform."
            }
        "ERROR_TOO_MANY_REQUESTS" ->
            "Too many failed login attempts. Please wait a few minutes and try again."
        "ERROR_NETWORK_REQUEST_FAILED" ->
            "Network error connecting to Firebase Authentication. Check your internet connection."
        "ERROR_TENANT_MISMATCH",
        "CONFIGURATION_NOT_FOUND" ->
            "Firebase Identity Platform tenant configuration is missing or mismatched for this app. Verify tenant_auth_configs and Firebase Console."
        "API_KEY_RESTRICTED" ->
            "Firebase API key configuration rejected this app package/SHA-1. Verify google-services.json."
        "ERROR_APP_CHECK_TOKEN_INVALID" ->
            if (com.example.BuildConfig.DEBUG) {
                "Firebase App Check rejected this debug build. Register the DebugAppCheckProvider token from Logcat in Firebase Console → App Check → Manage debug tokens (or set FIREBASE_APPCHECK_DEBUG_TOKEN in Secrets)."
            } else {
                "Firebase App Check Play Integrity verification failed. Ensure the app is signed with the Play Store certificate and its SHA-256 is registered in Firebase Console."
            }
        "ERROR_AUTH_TIMEOUT" ->
            "Authentication request timed out. Check your internet connection and retry."
        else -> fallbackMessage?.takeIf { it.isNotBlank() }
            ?: "Firebase Admin authentication failed ($normalizedCode)."
    }

    private val STRICT_EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    internal fun isValidAdminEmailSyntax(email: String): Boolean {
        val clean = email.trim()
        return clean.isNotBlank() && clean.length <= 254 && STRICT_EMAIL_REGEX.matches(clean)
    }

    /**
     * Validates an Admin password-reset request before invoking Firebase Authentication.
     * Resetting a password via email never grants Admin access on its own — Security Rules still
     * require the exact authorized Firebase UID.
     */
    internal fun validateAdminPasswordResetRequest(
        context: Context,
        email: String,
        confirmEmail: String? = null,
        activeSignedInAdminEmail: String? = null
    ): AdminPasswordResetResult? {
        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail.isBlank()) {
            return AdminPasswordResetResult.InvalidEmail(
                message = "Please enter your registered Admin email address.",
                errorCode = "ERROR_EMPTY_EMAIL"
            )
        }
        if (!isValidAdminEmailSyntax(normalizedEmail)) {
            return AdminPasswordResetResult.InvalidEmail(
                message = "Invalid email format. Please enter a valid Admin email address.",
                errorCode = "ERROR_INVALID_EMAIL"
            )
        }
        if (confirmEmail != null) {
            val normalizedConfirm = confirmEmail.trim().lowercase()
            if (normalizedConfirm.isBlank()) {
                return AdminPasswordResetResult.InvalidEmail(
                    message = "Please confirm your registered Admin email address.",
                    errorCode = "ERROR_CONFIRM_EMAIL_EMPTY"
                )
            }
            if (normalizedEmail != normalizedConfirm) {
                return AdminPasswordResetResult.InvalidEmail(
                    message = "Email addresses do not match. Re-enter the exact same Admin email to verify.",
                    errorCode = "ERROR_EMAIL_MISMATCH"
                )
            }
        }
        if (AdminSessionManager.isReviewerEmail(normalizedEmail, context)) {
            return AdminPasswordResetResult.UnauthorizedEmail(
                message = "Password reset is disabled for Reviewer accounts.",
                errorCode = "ERROR_REVIEWER_RESET_BLOCKED"
            )
        }

        val cleanSignedInAdmin = activeSignedInAdminEmail?.trim()?.lowercase().orEmpty()
        if (cleanSignedInAdmin.isNotBlank() && normalizedEmail != cleanSignedInAdmin) {
            return AdminPasswordResetResult.UnauthorizedEmail(
                message = "You can only request a password reset for your own signed-in Admin account.",
                errorCode = "ERROR_CROSS_ACCOUNT_RESET_BLOCKED"
            )
        }

        val isAllowlistedAdmin = AdminSessionManager.ALLOWED_ADMIN_EMAILS.any {
            it.equals(normalizedEmail, ignoreCase = true)
        }
        val isVerifiedSelfAdmin = AdminSessionManager.isFirebaseAdminVerified(context) &&
            AdminSessionManager.getAdminEmail(context).equals(normalizedEmail, ignoreCase = true)

        if (!isAllowlistedAdmin && !isVerifiedSelfAdmin) {
            return AdminPasswordResetResult.UnauthorizedEmail(
                message = "Unauthorized email address. Only the registered Admin account can request an Admin password reset.",
                errorCode = "ERROR_UNAUTHORIZED_ADMIN_EMAIL"
            )
        }

        return null
    }

    /**
     * Dispatches Firebase Authentication's verified password-reset email strictly scoped to the
     * active app's Identity Platform tenant (`FirebaseAuth.setTenantId`).
     */
    suspend fun sendAdminPasswordResetEmail(
        context: Context,
        appId: String = SampleData.currentActiveAppId.value,
        email: String,
        confirmEmail: String? = null,
        resetEmailSender: (suspend (FirebaseAuth, String) -> Unit)? = null
    ): AdminPasswordResetResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val normalizedEmail = email.trim().lowercase()
        AdminAuthDebugLogger.startAttempt(
            flowName = "ADMIN_PASSWORD_RESET",
            appId = appId,
            email = normalizedEmail,
            context = appContext
        )

        val activeSignedInAdminEmail = if (AdminSessionManager.isAdminLoggedIn(appContext) &&
            AdminSessionManager.isFirebaseAdminVerified(appContext)
        ) {
            AdminSessionManager.getAdminEmail(appContext).takeIf { it.isNotBlank() }
        } else {
            null
        }

        val validationFailure = validateAdminPasswordResetRequest(
            context = appContext,
            email = normalizedEmail,
            confirmEmail = confirmEmail,
            activeSignedInAdminEmail = activeSignedInAdminEmail
        )
        if (validationFailure != null) {
            val (code, summary) = when (validationFailure) {
                is AdminPasswordResetResult.InvalidEmail -> validationFailure.errorCode to validationFailure.message
                is AdminPasswordResetResult.UnauthorizedEmail -> validationFailure.errorCode to validationFailure.message
                is AdminPasswordResetResult.ProjectMismatch -> "ERROR_PROJECT_MISMATCH" to validationFailure.message
                is AdminPasswordResetResult.Error -> validationFailure.errorCode to validationFailure.message
                is AdminPasswordResetResult.EmailSent -> "" to validationFailure.message
            }
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.INPUT_VALIDATION,
                status = AdminAuthStepStatus.FAILURE,
                summary = summary,
                errorCode = code,
                details = mapOf("email" to AdminAuthDebugLogger.maskEmail(normalizedEmail)),
                context = appContext
            )
            return@withContext validationFailure
        }

        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.INPUT_VALIDATION,
            status = AdminAuthStepStatus.SUCCESS,
            summary = "Registered Admin email verified for password reset",
            details = mapOf("email" to AdminAuthDebugLogger.maskEmail(normalizedEmail)),
            context = appContext
        )

        try {
            TenantAuthManager.ensureInitialized(appContext)
            if (resetEmailSender == null) {
                refreshTenantConfigBestEffort(appId, appContext)
            }
            val auth = FirebaseSyncManager.auth
            val actualProjectId = auth.app.options.projectId
            val binding = resolveAdminAuthBinding(
                requestedAppId = appId,
                actualProjectId = actualProjectId,
                context = appContext
            )
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.TENANT_CONFIG_RESOLVE,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Resolved tenant binding for password reset",
                details = mapOf(
                    "requestedAppId" to appId,
                    "appId" to binding.internalAppTenantId,
                    "expectedTenantId" to binding.firebaseAuthTenantId,
                    "expectedProjectId" to binding.firebaseProjectId
                ),
                context = appContext
            )
            if (!actualProjectId.isNullOrBlank() && actualProjectId != binding.firebaseProjectId) {
                val reason = "Firebase project mismatch: app '${binding.internalAppTenantId}' requires project '${binding.firebaseProjectId}', but APK is configured for '$actualProjectId'."
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.FIREBASE_PROJECT_CHECK,
                    status = AdminAuthStepStatus.FAILURE,
                    summary = reason,
                    errorCode = "ERROR_PROJECT_MISMATCH",
                    details = mapOf(
                        "expectedProjectId" to binding.firebaseProjectId,
                        "actualProjectId" to actualProjectId
                    ),
                    context = appContext
                )
                return@withContext AdminPasswordResetResult.ProjectMismatch(
                    expectedProjectId = binding.firebaseProjectId,
                    actualProjectId = actualProjectId,
                    message = reason
                )
            }

            TenantAuthManager.configureAuthForTenant(
                auth = auth,
                appIdOverride = binding.internalAppTenantId,
                context = appContext
            )
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIREBASE_TENANT_BIND,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Bound FirebaseAuth to tenant '${auth.tenantId ?: binding.firebaseAuthTenantId}' for password reset",
                details = mapOf("boundTenantId" to (auth.tenantId ?: "null")),
                context = appContext
            )

            val maskedEmail = AdminAuthDebugLogger.maskEmail(normalizedEmail)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.PASSWORD_RESET,
                status = AdminAuthStepStatus.STARTED,
                summary = "Sending Firebase password-reset verification email",
                details = mapOf(
                    "email" to maskedEmail,
                    "tenantId" to (auth.tenantId ?: binding.firebaseAuthTenantId)
                ),
                context = appContext
            )

            withTimeout(AUTH_OPERATION_TIMEOUT_MS) {
                if (resetEmailSender != null) {
                    resetEmailSender(auth, normalizedEmail)
                } else {
                    auth.sendPasswordResetEmail(normalizedEmail).await()
                }
            }

            val successMessage = "A verified password-reset link has been sent to $maskedEmail for tenant '${binding.firebaseAuthTenantId}'. Open the link in your inbox to set a new password, then return here to sign in."
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.PASSWORD_RESET,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Password-reset verification email dispatched successfully",
                details = mapOf(
                    "email" to maskedEmail,
                    "tenantId" to binding.firebaseAuthTenantId,
                    "appId" to binding.internalAppTenantId
                ),
                context = appContext
            )
            AdminPasswordResetResult.EmailSent(
                maskedEmail = maskedEmail,
                tenantId = binding.firebaseAuthTenantId,
                appId = binding.internalAppTenantId,
                message = successMessage
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Admin password reset email request timed out")
            val msg = mapPasswordResetErrorCode("ERROR_AUTH_TIMEOUT")
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.PASSWORD_RESET,
                status = AdminAuthStepStatus.FAILURE,
                summary = msg,
                errorCode = "ERROR_AUTH_TIMEOUT",
                context = appContext
            )
            AdminPasswordResetResult.Error(
                message = msg,
                errorCode = "ERROR_AUTH_TIMEOUT",
                cause = e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            val normalizedCode = FirebaseAuthErrorHandler.extractErrorCode(e)
            Log.w(TAG, "Admin password reset FirebaseAuthException ($normalizedCode / ${e.errorCode}): ${e.message}")
            val mappedMessage = mapPasswordResetErrorCode(normalizedCode, e.localizedMessage)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.PASSWORD_RESET,
                status = AdminAuthStepStatus.FAILURE,
                summary = mappedMessage,
                errorCode = normalizedCode,
                details = mapOf("rawFirebaseCode" to e.errorCode),
                context = appContext
            )
            AdminPasswordResetResult.Error(
                message = mappedMessage,
                errorCode = normalizedCode,
                cause = e
            )
        } catch (e: Exception) {
            val normalizedCode = FirebaseAuthErrorHandler.extractErrorCode(e)
            Log.e(TAG, "Admin password reset exception ($normalizedCode): ${e.message}", e)
            val mappedMessage = mapPasswordResetErrorCode(normalizedCode, e.localizedMessage)
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.PASSWORD_RESET,
                status = AdminAuthStepStatus.FAILURE,
                summary = mappedMessage,
                errorCode = normalizedCode,
                details = mapOf("exceptionType" to e::class.java.simpleName),
                context = appContext
            )
            AdminPasswordResetResult.Error(
                message = mappedMessage,
                errorCode = normalizedCode,
                cause = e
            )
        }
    }

    internal fun mapPasswordResetErrorCode(normalizedCode: String, fallbackMessage: String? = null): String = when (normalizedCode) {
        "ERROR_INVALID_EMAIL" ->
            "Invalid email format. Please enter a valid registered Admin email address."
        "ERROR_USER_NOT_FOUND" ->
            "No Email/Password Admin account was found in this app tenant. Verify the email or use Google Admin Sign-In."
        "ERROR_USER_DISABLED" ->
            "This Admin account has been disabled in Firebase Identity Platform."
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Email/Password authentication is disabled for this Firebase tenant. Enable it in Identity Platform or use Google Sign-In."
        "ERROR_TOO_MANY_REQUESTS" ->
            "Too many password reset requests. Please wait a few minutes before requesting another reset link."
        "ERROR_NETWORK_REQUEST_FAILED" ->
            "Network error while sending the password-reset email. Check your internet connection and try again."
        "ERROR_TENANT_MISMATCH",
        "CONFIGURATION_NOT_FOUND" ->
            "Firebase Identity Platform tenant configuration is missing or mismatched for this app."
        "ERROR_AUTH_TIMEOUT" ->
            "Password reset request timed out while contacting Firebase. Check your connection and try again."
        else -> fallbackMessage?.takeIf { it.isNotBlank() }
            ?: "Unable to send password reset email ($normalizedCode). Please try again."
    }

    private fun mapGenericAuthError(
        e: Exception,
        normalizedCode: String,
        isGoogleSignInFlow: Boolean = false
    ): String {
        if (normalizedCode != "UNKNOWN_AUTH_ERROR") {
            return mapNormalizedAuthErrorCode(normalizedCode, e.localizedMessage, isGoogleSignInFlow)
        }
        return e.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Firebase Admin authentication failed."
    }
}
