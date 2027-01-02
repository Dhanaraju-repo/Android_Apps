package com.example.util

import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import java.util.Locale

/**
 * Represents a structured, actionable alert derived from a Firebase Auth failure, timeout,
 * or cross-provider conflict so authentication screens guide users cleanly rather than hanging
 * or failing silently.
 */
data class AuthActionableAlert(
    val title: String,
    val message: String,
    val errorCode: String,
    val showGoogleSignInAction: Boolean = false,
    val showResetPasswordAction: Boolean = false,
    val showCreateAccountAction: Boolean = false,
    val isGoogleAccountConflict: Boolean = false,
    val emailHint: String = "",
)

/**
 * Centralized classifier for Firebase Authentication and Identity Platform tenant errors.
 * Normalizes both Android SDK error codes (e.g. ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL)
 * and REST / Identity Platform message tokens (e.g. account-exists-with-different-credential).
 */
object FirebaseAuthErrorHandler {

    private val KNOWN_GOOGLE_CONFLICT_CODES = setOf(
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
        "ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
        "ERROR_CREDENTIAL_ALREADY_IN_USE",
        "CREDENTIAL_ALREADY_IN_USE",
        "ERROR_EMAIL_ALREADY_IN_USE",
        "EMAIL_EXISTS",
        "EMAIL_ALREADY_IN_USE",
    )

    private val KNOWN_CREDENTIAL_MISMATCH_CODES = setOf(
        "ERROR_INVALID_LOGIN_CREDENTIALS",
        "INVALID_LOGIN_CREDENTIALS",
        "ERROR_WRONG_PASSWORD",
        "INVALID_PASSWORD",
        "WRONG_PASSWORD",
        "ERROR_INVALID_CREDENTIAL",
        "INVALID_CREDENTIAL",
    )

    /**
     * Extracts and canonicalizes the Firebase Auth error code from an exception or its message.
     */
    fun extractErrorCode(exception: Throwable?): String {
        if (exception == null) return "UNKNOWN_AUTH_ERROR"
        val raw = buildString {
            exception.localizedMessage?.takeIf { it.isNotBlank() }?.let { append(it).append(' ') }
            exception.cause?.localizedMessage?.takeIf { it.isNotBlank() }?.let { append(it) }
        }.trim()
        val lower = raw.lowercase(Locale.US)
        if (lower.contains("app check") ||
            lower.contains("app-check") ||
            lower.contains("app_check") ||
            lower.contains("appcheck")
        ) {
            return "ERROR_APP_CHECK_TOKEN_INVALID"
        }
        val sdkCode = (exception as? FirebaseAuthException)?.errorCode?.trim()?.uppercase(Locale.US)
        if (!sdkCode.isNullOrBlank()) {
            return normalizeCodeToken(sdkCode)
        }
        return when {
            lower.contains("account-exists-with-different-credential") ||
                lower.contains("account_exists_with_different_credential") ->
                "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL"
            lower.contains("credential-already-in-use") ||
                lower.contains("credential_already_in_use") ->
                "ERROR_CREDENTIAL_ALREADY_IN_USE"
            lower.contains("email-already-in-use") ||
                lower.contains("email_already_in_use") ||
                lower.contains("email_exists") ->
                "ERROR_EMAIL_ALREADY_IN_USE"
            lower.contains("invalid-login-credentials") ||
                lower.contains("invalid_login_credentials") ->
                "ERROR_INVALID_LOGIN_CREDENTIALS"
            lower.contains("wrong-password") ||
                lower.contains("invalid_password") ->
                "ERROR_WRONG_PASSWORD"
            lower.contains("invalid-credential") ||
                lower.contains("invalid_credential") ->
                "ERROR_INVALID_CREDENTIAL"
            lower.contains("user-not-found") ||
                lower.contains("user_not_found") ||
                lower.contains("email_not_found") ->
                "ERROR_USER_NOT_FOUND"
            lower.contains("user-disabled") ||
                lower.contains("user_disabled") ->
                "ERROR_USER_DISABLED"
            lower.contains("operation-not-allowed") ||
                lower.contains("operation_not_allowed") ->
                "ERROR_OPERATION_NOT_ALLOWED"
            lower.contains("too-many-requests") ||
                lower.contains("too_many_attempts") ->
                "ERROR_TOO_MANY_REQUESTS"
            lower.contains("invalid_tenant_id") ||
                lower.contains("invalid-tenant-id") ||
                lower.contains("tenant_id_mismatch") ||
                lower.contains("tenant_not_found") ||
                lower.contains("tenant-not-found") ->
                "ERROR_TENANT_MISMATCH"
            lower.contains("configuration_not_found") ->
                "CONFIGURATION_NOT_FOUND"
            lower.contains("api_key") ->
                "API_KEY_RESTRICTED"
            (exception is FirebaseNetworkException) ||
                (lower.contains("network") || lower.contains("timeout")) ->
                "ERROR_NETWORK_REQUEST_FAILED"
            exception is FirebaseAuthUserCollisionException ->
                "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL"
            exception is FirebaseAuthInvalidCredentialsException ->
                "ERROR_INVALID_LOGIN_CREDENTIALS"
            exception is FirebaseAuthInvalidUserException ->
                "ERROR_USER_NOT_FOUND"
            else -> "UNKNOWN_AUTH_ERROR"
        }
    }

