package com.example.repository

import com.example.model.AdminUserModel
import com.example.model.SubscriptionSource
import com.example.model.UserAccountStatus
import com.example.util.FirebaseSyncManager
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class PlatformAnalyticsSummary(
    val available: Boolean = false,
    val cached: Boolean = false,
    val appId: String = "",
    val generatedAt: Long = 0L,
    val totalRegisteredUsers: Long = 0L,
    val activeUsers30d: Long = 0L,
    val verifiedUsers: Long = 0L,
    val activeSubscriptions: Long = 0L,
    val expiredSubscriptions: Long = 0L,
    val error: String? = null
)

data class AdminUsersPageResult(
    val available: Boolean = false,
    val appId: String = "",
    val pageSize: Int = 25,
    val hasMore: Boolean = false,
    val nextCursorId: String? = null,
    val users: List<AdminUserModel> = emptyList(),
    val error: String? = null
)

/**
 * Connects Admin Panel analytics & user directory directly to server-side Cloud Functions
 * (`getPlatformAnalyticsSummary` and `listAdminUsersDirectory`). Never fabricates fake counts.
 */
object AdminAnalyticsRepository {
    private const val FUNCTIONS_REGION = "us-central1"

    private fun functionsClient(): FirebaseFunctions =
        FirebaseFunctions.getInstance(FirebaseSyncManager.firestore.app, FUNCTIONS_REGION)

    @Suppress("UNCHECKED_CAST")
    suspend fun fetchSummary(
        appId: String = "",
        forceRefresh: Boolean = false
    ): Result<PlatformAnalyticsSummary> = try {
        val payload = hashMapOf<String, Any>(
            "forceRefresh" to forceRefresh
        ).apply {
            if (appId.isNotBlank() && !appId.equals("ALL", ignoreCase = true)) {
                put("appId", appId.trim())
            }
        }
        val raw = functionsClient()
            .getHttpsCallable("getPlatformAnalyticsSummary")
            .call(payload)
            .await()
            .data as? Map<String, Any?>
            ?: return Result.success(
                PlatformAnalyticsSummary(available = false, appId = appId, error = "Empty analytics response.")
            )

        val available = raw["available"] == true
        Result.success(
            PlatformAnalyticsSummary(
                available = available,
                cached = raw["cached"] == true,
                appId = raw["appId"]?.toString().orEmpty(),
                generatedAt = (raw["generatedAt"] as? Number)?.toLong() ?: 0L,
                totalRegisteredUsers = (raw["totalRegisteredUsers"] as? Number)?.toLong() ?: 0L,
                activeUsers30d = (raw["activeUsers30d"] as? Number)?.toLong() ?: 0L,
                verifiedUsers = (raw["verifiedUsers"] as? Number)?.toLong() ?: 0L,
                activeSubscriptions = (raw["activeSubscriptions"] as? Number)?.toLong() ?: 0L,
                expiredSubscriptions = (raw["expiredSubscriptions"] as? Number)?.toLong() ?: 0L,
                error = raw["error"]?.toString()
            )
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (err: Exception) {
        Result.failure(err)
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun fetchUsersPage(
        appId: String = "",
        pageSize: Int = 25,
        cursorId: String? = null,
        subscriptionFilter: String = "ALL"
    ): Result<AdminUsersPageResult> = try {
        val payload = hashMapOf<String, Any>(
            "pageSize" to pageSize.coerceIn(1, 100),
            "subscriptionFilter" to subscriptionFilter.uppercase()
        ).apply {
            if (appId.isNotBlank() && !appId.equals("ALL", ignoreCase = true)) {
                put("appId", appId.trim())
            }
            if (!cursorId.isNullOrBlank()) {
                put("cursorId", cursorId.trim())
            }
        }
        val raw = functionsClient()
            .getHttpsCallable("listAdminUsersDirectory")
            .call(payload)
            .await()
            .data as? Map<String, Any?>
            ?: return Result.success(
                AdminUsersPageResult(available = false, appId = appId, error = "Empty user directory response.")
            )

        val rows = (raw["users"] as? List<Map<String, Any?>>).orEmpty()
        val mappedUsers = rows.map { row ->
            val isPro = row["isProSubscribed"] == true
            val expiresMs = (row["expiresAt"] as? Number)?.toLong()?.takeIf { it > 0L }
            AdminUserModel(
                id = row["uid"]?.toString()?.ifBlank { row["id"]?.toString().orEmpty() }.orEmpty(),
                appId = row["appId"]?.toString()?.ifBlank { appId }.orEmpty(),
                name = row["displayName"]?.toString().orEmpty().ifBlank { "Registered Candidate" },
                email = row["email"]?.toString().orEmpty(),
                phone = row["phone"]?.toString().orEmpty(),
                registeredAt = (row["createdAt"] as? Number)?.toLong() ?: 0L,
                lastActiveAt = (row["lastActiveAt"] as? Number)?.toLong() ?: 0L,
                isPremium = isPro,
                subscriptionPlan = row["subscriptionPlan"]?.toString()?.takeIf { it.isNotBlank() },
                status = UserAccountStatus.ACTIVE,
                totalMcqsAttempted = (row["totalMcqsAttempted"] as? Number)?.toInt() ?: 0,
                totalMockTestsAttempted = (row["totalMockTestsAttempted"] as? Number)?.toInt() ?: 0,
                averageAccuracy = (row["averageAccuracy"] as? Number)?.toDouble() ?: 0.0,
                subscriptionSource = if (isPro) SubscriptionSource.PAID else SubscriptionSource.NONE,
                expiresAt = expiresMs
            )
        }
        Result.success(
            AdminUsersPageResult(
                available = raw["available"] == true,
                appId = raw["appId"]?.toString().orEmpty(),
                pageSize = (raw["pageSize"] as? Number)?.toInt() ?: pageSize,
                hasMore = raw["hasMore"] == true,
                nextCursorId = raw["nextCursorId"]?.toString()?.takeIf { it.isNotBlank() },
                users = mappedUsers,
                error = raw["error"]?.toString()
            )
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (err: Exception) {
        Result.failure(err)
    }
}
