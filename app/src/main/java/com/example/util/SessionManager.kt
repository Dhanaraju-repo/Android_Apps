package com.example.util

import android.content.Context
import java.util.UUID

object SessionManager {
    private const val PREF_NAME = "session_prefs"
    private const val KEY_DEVICE_ID = "device_id"

    fun getDeviceId(context: Context, appIdOverride: String? = null): String {
        val appContext = context.applicationContext ?: context
        val scope = TenantAuthManager.buildLocalScopeKey(
            appIdOverride = appIdOverride,
            context = appContext,
            includeUserScope = false
        )
        val scopedKey = "$scope|$KEY_DEVICE_ID"
        val prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        var deviceId = prefs.getString(scopedKey, null)
        if (deviceId == null) {
            deviceId = UUID.randomUUID().toString()
            prefs.edit().putString(scopedKey, deviceId).apply()
        }
        return deviceId
    }
}