    private fun normalizeCodeToken(rawCode: String): String {
        return when (val cleaned = rawCode.removePrefix("AUTH/").replace('-', '_').trim()) {
            "ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL"
            "CREDENTIAL_ALREADY_IN_USE" -> "ERROR_CREDENTIAL_ALREADY_IN_USE"
            "EMAIL_ALREADY_IN_USE", "EMAIL_EXISTS" -> "ERROR_EMAIL_ALREADY_IN_USE"
            "INVALID_LOGIN_CREDENTIALS" -> "ERROR_INVALID_LOGIN_CREDENTIALS"
            "WRONG_PASSWORD", "INVALID_PASSWORD" -> "ERROR_WRONG_PASSWORD"
            "INVALID_CREDENTIAL" -> "ERROR_INVALID_CREDENTIAL"
            "USER_NOT_FOUND", "EMAIL_NOT_FOUND" -> "ERROR_USER_NOT_FOUND"
            "USER_DISABLED" -> "ERROR_USER_DISABLED"
            "OPERATION_NOT_ALLOWED" -> "ERROR_OPERATION_NOT_ALLOWED"
            "TOO_MANY_REQUESTS", "TOO_MANY_ATTEMPTS_TRY_LATER" -> "ERROR_TOO_MANY_REQUESTS"
            "NETWORK_REQUEST_FAILED" -> "ERROR_NETWORK_REQUEST_FAILED"
            "APP_CHECK_TOKEN_INVALID",
            "INVALID_APP_CHECK_TOKEN",
            "FIREBASE_APP_CHECK_TOKEN_INVALID",
            "ERROR_APP_CHECK_TOKEN_INVALID" -> "ERROR_APP_CHECK_TOKEN_INVALID"
            else -> cleaned
        }
    }

    fun buildGoogleLinkedDetectedAlert(email: String, appName: String): AuthActionableAlert {
        val cleanEmail = email.trim()
        val displayApp = appName.ifBlank { "this app" }
        val targetLabel = if (cleanEmail.isNotBlank()) cleanEmail else "This email"
        return AuthActionableAlert(
            title = "Account Linked with Google Sign-In",
            message = "$targetLabel is signed in with Google for $displayApp and does not have an email password yet. Sign in with Google directly, or tap 'Reset / Set Password' to add an email password.",
            errorCode = "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
            showGoogleSignInAction = true,
            showResetPasswordAction = true,
            isGoogleAccountConflict = true,
            emailHint = cleanEmail
        )
    }

