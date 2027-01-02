package com.example.model

import kotlinx.serialization.Serializable

/**
 * Explicit 1:1 mapping between an Android application tenant in apps_config.json
 * and its isolated Google Cloud Identity Platform / Firebase Authentication tenant.
 */
@Serializable
data class TenantAuthBinding(
    val internalAppTenantId: String,
    val packageName: String = "",
    val appName: String = "",
    val shortName: String = "",
    val medium: String = "English",
    val languageCode: String = "en",
    val supportedLanguages: List<String> = emptyList(),
    val legacyAppIds: List<String> = emptyList(),
    val firebaseAuthTenantId: String,
    val firebaseAuthTenantDisplayName: String? = null,
    val firebaseProjectId: String = DEFAULT_FIREBASE_PROJECT_ID,
    val firebaseProjectNumber: String = "",
    val authProviders: List<String> = listOf("password", "google.com"),
    val isIdentityPlatformEnabled: Boolean = true,
    val isTenantAuthEnabled: Boolean = true,
    val identityPlatformProvisioned: Boolean = false,
    val updatedAt: Long = 0L
) {
    companion object {
        const val DEFAULT_FIREBASE_PROJECT_ID = "android-apps-001"
        const val DEFAULT_INTERNAL_TENANT_ID = "andhra-pradesh-appsc-group-2"
        const val DEFAULT_FIREBASE_TENANT_ID = "APPSC-Group-2-ll5o9"
        const val DEFAULT_FIREBASE_TENANT_DISPLAY_NAME = "APPSC-Group-2"
        const val AP_DSC_INTERNAL_TENANT_ID = "andhra-pradesh-ap-dsc"
        const val AP_DSC_FIREBASE_TENANT_ID = "tn-andhra-pradesh-ap-dsc"
        const val LEGACY_DEFAULT_INTERNAL_TENANT_ID = "andhra-pradesh-appsc-group-2-en"
        const val AP_DSC_EN_INTERNAL_TENANT_ID = "andhra-pradesh-ap-dsc-en"
        const val AP_DSC_EN_FIREBASE_TENANT_ID = "tn-andhra-pradesh-ap-dsc-en"
    }
}

data class TenantAccountIdentity(
    val firebaseProjectId: String,
    val firebaseAuthTenantId: String,
    val appId: String,
    val uid: String
)

sealed class TenantAuthValidationResult {
    data class Valid(val binding: TenantAuthBinding, val uid: String) : TenantAuthValidationResult()
    object Unauthenticated : TenantAuthValidationResult()
    data class TenantMismatch(
        val expectedTenantId: String,
        val actualTenantId: String?,
        val internalAppTenantId: String,
        val reason: String
    ) : TenantAuthValidationResult()
}
