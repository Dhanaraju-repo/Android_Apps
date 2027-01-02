package com.example.model

import java.util.Locale

/**
 * Target track for an application icon.
 * Enforces strict independence: Launcher icon and Play Store icon are decoupled.
 */
enum class AppIconTarget(val code: String, val label: String) {
    LAUNCHER("LAUNCHER", "Android Launcher Icon"),
    PLAY_STORE("PLAY_STORE", "Google Play Store Listing Icon");

    companion object {
        fun fromCode(raw: String?): AppIconTarget {
            val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.code == clean } ?: LAUNCHER
        }
    }
}

/**
 * Status lifecycle for Android Launcher Icon.
 * Draft -> Updated -> Build Required (needs APK/AAB release) -> Released.
 */
enum class LauncherIconStatus(val code: String, val label: String) {
    DRAFT("DRAFT", "Draft"),
    UPDATED("UPDATED", "Updated"),
    BUILD_REQUIRED("BUILD_REQUIRED", "Build Required"),
    RELEASED("RELEASED", "Released");

    companion object {
        fun fromCode(raw: String?): LauncherIconStatus {
            val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.code == clean } ?: DRAFT
        }
    }
}

/**
 * Status lifecycle for Google Play Store Listing Icon.
 * Draft -> Validated -> Ready to Publish -> Published (strictly confirmed).
 */
enum class PlayStoreIconStatus(val code: String, val label: String) {
    DRAFT("DRAFT", "Draft"),
    VALIDATED("VALIDATED", "Validated"),
    READY_TO_PUBLISH("READY_TO_PUBLISH", "Ready to Publish"),
    PUBLISHED("PUBLISHED", "Published");

    companion object {
        fun fromCode(raw: String?): PlayStoreIconStatus {
            val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.code == clean } ?: DRAFT
        }
    }
}

/**
 * Status of an app icon within the legacy App Icon Management lifecycle.
 */
enum class AppIconStatus(val code: String, val label: String) {
    DRAFT("DRAFT", "Draft"),
    UPLOADED("UPLOADED", "Uploaded"),
    VALIDATED("VALIDATED", "Validated"),
    PUBLISHED("PUBLISHED", "In-App Published"),
    BUILD_REQUIRED("BUILD_REQUIRED", "Build Required");

    companion object {
        fun fromCode(raw: String?): AppIconStatus {
            val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.code == clean } ?: DRAFT
        }
    }
}

/**
 * Historic or active version of an uploaded application icon.
 * Explicitly tracks which icon track (LAUNCHER vs PLAY_STORE) this version belongs to.
 */
data class AppIconVersion(
    val versionNumber: Int = 1,
    val versionId: String = "",
    val iconTarget: AppIconTarget = AppIconTarget.LAUNCHER,
    val iconUrl: String = "",
    val r2StoragePath: String = "",
    val uploadedAtMs: Long = System.currentTimeMillis(),
    val uploadedByEmail: String = "",
    val fileSizeBytes: Long = 0L,
    val dimensions: String = "512x512",
    val format: String = "PNG",
    val checksum: String = "",
    val isActive: Boolean = false,
    val note: String = ""
) {
    fun toFirestoreMap(): Map<String, Any?> = mapOf(
        "versionNumber" to versionNumber,
        "versionId" to versionId,
        "iconTarget" to iconTarget.code,
        "iconUrl" to iconUrl,
        "r2StoragePath" to r2StoragePath,
        "uploadedAtMs" to uploadedAtMs,
        "uploadedByEmail" to uploadedByEmail,
        "fileSizeBytes" to fileSizeBytes,
        "dimensions" to dimensions,
        "format" to format,
        "checksum" to checksum,
        "isActive" to isActive,
        "note" to note
    )

    companion object {
        fun fromFirestoreMap(data: Map<String, Any?>): AppIconVersion {
            return AppIconVersion(
                versionNumber = (data["versionNumber"] as? Number)?.toInt() ?: 1,
                versionId = data["versionId"]?.toString().orEmpty(),
                iconTarget = AppIconTarget.fromCode(data["iconTarget"]?.toString()),
                iconUrl = data["iconUrl"]?.toString().orEmpty(),
                r2StoragePath = data["r2StoragePath"]?.toString().orEmpty(),
                uploadedAtMs = (data["uploadedAtMs"] as? Number)?.toLong() ?: 0L,
                uploadedByEmail = data["uploadedByEmail"]?.toString().orEmpty(),
                fileSizeBytes = (data["fileSizeBytes"] as? Number)?.toLong() ?: 0L,
                dimensions = data["dimensions"]?.toString() ?: "512x512",
                format = data["format"]?.toString() ?: "PNG",
                checksum = data["checksum"]?.toString().orEmpty(),
                isActive = data["isActive"] as? Boolean ?: false,
                note = data["note"]?.toString().orEmpty()
            )
        }
    }
}

