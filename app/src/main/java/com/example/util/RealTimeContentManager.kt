package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.SampleData
import com.example.model.*
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class LiveContentVersionState(
    val appId: String = "",
    val version: Long = 0L,
    val section: String = "",
    val latestContentKey: String = "",
    val latestContentUrl: String = "",
    val storageProvider: String = "cloudflare_r2",
    val updatedAt: Long = 0L
)

/**
 * Centralized RealTimeContentManager service using Firestore onSnapshot listeners
 * to manage all content synchronization (Subjects, Units, Topics, Current Affairs,
 * Mock Tests, Themes, Posters, and Live Content Version for Cloudflare R2 CDN).
 *
 * Implements proper lifecycle handling (startSync / stopSync / onStart / onStop)
 * to clean up listeners and prevent duplicate stream subscriptions across navigation cycles.
 */
object RealTimeContentManager {
    private const val TAG = "RealTimeContentManager"
    private val activeListeners = ConcurrentHashMap<String, ListenerRegistration>()
    private var isStarted = false
    private var currentSyncedAppId: String? = null

    private val _liveContentVersion = MutableStateFlow(LiveContentVersionState())
    val liveContentVersion: StateFlow<LiveContentVersionState> = _liveContentVersion.asStateFlow()

    @Synchronized
    fun startSync(context: Context, appId: String = SampleData.currentActiveAppId.value) {
        if (isStarted && currentSyncedAppId == appId) {
            Log.d(TAG, "RealTimeContentManager already active for app: $appId")
            return
        }

        // Clean up any existing listeners before starting fresh
        stopSync()

        isStarted = true
        currentSyncedAppId = appId
        Log.d(TAG, "Starting RealTimeContentManager sync for app: $appId")

        val db = FirebaseSyncManager.firestore

        // 1. Listen to Dynamic Theme Config + Live Content Version (Cloudflare R2 CDN invalidation signal)
        try {
            val configReg = db.collection("apps").document(appId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "App config snapshot listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        try {
                            val remoteVersion = snapshot.getLong("liveContentVersion") ?: 0L
                            if (remoteVersion > 0L && remoteVersion != _liveContentVersion.value.version) {
                                val nextState = LiveContentVersionState(
                                    appId = appId,
                                    version = remoteVersion,
                                    section = snapshot.getString("liveContentSection").orEmpty(),
                                    latestContentKey = snapshot.getString("latestContentKey").orEmpty(),
                                    latestContentUrl = snapshot.getString("latestContentUrl").orEmpty(),
                                    storageProvider = snapshot.getString("storageProvider") ?: "cloudflare_r2",
                                    updatedAt = snapshot.getLong("liveContentUpdatedAt") ?: remoteVersion
                                )
                                _liveContentVersion.value = nextState
                                Log.d(TAG, "Live content version updated for $appId -> v${nextState.version} (${nextState.section})")
                            }

                            val themeModel = snapshot.toObject(DynamicThemeConfigModel::class.java)
                            if (themeModel != null) {
                                SampleData.updateDynamicThemeConfig(themeModel)
                                Log.d(TAG, "Synced dynamic theme config for $appId")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing dynamic theme config: ${e.message}")
                        }
                    }
                }
            configReg?.let { activeListeners["app_config_$appId"] = it }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach app config listener: ${e.message}")
        }

