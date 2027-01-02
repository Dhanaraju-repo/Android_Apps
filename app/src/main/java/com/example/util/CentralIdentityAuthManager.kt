package com.example.util

import android.content.Context
import com.example.R
import com.example.data.SampleData
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONObject

/**
 * One Firebase Auth app for every exam application.
 * Tenant id stays null. APP_ID isolation is enforced by the backend, not by Auth tenants.
 * This config is a client API key, not an admin credential.
 */
object CentralIdentityAuthManager {
    const val APP_NAME = "central-identity"
    const val PROJECT_ID = "android-apps-001"
    private const val ASSET = "central_identity_config.json"

    fun isCentralAuth(auth: FirebaseAuth): Boolean {
        return try {
            auth.app.name == APP_NAME
        } catch (_: Exception) {
            false
        }
    }

    fun getAuth(context: Context? = null): FirebaseAuth {
        val app = getOrInitApp(context)
        val auth = FirebaseAuth.getInstance(app)
        clearTenant(auth)
        return auth
    }

    fun getFirestore(context: Context? = null): FirebaseFirestore {
        val app = getOrInitApp(context)
        return FirebaseFirestore.getInstance(app, FirebaseSyncManager.FIRESTORE_DATABASE_ID)
    }

    fun currentUserOrNull(): FirebaseUser? {
        return try {
            val auth = FirebaseAuth.getInstance(FirebaseApp.getInstance(APP_NAME))
            val user = auth.currentUser
            if (user == null || user.isAnonymous || !user.tenantId.isNullOrBlank()) null else user
        } catch (_: Exception) {
            null
        }
    }

    fun signOutIfInitialized() {
        try {
            val auth = FirebaseAuth.getInstance(FirebaseApp.getInstance(APP_NAME))
            auth.signOut()
            clearTenant(auth)
        } catch (_: Exception) {
        }
    }

    fun resolveCentralWebClientId(context: Context): String {
        val appCtx = context.applicationContext ?: context
        val assetWebClientId = try {
            val config = JSONObject(appCtx.assets.open(ASSET).bufferedReader().use { it.readText() })
            config.optString("webClientId").trim()
        } catch (_: Exception) {
            ""
        }
        if (assetWebClientId.endsWith(".apps.googleusercontent.com", ignoreCase = true)) {
            return assetWebClientId
        }
        return try {
            appCtx.getString(R.string.default_web_client_id).trim()
        } catch (_: Exception) {
            ""
        }
    }

    fun resolveGoogleSignInWebClientId(context: Context): String {
        val appCtx = context.applicationContext ?: context
        val centralWebClientId = resolveCentralWebClientId(appCtx)
        if (centralWebClientId.endsWith(".apps.googleusercontent.com", ignoreCase = true)) {
            return centralWebClientId
        }
        val appDefaultWebClientId = try {
            appCtx.getString(R.string.default_web_client_id).trim()
        } catch (_: Exception) {
            ""
        }
        if (appDefaultWebClientId.endsWith(".apps.googleusercontent.com", ignoreCase = true)) {
            return appDefaultWebClientId
        }
        return ""
    }

    private fun getOrInitApp(context: Context?): FirebaseApp {
        // App Check is intentionally NOT installed on the "central-identity" FirebaseApp:
        // central_identity_config.json uses a single registered Android App ID across all 264
        // distinct package names, so Play Integrity attestation would fail for 263 packages.
        // Per-shard FirebaseApps retain App Check initialization via configureAppCheck().
        // Central-identity security relies on verified Firebase ID tokens, backend authorization,
        // and strict (appId, uid) Firestore Security Rules.
        try {
            return FirebaseApp.getInstance(APP_NAME)
        } catch (_: IllegalStateException) {
            val ctx = context?.applicationContext ?: SampleData.getAppContext()
                ?: throw IllegalStateException("Central identity Auth requires an application context.")
            val config = JSONObject(ctx.assets.open(ASSET).bufferedReader().use { it.readText() })
            val projectId = config.optString("projectId").trim()
            val applicationId = config.optString("applicationId").trim()
            val apiKey = config.optString("apiKey").trim()
            if (projectId != PROJECT_ID || applicationId.isBlank() || apiKey.isBlank()) {
                throw IllegalStateException("Central identity config is missing the shared Firebase app registration.")
            }
            val options = FirebaseOptions.Builder()
                .setProjectId(projectId)
                .setApplicationId(applicationId)
                .setApiKey(apiKey)
                .setGcmSenderId(config.optString("projectNumber").trim())
                .setStorageBucket(config.optString("storageBucket").trim())
                .build()
            return FirebaseApp.initializeApp(ctx, options, APP_NAME)
        }
    }

    fun clearTenant(auth: FirebaseAuth) {
        if (auth.tenantId.isNullOrBlank()) return
        // FirebaseAuth.setTenantId(String) rejects null/empty strings via Preconditions.checkNotEmpty in 23.2.0+.
        // Central Identity uses a dedicated FirebaseApp ("central-identity") whose FirebaseAuth never sets a tenantId.
        android.util.Log.w(APP_NAME, "Unexpected non-null tenantId '${auth.tenantId}' on central-identity FirebaseAuth")
    }
}