    fun buildTimeoutAlert(
        email: String,
        appName: String,
        isSignUpFlow: Boolean = false
    ): AuthActionableAlert {
        val cleanEmail = email.trim()
        val displayApp = appName.ifBlank { "this app" }
        return if (isSignUpFlow) {
            AuthActionableAlert(
                title = "Account Setup Timed Out",
                message = "Creating your account for $displayApp took too long. Check your connection and try again, or sign in with Google.",
                errorCode = "ERROR_AUTH_TIMEOUT",
                showGoogleSignInAction = true,
                showResetPasswordAction = false,
                isGoogleAccountConflict = false,
                emailHint = cleanEmail
            )
        } else {
            AuthActionableAlert(
                title = "Sign-In Request Timed Out",
                message = "Email sign-in for $displayApp did not respond in time. Check your connection, or use Google Sign-In / Reset Password below.",
                errorCode = "ERROR_AUTH_TIMEOUT",
                showGoogleSignInAction = true,
                showResetPasswordAction = true,
                isGoogleAccountConflict = false,
                emailHint = cleanEmail
            )
        }
    }

    fun classifyAuthException(
        exception: Throwable?,
        email: String = "",
        appName: String = "this app",
        isGoogleAccountKnownInTenant: Boolean = false,
        isSignUpFlow: Boolean = false,
        isGoogleSignInFlow: Boolean = false
    ): AuthActionableAlert {
        val cleanEmail = email.trim()
        val displayApp = appName.ifBlank { "this app" }
        val errorCode = extractErrorCode(exception)
        val raw = exception?.localizedMessage.orEmpty()
        val accountSubject = if (cleanEmail.isNotBlank()) cleanEmail else "This email"

        return when {
            exception is FirebaseAuthUserCollisionException || errorCode in KNOWN_GOOGLE_CONFLICT_CODES -> {
                val actionMsg = if (isSignUpFlow) {
                    "$accountSubject is already registered in $displayApp (likely with Google Sign-In). Sign in with Google instead, or use Reset / Set Password to add a password."
                } else {
                    "$accountSubject is already linked to Google Sign-In for $displayApp. Please sign in with Google instead, or reset/set a password to use email login."
                }
                AuthActionableAlert(
                    title = "Account Exists with Google Sign-In",
                    message = actionMsg,
                    errorCode = errorCode,
                    showGoogleSignInAction = true,
                    showResetPasswordAction = true,
                    isGoogleAccountConflict = true,
                    emailHint = cleanEmail
                )
            }

            exception is FirebaseAuthInvalidCredentialsException || errorCode in KNOWN_CREDENTIAL_MISMATCH_CODES -> {
                if (isGoogleAccountKnownInTenant) {
                    AuthActionableAlert(
                        title = "Google Sign-In Account Detected",
                        message = "$accountSubject was previously used with Google Sign-In for $displayApp. Tap 'Sign in with Google' to continue, or 'Reset / Set Password' to add an email password.",
                        errorCode = errorCode,
                        showGoogleSignInAction = true,
                        showResetPasswordAction = true,
                        isGoogleAccountConflict = true,
                        emailHint = cleanEmail
                    )
                } else {
                    AuthActionableAlert(
                        title = "Sign-In Credentials Not Accepted",
                        message = "The email or password could not be verified for $displayApp. If you previously used Google Sign-In, tap 'Sign in with Google' below or reset your password.",
                        errorCode = errorCode,
                        showGoogleSignInAction = true,
                        showResetPasswordAction = true,
                        isGoogleAccountConflict = false,
                        emailHint = cleanEmail
                    )
                }
            }

            exception is FirebaseAuthInvalidUserException || errorCode == "ERROR_USER_NOT_FOUND" -> {
                AuthActionableAlert(
                    title = "No Password Account Found",
                    message = "No password-based account was found for $accountSubject in $displayApp. If you registered with Google, tap 'Sign in with Google', or create a new account.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true,
                    showResetPasswordAction = false,
                    showCreateAccountAction = !isSignUpFlow,
                    isGoogleAccountConflict = isGoogleAccountKnownInTenant,
                    emailHint = cleanEmail
                )
            }

            errorCode == "ERROR_USER_DISABLED" -> {
                AuthActionableAlert(
                    title = "Account Disabled",
                    message = "This account has been disabled for $displayApp. Please contact support for assistance.",
                    errorCode = errorCode,
                    showGoogleSignInAction = false,
                    showResetPasswordAction = false,
                    emailHint = cleanEmail
                )
            }

            errorCode == "ERROR_OPERATION_NOT_ALLOWED" -> {
                if (isGoogleSignInFlow) {
                    AuthActionableAlert(
                        title = "Google Sign-In Not Enabled for Tenant",
                        message = "Google Sign-In (google.com) is not enabled on the Identity Platform tenant for $displayApp ($errorCode). Enable Google as a Sign-in provider inside this tenant in Firebase Console / Google Cloud Identity Platform, or sign in with Email & Password.",
                        errorCode = errorCode,
                        showGoogleSignInAction = false,
                        showResetPasswordAction = false,
                        emailHint = cleanEmail
                    )
                } else {
                    AuthActionableAlert(
                        title = "Email Sign-In Unavailable",
                        message = "Email/Password sign-in is not enabled for this app's tenant yet ($errorCode). Please use 'Sign in with Google' below.",
                        errorCode = errorCode,
                        showGoogleSignInAction = true,
                        showResetPasswordAction = false,
                        emailHint = cleanEmail
                    )
                }
            }

            errorCode == "ERROR_TOO_MANY_REQUESTS" -> {
                AuthActionableAlert(
                    title = "Too Many Attempts",
                    message = "Too many unsuccessful attempts were made. Wait a moment, reset your password, or sign in directly with Google.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true,
                    showResetPasswordAction = true,
                    emailHint = cleanEmail
                )
            }

            errorCode == "ERROR_TENANT_MISMATCH" || errorCode == "CONFIGURATION_NOT_FOUND" -> {
                val tenantConfigMessage = if (isGoogleSignInFlow) {
                    "Identity Platform multi-tenant Google Sign-In configuration for $displayApp is missing Google (google.com) provider or Web Client ID setup ($errorCode). Verify the tenant and Google provider in Firebase Console."
                } else {
                    "Identity Platform tenant configuration for $displayApp is missing or mismatched ($errorCode). Please verify the tenant setup in Firebase Console."
                }
                AuthActionableAlert(
                    title = "App Tenant Configuration Issue",
                    message = tenantConfigMessage,
                    errorCode = errorCode,
                    showGoogleSignInAction = false,
                    showResetPasswordAction = false,
                    emailHint = cleanEmail
                )
            }

            errorCode == "API_KEY_RESTRICTED" -> {
                AuthActionableAlert(
                    title = "App Key Configuration Error",
                    message = "Firebase API key blocked this Android package/SHA-1 ($errorCode). Verify google-services.json and Cloud Console API key restrictions.",
                    errorCode = errorCode,
                    showGoogleSignInAction = false,
                    showResetPasswordAction = false,
                    emailHint = cleanEmail
                )
            }

            errorCode == "ERROR_APP_CHECK_TOKEN_INVALID" -> {
                val appCheckGuidance = if (com.example.BuildConfig.DEBUG) {
                    "Firebase App Check rejected this debug build for $displayApp ($errorCode). Register this device's DebugAppCheckProvider token in Firebase Console → App Check → Apps → Manage debug tokens, or configure FIREBASE_APPCHECK_DEBUG_TOKEN in Secrets."
                } else {
                    "App integrity verification failed for $displayApp ($errorCode). Ensure the app is installed from Google Play with Play Integrity enabled and the release SHA-256 fingerprint registered in Firebase Console."
                }
                AuthActionableAlert(
                    title = "App Check Verification Failed",
                    message = appCheckGuidance,
                    errorCode = errorCode,
                    showGoogleSignInAction = false,
                    showResetPasswordAction = false,
                    emailHint = cleanEmail
                )
            }

            errorCode == "ERROR_NETWORK_REQUEST_FAILED" -> {
                AuthActionableAlert(
                    title = "Network Error",
                    message = "Could not reach Firebase Authentication servers. Check your internet connection and try again, or try Google Sign-In.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true,
                    showResetPasswordAction = false,
                    emailHint = cleanEmail
                )
            }

            else -> {
                AuthActionableAlert(
                    title = "Authentication Failed",
                    message = raw.ifBlank { "Authentication could not be completed. Please try again or sign in with Google." },
                    errorCode = errorCode,
                    showGoogleSignInAction = true,
                    showResetPasswordAction = !isSignUpFlow,
                    emailHint = cleanEmail
                )
            }
        }
    }

