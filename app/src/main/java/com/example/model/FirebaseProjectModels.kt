package com.example.model

import java.util.Locale

/**
 * Supported environments for Firebase Project and App Mapping configurations.
 */
enum class FirebaseEnvironment(val code: String, val label: String) {
    PRODUCTION("PRODUCTION", "Production"),
    STAGING("STAGING", "Staging"),
    DEVELOPMENT("DEVELOPMENT", "Development");

    companion object {
        fun fromCode(raw: String?): FirebaseEnvironment {
            val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.code == clean } ?: PRODUCTION
        }
    }
}

/**
 * Status indicator for an app's Firebase project registration & configuration.
 */
enum class FirebaseMappingStatus(val code: String, val label: String) {
    VALID("VALID", "Configured & Verified"),
    PENDING("PENDING", "Pending App Registration"),
    PACKAGE_MISMATCH("PACKAGE_MISMATCH", "Package Name Mismatch"),
    MISSING_APP_ID("MISSING_APP_ID", "Missing Firebase App ID"),
    INVALID_SHA("INVALID_SHA", "Invalid SHA Fingerprint"),
    PROJECT_INACTIVE("PROJECT_INACTIVE", "Assigned Project Inactive"),
    PROJECT_NOT_FOUND("PROJECT_NOT_FOUND", "Unregistered Firebase Project");

    companion object {
        fun fromCode(raw: String?): FirebaseMappingStatus {
            val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.code == clean } ?: PENDING
        }
    }
}

/**
 * Represents a registered Firebase Console project.
 * Supports up to ~30 Android applications per project to respect Firebase Console quotas.
 */
data class FirebaseProjectConfig(
    val projectId: String = "",
    val projectName: String = "",
    val projectNumber: String = "",
    val defaultStorageBucket: String = "",
    val defaultWebClientId: String = "",
    val authDomain: String = "",
    val environment: FirebaseEnvironment = FirebaseEnvironment.PRODUCTION,
    val isActive: Boolean = true,
    val description: String = "",
    val maxAllowedApps: Int = 30,
    val assignedAppCount: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val updatedByUid: String = "",
    val updatedByEmail: String = ""
) {
    val isWithinQuota: Boolean
        get() = assignedAppCount <= maxAllowedApps
}

/**
 * Secure App-to-Firebase mapping record for each of the 264 Learning Academy Android applications.
 */
data class AppFirebaseMapping(
    val appId: String = "",
    val appName: String = "",
    val packageName: String = "",
    val firebaseProjectId: String = "",
    val firebaseProjectNumber: String = "",
    val firebaseAppId: String = "",
    val configReference: String = "google-services.json",
    val sha1Debug: String = "",
    val sha256Debug: String = "",
    val sha1Release: String = "",
    val sha256Release: String = "",
    val signingConfigRef: String = "release",
    val environment: FirebaseEnvironment = FirebaseEnvironment.PRODUCTION,
    val status: FirebaseMappingStatus = FirebaseMappingStatus.PENDING,
    val validationMessage: String = "",
    val lastValidatedAtMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val updatedByEmail: String = ""
)

/**
 * Result of validating a Firebase Project or App-wise Firebase mapping.
 */
data class FirebaseConfigValidationResult(
    val isValid: Boolean,
    val status: FirebaseMappingStatus,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val formattedSummary: String = ""
)

/**
 * Comprehensive validator for Firebase Project configurations, package names,
 * SHA fingerprints, and google-services.json payloads.
 */
object FirebaseProjectValidator {

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val PROJECT_ID_REGEX = Regex("^[a-z0-9-]{4,63}$")
    private val PROJECT_NUMBER_REGEX = Regex("^[0-9]{8,18}$")
    private val FIREBASE_APP_ID_REGEX = Regex("^1:[0-9]{8,18}:android:[0-9a-fA-F]{12,64}$")
    private val SHA1_HEX_REGEX = Regex("^([0-9A-Fa-f]{2}[:-]){19}([0-9A-Fa-f]{2})$|^[0-9A-Fa-f]{40}$")
    private val SHA256_HEX_REGEX = Regex("^([0-9A-Fa-f]{2}[:-]){31}([0-9A-Fa-f]{2})$|^[0-9A-Fa-f]{64}$")

    fun isValidPackageName(pkg: String): Boolean =
        pkg.isNotBlank() && PACKAGE_NAME_REGEX.matches(pkg.trim())

    fun isValidProjectId(projectId: String): Boolean =
        projectId.isNotBlank() && PROJECT_ID_REGEX.matches(projectId.trim())

    fun isValidProjectNumber(projectNumber: String): Boolean =
        projectNumber.isNotBlank() && PROJECT_NUMBER_REGEX.matches(projectNumber.trim())

    fun isValidFirebaseAppId(appId: String): Boolean =
        appId.isNotBlank() && FIREBASE_APP_ID_REGEX.matches(appId.trim())

    fun isValidSha1(sha1: String): Boolean =
        sha1.isBlank() || SHA1_HEX_REGEX.matches(sha1.trim())

    fun isValidSha256(sha256: String): Boolean =
        sha256.isBlank() || SHA256_HEX_REGEX.matches(sha256.trim())

    fun normalizeSha(raw: String): String =
        raw.trim().replace(":", "").replace("-", "").uppercase(Locale.ROOT)

