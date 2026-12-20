package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

/**
 * Centralized Firestore configuration model for the public Cloudflare R2 CDN Base URL.
 *
 * Firestore path: `global_config/storage`
 * Fields:
 * - `cdn_base_url`: String (HTTPS base URL without trailing slash)
 * - `config_version`: Long (monotonically incremented on every Admin update)
 * - `enabled`: Boolean (when false, clients safely fall back to [DEFAULT_CDN_BASE_URL])
 * - `updated_at`: Firestore server Timestamp
 * - `updated_by`: Optional admin identifier string for audit display
 */
@Keep
@IgnoreExtraProperties
data class CdnStorageConfig(
    val cdnBaseUrl: String = DEFAULT_CDN_BASE_URL,
    val configVersion: Long = DEFAULT_CONFIG_VERSION,
    val enabled: Boolean = true,
    val updatedAtMs: Long = 0L,
    val updatedBy: String = "",
    val isFromRemote: Boolean = false
) {
    /**
     * Effective CDN base URL currently used for constructing and resolving public asset URLs.
     * Falls back safely to [DEFAULT_CDN_BASE_URL] when remote override is disabled or blank.
     */
    val effectiveBaseUrl: String
        get() = if (enabled && cdnBaseUrl.isNotBlank()) {
            cdnBaseUrl.trim().trimEnd('/')
        } else {
            DEFAULT_CDN_BASE_URL
        }

    companion object {
        const val COLLECTION_GLOBAL_CONFIG = "global_config"
        const val DOCUMENT_STORAGE = "storage"

        const val FIELD_CDN_BASE_URL = "cdn_base_url"
        const val FIELD_CONFIG_VERSION = "config_version"
        const val FIELD_ENABLED = "enabled"
        const val FIELD_UPDATED_AT = "updated_at"
        const val FIELD_UPDATED_BY = "updated_by"

        /**
         * Primary Cloudflare R2 Public Custom CDN Base URL (matches Worker PUBLIC_ASSETS_URL).
         */
        const val DEFAULT_CDN_BASE_URL = "https://app-cdn.learning-academy.in"

        /**
         * Legacy Cloudflare R2 public dev origin retained for backward-compatible URL rewriting and fallback.
         */
        const val LEGACY_R2_DEV_BASE_URL = "https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev"
        const val DEFAULT_CONFIG_VERSION = 1L

        fun defaultFallback(): CdnStorageConfig = CdnStorageConfig(
            cdnBaseUrl = DEFAULT_CDN_BASE_URL,
            configVersion = DEFAULT_CONFIG_VERSION,
            enabled = true,
            updatedAtMs = 0L,
            updatedBy = "",
            isFromRemote = false
        )
    }
}

/**
 * Validation result for Admin-entered CDN Base URLs.
 */
sealed class CdnUrlValidationResult {
    data class Valid(val normalizedUrl: String) : CdnUrlValidationResult()
    data class Invalid(val errorMessage: String) : CdnUrlValidationResult()
}