/**
 * Independent icon configuration record for a single Learning Academy Android application.
 * Guaranteed 1:1 isolation per app ID and package name.
 * Strictly maintains separate pipelines for Android Launcher Icon and Google Play Store Listing Icon.
 */
data class AppIconConfig(
    val appId: String = "",
    val appName: String = "",
    val packageName: String = "",
    val firebaseProjectId: String = "",
    val tenantId: String = "",

    // Android Launcher Icon Track (Homescreen & App Drawer)
    val launcherIconUrl: String = "",
    val launcherIconR2Path: String = "",
    val launcherVersion: Int = 1,
    val launcherStatus: LauncherIconStatus = LauncherIconStatus.DRAFT,
    val launcherLastUpdatedAtMs: Long = System.currentTimeMillis(),
    val launcherVersions: List<AppIconVersion> = emptyList(),
    val launcherIconPrepared: Boolean = false,

    // Google Play Store Listing Icon Track (512x512 Storefront)
    val playStoreIconUrl: String = "",
    val playStoreIconR2Path: String = "",
    val playStoreVersion: Int = 1,
    val playStoreStatus: PlayStoreIconStatus = PlayStoreIconStatus.DRAFT,
    val playStoreLastUpdatedAtMs: Long = System.currentTimeMillis(),
    val playStoreVersions: List<AppIconVersion> = emptyList(),
    val playStoreListingAssetReady: Boolean = false,

    // Shared visual attributes & metadata
    val backgroundColorHex: String = "#FFF8F0",
    val iconPaddingPercent: Int = 0,
    val inAppBrandingPublished: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val updatedByEmail: String = ""
) {
    // Backward-compatibility bridges for legacy UI and callers (strictly launcher track; never bleed Play Store icon)
    val currentIconUrl: String
        get() = launcherIconUrl

    val currentIconR2Path: String
        get() = launcherIconR2Path

    val currentVersion: Int
        get() = launcherVersion

    val status: AppIconStatus
        get() = when (launcherStatus) {
            LauncherIconStatus.DRAFT -> AppIconStatus.DRAFT
            LauncherIconStatus.UPDATED -> AppIconStatus.UPLOADED
            LauncherIconStatus.BUILD_REQUIRED -> AppIconStatus.BUILD_REQUIRED
            LauncherIconStatus.RELEASED -> AppIconStatus.PUBLISHED
        }

    val versions: List<AppIconVersion>
        get() = (launcherVersions + playStoreVersions).sortedByDescending { it.uploadedAtMs }

    val activeLauncherVersion: AppIconVersion?
        get() = launcherVersions.firstOrNull { it.isActive } ?: launcherVersions.maxByOrNull { it.versionNumber }

    val activePlayStoreVersion: AppIconVersion?
        get() = playStoreVersions.firstOrNull { it.isActive } ?: playStoreVersions.maxByOrNull { it.versionNumber }

    val activeVersion: AppIconVersion?
        get() = activeLauncherVersion

    val activeIconUrl: String
        get() = launcherIconUrl.ifBlank { activeLauncherVersion?.iconUrl.orEmpty() }

    val activeVersionNumber: Int
        get() = launcherVersion

    val lastUpdatedAtMs: Long
        get() = maxOf(launcherLastUpdatedAtMs, playStoreLastUpdatedAtMs, updatedAtMs)

    val customBackgroundColorHex: String
        get() = backgroundColorHex

    val category: String
        get() = "Competitive Exams"

    fun toFirestoreMap(): Map<String, Any?> = mapOf(
        "appId" to appId,
        "appName" to appName,
        "packageName" to packageName,
        "firebaseProjectId" to firebaseProjectId,
        "tenantId" to tenantId,
        // Launcher track
        "launcherIconUrl" to launcherIconUrl,
        "launcherIconR2Path" to launcherIconR2Path,
        "launcherVersion" to launcherVersion,
        "launcherStatus" to launcherStatus.code,
        "launcherLastUpdatedAtMs" to launcherLastUpdatedAtMs,
        "launcherVersions" to launcherVersions.map { it.toFirestoreMap() },
        "launcherIconPrepared" to launcherIconPrepared,
        // Play Store track
        "playStoreIconUrl" to playStoreIconUrl,
        "playStoreIconR2Path" to playStoreIconR2Path,
        "playStoreVersion" to playStoreVersion,
        "playStoreStatus" to playStoreStatus.code,
        "playStoreLastUpdatedAtMs" to playStoreLastUpdatedAtMs,
        "playStoreVersions" to playStoreVersions.map { it.toFirestoreMap() },
        "playStoreListingAssetReady" to playStoreListingAssetReady,
        // Shared
        "backgroundColorHex" to backgroundColorHex,
        "iconPaddingPercent" to iconPaddingPercent,
        "inAppBrandingPublished" to inAppBrandingPublished,
        "updatedAtMs" to updatedAtMs,
        "updatedByEmail" to updatedByEmail,
        // Legacy fallback fields for backward compatibility
        "currentIconUrl" to currentIconUrl,
        "currentIconR2Path" to currentIconR2Path,
        "currentVersion" to currentVersion,
        "status" to status.code,
        "versions" to versions.map { it.toFirestoreMap() }
    )

    companion object {
        fun fromFirestoreMap(data: Map<String, Any?>, fallbackAppId: String = ""): AppIconConfig {
            val rawVersions = (data["versions"] as? List<*>)?.mapNotNull { item ->
                (item as? Map<String, Any?>)?.let { AppIconVersion.fromFirestoreMap(it) }
            }.orEmpty()

            val rawLauncherVersions = (data["launcherVersions"] as? List<*>)?.mapNotNull { item ->
                (item as? Map<String, Any?>)?.let { AppIconVersion.fromFirestoreMap(it) }
            }.orEmpty().ifEmpty {
                rawVersions.filter { it.iconTarget == AppIconTarget.LAUNCHER }
            }

            val rawPlayStoreVersions = (data["playStoreVersions"] as? List<*>)?.mapNotNull { item ->
                (item as? Map<String, Any?>)?.let { AppIconVersion.fromFirestoreMap(it) }
            }.orEmpty().ifEmpty {
                rawVersions.filter { it.iconTarget == AppIconTarget.PLAY_STORE }
            }

            val legacyIconUrl = data["currentIconUrl"]?.toString().orEmpty()
            val legacyR2Path = data["currentIconR2Path"]?.toString().orEmpty()
            val legacyVersion = (data["currentVersion"] as? Number)?.toInt() ?: 1

            val launcherUrl = if (data.containsKey("launcherIconUrl")) {
                data["launcherIconUrl"]?.toString().orEmpty()
            } else {
                legacyIconUrl
            }
            val launcherR2 = if (data.containsKey("launcherIconR2Path")) {
                data["launcherIconR2Path"]?.toString().orEmpty()
            } else {
                legacyR2Path
            }
            val launcherVer = (data["launcherVersion"] as? Number)?.toInt() ?: legacyVersion

            val playStoreUrl = data["playStoreIconUrl"]?.toString().orEmpty()
            val playStoreR2 = data["playStoreIconR2Path"]?.toString().orEmpty()
            val playStoreVer = (data["playStoreVersion"] as? Number)?.toInt() ?: 1

            return AppIconConfig(
                appId = data["appId"]?.toString()?.ifBlank { fallbackAppId } ?: fallbackAppId,
                appName = data["appName"]?.toString().orEmpty(),
                packageName = data["packageName"]?.toString().orEmpty(),
                firebaseProjectId = data["firebaseProjectId"]?.toString().orEmpty(),
                tenantId = data["tenantId"]?.toString().orEmpty(),

                launcherIconUrl = launcherUrl,
                launcherIconR2Path = launcherR2,
                launcherVersion = launcherVer,
                launcherStatus = LauncherIconStatus.fromCode(data["launcherStatus"]?.toString()),
                launcherLastUpdatedAtMs = (data["launcherLastUpdatedAtMs"] as? Number)?.toLong()
                    ?: (data["updatedAtMs"] as? Number)?.toLong()
                    ?: System.currentTimeMillis(),
                launcherVersions = rawLauncherVersions,
                launcherIconPrepared = data["launcherIconPrepared"] as? Boolean ?: false,

                playStoreIconUrl = playStoreUrl,
                playStoreIconR2Path = playStoreR2,
                playStoreVersion = playStoreVer,
                playStoreStatus = PlayStoreIconStatus.fromCode(data["playStoreStatus"]?.toString()),
                playStoreLastUpdatedAtMs = (data["playStoreLastUpdatedAtMs"] as? Number)?.toLong()
                    ?: System.currentTimeMillis(),
                playStoreVersions = rawPlayStoreVersions,
                playStoreListingAssetReady = data["playStoreListingAssetReady"] as? Boolean ?: false,

                backgroundColorHex = data["backgroundColorHex"]?.toString() ?: "#FFF8F0",
                iconPaddingPercent = (data["iconPaddingPercent"] as? Number)?.toInt() ?: 0,
                inAppBrandingPublished = data["inAppBrandingPublished"] as? Boolean ?: false,
                updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                updatedByEmail = data["updatedByEmail"]?.toString().orEmpty()
            )
        }
    }
}

