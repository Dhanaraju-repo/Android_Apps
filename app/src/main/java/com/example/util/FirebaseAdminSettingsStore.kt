package com.example.util

import android.util.Log
import com.example.data.SampleData
import com.google.firebase.firestore.ListenerRegistration
import com.google.gson.Gson
import java.util.concurrent.ConcurrentHashMap

object FirebaseAdminSettingsStore {
    private const val TAG = "FirebaseAdminSettings"
    private val gson = Gson()
    private val listeners = ConcurrentHashMap<String, ListenerRegistration>()

    fun appId(): String =
        TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)

    fun observe(
        settingId: String,
        type: Class<*>,
        onValue: (Any) -> Unit
    ) {
        val normalizedAppId = appId()
        val tenantId = TenantAuthManager.resolveBindingForAppId(normalizedAppId).firebaseAuthTenantId
        val listenerKey = "$normalizedAppId/$settingId"
        listeners.computeIfAbsent(listenerKey) {
            FirebaseSyncManager.firestore.collection("apps")
                .document(normalizedAppId)
                .collection("admin_settings")
                .document(settingId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e(TAG, "Failed observing Admin setting '$settingId' for '$normalizedAppId'.", error)
                        return@addSnapshotListener
                    }
                    if (snapshot == null || !snapshot.exists()) return@addSnapshotListener
                    if (snapshot.getString("appId") != normalizedAppId ||
                        snapshot.getString("tenantId") != tenantId
                    ) {
                        Log.e(TAG, "Ignored Admin setting '$settingId' with mismatched app or tenant metadata.")
                        return@addSnapshotListener
                    }
                    val json = snapshot.getString("settingsJson")
                    if (json.isNullOrBlank()) {
                        Log.e(TAG, "Admin setting '$settingId' has no serialized settings.")
                        return@addSnapshotListener
                    }
                    try {
                        val value = gson.fromJson(json, type)
                        if (value != null) onValue(value)
                    } catch (parseError: Exception) {
                        Log.e(TAG, "Failed parsing Admin setting '$settingId'.", parseError)
                    }
                }
        }
    }

    /** Detaches listeners scoped to a tenant that is no longer active. */
    fun stopObservingApp(appId: String) {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val prefix = "$normalizedAppId/"
        listeners.entries
            .filter { it.key.startsWith(prefix) }
            .forEach { entry ->
                if (listeners.remove(entry.key, entry.value)) {
                    runCatching { entry.value.remove() }
                }
            }
    }

    fun save(
        settingId: String,
        value: Any,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        val normalizedAppId = appId()
        val tenantId = TenantAuthManager.resolveBindingForAppId(normalizedAppId).firebaseAuthTenantId
        require(settingId.isNotBlank()) { "Admin setting ID cannot be blank." }
        require(tenantId.isNotBlank()) { "Admin setting tenant ID cannot be blank." }

        FirebaseSyncManager.firestore.collection("apps")
            .document(normalizedAppId)
            .collection("admin_settings")
            .document(settingId)
            .set(
                mapOf(
                    "appId" to normalizedAppId,
                    "tenantId" to tenantId,
                    "settingId" to settingId,
                    "settingsJson" to gson.toJson(value),
                    "updatedAt" to System.currentTimeMillis()
                )
            )
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { error ->
                Log.e(TAG, "Failed saving Admin setting '$settingId' for '$normalizedAppId'.", error)
                onFailure(error)
            }
    }

    fun refreshOnce(
        settingId: String,
        type: Class<*>,
        onValue: (Any) -> Unit
    ) {
        val normalizedAppId = appId()
        val tenantId = TenantAuthManager.resolveBindingForAppId(normalizedAppId).firebaseAuthTenantId
        try {
            FirebaseSyncManager.firestore.collection("apps")
                .document(normalizedAppId)
                .collection("admin_settings")
                .document(settingId)
                .get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot == null || !snapshot.exists()) return@addOnSuccessListener
                    if (snapshot.getString("appId") != normalizedAppId ||
                        snapshot.getString("tenantId") != tenantId
                    ) {
                        return@addOnSuccessListener
                    }
                    val json = snapshot.getString("settingsJson")
                    if (json.isNullOrBlank()) return@addOnSuccessListener
                    try {
                        val value = gson.fromJson(json, type)
                        if (value != null) onValue(value)
                    } catch (parseError: Exception) {
                        Log.e(TAG, "Failed parsing refreshed Admin setting '$settingId'.", parseError)
                    }
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "Unable to refresh Admin setting '$settingId' from Firestore: ${error.message}")
                }
        } catch (t: Throwable) {
            Log.w(TAG, "Skipping refreshOnce for Admin setting '$settingId': ${t.message}")
        }
    }
}