    /**
     * Extracts a canonical, loggable error code from Credential Manager, Google Play Services,
     * Google ID token parsing, or Firebase Authentication exceptions.
     */
    fun extractCredentialErrorCode(exception: Throwable?): String {
        if (exception == null) return "UNKNOWN_CREDENTIAL_ERROR"

        val apiException = (exception as? com.google.android.gms.common.api.ApiException)
            ?: (exception.cause as? com.google.android.gms.common.api.ApiException)
        if (apiException != null) {
            return when (apiException.statusCode) {
                10 -> "GOOGLE_DEVELOPER_ERROR_10"
                7 -> "GOOGLE_NETWORK_ERROR_7"
                16 -> "GOOGLE_REAUTH_FAILED_16"
                12500 -> "GOOGLE_SIGN_IN_FAILED_12500"
                12501 -> "GOOGLE_SIGN_IN_CANCELLED_12501"
                else -> "GOOGLE_API_${apiException.statusCode}"
            }
        }

        if (exception is com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException) {
            return "GOOGLE_ID_TOKEN_PARSE_ERROR"
        }

        val rawDetail = buildString {
            if (exception is androidx.credentials.exceptions.GetCredentialException) {
                exception.errorMessage?.toString()?.takeIf { it.isNotBlank() }?.let { append(it).append(' ') }
            }
            exception.localizedMessage?.takeIf { it.isNotBlank() }?.let { append(it).append(' ') }
            exception.cause?.localizedMessage?.takeIf { it.isNotBlank() }?.let { append(it) }
        }.trim()
        val lowerDetail = rawDetail.lowercase(Locale.US)

        if (exception is androidx.credentials.exceptions.GetCredentialCancellationException) {
            return when {
                lowerDetail.contains("temporarily blocked") || lowerDetail.contains("cooldown") || lowerDetail.contains("too many canceled") ->
                    "GOOGLE_ONE_TAP_COOLDOWN_BLOCKED"
                lowerDetail.contains("reauth") || lowerDetail.contains("[16]") || lowerDetail.contains("16:") ->
                    "GOOGLE_REAUTH_FAILED_16"
                lowerDetail.contains("developer_error") ||
                    lowerDetail.contains("[10]") ||
                    lowerDetail.contains("10:") ||
                    lowerDetail.contains("28444") ||
                    lowerDetail.contains("developer console") ||
                    lowerDetail.contains("sha1") ||
                    lowerDetail.contains("sha-1") ->
                    "GOOGLE_DEVELOPER_ERROR_10"
                else -> "CREDENTIAL_CANCELLED"
            }
        }

        if (exception is androidx.credentials.exceptions.NoCredentialException) {
            return "NO_GOOGLE_CREDENTIAL"
        }

        if (exception is androidx.credentials.exceptions.GetCredentialProviderConfigurationException) {
            return "CREDENTIAL_PROVIDER_CONFIGURATION_ERROR"
        }

        if (exception is androidx.credentials.exceptions.GetCredentialUnsupportedException) {
            return "CREDENTIAL_UNSUPPORTED"
        }

        if (exception is androidx.credentials.exceptions.GetCredentialException) {
            return when {
                lowerDetail.contains("developer_error") ||
                    lowerDetail.contains("[10]") ||
                    lowerDetail.contains("10:") ||
                    lowerDetail.contains("28444") ||
                    lowerDetail.contains("developer console") ||
                    lowerDetail.contains("sha1") ||
                    lowerDetail.contains("sha-1") ->
                    "GOOGLE_DEVELOPER_ERROR_10"
                lowerDetail.contains("reauth") || lowerDetail.contains("[16]") || lowerDetail.contains("16:") ->
                    "GOOGLE_REAUTH_FAILED_16"
                lowerDetail.contains("cannot find a matching credential") || lowerDetail.contains("no credentials available") ->
                    "NO_GOOGLE_CREDENTIAL"
                lowerDetail.contains("temporarily blocked") || lowerDetail.contains("cooldown") ->
                    "GOOGLE_ONE_TAP_COOLDOWN_BLOCKED"
                else -> exception.type.substringAfterLast('.').ifBlank { "GET_CREDENTIAL_ERROR" }
            }
        }

        val firebaseCode = extractErrorCode(exception)
        if (firebaseCode != "UNKNOWN_AUTH_ERROR") {
            return firebaseCode
        }
        return exception::class.java.simpleName.uppercase(Locale.US).ifBlank { "UNKNOWN_CREDENTIAL_ERROR" }
    }