/**
 * Validation result for an uploaded icon file.
 * Includes explicit compliance checks for Play Store (512x512, <=1MB, PNG/WebP)
 * and Android Adaptive Launcher (>=512x512 square).
 */
data class AppIconValidationResult(
    val isValid: Boolean,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val format: String,
    val isSquare: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val formattedDimensions: String = "${width}×${height} px",
    val isPlayStoreCompliant: Boolean = false,
    val isAdaptiveLauncherCompliant: Boolean = false
) {
    val dimensions: String
        get() = formattedDimensions

    val formattedFileSize: String
        get() {
            val kb = fileSizeBytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> "%.2f MB".format(mb)
                kb >= 1.0 -> "%.1f KB".format(kb)
                else -> "$fileSizeBytes B"
            }
        }

    val fileSizeFormatted: String
        get() = formattedFileSize
}

/**
 * Confidence level of bulk file-to-app matching.
 */
enum class BulkMatchConfidence(val label: String, val score: Int) {
    EXACT_APP_ID("Exact App ID", 100),
    EXACT_PACKAGE("Exact Package Name", 95),
    FUZZY_NAME("App Name Match", 70),
    MANUAL_SELECTION("Manual Selection", 90),
    HIGH("High Confidence", 100),
    MEDIUM("Medium Confidence", 70),
    LOW("Low Confidence", 40),
    UNMATCHED("Unmatched", 0)
}

