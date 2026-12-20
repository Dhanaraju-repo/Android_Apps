package com.example.util

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

enum class FirestoreOperationType {
    CREATE,
    UPDATE,
    GET,
    LIST,
    WRITE
}

/**
 * Firestore-persisted Single-Admin Authentication session record stored at:
 * `/apps/{appId}/admin_auth_sessions/{uid}`
 */
@Keep
@IgnoreExtraProperties
data class AdminAuthSessionRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val appId: String = "",
    val firebaseAuthTenantId: String = "",
    val firebaseProjectId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = ROLE_ADMIN,
    val status: String = STATUS_ACTIVE,
    val authMethod: String = AUTH_METHOD_EMAIL_PASSWORD,
    val sessionExpiresAtMs: Long = 0L,
    val tokenExpiryMs: Long = 0L,
    val deviceSessionId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastVerifiedAt: Timestamp? = null
) {
    companion object {
        const val ROLE_ADMIN = "ADMIN"

        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_EXPIRED = "EXPIRED"
        const val STATUS_REVOKED = "REVOKED"
        const val STATUS_SIGNED_OUT = "SIGNED_OUT"

        const val AUTH_METHOD_EMAIL_PASSWORD = "EMAIL_PASSWORD"
        const val AUTH_METHOD_GOOGLE = "GOOGLE_CREDENTIAL_MANAGER"
        const val AUTH_METHOD_SESSION_RESTORE = "SESSION_RESTORE"

        val VALID_STATUSES = setOf(STATUS_ACTIVE, STATUS_EXPIRED, STATUS_REVOKED, STATUS_SIGNED_OUT)
        val VALID_ROLES = setOf(ROLE_ADMIN)
        val VALID_AUTH_METHODS = setOf(
            AUTH_METHOD_EMAIL_PASSWORD,
            AUTH_METHOD_GOOGLE,
            AUTH_METHOD_SESSION_RESTORE
        )
    }
}

sealed class FirestoreAuthStateResult {
    data class Active(val record: AdminAuthSessionRecord) : FirestoreAuthStateResult()
    data class Revoked(val status: String, val reason: String) : FirestoreAuthStateResult()
    data class Expired(val reason: String) : FirestoreAuthStateResult()
    data class Unauthorized(val errorCode: String, val message: String) : FirestoreAuthStateResult()
    data object Missing : FirestoreAuthStateResult()
    data class Unavailable(val errorCode: String, val message: String) : FirestoreAuthStateResult()
}

/**
 * Firestore-backed persistence and real-time observation layer for Single-Admin Auth State.
 *
 * Security & Architecture invariants:
 * - Always uses the named database via [FirebaseSyncManager.firestore] (never `(default)`).
 * - Scopes every session document to `/apps/{appId}/admin_auth_sessions/{uid}`.
 * - Relies on Firebase Security Rules (`authorizedAdminUid()` + `authorizedAdminTenantId()`) so
 *   only the deployment-configured Admin UID can read or write `/apps/{appId}/admin_auth_sessions/{uid}`.
 * - Preserves immutable `createdAt` across partial updates and excludes forbidden legacy fields.
 */
object AdminAuthStateRepository {
    private const val TAG = "AdminAuthStateRepo"
    private const val COLLECTION_APPS = "apps"
    private const val SUBCOLLECTION_SESSIONS = "admin_auth_sessions"
    private const val WRITE_TIMEOUT_MS = 15_000L
    private const val READ_TIMEOUT_MS = 12_000L

    private fun firestoreInstance(overrideDb: FirebaseFirestore? = null): FirebaseFirestore =
        overrideDb ?: FirebaseSyncManager.firestore

    fun sessionDocumentPath(appId: String, uid: String): String {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val cleanUid = uid.trim()
        return "$COLLECTION_APPS/$cleanAppId/$SUBCOLLECTION_SESSIONS/$cleanUid"
    }

    private fun requireSignedInUid(): String {
        val uid = FirebaseSyncManager.auth.currentUser?.uid?.trim().orEmpty()
        require(uid.isNotBlank()) { "Firebase Admin user must be signed in before accessing Firestore auth state." }
        return uid
    }