    /**
     * Logs structured diagnostics for Google One Tap / Credential Manager / Firebase Auth failures,
     * explicitly recording the canonical error code, stage, app/tenant scope, and exception type.
     */
    fun logGoogleOneTapFailure(
        stage: String,
        errorCode: String,
        appId: String,
        tenantId: String? = null,
        isOneTap: Boolean = true,
        detail: String? = null,
        exception: Throwable? = null,
        isWarningOnly: Boolean = false
    ) {
        val resolvedCode = errorCode.ifBlank { extractCredentialErrorCode(exception) }
        val exceptionType = exception?.let { it::class.java.simpleName } ?: "None"
        val rawDetail = detail?.takeIf { it.isNotBlank() }
            ?: (exception as? androidx.credentials.exceptions.GetCredentialException)?.errorMessage?.toString()?.takeIf { it.isNotBlank() }
            ?: exception?.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "No additional error detail"
        val logLine = "GoogleOneTapResponse failure | stage=$stage | errorCode=$resolvedCode | " +
            "exceptionType=$exceptionType | mode=${if (isOneTap) "ONE_TAP" else "STANDARD"} | " +
            "appId=$appId | tenantId=${tenantId ?: "unbound"} | detail=$rawDetail"
        if (isWarningOnly) {
            Log.w("Auth", logLine, exception)
        } else {
            Log.e("Auth", logLine, exception)
        }
    }

