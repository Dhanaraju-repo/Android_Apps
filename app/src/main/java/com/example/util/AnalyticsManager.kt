package com.example.util

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Safe, centralized Firebase Analytics (GA4) wrapper for all 264 apps across Projects 001–009.
 * Never crashes in unit tests, offline environments, or devices without Google Play Services.
 */
object AnalyticsManager {
    private const val TAG = "AnalyticsManager"

    @Volatile
    private var analytics: FirebaseAnalytics? = null

    @Volatile
    private var initializedAppId: String = ""

    fun initialize(context: Context, appId: String = "", collectionEnabled: Boolean = true) {
        runCatching {
            val appContext = context.applicationContext
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            val instance = analytics ?: FirebaseAnalytics.getInstance(appContext).also {
                analytics = it
            }
            instance.setAnalyticsCollectionEnabled(collectionEnabled)
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                .ifBlank { appId.trim() }
            if (cleanAppId.isNotBlank() && cleanAppId != initializedAppId) {
                initializedAppId = cleanAppId
                instance.setUserProperty("learning_app_id", cleanAppId.take(36))
                val projectId = runCatching {
                    FirebaseApp.getInstance().options.projectId.orEmpty()
                }.getOrDefault("")
                if (projectId.isNotBlank()) {
                    instance.setUserProperty("firebase_project_id", projectId.take(36))
                }
            }
            Log.d(TAG, "Firebase Analytics initialized (appId=$initializedAppId, enabled=$collectionEnabled)")
        }.onFailure { e ->
            Log.w(TAG, "Firebase Analytics initialization skipped: ${e.message}")
        }
    }

    fun setCollectionEnabled(enabled: Boolean) {
        runCatching {
            analytics?.setAnalyticsCollectionEnabled(enabled)
        }
    }

    fun logScreenView(screenName: String, screenClass: String = "MainActivity") {
        val cleanName = screenName.trim().take(100)
        if (cleanName.isBlank()) return
        runCatching {
            val bundle = Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, cleanName)
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenClass.take(100))
            }
            analytics?.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle)
        }
    }

    fun logEvent(eventName: String, params: Map<String, String> = emptyMap()) {
        val cleanEvent = eventName.trim()
            .replace(Regex("[^A-Za-z0-9_]"), "_")
            .take(40)
        if (cleanEvent.isBlank()) return
        runCatching {
            val bundle = Bundle().apply {
                params.entries.take(20).forEach { (k, v) ->
                    val safeKey = k.trim().replace(Regex("[^A-Za-z0-9_]"), "_").take(40)
                    if (safeKey.isNotBlank()) {
                        putString(safeKey, v.take(100))
                    }
                }
            }
            analytics?.logEvent(cleanEvent, bundle)
        }
    }
}