/**
 * Item representing an individual file in a bulk icon upload operation.
 */
data class BulkIconUploadItem(
    val id: String,
    val fileName: String,
    val targetType: AppIconTarget = AppIconTarget.LAUNCHER,
    val sourceUri: String = "",
    val fileBytes: ByteArray? = null,
    val fileSizeBytes: Long = 0L,
    val matchedAppId: String? = null,
    val matchedAppName: String? = null,
    val matchedPackageName: String? = null,
    val matchedProjectId: String? = null,
    val matchConfidence: BulkMatchConfidence = BulkMatchConfidence.UNMATCHED,
    val validationResult: AppIconValidationResult? = null,
    val isSelectedForUpload: Boolean = true,
    val uploadProgressPercent: Float = 0f,
    val uploadError: String? = null,
    val isUploaded: Boolean = false
) {
    val originalFileName: String
        get() = fileName

    val tempFileUri: String
        get() = sourceUri

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BulkIconUploadItem) return false
        return id == other.id && fileName == other.fileName && matchedAppId == other.matchedAppId && targetType == other.targetType
    }

    override fun hashCode(): Int = id.hashCode()
}

/**
 * Android launcher icon resource bundle ready for packaging or export.
 */
data class PreparedLauncherIconBundle(
    val appId: String,
    val packageName: String,
    val iconUrl: String,
    val backgroundColorHex: String,
    val foregroundXml: String,
    val backgroundXml: String,
    val adaptiveIconXml: String,
    val adaptiveRoundXml: String,
    val densitySizesMap: Map<String, Int> = mapOf(
        "mdpi" to 48,
        "hdpi" to 72,
        "xhdpi" to 96,
        "xxhdpi" to 144,
        "xxxhdpi" to 192
    ),
    val playStoreListingDimensions: String = "512x512",
    val generatedAtMs: Long = System.currentTimeMillis()
) {
    val adaptiveXml: String
        get() = adaptiveIconXml

    val mipmapDensities: Map<String, Int>
        get() = densitySizesMap + mapOf(
            "mipmap-mdpi" to 48,
            "mipmap-hdpi" to 72,
            "mipmap-xhdpi" to 96,
            "mipmap-xxhdpi" to 144,
            "mipmap-xxxhdpi" to 192
        )
}