    fun classifyCredentialManagerException(
        exception: Throwable?,
        appName: String = "this app"
    ): AuthActionableAlert {
        val displayApp = appName.ifBlank { "this app" }
        val errorCode = extractCredentialErrorCode(exception)
        val apiException = (exception as? com.google.android.gms.common.api.ApiException)
            ?: (exception?.cause as? com.google.android.gms.common.api.ApiException)

        if (apiException != null) {
            return when (apiException.statusCode) {
                10 -> AuthActionableAlert(
                    title = "Google Sign-In Configuration Mismatch",
                    message = "Unable to verify app identity for $displayApp (Code: $errorCode). Please verify the app's SHA-1 fingerprint and OAuth configuration, or sign in with Email.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                7 -> AuthActionableAlert(
                    title = "Network Connection Issue",
                    message = "Unable to reach Google Sign-In services for $displayApp. Check your internet connection and try again.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                16 -> AuthActionableAlert(
                    title = "Google Account Verification Failed",
                    message = "Google Play Services could not verify your account for $displayApp. Please check your Google account on this device or tap Sign in with Google to retry.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                12500 -> AuthActionableAlert(
                    title = "Google Play Services Update Required",
                    message = "Google Sign-In could not start on this device (Status 12500). Update Google Play Services or sign in with Email.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                else -> AuthActionableAlert(
                    title = "Google Sign-In Unavailable",
                    message = apiException.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Google Sign-In failed with status code ${apiException.statusCode}. Please try again.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
            }
        }

        if (exception is com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException) {
            return AuthActionableAlert(
                title = "Google Sign-In Response Error",
                message = "Received an invalid Google sign-in token for $displayApp. Please try signing in with Google again.",
                errorCode = errorCode,
                showGoogleSignInAction = true
            )
        }

        if (exception is androidx.credentials.exceptions.GetCredentialCancellationException) {
            return when (errorCode) {
                "GOOGLE_ONE_TAP_COOLDOWN_BLOCKED" -> AuthActionableAlert(
                    title = "Google One Tap Temporarily Paused",
                    message = "Google temporarily paused One Tap after repeated dismissals. Tap Sign in with Google below or sign in using Email.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                "GOOGLE_REAUTH_FAILED_16" -> AuthActionableAlert(
                    title = "Google Account Verification Failed",
                    message = "Google could not verify your account or app certificate for $displayApp. Ensure a Google account is signed in on this device and try Sign in with Google again.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                "GOOGLE_DEVELOPER_ERROR_10" -> AuthActionableAlert(
                    title = "Google Sign-In Configuration Mismatch",
                    message = "App certificate (SHA-1) or OAuth client configuration did not match for $displayApp. Please verify Firebase configuration or sign in with Email.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                else -> AuthActionableAlert(
                    title = "Google Sign-In Cancelled",
                    message = "Google Sign-In was dismissed before completing. Tap Sign in with Google whenever you're ready to continue.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
            }
        }

        if (exception is androidx.credentials.exceptions.NoCredentialException) {
            return AuthActionableAlert(
                title = "No Google Account Found",
                message = "No Google account credential is available on this device for $displayApp. Add a Google account in device Settings or sign in using Email.",
                errorCode = errorCode,
                showGoogleSignInAction = true
            )
        }

        if (exception is androidx.credentials.exceptions.GetCredentialProviderConfigurationException) {
            return AuthActionableAlert(
                title = "Credential Provider Unavailable",
                message = "Google Play Services Credential Manager is unavailable or outdated on this device. Update Google Play Services or use Email sign-in.",
                errorCode = errorCode,
                showGoogleSignInAction = true
            )
        }

        if (exception is androidx.credentials.exceptions.GetCredentialUnsupportedException) {
            return AuthActionableAlert(
                title = "Google Sign-In Not Supported",
                message = "Credential Manager Google Sign-In is not supported on this device profile. Please sign in with Email instead.",
                errorCode = errorCode
            )
        }

        if (exception is androidx.credentials.exceptions.GetCredentialException) {
            val detail = exception.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                ?: exception.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Google Sign-In could not be completed. Please try again."
            return when (errorCode) {
                "GOOGLE_DEVELOPER_ERROR_10",
                "GOOGLE_REAUTH_FAILED_16" -> AuthActionableAlert(
                    title = "Google One Tap Configuration Issue",
                    message = "Google One Tap could not verify app identity for $displayApp ($detail). Verify OAuth Web Client ID & SHA-1 fingerprint or use standard Google Sign-In.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                "GOOGLE_ONE_TAP_COOLDOWN_BLOCKED" -> AuthActionableAlert(
                    title = "Google One Tap Temporarily Paused",
                    message = "Google temporarily paused One Tap after repeated dismissals. Tap Sign in with Google below or sign in using Email.",
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
                else -> AuthActionableAlert(
                    title = "Google One Tap Sign-In Error",
                    message = detail,
                    errorCode = errorCode,
                    showGoogleSignInAction = true
                )
            }
        }

        return classifyAuthException(
            exception = exception,
            appName = displayApp,
            isGoogleAccountKnownInTenant = true,
            isSignUpFlow = false,
            isGoogleSignInFlow = true
        )
    }
}