    /**
     * Validates a Firebase Project configuration.
     */
    fun validateProjectConfig(project: FirebaseProjectConfig): FirebaseConfigValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!isValidProjectId(project.projectId)) {
            errors.add("Invalid Firebase Project ID '${project.projectId}'. Must be 4-63 lowercase alphanumeric characters or hyphens.")
        }
        if (project.projectName.isBlank()) {
            errors.add("Project Name cannot be empty.")
        }
        if (project.projectNumber.isNotBlank() && !isValidProjectNumber(project.projectNumber)) {
            errors.add("Invalid Project Number '${project.projectNumber}'. Must be 8-18 numeric digits.")
        }
        if (project.defaultWebClientId.isNotBlank() && !project.defaultWebClientId.contains(".apps.googleusercontent.com")) {
            warnings.add("OAuth Client ID '${project.defaultWebClientId}' usually ends with '.apps.googleusercontent.com'.")
        }
        if (project.assignedAppCount > project.maxAllowedApps) {
            warnings.add("Project has ${project.assignedAppCount} assigned apps, exceeding the recommended Firebase limit of ${project.maxAllowedApps}.")
        }

        val isValid = errors.isEmpty()
        val status = if (isValid) FirebaseMappingStatus.VALID else FirebaseMappingStatus.PENDING
        val summary = if (isValid) {
            if (warnings.isEmpty()) "Firebase Project configuration is valid." else "Valid with ${warnings.size} warning(s)."
        } else {
            errors.joinToString("; ")
        }

        return FirebaseConfigValidationResult(
            isValid = isValid,
            status = status,
            errors = errors,
            warnings = warnings,
            formattedSummary = summary
        )
    }

    /**
     * Validates an app-to-Firebase mapping record against its assigned project and package constraints.
     */
    fun validateAppMapping(
        mapping: AppFirebaseMapping,
        assignedProject: FirebaseProjectConfig?
    ): FirebaseConfigValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (mapping.appId.isBlank()) {
            errors.add("Exam App ID is required.")
        }
        if (!isValidPackageName(mapping.packageName)) {
            errors.add("Invalid Android Package Name '${mapping.packageName}'. Must be a valid Java package identifier.")
        }
        if (mapping.firebaseProjectId.isBlank()) {
            errors.add("Firebase Project ID is required.")
        } else if (!isValidProjectId(mapping.firebaseProjectId)) {
            errors.add("Invalid Firebase Project ID '${mapping.firebaseProjectId}'.")
        }

        if (assignedProject == null) {
            errors.add("Assigned Firebase Project '${mapping.firebaseProjectId}' is not registered.")
        } else if (!assignedProject.isActive) {
            errors.add("Assigned Firebase Project '${assignedProject.projectId}' is deactivated.")
        }

        if (mapping.firebaseAppId.isNotBlank() && !isValidFirebaseAppId(mapping.firebaseAppId)) {
            errors.add("Invalid Firebase Android App ID '${mapping.firebaseAppId}'. Expected format: '1:1234567890:android:abcdef1234'.")
        }

        if (mapping.sha1Debug.isNotBlank() && !isValidSha1(mapping.sha1Debug)) {
            errors.add("Invalid Debug SHA-1 fingerprint '${mapping.sha1Debug}'.")
        }
        if (mapping.sha256Debug.isNotBlank() && !isValidSha256(mapping.sha256Debug)) {
            errors.add("Invalid Debug SHA-256 fingerprint '${mapping.sha256Debug}'.")
        }
        if (mapping.sha1Release.isNotBlank() && !isValidSha1(mapping.sha1Release)) {
            errors.add("Invalid Release SHA-1 fingerprint '${mapping.sha1Release}'.")
        }
        if (mapping.sha256Release.isNotBlank() && !isValidSha256(mapping.sha256Release)) {
            errors.add("Invalid Release SHA-256 fingerprint '${mapping.sha256Release}'.")
        }

        if (mapping.firebaseAppId.isBlank()) {
            warnings.add("Firebase Android App ID is not yet assigned. Required before Google Services compilation.")
        }
        if (mapping.sha1Release.isBlank() && mapping.sha256Release.isBlank()) {
            warnings.add("Release SHA fingerprints are empty. Required for Google Sign-In & App Check in production.")
        }

        val status = when {
            errors.any { it.contains("Package Name") } -> FirebaseMappingStatus.PACKAGE_MISMATCH
            errors.any { it.contains("deactivated") } -> FirebaseMappingStatus.PROJECT_INACTIVE
            errors.any { it.contains("not registered") } -> FirebaseMappingStatus.PROJECT_NOT_FOUND
            errors.any { it.contains("SHA") } -> FirebaseMappingStatus.INVALID_SHA
            mapping.firebaseAppId.isBlank() -> FirebaseMappingStatus.MISSING_APP_ID
            errors.isNotEmpty() -> FirebaseMappingStatus.PENDING
            else -> FirebaseMappingStatus.VALID
        }

        val isValid = errors.isEmpty()
        val summary = if (isValid) {
            if (warnings.isEmpty()) "Verified & ready for automated build." else "Verified (${warnings.size} warning(s))."
        } else {
            errors.joinToString("; ")
        }

        return FirebaseConfigValidationResult(
            isValid = isValid,
            status = status,
            errors = errors,
            warnings = warnings,
            formattedSummary = summary
        )
    }
}