        // 2. Listen to Syllabus Real-time Collection (canonical path apps/{appId}/syllabus)
        try {
            val subjectsReg = db.collection("apps").document(appId).collection("syllabus")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Syllabus snapshot listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null && !snapshot.isEmpty) {
                        try {
                            val remoteSubjects = snapshot.documents.mapNotNull { doc ->
                                doc.toObject(Subject::class.java)?.copy(id = doc.id, appId = appId)
                            }
                            if (remoteSubjects.isNotEmpty()) {
                                SampleData.mergeRemoteSubjectsForApp(
                                    appId = appId,
                                    remoteSubjects = remoteSubjects,
                                    preserveLocalDirty = true
                                )
                                Log.d(TAG, "Merged ${remoteSubjects.size} syllabus subjects in real-time for $appId")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing syllabus snapshot: ${e.message}")
                        }
                    }
                }
            subjectsReg?.let { activeListeners["subjects_$appId"] = it }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach syllabus listener: ${e.message}")
        }

        // 3. Listen to Promotional Posters Real-time Collection
        try {
            val postersReg = db.collection("apps").document(appId).collection("posters")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Posters snapshot listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        try {
                            val remotePosters = snapshot.documents.mapNotNull { doc ->
                                doc.toObject(PromotionalPosterModel::class.java)?.copy(id = doc.id)
                            }
                            if (remotePosters.isNotEmpty()) {
                                remotePosters.forEach { SampleData.upsertPosterLocalOnly(it) }
                                Log.d(TAG, "Synced ${remotePosters.size} promotional posters in real-time")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing posters snapshot: ${e.message}")
                        }
                    }
                }
            postersReg?.let { activeListeners["posters_$appId"] = it }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach posters listener: ${e.message}")
        }

        // 4. Listen to Mock Tests Real-time Collection
        try {
            val mockTestsReg = db.collection("apps").document(appId).collection("mock_tests")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Mock Tests snapshot listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        try {
                            val remoteTests = snapshot.documents.mapNotNull { doc ->
                                doc.toObject(GeneratedMockTest::class.java)?.copy(id = doc.id)
                            }
                            if (remoteTests.isNotEmpty()) {
                                remoteTests.forEach { test ->
                                    if (!SampleData.generatedMockTestsState.any { it.id == test.id }) {
                                        SampleData.generatedMockTestsState.add(test)
                                    }
                                }
                                Log.d(TAG, "Synced ${remoteTests.size} mock tests in real-time")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing mock tests snapshot: ${e.message}")
                        }
                    }
                }
            mockTestsReg?.let { activeListeners["mock_tests_$appId"] = it }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach mock tests listener: ${e.message}")
        }

        // 5. Listen to Authoritative Per-App Subscription Plans (apps/{appId}/subscription_plans)
        // Strict appId query + defensive client-side appId check prevents cross-app leakage.
        try {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
            val plansReg = db.collection("apps").document(cleanAppId)
                .collection("subscription_plans")
                .whereEqualTo("appId", cleanAppId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Subscription plans snapshot listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        try {
                            val remotePlans = snapshot.documents.mapNotNull { doc ->
                                val data = doc.data ?: return@mapNotNull null
                                FirebaseSyncManager.parseFirestoreSubscriptionPlan(doc.id, data, cleanAppId)
                            }
                            com.example.data.SubscriptionRepository.replaceRemoteAppPlans(cleanAppId, remotePlans)
                            Log.d(TAG, "Synced ${remotePlans.size} strict subscription plans for $cleanAppId")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing subscription_plans snapshot: ${e.message}")
                        }
                    }
                }
            plansReg?.let { activeListeners["subscription_plans_$cleanAppId"] = it }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach subscription_plans listener: ${e.message}")
        }
    }

    /**
     * Lifecycle handler (onStop): cleans up all active Firestore listeners and prevents memory leaks or duplicate stream subscriptions.
     */
    @Synchronized
    fun stopSync() {
        if (!isStarted && activeListeners.isEmpty()) return

        Log.d(TAG, "Stopping RealTimeContentManager sync and detaching ${activeListeners.size} listeners")
        activeListeners.forEach { (key, registration) ->
            try {
                registration.remove()
                Log.d(TAG, "Detached listener: $key")
            } catch (e: Exception) {
                Log.e(TAG, "Error removing listener $key: ${e.message}")
            }
        }
        activeListeners.clear()
        isStarted = false
        currentSyncedAppId = null
    }

    fun onStart(context: Context, appId: String = SampleData.currentActiveAppId.value) {
        startSync(context, appId)
    }

    fun onStop() {
        stopSync()
    }
}
