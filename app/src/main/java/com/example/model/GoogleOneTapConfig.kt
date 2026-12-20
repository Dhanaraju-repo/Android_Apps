package com.example.model

import androidx.annotation.Keep

/**
 * Configuration model for Google One Tap and Credential Manager authentication switch.
 * Centralized across all configured multi-app exam tenants.
 *
 * Parameter Name: "google_one_tap_enabled"
 * Default: true (enabled by default; authorized Administrator can disable globally).
 */
@Keep
data class GoogleOneTapConfig(
    val isGloballyEnabled: Boolean = true,
    val targetScope: String = SCOPE_ALL,
    val appOverrides: Map<String, Boolean> = emptyMap(),
    val lastUpdatedTimestamp: Long = System.currentTimeMillis(),
    val lastUpdatedByEmail: String = "",
    val lastUpdatedRole: String = "ADMIN",
    val parameterName: String = PARAM_GOOGLE_ONE_TAP_ENABLED
) {
    fun isOneTapEnabledForApp(appId: String): Boolean {
        return isGloballyEnabled
    }

    companion object {
        const val PARAM_GOOGLE_ONE_TAP_ENABLED = "google_one_tap_enabled"
        const val SCOPE_ALL = "ALL"
        const val SCOPE_OVERRIDE = "OVERRIDE"
        const val ROLE_ADMIN = "ADMIN"

        fun defaultDisabled(): GoogleOneTapConfig = GoogleOneTapConfig(
            isGloballyEnabled = false,
            targetScope = SCOPE_ALL,
            appOverrides = emptyMap(),
            lastUpdatedTimestamp = System.currentTimeMillis(),
            lastUpdatedByEmail = "",
            lastUpdatedRole = "ADMIN",
            parameterName = PARAM_GOOGLE_ONE_TAP_ENABLED
        )

        fun defaultEnabled(): GoogleOneTapConfig = GoogleOneTapConfig(
            isGloballyEnabled = true,
            targetScope = SCOPE_ALL,
            appOverrides = emptyMap(),
            lastUpdatedTimestamp = System.currentTimeMillis(),
            lastUpdatedByEmail = "",
            lastUpdatedRole = "ADMIN",
            parameterName = PARAM_GOOGLE_ONE_TAP_ENABLED
        )
    }
}
