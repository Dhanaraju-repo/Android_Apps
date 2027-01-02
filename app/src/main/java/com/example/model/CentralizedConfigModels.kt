package com.example.model

enum class ServiceConfigCategory(
    val code: String,
    val displayName: String,
    val description: String
) {
    API_KEYS("API_KEYS", "API Keys", "App API keys & key identifiers"),
    OAUTH_CLIENT("OAUTH_CLIENT", "OAuth Client", "Google / OAuth 2.0 Client IDs"),
    FIREBASE("FIREBASE", "Firebase", "Firebase Web API keys & app bindings"),
    PAYMENT_GATEWAY("PAYMENT_GATEWAY", "Payment Gateway", "Razorpay, Cashfree & Billing credentials"),
    CLOUDFLARE_WORKER("CLOUDFLARE_WORKER", "Cloudflare / Worker", "Worker endpoints & R2 bucket bindings"),
    CDN("CDN", "CDN Storage", "Media CDN base URLs & edge routes"),
    DATABASE("DATABASE", "Database", "Cloud database endpoints & connection settings"),
    THIRD_PARTY("THIRD_PARTY", "3rd-Party", "Other current & future integration keys");

    companion object {
        fun fromCode(raw: String?): ServiceConfigCategory {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.code == clean } ?: THIRD_PARTY
        }
    }
}

enum class ConfigEnvironment(
    val code: String,
    val label: String
) {
    PRODUCTION("PRODUCTION", "Production"),
    STAGING("STAGING", "Staging"),
    SANDBOX("SANDBOX", "Sandbox");

    companion object {
        fun fromCode(raw: String?): ConfigEnvironment {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.code == clean } ?: PRODUCTION
        }
    }
}

data class AppServiceConfigMetadata(
    val configId: String = "",
    val appId: String = "",
    val appDisplayName: String = "",
    val serviceCategory: ServiceConfigCategory = ServiceConfigCategory.THIRD_PARTY,
    val environment: ConfigEnvironment = ConfigEnvironment.PRODUCTION,
    val providerName: String = "",
    val keyIdentifier: String = "",
    val endpointUrl: String = "",
    val configSettings: Map<String, String> = emptyMap(),
    val maskedValue: String = "",
    val hasSecret: Boolean = false,
    val isActive: Boolean = true,
    val validationStatus: String = "PENDING",
    val validationMessage: String = "",
    val lastValidatedAtMs: Long = 0L,
    val usageCount: Long = 0L,
    val lastUsedAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val updatedByUid: String = "",
    val updatedByEmail: String = ""
)

data class ConfigAuditLogEntry(
    val logId: String = "",
    val configId: String = "",
    val appId: String = "",
    val serviceCategory: String = "",
    val environment: String = "",
    val action: String = "",
    val summary: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val tenantId: String = "",
    val timestampMs: Long = 0L,
    val timestampIso: String = ""
)

data class UpsertCentralizedConfigRequest(
    val configId: String? = null,
    val appId: String,
    val appDisplayName: String,
    val serviceCategory: ServiceConfigCategory,
    val environment: ConfigEnvironment,
    val providerName: String,
    val keyIdentifier: String = "",
    val endpointUrl: String = "",
    val configSettings: Map<String, String> = emptyMap(),
    val secretValue: String = "",
    val isActive: Boolean = true
)

/**
 * Client-side preflight guard mirroring backend `PROHIBITED_CREDENTIAL_PATTERNS`.
 * Ensures Android signing keystores and Firebase Admin service-account keys cannot be
 * entered into Admin Panel payloads even before reaching Cloud Functions.
 */
object CentralizedConfigSecurityGuard {
    private val PROHIBITED_PATTERNS = listOf(
        Regex("KEYSTORE", RegexOption.IGNORE_CASE),
        Regex("\\.JKS\\b", RegexOption.IGNORE_CASE),
        Regex("\\bJKS\\b", RegexOption.IGNORE_CASE),
        Regex("PKCS12", RegexOption.IGNORE_CASE),
        Regex("SIGNING[_\\s-]?KEY", RegexOption.IGNORE_CASE),
        Regex("KEY[_\\s-]?ALIAS[_\\s-]?PASSWORD", RegexOption.IGNORE_CASE),
        Regex("STORE[_\\s-]?PASSWORD", RegexOption.IGNORE_CASE),
        Regex("FIREBASE[_\\s-]?ADMIN", RegexOption.IGNORE_CASE),
        Regex("SERVICE[_\\s-]?ACCOUNT", RegexOption.IGNORE_CASE),
        Regex("GOOGLE[_\\s-]?APPLICATION[_\\s-]?CREDENTIALS", RegexOption.IGNORE_CASE),
        Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----", RegexOption.IGNORE_CASE),
        Regex("\"type\"\\s*:\\s*\"service_account\"", RegexOption.IGNORE_CASE)
    )

    private val SENSITIVE_SETTING_KEY_REGEX = Regex("secret|password|private|token", RegexOption.IGNORE_CASE)

    fun validateRequest(request: UpsertCentralizedConfigRequest): Result<Unit> {
        if (request.appId.isBlank() || request.appId.contains("/")) {
            return Result.failure(IllegalArgumentException("Valid single-segment App ID is required."))
        }
        if (request.providerName.isBlank()) {
            return Result.failure(IllegalArgumentException("Provider / Service name is required."))
        }

        val fieldsToInspect = listOf(
            "Provider name" to request.providerName,
            "Key identifier" to request.keyIdentifier,
            "Endpoint URL" to request.endpointUrl,
            "Secret value" to request.secretValue
        )
        fieldsToInspect.forEach { (label, raw) ->
            if (raw.isNotBlank() && PROHIBITED_PATTERNS.any { it.containsMatchIn(raw) }) {
                return Result.failure(
                    SecurityException(
                        "$label violates security policy: Android signing keystores (.jks/PKCS12) and Firebase Admin service-account credentials must remain in CI/CD or Secret Manager only."
                    )
                )
            }
        }

        request.configSettings.forEach { (k, v) ->
            if (SENSITIVE_SETTING_KEY_REGEX.containsMatchIn(k)) {
                return Result.failure(
                    IllegalArgumentException("Sensitive setting '$k' must be stored in the encrypted Secret field, not plain configSettings.")
                )
            }
            if (PROHIBITED_PATTERNS.any { it.containsMatchIn(k) || it.containsMatchIn(v) }) {
                return Result.failure(
                    SecurityException("Setting '$k' violates security policy for prohibited keystore or service-account material.")
                )
            }
        }

        return Result.success(Unit)
    }

    fun maskLocalPreview(raw: String): String {
        val value = raw.trim()
        if (value.isBlank()) return ""
        if (value.length <= 6) return "•".repeat(maxOf(4, value.length))
        if (value.length <= 12) return "${value.take(2)}${"•".repeat(value.length - 4)}${value.takeLast(2)}"
        return "${value.take(4)}${"•".repeat(8)}${value.takeLast(4)}"
    }
}
