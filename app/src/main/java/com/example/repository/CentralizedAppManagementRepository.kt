package com.example.repository

import android.content.Context
import android.util.Log
import com.example.data.SampleData
import com.example.model.AppStatus
import com.example.model.AppTenantModel
import com.example.util.AdminFirebaseAuthManager
import com.example.util.AdminSessionManager
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.UUID

/**
 * Writes app-specific management status and audit records under each selected app's own scope.
 */
object CentralizedAppManagementRepository {

    suspend fun refreshStatuses(context: Context): Result<Int> {
        val appContext = context.applicationContext
        if (!AdminSessionManager.canModifyProductionData(appContext) ||
            !AdminSessionManager.isSingleAdminSession(appContext)
        ) {
            return Result.failure(SecurityException("Verified Super Admin access is required."))
        }

        val adminApp = com.example.data.ExamAppsData.allExams.firstOrNull()
            ?: return Result.failure(IllegalStateException("The registered app catalog is empty."))
        AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(appContext, adminApp.id)
            .getOrElse { return Result.failure(it) }

        return try {
            val snapshots = FirebaseSyncManager.firestore
                .collectionGroup("admin_settings")
                .whereEqualTo("settingId", "central_management")
                .get()
                .await()
            val officialAppIds = com.example.data.ExamAppsData.allExams.mapTo(hashSetOf()) { it.id }
            var refreshedCount = 0

            snapshots.documents.forEach { document ->
                val appId = document.getString("appId").orEmpty()
                if (appId !in officialAppIds || document.reference.parent.parent?.id != appId) {
                    return@forEach
                }
                val rawSettings = document.getString("settingsJson").orEmpty()
                val rawStatus = try {
                    JSONObject(rawSettings).optString("status")
                } catch (error: Exception) {
                    Log.w("CentralAppManagement", "Ignoring malformed status config for $appId.", error)
                    return@forEach
                }
                val status = AppStatus.entries.firstOrNull { it.name == rawStatus }
                if (status == null) {
                    Log.w("CentralAppManagement", "Ignoring unsupported status '$rawStatus' for $appId.")
                    return@forEach
                }
                val index = SampleData.appsListState.indexOfFirst { it.id == appId }
                if (index >= 0) {
                    SampleData.appsListState[index] = SampleData.appsListState[index].copy(
                        status = status,
                        updatedAt = document.getLong("updatedAtMs") ?: SampleData.appsListState[index].updatedAt
                    )
                    refreshedCount += 1
                }
            }
            Result.success(refreshedCount)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun updateStatuses(
        context: Context,
        targetApps: List<AppTenantModel>,
        status: AppStatus
    ): Result<Int> {
        val appContext = context.applicationContext
        if (!AdminSessionManager.canModifyProductionData(appContext) ||
            !AdminSessionManager.isSingleAdminSession(appContext)
        ) {
            return Result.failure(SecurityException("Verified Super Admin access is required."))
        }

        val appsById = SampleData.appsListState.associateBy { it.id }
        val officialAppIds = com.example.data.ExamAppsData.allExams.mapTo(hashSetOf()) { it.id }
        val apps = targetApps.distinctBy { it.id }
        if (apps.isEmpty() || apps.any { candidate ->
                candidate.id.isBlank() || candidate.id !in officialAppIds || appsById[candidate.id] == null
            }
        ) {
            return Result.failure(IllegalArgumentException("Only registered apps can receive a centralized status update."))
        }

        val admin = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
            context = appContext,
            appId = apps.first().id
        ).getOrElse { return Result.failure(it) }

        val operationId = UUID.randomUUID().toString()
        var completedCount = 0
        val firestore = FirebaseSyncManager.firestore

        return try {
            // Two writes per app (setting + audit entry), kept below Firestore's 500-write limit.
            apps.chunked(200).forEach { appChunk ->
                val batch = firestore.batch()
                appChunk.forEach { app ->
                    val binding = TenantAuthManager.resolveBindingForAppModel(app)
                    if (!AdminSessionManager.canSwitchToApp(
                            appContext,
                            app.id,
                            binding.firebaseAuthTenantId
                        )
                    ) {
                        throw SecurityException("Admin access is not authorized for ${app.id}.")
                    }

                    val nowMs = System.currentTimeMillis()
                    val settingRef = firestore.collection("apps")
                        .document(app.id)
                        .collection("admin_settings")
                        .document("central_management")
                    val auditRef = firestore.collection("apps")
                        .document(app.id)
                        .collection("content_audit_logs")
                        .document("$operationId-${app.id}")

                    batch.set(
                        settingRef,
                        mapOf(
                            "appId" to app.id,
                            "settingId" to "central_management",
                            "tenantId" to binding.firebaseAuthTenantId,
                            "settingsJson" to """{"status":"${status.name}"}""",
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "updatedAtMs" to nowMs,
                            "updatedByUid" to admin.uid,
                            "updatedByEmail" to admin.email
                        )
                    )
                    batch.set(
                        auditRef,
                        mapOf(
                            "appId" to app.id,
                            "tenantId" to binding.firebaseAuthTenantId,
                            "action" to "APP_STATUS_UPDATED",
                            "status" to status.name,
                            "operationId" to operationId,
                            "adminUid" to admin.uid,
                            "adminEmail" to admin.email,
                            "timestamp" to FieldValue.serverTimestamp(),
                            "timestampMs" to nowMs
                        )
                    )
                }

                batch.commit().await()
                appChunk.forEach { app ->
                    val index = SampleData.appsListState.indexOfFirst { it.id == app.id }
                    if (index >= 0) {
                        val updated = SampleData.appsListState[index].copy(
                            status = status,
                            updatedAt = System.currentTimeMillis()
                        )
                        SampleData.appsListState[index] = updated
                        SampleData.logAction(
                            adminId = admin.uid,
                            adminName = admin.email,
                            action = "UPDATED",
                            appId = app.id,
                            appName = app.name,
                            details = "Status changed to ${status.name} (central operation $operationId)"
                        )
                    }
                }
                completedCount += appChunk.size
            }
            Result.success(completedCount)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = if (completedCount > 0) {
                "Status sync stopped after $completedCount of ${apps.size} apps. ${error.message.orEmpty()}"
            } else {
                error.message ?: "Unable to synchronize app status."
            }
            Result.failure(IllegalStateException(message, error))
        }
    }
}