    internal fun extractFirestoreException(throwable: Throwable?): FirebaseFirestoreException? =
        generateSequence(throwable) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    internal fun handleFirestoreError(
        exception: Exception,
        operationType: FirestoreOperationType,
        path: String,
        stage: AdminAuthStage = AdminAuthStage.FIRESTORE_AUTH_STATE_PERSIST,
        context: Context? = null
    ) {
        val firestoreException = extractFirestoreException(exception)
        val errorCode = firestoreException?.code?.name
            ?: if (exception is TimeoutCancellationException) "DEADLINE_EXCEEDED" else exception::class.java.simpleName
        val currentUser = try {
            FirebaseSyncManager.auth.currentUser
        } catch (_: Throwable) {
            null
        }
        val structuredPayload = buildString {
            append("{")
            append("\"operation\":\"${operationType.name}\",")
            append("\"path\":\"$path\",")
            append("\"databaseId\":\"${FirebaseSyncManager.FIRESTORE_DATABASE_ID}\",")
            append("\"errorCode\":\"$errorCode\",")
            append("\"uid\":\"${currentUser?.uid.orEmpty()}\",")
            append("\"tenantId\":\"${currentUser?.tenantId.orEmpty()}\",")
            append("\"message\":\"${(firestoreException?.message ?: exception.message).orEmpty().replace("\"", "'")}\"")
            append("}")
        }
        try {
            Log.e(TAG, "FirestoreError $structuredPayload", exception)
        } catch (_: Throwable) {
            // Safe no-op in pure JVM tests
        }
        AdminAuthDebugLogger.logStep(
            stage = stage,
            status = AdminAuthStepStatus.WARNING,
            summary = "Firestore ${operationType.name} failed ($errorCode): ${firestoreException?.message ?: exception.message ?: "unknown error"}",
            errorCode = errorCode,
            details = mapOf(
                "firestorePath" to path,
                "databaseId" to FirebaseSyncManager.FIRESTORE_DATABASE_ID,
                "uid" to currentUser?.uid.orEmpty().ifBlank { "none" },
                "tenantId" to currentUser?.tenantId.orEmpty().ifBlank { "none" }
            ),
            context = context
        )
    }

    /**
     * Pure deterministic evaluator for a fetched [AdminAuthSessionRecord].
     * Enforces UID/app binding, single-admin role, remote revocation/sign-out status, and expiry timestamps.
     */
    fun evaluateRemoteSessionRecord(
        record: AdminAuthSessionRecord?,
        expectedUid: String,
        expectedAppId: String,
        nowMs: Long = System.currentTimeMillis()
    ): FirestoreAuthStateResult {
        if (record == null) return FirestoreAuthStateResult.Missing
        val cleanExpectedUid = expectedUid.trim()
        val normalizedExpectedApp = TenantAuthManager.normalizeInternalAppId(expectedAppId)
        val recordUid = record.uid.ifBlank { record.id }.trim()
        val recordApp = TenantAuthManager.normalizeInternalAppId(record.appId)

        if (recordUid != cleanExpectedUid) {
            return FirestoreAuthStateResult.Revoked(
                status = "UID_MISMATCH",
                reason = "Firestore auth session belongs to a different account."
            )
        }
        if (recordApp.isNotBlank() && recordApp != normalizedExpectedApp) {
            return FirestoreAuthStateResult.Revoked(
                status = "APP_MISMATCH",
                reason = "Firestore auth session is scoped to '$recordApp', not '$normalizedExpectedApp'."
            )
        }
        if (record.role.trim().uppercase() != AdminAuthSessionRecord.ROLE_ADMIN) {
            return FirestoreAuthStateResult.Revoked(
                status = "ROLE_INVALID",
                reason = "Firestore auth session role '${record.role}' is not valid for the Single-Admin policy."
            )
        }
        val normalizedStatus = record.status.trim().uppercase()
        return when (normalizedStatus) {
            AdminAuthSessionRecord.STATUS_REVOKED ->
                FirestoreAuthStateResult.Revoked(
                    status = normalizedStatus,
                    reason = "Your Admin session was revoked remotely. Please sign in again."
                )
            AdminAuthSessionRecord.STATUS_SIGNED_OUT ->
                FirestoreAuthStateResult.Revoked(
                    status = normalizedStatus,
                    reason = "This Admin session was signed out. Please sign in again."
                )
            AdminAuthSessionRecord.STATUS_EXPIRED ->
                FirestoreAuthStateResult.Expired(
                    reason = "Your Admin session expired in cloud auth state. Please sign in again."
                )
            AdminAuthSessionRecord.STATUS_ACTIVE -> {
                if (record.sessionExpiresAtMs > 0L && nowMs >= record.sessionExpiresAtMs) {
                    FirestoreAuthStateResult.Expired(
                        reason = "Your Admin session TTL has expired. Please sign in again."
                    )
                } else {
                    FirestoreAuthStateResult.Active(record)
                }
            }
            else ->
                FirestoreAuthStateResult.Revoked(
                    status = normalizedStatus.ifBlank { "UNKNOWN" },
                    reason = "Unrecognized Admin session status ('$normalizedStatus'). Please sign in again."
                )
        }
    }

    /**
     * Persists a verified active Admin session to Firestore at `/apps/{appId}/admin_auth_sessions/{uid}`.
     * Preserves immutable `createdAt` if updating an existing session document.
     *
     * When [verifyFromServer] is `true`, performs a [Source.SERVER] readback immediately after
     * writing so the Firebase Security Rules check (`authorizedAdminUid()`) is confirmed live.
     */
    suspend fun persistActiveSession(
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
        verifyFromServer: Boolean = false,
        firestoreOverride: FirebaseFirestore? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val cleanUid = uid.trim()
        val docPath = sessionDocumentPath(normalizedAppId, cleanUid)
        val roleValue = AdminAuthSessionRecord.ROLE_ADMIN
        val safeAuthMethod = if (authMethod in AdminAuthSessionRecord.VALID_AUTH_METHODS) {
            authMethod
        } else {
            AdminAuthSessionRecord.AUTH_METHOD_EMAIL_PASSWORD
        }

        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.FIRESTORE_AUTH_STATE_PERSIST,
            status = AdminAuthStepStatus.STARTED,
            summary = "Verifying protected Admin access & persisting $roleValue auth state to Firestore",
            details = mapOf(
                "firestorePath" to docPath,
                "role" to roleValue,
                "tenantId" to firebaseAuthTenantId,
                "authMethod" to safeAuthMethod,
                "verifyFromServer" to verifyFromServer.toString()
            ),
            context = context
        )

        try {
            val signedInUid = requireSignedInUid()
            require(cleanUid == signedInUid) { "Cannot persist Admin session for UID '$cleanUid' while signed in as '$signedInUid'." }
            require(normalizedAppId.isNotBlank()) { "appId is required." }
            require(firebaseAuthTenantId.isNotBlank()) { "firebaseAuthTenantId is required." }
            require(firebaseProjectId.isNotBlank()) { "firebaseProjectId is required." }
            require(sessionExpiresAtMs > 0L) { "sessionExpiresAtMs must be positive." }

            val db = firestoreInstance(firestoreOverride)
            val docRef = db.collection(COLLECTION_APPS)
                .document(normalizedAppId)
                .collection(SUBCOLLECTION_SESSIONS)
                .document(cleanUid)

            val existing = withTimeout(WRITE_TIMEOUT_MS) {
                docRef.get(if (verifyFromServer) Source.SERVER else Source.DEFAULT).await()
            }

            val baseFields = linkedMapOf<String, Any>(
                "uid" to cleanUid,
                "appId" to normalizedAppId,
                "firebaseAuthTenantId" to firebaseAuthTenantId.trim(),
                "firebaseProjectId" to firebaseProjectId.trim(),
                "email" to email.trim().lowercase().take(320),
                "displayName" to displayName.trim().take(120).ifBlank { AdminSessionManager.ADMIN_NAME },
                "role" to roleValue,
                "status" to AdminAuthSessionRecord.STATUS_ACTIVE,
                "authMethod" to safeAuthMethod,
                "sessionExpiresAtMs" to sessionExpiresAtMs,
                "tokenExpiryMs" to tokenExpiryMs.coerceAtLeast(0L),
                "deviceSessionId" to UUID.randomUUID().toString().take(16),
                "updatedAt" to FieldValue.serverTimestamp(),
                "lastVerifiedAt" to FieldValue.serverTimestamp()
            )

            withTimeout(WRITE_TIMEOUT_MS) {
                if (existing.exists() && existing.getTimestamp("createdAt") != null) {
                    docRef.update(baseFields).await()
                } else {
                    baseFields["createdAt"] = FieldValue.serverTimestamp()
                    docRef.set(baseFields).await()
                }
            }

            if (verifyFromServer) {
                val verifiedSnapshot = withTimeout(READ_TIMEOUT_MS) {
                    docRef.get(Source.SERVER).await()
                }
                if (!verifiedSnapshot.exists()) {
                    throw IllegalStateException("Server verification readback returned no Admin session document.")
                }
                val record = verifiedSnapshot.toObject(
                    AdminAuthSessionRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val evaluation = evaluateRemoteSessionRecord(
                    record = record,
                    expectedUid = cleanUid,
                    expectedAppId = normalizedAppId
                )
                if (evaluation !is FirestoreAuthStateResult.Active) {
                    throw IllegalStateException("Server verification readback did not confirm an ACTIVE ADMIN session ($evaluation).")
                }
            }

            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.FIRESTORE_AUTH_STATE_PERSIST,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Protected Admin write & verification succeeded ($roleValue / ACTIVE)",
                details = mapOf(
                    "firestorePath" to docPath,
                    "operation" to if (existing.exists()) "UPDATE" else "CREATE"
                ),
                context = context
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, FirestoreOperationType.WRITE, docPath, context = context)
                Result.failure(e)
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.WRITE, docPath, context = context)
            Result.failure(e)
        }
    }

    /**
     * Fetches `/apps/{appId}/admin_auth_sessions/{uid}` from Firestore and validates
     * whether the remote session is active, expired, revoked, or rejected by Security Rules.
     */
    suspend fun fetchAndValidateRemoteSession(
        context: Context,
        appId: String,
        uid: String,
        nowMs: Long = System.currentTimeMillis(),
        source: Source = Source.DEFAULT,
        firestoreOverride: FirebaseFirestore? = null
    ): FirestoreAuthStateResult = withContext(Dispatchers.IO) {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val cleanUid = uid.trim()
        val docPath = sessionDocumentPath(normalizedAppId, cleanUid)
        if (normalizedAppId.isBlank() || cleanUid.isBlank()) {
            return@withContext FirestoreAuthStateResult.Missing
        }

        AdminAuthDebugLogger.logStep(
            stage = AdminAuthStage.SESSION_RESTORE,
            status = AdminAuthStepStatus.STARTED,
            summary = "Checking protected Firestore Admin auth state (source=${source.name})",
            details = mapOf("firestorePath" to docPath),
            context = context
        )

        try {
            val db = firestoreInstance(firestoreOverride)
            val docRef = db.collection(COLLECTION_APPS)
                .document(normalizedAppId)
                .collection(SUBCOLLECTION_SESSIONS)
                .document(cleanUid)

            val snapshot = withTimeout(READ_TIMEOUT_MS) {
                docRef.get(source).await()
            }
            if (!snapshot.exists()) {
                AdminAuthDebugLogger.logStep(
                    stage = AdminAuthStage.SESSION_RESTORE,
                    status = AdminAuthStepStatus.WARNING,
                    summary = "No Firestore auth session document found yet",
                    details = mapOf("firestorePath" to docPath),
                    context = context
                )
                return@withContext FirestoreAuthStateResult.Missing
            }

            val record = snapshot.toObject(
                AdminAuthSessionRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val evaluation = evaluateRemoteSessionRecord(
                record = record,
                expectedUid = cleanUid,
                expectedAppId = normalizedAppId,
                nowMs = nowMs
            )
            when (evaluation) {
                is FirestoreAuthStateResult.Active -> {
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.SESSION_RESTORE,
                        status = AdminAuthStepStatus.SUCCESS,
                        summary = "Firestore auth state verified ACTIVE (role=${evaluation.record.role})",
                        details = mapOf(
                            "firestorePath" to docPath,
                            "role" to evaluation.record.role,
                            "status" to evaluation.record.status
                        ),
                        context = context
                    )
                }
                is FirestoreAuthStateResult.Revoked -> {
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.SESSION_RESTORE,
                        status = AdminAuthStepStatus.FAILURE,
                        summary = evaluation.reason,
                        errorCode = "SESSION_${evaluation.status}",
                        details = mapOf("firestorePath" to docPath),
                        context = context
                    )
                }
                is FirestoreAuthStateResult.Expired -> {
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.SESSION_RESTORE,
                        status = AdminAuthStepStatus.FAILURE,
                        summary = evaluation.reason,
                        errorCode = "SESSION_EXPIRED",
                        details = mapOf("firestorePath" to docPath),
                        context = context
                    )
                }
                else -> Unit
            }
            evaluation
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, FirestoreOperationType.GET, docPath, AdminAuthStage.SESSION_RESTORE, context)
                FirestoreAuthStateResult.Unavailable("DEADLINE_EXCEEDED", "Timed out checking Firestore auth state.")
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.GET, docPath, AdminAuthStage.SESSION_RESTORE, context)
            val firestoreError = extractFirestoreException(e)
            val code = firestoreError?.code?.name ?: e::class.java.simpleName
            if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                FirestoreAuthStateResult.Unauthorized(
                    errorCode = code,
                    message = firestoreError.message ?: "Account is not authorized by Firebase Security Rules."
                )
            } else {
                FirestoreAuthStateResult.Unavailable(code, e.message ?: "Unable to read Firestore auth state.")
            }
        }
    }

    /**
     * Marks the Firestore Admin auth session document as [targetStatus] (e.g. `SIGNED_OUT` or `EXPIRED`).
     * Must be invoked BEFORE `FirebaseAuth.signOut()` so security rules can authorize the status update.
     */
    suspend fun markSessionStatus(
        context: Context,
        appId: String,
        uid: String,
        targetStatus: String = AdminAuthSessionRecord.STATUS_SIGNED_OUT,
        firestoreOverride: FirebaseFirestore? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val cleanUid = uid.trim()
        val docPath = sessionDocumentPath(normalizedAppId, cleanUid)
        if (normalizedAppId.isBlank() || cleanUid.isBlank()) {
            return@withContext Result.success(Unit)
        }
        val safeStatus = if (targetStatus in AdminAuthSessionRecord.VALID_STATUSES) {
            targetStatus
        } else {
            AdminAuthSessionRecord.STATUS_SIGNED_OUT
        }

        try {
            val currentUid = FirebaseSyncManager.auth.currentUser?.uid?.trim().orEmpty()
            if (currentUid.isBlank()) {
                return@withContext Result.success(Unit)
            }
            val db = firestoreInstance(firestoreOverride)
            val docRef = db.collection(COLLECTION_APPS)
                .document(normalizedAppId)
                .collection(SUBCOLLECTION_SESSIONS)
                .document(cleanUid)

            withTimeout(WRITE_TIMEOUT_MS) {
                val existing = docRef.get().await()
                if (existing.exists()) {
                    docRef.update(
                        mapOf(
                            "status" to safeStatus,
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "lastVerifiedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            AdminAuthDebugLogger.logStep(
                stage = AdminAuthStage.SESSION_LOGOUT,
                status = AdminAuthStepStatus.SUCCESS,
                summary = "Updated Firestore auth session status to $safeStatus",
                details = mapOf("firestorePath" to docPath, "status" to safeStatus),
                context = context
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, FirestoreOperationType.UPDATE, docPath, AdminAuthStage.SESSION_LOGOUT, context)
                Result.failure(e)
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.UPDATE, docPath, AdminAuthStage.SESSION_LOGOUT, context)
            Result.failure(e)
        }
    }

    /**
     * Real-time observer for `/apps/{appId}/admin_auth_sessions/{uid}` using first-party
     * `DocumentReference.snapshots()`. Emits `Result<AdminAuthSessionRecord?>` so live
     * revocations or remote sign-outs immediately propagate to the Admin Dashboard.
     */
    fun observeAdminAuthSession(
        appId: String,
        uid: String,
        firestoreOverride: FirebaseFirestore? = null
    ): Flow<Result<AdminAuthSessionRecord?>> = flow {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val cleanUid = uid.trim()
        if (normalizedAppId.isBlank() || cleanUid.isBlank()) {
            emit(Result.success(null))
            return@flow
        }
        val docPath = sessionDocumentPath(normalizedAppId, cleanUid)
        val db = firestoreInstance(firestoreOverride)
        val docRef = db.collection(COLLECTION_APPS)
            .document(normalizedAppId)
            .collection(SUBCOLLECTION_SESSIONS)
            .document(cleanUid)

        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    val record = if (snapshot.exists()) {
                        snapshot.toObject(
                            AdminAuthSessionRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                    // Prevent stale offline-cache SIGNED_OUT documents from falsely terminating a freshly restored or re-logged-in session
                    if (snapshot.metadata.isFromCache &&
                        record != null &&
                        record.status.equals(AdminAuthSessionRecord.STATUS_SIGNED_OUT, ignoreCase = true)
                    ) {
                        Result.success(null)
                    } else {
                        Result.success(record)
                    }
                }
                .catch { error ->
                    val firestoreError = extractFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    val stillSignedInAsUid = try {
                        FirebaseSyncManager.auth.currentUser?.uid == cleanUid
                    } catch (_: Throwable) {
                        false
                    }
                    if (exceptionToLog != null && stillSignedInAsUid) {
                        handleFirestoreError(
                            exception = exceptionToLog,
                            operationType = FirestoreOperationType.GET,
                            path = docPath,
                            stage = AdminAuthStage.SESSION_RESTORE
                        )
                    }
                    emit(Result.failure(firestoreError ?: error))
                }
        )
    }
}
