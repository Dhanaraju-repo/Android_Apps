package com.example.ui.screens

import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.example.R
import com.example.data.SampleData
import com.example.ui.components.AdminSummaryDashboardCharts
import com.example.model.AppTenantModel
import com.example.model.PromotionalPosterModel
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import com.example.util.AdminAuthDebugLogger
import com.example.util.AdminAuthStage
import com.example.util.AdminAuthStateRepository
import com.example.util.AdminAuthStepStatus
import com.example.util.AdminAuthVerificationResult
import com.example.util.AdminFirebaseAuthManager
import com.example.util.AdminPasswordResetResult
import com.example.util.AdminSessionManager
import com.example.util.AdminRole
import com.example.util.FirestoreAuthStateResult
import com.example.util.ImageStorageManager
import com.example.util.TenantAuthManager
import com.example.ui.screens.voice.VoiceLearningScreen
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.util.UUID
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private tailrec fun Context.findAdminActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findAdminActivity()
    else -> null
}

/**
 * Admin Login Dialog / Full Screen Composable
 * Enforces authorized Administrator Gmail authentication and cryptographic verification.
 * Only verified admins (sobhadhanaraju1@gmail.com) have access.
 */
@Composable
fun AdminLoginDialog(
    onDismiss: () -> Unit,
    onLoginSuccess: () -> Unit,
    onSendPasswordReset: (suspend (email: String, confirmEmail: String) -> AdminPasswordResetResult)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val activeBinding = remember(SampleData.currentActiveAppId.value) {
        val actualProjectId = try {
            com.example.util.FirebaseSyncManager.auth.app.options.projectId
        } catch (_: Exception) {
            null
        }
        AdminFirebaseAuthManager.resolveAdminAuthBinding(
            requestedAppId = SampleData.currentActiveAppId.value,
            actualProjectId = actualProjectId,
            context = context
        )
    }

    val clipboardManager = LocalClipboardManager.current
    val debugEntries by AdminAuthDebugLogger.entries.collectAsStateWithLifecycle()
    val lastAuthFailure by AdminAuthDebugLogger.lastFailure.collectAsStateWithLifecycle()

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isGoogleSignInLoading by remember { mutableStateOf(false) }
    var showDebugPanel by remember { mutableStateOf(false) }

    // Admin Email & Password login states
    var adminEmail by remember { mutableStateOf("") }
    var adminPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    // Forgot / Reset Password flow states
    var isResetPasswordMode by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var resetConfirmEmail by remember { mutableStateOf("") }
    var resetErrorMessage by remember { mutableStateOf<String?>(null) }
    var resetSuccessResult by remember { mutableStateOf<AdminPasswordResetResult.EmailSent?>(null) }
    var resetCooldownSeconds by remember { mutableIntStateOf(0) }
    var postResetSignInBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resetCooldownSeconds) {
        if (resetCooldownSeconds > 0) {
            kotlinx.coroutines.delay(1_000L)
            resetCooldownSeconds = (resetCooldownSeconds - 1).coerceAtLeast(0)
        }
    }

    // Watchdog guarantees the loading spinner can never stay stuck indefinitely
    LaunchedEffect(isLoading, isResetPasswordMode) {
        if (isLoading) {
            kotlinx.coroutines.delay(25_000L)
            if (isLoading) {
                isLoading = false
                if (isResetPasswordMode) {
                    resetErrorMessage = "Password reset request timed out. Check your connection and try again."
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.PASSWORD_RESET,
                        status = AdminAuthStepStatus.FAILURE,
                        summary = "UI password reset watchdog triggered after 25s",
                        errorCode = "UI_WATCHDOG_TIMEOUT",
                        context = context
                    )
                } else {
                    errorMessage = "Admin sign-in timed out. Check your internet connection and Firebase tenant configuration, then try again."
                    AdminAuthDebugLogger.logStep(
                        stage = AdminAuthStage.FIREBASE_AUTH_SIGN_IN,
                        status = AdminAuthStepStatus.FAILURE,
                        summary = "UI login watchdog triggered after 25s",
                        errorCode = "UI_WATCHDOG_TIMEOUT",
                        context = context
                    )
                }
            }
        }
    }

    fun dispatchPasswordReset(isResend: Boolean = false) {
        if (isLoading) return
        focusManager.clearFocus()
        val emailToReset = resetEmail.trim()
        val confirmToVerify = resetConfirmEmail.trim()
        coroutineScope.launch {
            isLoading = true
            resetErrorMessage = null
            if (!isResend) {
                resetSuccessResult = null
            }
            try {
                val result = if (onSendPasswordReset != null) {
                    onSendPasswordReset(emailToReset, confirmToVerify)
                } else {
                    AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
                        context = context,
                        appId = activeBinding.internalAppTenantId,
                        email = emailToReset,
                        confirmEmail = confirmToVerify
                    )
                }
                when (result) {
                    is AdminPasswordResetResult.EmailSent -> {
                        resetSuccessResult = result
                        resetErrorMessage = null
                        resetCooldownSeconds = 30
                        Toast.makeText(
                            context,
                            "Verification reset email sent to ${result.maskedEmail}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    is AdminPasswordResetResult.InvalidEmail -> {
                        resetErrorMessage = result.message
                    }
                    is AdminPasswordResetResult.UnauthorizedEmail -> {
                        resetErrorMessage = result.message
                    }
                    is AdminPasswordResetResult.ProjectMismatch -> {
                        resetErrorMessage = result.message
                    }
                    is AdminPasswordResetResult.Error -> {
                        resetErrorMessage = result.message
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                resetErrorMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Unable to send password reset email. Please try again."
            } finally {
                isLoading = false
            }
        }
    }

    com.example.ui.components.AdminLightTheme {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = Color(0xFFFFF9F0),
            shape = RoundedCornerShape(24.dp),
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (isResetPasswordMode) {
                                    listOf(Color(0xFF047857), Color(0xFFD6A64F))
                                } else {
                                    listOf(Color(0xFF7C3AED), Color(0xFFD6A64F))
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isResetPasswordMode) Icons.Default.LockReset else Icons.Default.AdminPanelSettings,
                        contentDescription = if (isResetPasswordMode) "Reset Admin Password" else "Admin Access",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isResetPasswordMode) {
                        stringResource(R.string.admin_reset_password_title)
                    } else {
                        "${SampleData.getActiveApp().name} Admin Access"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF45216B),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Tenant: ${activeBinding.firebaseAuthTenantId}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF705B70),
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isResetPasswordMode) {
                    Text(
                        text = stringResource(R.string.admin_reset_password_subtitle),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = Color(0xFF475569)
                    )

                    if (resetSuccessResult != null) {
                        val sent = resetSuccessResult!!
                        Surface(
                            color = Color(0xFFECFDF5),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_reset_success_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.MarkEmailRead,
                                        contentDescription = "Verification email sent",
                                        tint = Color(0xFF047857),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.admin_reset_success_title),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF065F46)
                                    )
                                }
                                Text(
                                    text = sent.message,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = Color(0xFF064E3B)
                                )
                                HorizontalDivider(color = Color(0xFFA7F3D0))
                                Text(
                                    text = "1. Open the Firebase verification email sent to ${sent.maskedEmail}\n" +
                                        "2. Follow the secure link to set your new password\n" +
                                        "3. Tap \"Back to Sign In\" and log in with your new password",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = Color(0xFF065F46),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { dispatchPasswordReset(isResend = true) },
                            enabled = !isLoading && resetCooldownSeconds == 0,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (resetCooldownSeconds == 0) Color(0xFF047857) else Color(0xFFCBD5E1)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("admin_reset_resend_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = if (resetCooldownSeconds == 0) Color(0xFF047857) else Color(0xFF94A3B8),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (resetCooldownSeconds > 0) {
                                    "Resend available in ${resetCooldownSeconds}s"
                                } else {
                                    stringResource(R.string.admin_reset_resend_button)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (resetCooldownSeconds == 0) Color(0xFF047857) else Color(0xFF64748B)
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = resetEmail,
                            onValueChange = {
                                resetEmail = it
                                if (resetErrorMessage != null) resetErrorMessage = null
                            },
                            label = { Text(stringResource(R.string.admin_reset_email_label), color = Color(0xFF45216B)) },
                            placeholder = { Text("Enter registered admin email", color = Color(0xFF827A87)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = null,
                                    tint = Color(0xFF7C3AED),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFFFFFFFF),
                                unfocusedContainerColor = Color(0xFFFFFFFF),
                                disabledContainerColor = Color(0xFFFFFFFF),
                                focusedBorderColor = Color(0xFF047857),
                                unfocusedBorderColor = Color(0xFFD6A64F),
                                focusedTextColor = Color(0xFF29243A),
                                unfocusedTextColor = Color(0xFF29243A),
                                cursorColor = Color(0xFF047857),
                                focusedLabelColor = Color(0xFF047857),
                                unfocusedLabelColor = Color(0xFF45216B)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_reset_email_input"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
                        )

                        OutlinedTextField(
                            value = resetConfirmEmail,
                            onValueChange = {
                                resetConfirmEmail = it
                                if (resetErrorMessage != null) resetErrorMessage = null
                            },
                            label = { Text(stringResource(R.string.admin_reset_confirm_email_label), color = Color(0xFF45216B)) },
                            placeholder = { Text("Re-enter admin email to verify", color = Color(0xFF827A87)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = Color(0xFF047857),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFFFFFFFF),
                                unfocusedContainerColor = Color(0xFFFFFFFF),
                                disabledContainerColor = Color(0xFFFFFFFF),
                                focusedBorderColor = Color(0xFF047857),
                                unfocusedBorderColor = Color(0xFFD6A64F),
                                focusedTextColor = Color(0xFF29243A),
                                unfocusedTextColor = Color(0xFF29243A),
                                cursorColor = Color(0xFF047857),
                                focusedLabelColor = Color(0xFF047857),
                                unfocusedLabelColor = Color(0xFF45216B)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_reset_confirm_email_input"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { dispatchPasswordReset() })
                        )
                    }

                    if (resetErrorMessage != null) {
                        Surface(
                            color = Color(0xFFFEF2F2),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Password reset error",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(16.dp).padding(top = 1.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = resetErrorMessage!!,
                                    color = Color(0xFFB91C1C),
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.testTag("admin_reset_error_text")
                                )
                            }
                        }
                    }

                    Surface(
                        color = Color(0xFFF5F3FF),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_reset_security_note")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = Color(0xFF5B21B6),
                                modifier = Modifier.size(15.dp).padding(top = 1.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.admin_reset_security_note),
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = Color(0xFF4C1D95)
                            )
                        }
                    }
                } else {
                    if (postResetSignInBanner != null) {
                        Surface(
                            color = Color(0xFFECFDF5),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_post_reset_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MarkEmailRead,
                                    contentDescription = null,
                                    tint = Color(0xFF047857),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = postResetSignInBanner!!,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF065F46)
                                )
                            }
                        }
                    }
                Text(
                    text = "Login with Admin Credentials",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF45216B)
                )

                // Email + Password Flow
                OutlinedTextField(
                    value = adminEmail,
                    onValueChange = { adminEmail = it },
                    label = { Text("Admin Email", color = Color(0xFF45216B)) },
                    placeholder = { Text("Enter admin email", color = Color(0xFF827A87)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFFFFFFF),
                        unfocusedContainerColor = Color(0xFFFFFFFF),
                        disabledContainerColor = Color(0xFFFFFFFF),
                        focusedBorderColor = Color(0xFFA855F7),
                        unfocusedBorderColor = Color(0xFFD6A64F),
                        focusedTextColor = Color(0xFF29243A),
                        unfocusedTextColor = Color(0xFF29243A),
                        cursorColor = Color(0xFFA855F7),
                        focusedLabelColor = Color(0xFF7C3AED),
                        unfocusedLabelColor = Color(0xFF45216B)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("admin_email_input"),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
                )
                OutlinedTextField(
                    value = adminPassword,
                    onValueChange = { adminPassword = it },
                    label = { Text("Admin Password", color = Color(0xFF45216B)) },
                    placeholder = { Text("Enter admin password", color = Color(0xFF827A87)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFFFFFFF),
                        unfocusedContainerColor = Color(0xFFFFFFFF),
                        disabledContainerColor = Color(0xFFFFFFFF),
                        focusedBorderColor = Color(0xFFA855F7),
                        unfocusedBorderColor = Color(0xFFD6A64F),
                        focusedTextColor = Color(0xFF29243A),
                        unfocusedTextColor = Color(0xFF29243A),
                        cursorColor = Color(0xFFA855F7),
                        focusedLabelColor = Color(0xFF7C3AED),
                        unfocusedLabelColor = Color(0xFF45216B)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("admin_password_input"),
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility",
                                tint = Color(0xFF45216B)
                            )
                        }
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            if (!isLoading) {
                                resetEmail = adminEmail.trim()
                                resetConfirmEmail = ""
                                resetErrorMessage = null
                                resetSuccessResult = null
                                errorMessage = null
                                isResetPasswordMode = true
                            }
                        },
                        enabled = !isLoading,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_forgot_password_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockReset,
                            contentDescription = null,
                            tint = Color(0xFF7C3AED),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.admin_forgot_password_action),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7C3AED)
                        )
                    }
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = Color(0xFFDC2626),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("admin_login_error_text")
                    )
                }
                }

                // Exact Failure Point Badge & Collapsible Auth Debug Trace
                if (lastAuthFailure != null) {
                    Surface(
                        color = Color(0xFFFEF2F2),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_auth_failed_stage_badge")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "Failed at: ${lastAuthFailure!!.stage.label} (${lastAuthFailure!!.stage.name})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF991B1B)
                            )
                            lastAuthFailure!!.errorCode?.let { code ->
                                Text(
                                    text = "Error Code: $code (+${lastAuthFailure!!.elapsedMs}ms)",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFFB91C1C)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showDebugPanel = !showDebugPanel },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("admin_auth_debug_toggle")
                    ) {
                        Icon(
                            imageVector = if (showDebugPanel) Icons.Default.ExpandLess else Icons.Default.BugReport,
                            contentDescription = "Toggle auth debug log",
                            tint = Color(0xFF5B21B6),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (showDebugPanel) "Hide Auth Trace (${debugEntries.size})" else "Auth Diagnostics (${debugEntries.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF5B21B6)
                        )
                    }
                    if (debugEntries.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(AdminAuthDebugLogger.exportDiagnosticReport()))
                                Toast.makeText(context, "Auth diagnostic report copied", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("admin_auth_copy_diagnostics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy auth diagnostic report",
                                tint = Color(0xFF047857),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Copy Report",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF047857)
                            )
                        }
                    }
                }

                if (showDebugPanel) {
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .testTag("admin_auth_debug_panel")
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (debugEntries.isEmpty()) {
                                Text(
                                    text = "No auth events yet. Attempt sign-in to trace every stage.",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF64748B)
                                )
                            } else {
                                debugEntries.takeLast(14).forEach { entry ->
                                    val statusMarker = when (entry.status) {
                                        AdminAuthStepStatus.SUCCESS -> "✓"
                                        AdminAuthStepStatus.FAILURE -> "✕"
                                        AdminAuthStepStatus.WARNING -> "!"
                                        AdminAuthStepStatus.STARTED -> "•"
                                    }
                                    val statusColor = when (entry.status) {
                                        AdminAuthStepStatus.SUCCESS -> Color(0xFF047857)
                                        AdminAuthStepStatus.FAILURE -> Color(0xFFDC2626)
                                        AdminAuthStepStatus.WARNING -> Color(0xFFB45309)
                                        AdminAuthStepStatus.STARTED -> Color(0xFF475569)
                                    }
                                    val codeTag = entry.errorCode?.let { " [$it]" }.orEmpty()
                                    Text(
                                        text = "$statusMarker +${entry.elapsedMs}ms ${entry.stage.name}$codeTag: ${entry.summary}",
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = statusColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isResetPasswordMode) {
                if (resetSuccessResult != null) {
                    Button(
                        onClick = {
                            adminEmail = resetEmail.trim()
                            adminPassword = ""
                            postResetSignInBanner = context.getString(R.string.admin_reset_post_banner)
                            resetErrorMessage = null
                            errorMessage = null
                            isResetPasswordMode = false
                        },
                        modifier = Modifier.testTag("admin_reset_return_login_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF047857),
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.admin_reset_back_to_login),
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = { dispatchPasswordReset(isResend = false) },
                        enabled = !isLoading,
                        modifier = Modifier.testTag("admin_reset_submit_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF047857),
                            contentColor = Color.White
                        )
                    ) {
                        if (isLoading) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 20.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Sending reset email"
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.admin_reset_send_button),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isLoading || isGoogleSignInLoading) return@Button
                            val email = adminEmail.trim()
                            val pass = adminPassword
                            if (email.isBlank() || pass.isEmpty()) {
                                errorMessage = "Please enter both Admin Email and Password."
                                AdminAuthDebugLogger.startAttempt(
                                    flowName = "EMAIL_PASSWORD_LOGIN",
                                    appId = activeBinding.internalAppTenantId,
                                    expectedTenantId = activeBinding.firebaseAuthTenantId,
                                    email = email,
                                    context = context
                                )
                                AdminAuthDebugLogger.logStep(
                                    stage = AdminAuthStage.INPUT_VALIDATION,
                                    status = AdminAuthStepStatus.FAILURE,
                                    summary = "Missing Admin email or password before Firebase sign-in",
                                    errorCode = "ERROR_EMPTY_CREDENTIALS",
                                    context = context
                                )
                                return@Button
                            }

                            coroutineScope.launch {
                                isLoading = true
                                errorMessage = null
                                try {
                                    val authResult = AdminFirebaseAuthManager.signInAdminWithEmailPassword(
                                        context = context,
                                        appId = activeBinding.internalAppTenantId,
                                        email = email,
                                        password = pass
                                    )
                                    when (authResult) {
                                        is AdminAuthVerificationResult.Authorized -> {
                                            val roleLabel = "Administrator"
                                            Toast.makeText(context, "$roleLabel verified: ${authResult.email}", Toast.LENGTH_SHORT).show()
                                            onLoginSuccess()
                                        }
                                        else -> {
                                            errorMessage = AdminFirebaseAuthManager.formatUserFriendlyAuthError(
                                                result = authResult,
                                                targetAppId = activeBinding.internalAppTenantId,
                                                targetTenantId = activeBinding.firebaseAuthTenantId
                                            )
                                        }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                                        ?: "Admin sign-in failed unexpectedly. Please try again."
                                } finally {
                                    isLoading = false
                                }
                            }
                        },
                        enabled = !isLoading && !isGoogleSignInLoading,
                        modifier = Modifier.fillMaxWidth().testTag("admin_login_submit_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF7C3AED),
                            contentColor = Color.White
                        )
                    ) {
                        if (isLoading && !isGoogleSignInLoading) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 20.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Signing in admin"
                            )
                        } else {
                            Text("Sign In", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE7DEC8))
                        Text(
                            text = "OR",
                            color = Color(0xFF827A87),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE7DEC8))
                    }

                    OutlinedButton(
                        onClick = {
                            if (isLoading || isGoogleSignInLoading) return@OutlinedButton
                            val activity = context.findAdminActivity()
                            AdminAuthDebugLogger.startAttempt(
                                flowName = "GOOGLE_ADMIN_LOGIN",
                                appId = activeBinding.internalAppTenantId,
                                expectedTenantId = activeBinding.firebaseAuthTenantId,
                                context = context
                            )
                            if (activity == null) {
                                errorMessage = "Activity context unavailable for Google Sign-In."
                                AdminAuthDebugLogger.logStep(
                                    stage = AdminAuthStage.GOOGLE_CREDENTIAL_MANAGER,
                                    status = AdminAuthStepStatus.FAILURE,
                                    summary = "Activity context unavailable for Credential Manager",
                                    errorCode = "NO_ACTIVITY_CONTEXT",
                                    context = context
                                )
                                return@OutlinedButton
                            }
                            coroutineScope.launch {
                                isLoading = true
                                isGoogleSignInLoading = true
                                errorMessage = null
                                try {
                                    AdminAuthDebugLogger.logStep(
                                        stage = AdminAuthStage.GOOGLE_CREDENTIAL_MANAGER,
                                        status = AdminAuthStepStatus.STARTED,
                                        summary = "Requesting Google ID credential via CredentialManager",
                                        details = mapOf("appId" to activeBinding.internalAppTenantId),
                                        context = context
                                    )
                                    val clientId = com.example.util.CentralIdentityAuthManager
                                        .resolveGoogleSignInWebClientId(context)
                                    require(clientId.isNotBlank()) { "Missing default_web_client_id configuration." }
                                    val credentialManager = CredentialManager.create(context)
                                    val request = GetCredentialRequest.Builder()
                                        .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                                        .build()
                                    val credentialResult = credentialManager.getCredential(activity, request)
                                    val customCred = credentialResult.credential as? CustomCredential
                                        ?: throw IllegalStateException("Unexpected Google credential type (${credentialResult.credential.type}).")
                                    val googleCred = GoogleIdTokenCredential.createFrom(customCred.data)
                                    AdminAuthDebugLogger.logStep(
                                        stage = AdminAuthStage.GOOGLE_CREDENTIAL_MANAGER,
                                        status = AdminAuthStepStatus.SUCCESS,
                                        summary = "Received Google ID credential from CredentialManager",
                                        details = mapOf("email" to AdminAuthDebugLogger.maskEmail(googleCred.id)),
                                        context = context
                                    )
                                    val authResult = AdminFirebaseAuthManager.signInAdminWithGoogleIdToken(
                                        context = context,
                                        appId = activeBinding.internalAppTenantId,
                                        idToken = googleCred.idToken
                                    )
                                    when (authResult) {
                                        is AdminAuthVerificationResult.Authorized -> {
                                            SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(role = com.example.model.UserRole.ADMIN)
                                            Toast.makeText(context, "Administrator verified: ${authResult.email}", Toast.LENGTH_SHORT).show()
                                            onLoginSuccess()
                                        }
                                        else -> {
                                            val friendlyError = AdminFirebaseAuthManager.formatUserFriendlyAuthError(
                                                result = authResult,
                                                targetAppId = activeBinding.internalAppTenantId,
                                                targetTenantId = activeBinding.firebaseAuthTenantId
                                            )
                                            val authCode = when (authResult) {
                                                is AdminAuthVerificationResult.Error -> authResult.errorCode.ifBlank { "ADMIN_GOOGLE_AUTH_ERROR" }
                                                is AdminAuthVerificationResult.ConnectivityError -> authResult.errorCode.ifBlank { "ADMIN_CONNECTIVITY_ERROR" }
                                                else -> authResult::class.java.simpleName.uppercase()
                                            }
                                            com.example.util.FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                                stage = "ADMIN_GOOGLE_FIREBASE_AUTH",
                                                errorCode = authCode,
                                                appId = activeBinding.internalAppTenantId,
                                                tenantId = activeBinding.firebaseAuthTenantId,
                                                isOneTap = false,
                                                detail = friendlyError
                                            )
                                            errorMessage = "$friendlyError (Code: $authCode)"
                                        }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: GetCredentialCancellationException) {
                                    val classified = com.example.util.FirebaseAuthErrorHandler
                                        .classifyCredentialManagerException(e, activeBinding.appName)
                                    val rawDetail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                                        ?: e.localizedMessage?.takeIf { it.isNotBlank() }
                                        ?: "Sheet cancelled or dismissed"
                                    val isUserCancel = classified.errorCode == "CREDENTIAL_CANCELLED"
                                    com.example.util.FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                        stage = "ADMIN_GOOGLE_CREDENTIAL_MANAGER",
                                        errorCode = classified.errorCode,
                                        appId = activeBinding.internalAppTenantId,
                                        tenantId = activeBinding.firebaseAuthTenantId,
                                        isOneTap = false,
                                        detail = rawDetail,
                                        exception = e,
                                        isWarningOnly = isUserCancel
                                    )
                                    errorMessage = if (isUserCancel) {
                                        "${classified.message} (Code: ${classified.errorCode})"
                                    } else {
                                        "${classified.title}: ${classified.message} (Code: ${classified.errorCode})"
                                    }
                                    AdminAuthDebugLogger.logStep(
                                        stage = AdminAuthStage.GOOGLE_CREDENTIAL_MANAGER,
                                        status = AdminAuthStepStatus.FAILURE,
                                        summary = "${classified.title}: $rawDetail",
                                        errorCode = classified.errorCode,
                                        details = mapOf(
                                            "exceptionType" to e::class.java.simpleName,
                                            "rawErrorMessage" to rawDetail
                                        ),
                                        context = context
                                    )
                                } catch (e: Exception) {
                                    val classified = com.example.util.FirebaseAuthErrorHandler
                                        .classifyCredentialManagerException(e, activeBinding.appName)
                                    val rawDetail = (e as? androidx.credentials.exceptions.GetCredentialException)
                                        ?.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                                        ?: e.localizedMessage?.takeIf { it.isNotBlank() }
                                        ?: classified.message
                                    com.example.util.FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                        stage = "ADMIN_GOOGLE_CREDENTIAL_MANAGER",
                                        errorCode = classified.errorCode,
                                        appId = activeBinding.internalAppTenantId,
                                        tenantId = activeBinding.firebaseAuthTenantId,
                                        isOneTap = false,
                                        detail = rawDetail,
                                        exception = e
                                    )
                                    errorMessage = "${classified.title}: ${classified.message} (Code: ${classified.errorCode})"
                                    AdminAuthDebugLogger.logStep(
                                        stage = AdminAuthStage.GOOGLE_CREDENTIAL_MANAGER,
                                        status = AdminAuthStepStatus.FAILURE,
                                        summary = "${classified.message} [$rawDetail]",
                                        errorCode = classified.errorCode,
                                        details = mapOf(
                                            "exceptionType" to e::class.java.simpleName,
                                            "rawErrorMessage" to rawDetail
                                        ),
                                        context = context
                                    )
                                } finally {
                                    isGoogleSignInLoading = false
                                    isLoading = false
                                }
                            }
                        },
                        enabled = !isLoading && !isGoogleSignInLoading,
                        border = BorderStroke(1.dp, Color(0xFF7C3AED)),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth().testTag("admin_google_signin_button")
                    ) {
                        if (isGoogleSignInLoading) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 20.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Signing in with Google"
                            )
                        } else {
                            Text(
                                text = "G",
                                color = Color(0xFF4285F4),
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isGoogleSignInLoading) "Connecting to Google..." else "Continue with Google",
                            color = Color(0xFF45216B),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel", color = Color(0xFF062C22))
                    }
                }
            }
        },
        dismissButton = {
            if (isResetPasswordMode) {
                OutlinedButton(
                    onClick = {
                        if (!isLoading) {
                            if (resetEmail.isNotBlank()) {
                                adminEmail = resetEmail.trim()
                            }
                            if (resetSuccessResult != null) {
                                postResetSignInBanner = context.getString(R.string.admin_reset_post_banner)
                            }
                            resetErrorMessage = null
                            isResetPasswordMode = false
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.testTag("admin_reset_back_button")
                ) {
                    Text(stringResource(R.string.admin_reset_back_to_login), color = Color(0xFF062C22))
                }
            }
        }
    )
    }
}

// Define responsive spacing constants
val AdminSpacing = 6.dp

@Composable
fun AdminCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFFFF)),
        border = BorderStroke(1.dp, Color(0xFFD6A64F)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(AdminSpacing),
            content = content
        )
    }
}

/**
 * Main Admin Dashboard Screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    onSwitchToUserPage: () -> Unit,
    onLogout: () -> Unit = {},
    onLogoutToHome: () -> Unit = onLogout,
    onLogoutToLogin: () -> Unit = onLogout,
    onNavigateToSubscription: () -> Unit = {}
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }
    var activeSubTabArg by remember { mutableStateOf<Int?>(null) }
    var activeLegalDocType by remember { mutableStateOf<String?>(null) }
    var activeCategoryId by remember { mutableStateOf(AdminCategoryId.OVERVIEW) }
    var settingsSearchQuery by remember { mutableStateOf("") }
    var unifiedUploadPreselect by remember { mutableStateOf<UnifiedUploadPreselect?>(null) }
    // Department-wise Grouped Admin Navigation Tabs
    val tabs = listOf(
        // Department 0: Overview
        "Dashboard",
        // Department 1: Academic & Learning Content (Unified Content Upload replaces separate MCQ & PDF Upload tabs)
        "Syllabus", "Content Upload", "Current Affairs", "Question Reports", "Home Filters",
        // Department 2: Design & UI
        "Posters", "Wallpapers & Images", "Carousel", "Card Design & Theme", "Header & Navigation", "Menu",
        // Department 3: Users & Payments
        "Users", "Subscriptions", "Payment Gateways",
        // Department 4: Apps, Infrastructure & Support (tab indices preserved for AdminSessionManager & unsaved-changes tracking)
        "App Management", "Tenant Generator", "Authentication Settings", "Notifications", "Live Dashboard", "Support", "CDN Configuration",
        // Department 5: Unified Multilingual Exam Studio
        "Multilingual Studio",
        // Department 4 (Admin Only): Centralized Configuration & Keys Vault
        "Config & Keys",
        // Department 4 (Admin Only): Voice Learning Management & Analytics
        "Voice Learning",
        // Department 4 (Admin Only): Centralized Firebase Multi-Project & App Mapping Management
        "Firebase Projects",
        // Department 4 (Admin Only): Centralized Multi-Tenant App Icon Management (264 apps across 9 projects)
        "App Icons",
        // 27: Subjects, Units & Topics Content Design Studio
        "Content Design Studio",
        // 28: Independent Multi-Format Content Visibility Settings
        "Content Visibility",
        // 29: Verified app-scoped Google Play Billing configuration
        "Google Play Billing"
    )

    val tabIcons = listOf(
        Icons.Default.Dashboard,         // 0: Dashboard
        Icons.Default.MenuBook,          // 1: Syllabus
        Icons.Default.CloudUpload,       // 2: Content Upload (Unified JSON & PDF)
        Icons.Default.Newspaper,         // 3: Current Affairs
        Icons.Default.Assessment,        // 4: Question Reports
        Icons.Default.FilterList,        // 5: Home Filters
        Icons.Default.Image,             // 6: Posters
        Icons.Default.PhotoLibrary,      // 7: Wallpapers & Images
        Icons.Default.ViewCarousel,      // 8: Carousel
        Icons.Default.Palette,           // 9: Theme & Appearance
        Icons.Default.Navigation,        // 10: Header & Navigation
        Icons.Default.Menu,              // 11: Menu
        Icons.Default.People,            // 12: Users
        Icons.Default.CardMembership,    // 13: Subscriptions
        Icons.Default.AccountBalanceWallet, // 14: Payment Gateways
        Icons.Default.Apps,              // 15: App Management
        Icons.Default.Build,             // 16: Tenant Generator
        Icons.Default.Security,          // 17: Authentication Settings (Google One Tap)
        Icons.Default.Notifications,     // 18: Notifications
        Icons.Default.Sensors,           // 19: Live
        Icons.Default.Help,              // 20: Support
        Icons.Default.CloudQueue,        // 21: CDN Configuration
        Icons.Default.Translate,         // 22: Unified Multilingual Studio
        Icons.Default.VpnKey,            // 23: Centralized Config & Keys
        Icons.Default.GraphicEq,         // 24: Voice Learning Management
        Icons.Default.SettingsApplications, // 25: Firebase Multi-Project Management
        Icons.Default.AppShortcut,         // 26: App Icon Management
        Icons.Default.AutoAwesome,         // 27: Content Design Studio
        Icons.Default.Visibility,           // 28: Content Visibility Settings
        Icons.Default.Shop                  // 29: Google Play Billing
    )

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showCloudReauthDialog by remember { mutableStateOf(false) }
    var showSearchAppDialog by remember { mutableStateOf(false) }
    var showAnimationStudioDialog by remember { mutableStateOf(false) }
    var cloudAuthCheckRevision by remember { mutableIntStateOf(0) }
    var sessionExpiredNotice by remember { mutableStateOf<String?>(null) }
    var activeCloudClaimVerified by remember { mutableStateOf(AdminSessionManager.isFirebaseAdminVerified(context)) }
    var activeCloudTenantMatch by remember { mutableStateOf(AdminSessionManager.isFirebaseAdminVerified(context)) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (!AdminSessionManager.isAdminLoggedIn(context)) {
                    sessionExpiredNotice = "Your Admin session has expired. Please sign in again."
                    activeCloudClaimVerified = false
                    activeCloudTenantMatch = false
                    showCloudReauthDialog = true
                } else {
                    cloudAuthCheckRevision++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val dashboardScope = rememberCoroutineScope()
    val verifiedAdminUid = AdminSessionManager.getVerifiedFirebaseUid(context)
    val sessionScopeAppId = AdminSessionManager.getSessionAppId(context)
        .ifBlank { SampleData.currentActiveAppId.value }

    // Real-time Firestore Admin Auth State listener: immediately enforces remote revocation/sign-out
    LaunchedEffect(verifiedAdminUid, sessionScopeAppId, cloudAuthCheckRevision) {
        if (verifiedAdminUid.isBlank() || !AdminSessionManager.isAdminLoggedIn(context)) {
            return@LaunchedEffect
        }
        AdminAuthStateRepository.observeAdminAuthSession(
            appId = sessionScopeAppId,
            uid = verifiedAdminUid
        ).collect { result ->
            result.onSuccess { record ->
                if (record != null) {
                    when (val eval = AdminAuthStateRepository.evaluateRemoteSessionRecord(
                        record = record,
                        expectedUid = verifiedAdminUid,
                        expectedAppId = sessionScopeAppId
                    )) {
                        is FirestoreAuthStateResult.Revoked -> {
                            AdminFirebaseAuthManager.invalidateVerifiedSessionCache("remote revocation: ${eval.status}")
                            AdminSessionManager.setAdminLoggedIn(context, false)
                            sessionExpiredNotice = eval.reason
                            activeCloudClaimVerified = false
                            activeCloudTenantMatch = false
                            showCloudReauthDialog = true
                        }
                        is FirestoreAuthStateResult.Expired -> {
                            AdminFirebaseAuthManager.invalidateVerifiedSessionCache("remote session expired")
                            AdminSessionManager.setAdminLoggedIn(context, false)
                            sessionExpiredNotice = eval.reason
                            activeCloudClaimVerified = false
                            activeCloudTenantMatch = false
                            showCloudReauthDialog = true
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    LaunchedEffect(verifiedAdminUid, sessionScopeAppId, cloudAuthCheckRevision) {
        if (!AdminSessionManager.isAdminLoggedIn(context)) {
            sessionExpiredNotice = "Your Admin session has expired. Please sign in again."
            activeCloudClaimVerified = false
            activeCloudTenantMatch = false
            showCloudReauthDialog = true
            return@LaunchedEffect
        }
        val result = AdminFirebaseAuthManager.restoreAndValidatePersistedAdminSession(
            context = context,
            appId = sessionScopeAppId,
            forceRefresh = cloudAuthCheckRevision > 0
        )
        when (result) {
            is AdminAuthVerificationResult.Authorized -> {
                sessionExpiredNotice = null
                activeCloudClaimVerified = true
                activeCloudTenantMatch = true
            }
            is AdminAuthVerificationResult.UnauthorizedAccount -> {
                AdminFirebaseAuthManager.invalidateVerifiedSessionCache("unauthorized account")
                AdminSessionManager.setAdminLoggedIn(context, false)
                sessionExpiredNotice = result.reason
                activeCloudClaimVerified = false
                activeCloudTenantMatch = false
                showCloudReauthDialog = true
            }
            is AdminAuthVerificationResult.SessionExpired -> {
                sessionExpiredNotice = result.reason
                activeCloudClaimVerified = false
                activeCloudTenantMatch = false
                showCloudReauthDialog = true
            }
            is AdminAuthVerificationResult.Unauthenticated -> {
                sessionExpiredNotice = result.reason
                activeCloudClaimVerified = false
                activeCloudTenantMatch = false
                showCloudReauthDialog = true
            }
            is AdminAuthVerificationResult.TenantMismatch -> {
                sessionExpiredNotice = "Account does not belong to tenant '${result.expectedTenantId}'."
                activeCloudClaimVerified = false
                activeCloudTenantMatch = false
                showCloudReauthDialog = true
            }
            is AdminAuthVerificationResult.ProjectMismatch -> {
                sessionExpiredNotice = result.reason
                activeCloudClaimVerified = false
                activeCloudTenantMatch = false
                showCloudReauthDialog = true
            }
            is AdminAuthVerificationResult.ConnectivityError -> {
                // Preserve verified Admin session on temporary network failures; never force logout
                sessionExpiredNotice = "${result.message} (Session preserved offline — retrying when online)"
            }
            is AdminAuthVerificationResult.Error -> {
                sessionExpiredNotice = result.message
            }
        }
    }
    val isSingleAdminAuthorized = AdminSessionManager.isSingleAdminSession(context) &&
        (!AdminSessionManager.isFirebaseAdminVerified(context) || activeCloudClaimVerified)
    val isCloudSyncing by com.example.util.FirebaseSyncManager.isSyncingState
    val lastCloudSyncStatus by com.example.util.FirebaseSyncManager.lastSyncStatusState

    val tabHistory = remember { mutableStateListOf<Pair<Int, Int?>>() }
    var lastRecordedEntry by remember { mutableStateOf(activeTab to activeSubTabArg) }
    var isPoppingTab by remember { mutableStateOf(false) }
    var pendingTabChange by remember { mutableStateOf<Int?>(null) }
    var pendingSubTabArg by remember { mutableStateOf<Int?>(null) }
    var pendingCategoryId by remember { mutableStateOf<AdminCategoryId?>(null) }
    var pendingBackNavigation by remember { mutableStateOf(false) }

    fun requestTabChange(
        targetTab: Int,
        isBackNavigation: Boolean = false,
        subTabArg: Int? = null,
        categoryId: AdminCategoryId? = null,
        legalDocType: String? = null
    ) {
        if (!AdminSessionManager.canAccessAdminTab(context, targetTab)) {
            Toast.makeText(
                context,
                "Authorized Administrator permission is required to access ${tabs.getOrElse(targetTab) { "this module" }}.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val resolvedCategory = categoryId ?: AdminSettingsRegistry.categoryForTab(targetTab, subTabArg).id
        if (targetTab != activeTab) {
            val hasUnsavedChanges = com.example.util.AdminUnsavedChangesRegistry.isDirty(activeTab)
            if (hasUnsavedChanges) {
                pendingTabChange = targetTab
                pendingSubTabArg = subTabArg
                pendingCategoryId = resolvedCategory
                pendingBackNavigation = isBackNavigation
            } else {
                if (isBackNavigation) {
                    isPoppingTab = true
                    if (tabHistory.lastOrNull()?.first == targetTab) {
                        tabHistory.removeAt(tabHistory.lastIndex)
                    }
                }
                activeTab = targetTab
                activeSubTabArg = subTabArg
                activeLegalDocType = legalDocType
                activeCategoryId = resolvedCategory
            }
        } else if (subTabArg != activeSubTabArg || resolvedCategory != activeCategoryId || legalDocType != activeLegalDocType) {
            activeSubTabArg = subTabArg
            activeLegalDocType = legalDocType
            activeCategoryId = resolvedCategory
        }
    }

    val openDestination: (AdminNavDestination) -> Unit = { dest ->
        if (dest.opensAnimationStudio) {
            showAnimationStudioDialog = true
        } else {
            requestTabChange(
                targetTab = dest.tabIndex,
                subTabArg = dest.subTabArg,
                categoryId = dest.categoryId,
                legalDocType = dest.legalDocType
            )
        }
    }

    val requestExitToUserView: () -> Unit = {
        if (com.example.util.AdminUnsavedChangesRegistry.isDirty(activeTab)) {
            pendingTabChange = -1
            pendingBackNavigation = false
        } else {
            onSwitchToUserPage()
        }
    }

    LaunchedEffect(activeTab, activeSubTabArg) {
        val currentEntry = activeTab to activeSubTabArg
        if (isPoppingTab) {
            isPoppingTab = false
            lastRecordedEntry = currentEntry
        } else if (currentEntry != lastRecordedEntry) {
            if (currentEntry.first != lastRecordedEntry.first) {
                tabHistory.removeAll { it.first == activeTab }
                if (tabHistory.lastOrNull()?.first != lastRecordedEntry.first) {
                    tabHistory.add(lastRecordedEntry)
                }
            }
            lastRecordedEntry = currentEntry
        }
    }

    val handleAdminBack: () -> Unit = {
        if (tabHistory.isNotEmpty()) {
            val prev = tabHistory.last()
            requestTabChange(prev.first, isBackNavigation = true, subTabArg = prev.second)
        } else if (activeTab != 0) {
            requestTabChange(0)
        } else if (com.example.util.AdminUnsavedChangesRegistry.isDirty(activeTab)) {
            pendingTabChange = -1
            pendingBackNavigation = true
        } else {
            onSwitchToUserPage()
        }
    }

    BackHandler {
        handleAdminBack()
    }

    com.example.ui.components.AdminLightTheme {
    pendingTabChange?.let { destination ->
        AlertDialog(
            onDismissRequest = {
                pendingTabChange = null
                pendingBackNavigation = false
            },
            title = { Text("Discard Unsaved Changes") },
            text = {
                Text("Any unsaved edits on this tab will be discarded if you leave.")
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.testTag("unsaved_tab_leave_confirm"),
                    onClick = {
                        com.example.util.AdminUnsavedChangesRegistry.clearDirty(activeTab)
                        if (destination == -1) {
                            pendingTabChange = null
                            pendingBackNavigation = false
                            onSwitchToUserPage()
                        } else {
                            if (pendingBackNavigation) {
                                isPoppingTab = true
                                if (tabHistory.lastOrNull()?.first == destination) {
                                    tabHistory.removeAt(tabHistory.lastIndex)
                                }
                            }
                            activeTab = destination
                            activeSubTabArg = pendingSubTabArg
                            activeCategoryId = pendingCategoryId ?: AdminSettingsRegistry.categoryForTab(destination, pendingSubTabArg).id
                            pendingTabChange = null
                            pendingSubTabArg = null
                            pendingCategoryId = null
                            pendingBackNavigation = false
                        }
                    }
                ) {
                    Text("Leave Tab")
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.testTag("unsaved_tab_stay"),
                    onClick = {
                        pendingTabChange = null
                        pendingBackNavigation = false
                    }
                ) {
                    Text("Stay Here")
                }
            }
        )
    }

    // Search and Switch Exam App Dialog (Single Admin multi-app switching)
    if (showSearchAppDialog && isSingleAdminAuthorized) {
        AdminAppSearchDialog(
            onDismiss = { showSearchAppDialog = false },
            onAppSelected = { selectedApp ->
                val targetBinding = TenantAuthManager.resolveBindingForAppModel(selectedApp)
                if (!AdminSessionManager.canSwitchToApp(context, selectedApp.id, targetBinding.firebaseAuthTenantId)) {
                    Toast.makeText(context, "Not authorized to switch to ${selectedApp.name}.", Toast.LENGTH_SHORT).show()
                    return@AdminAppSearchDialog
                }
                SampleData.setActiveApp(selectedApp.id, preserveAdminSession = true)
                showSearchAppDialog = false
                cloudAuthCheckRevision++
                Toast.makeText(context, "Switched to ${selectedApp.name}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAnimationStudioDialog) {
        AdminAnimationStudioDialog(
            onDismiss = { showAnimationStudioDialog = false }
        )
    }

    Scaffold(
        topBar = {
            val adminTheme = com.example.ui.components.PremiumHeaderThemes.AdminDashboard
            com.example.ui.components.PremiumPastelHeaderSurface(
                theme = adminTheme,
                modifier = Modifier.testTag("admin_dashboard_top_bar")
            ) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    navigationIcon = {
                        IconButton(onClick = handleAdminBack, modifier = Modifier.size(48.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = adminTheme.buttonBgColor,
                                border = BorderStroke(1.dp, adminTheme.buttonBorderColor),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = adminTheme.inkColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                if (isSingleAdminAuthorized) {
                                    showSearchAppDialog = true
                                } else {
                                    Toast.makeText(context, "Multi-app switching requires Single Admin permission.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF065F46), Color(0xFF059669))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                val activeApp = SampleData.getActiveApp()
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = activeApp.name,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adminTheme.inkColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isSingleAdminAuthorized) {
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Switch App", tint = adminTheme.accentColor, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(
                                    text = if (isSingleAdminAuthorized) "Admin Portal" else "Reviewer Portal (Read-Only)",
                                    fontSize = 10.5.sp,
                                    color = adminTheme.subtitleColor,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        // Manual Cloud Sync Fallback Button
                        IconButton(
                            onClick = {
                                if (!isCloudSyncing) {
                                    com.example.util.FirebaseSyncManager.triggerManualAdminSync(
                                        appId = SampleData.currentActiveAppId.value
                                    ) { _, msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) {
                            if (isCloudSyncing) {
                                com.example.ui.components.PremiumRainbowLoader(
                                    size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                    customDiameter = 18.dp,
                                    showHaloBackdrop = false,
                                    contentDesc = "Syncing to cloud"
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = "Manual Cloud Sync ($lastCloudSyncStatus)",
                                    tint = adminTheme.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Compact Quick Search Button (Authorized Single Admin only)
                        if (isSingleAdminAuthorized) {
                            IconButton(onClick = { showSearchAppDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search Apps",
                                    tint = adminTheme.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Compact Switch to User View Chip Button
                        IconButton(onClick = requestExitToUserView) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = "User View",
                                tint = adminTheme.accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Compact Logout Button
                        IconButton(onClick = { showLogoutDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Logout,
                                contentDescription = "Logout",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        },
        containerColor = Color(0xFFFFF9F0)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val activeApp = SampleData.getActiveApp()

            // Consolidated Feature-Wise Admin Navigation Categories (single source of truth via AdminSettingsRegistry)
            val categoryGroups = remember { AdminSettingsRegistry.categories }
            val activeCategoryGroup = remember(activeCategoryId, activeTab, activeSubTabArg) {
                categoryGroups.firstOrNull { it.id == activeCategoryId }
                    ?: AdminSettingsRegistry.categoryForTab(activeTab, activeSubTabArg)
            }
            val searchResults = remember(settingsSearchQuery) {
                AdminSettingsRegistry.search(settingsSearchQuery)
            }

            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFAF6EE))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("admin_category_nav_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(categoryGroups, key = { it.id.name }) { cat ->
                    val isSelectedGroup = cat.id == activeCategoryGroup.id
                    val countLabel = if (cat.id == AdminCategoryId.OVERVIEW) "Home" else "${cat.destinations.size}"
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (isSelectedGroup) cat.activeBg else Color(0xFFF4EDE0),
                        border = BorderStroke(
                            if (isSelectedGroup) 1.5.dp else 1.dp,
                            if (isSelectedGroup) cat.activeBorder else Color(0xFFE0D1B8)
                        ),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("admin_cat_pill_${cat.id.name.lowercase()}")
                            .clickable {
                                if (!isSelectedGroup && cat.destinations.isNotEmpty()) {
                                    openDestination(cat.destinations.first())
                                }
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                tint = if (isSelectedGroup) cat.activeBorder else Color(0xFF6B543E),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = cat.shortTitle,
                                fontSize = 11.sp,
                                fontWeight = if (isSelectedGroup) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isSelectedGroup) cat.activeText else Color(0xFF3F2E1A),
                                maxLines = 1,
                                softWrap = false
                            )
                            Surface(
                                color = if (isSelectedGroup) cat.activeBorder else Color(0xFFE5D7C1),
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text(
                                    text = countLabel,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelectedGroup) Color.White else Color(0xFF5C3A16),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Global Admin Settings Search Bar (instant jump to any consolidated feature or deep setting)
            AdminGlobalSettingsSearchBar(
                query = settingsSearchQuery,
                onQueryChange = { settingsSearchQuery = it },
                results = searchResults,
                isSingleAdminAuthorized = isSingleAdminAuthorized,
                onSelectResult = { hit ->
                    settingsSearchQuery = ""
                    if (hit.opensAnimationStudio) {
                        showAnimationStudioDialog = true
                    } else {
                        val targetCategory = AdminSettingsRegistry.categoryForTab(hit.tabIndex, hit.subTabArg).id
                        requestTabChange(
                            targetTab = hit.tabIndex,
                            subTabArg = hit.subTabArg,
                            categoryId = targetCategory
                        )
                    }
                }
            )

            // Compact Admin Profile & Status Header Bar
            val isReviewer = AdminSessionManager.isReviewerSession(context)
            val isCloudAuthorized = !isReviewer && activeCloudClaimVerified && activeCloudTenantMatch
            val roleBadgeBg = when {
                isReviewer -> Color(0xFFFEF3C7)
                isCloudAuthorized -> Color(0xFFDCFCE7)
                else -> Color(0xFFFEE2E2)
            }
            val roleDotColor = when {
                isReviewer -> Color(0xFFD97706)
                isCloudAuthorized -> Color(0xFF16A34A)
                else -> Color(0xFFDC2626)
            }
            val roleTextColor = when {
                isReviewer -> Color(0xFFB45309)
                isCloudAuthorized -> Color(0xFF15803D)
                else -> Color(0xFFB91C1C)
            }
            val roleLabel = when {
                isReviewer -> "Reviewer (Read-Only)"
                isCloudAuthorized -> "Admin · Verified"
                else -> "Verify Auth"
            }
            Surface(
                color = Color(0xFFF3EAD9),
                border = BorderStroke(1.dp, Color(0xFFE0D1B8)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (isReviewer) Color(0xFFD97706) else Color(0xFF0F766E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isReviewer) "GR" else "AD",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AdminSessionManager.getAdminName(context),
                            color = Color(0xFF1F2937),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "(${AdminSessionManager.getAdminEmail(context)})",
                            color = Color(0xFF6B543E),
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    Surface(
                        color = roleBadgeBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .testTag("admin_cloud_auth_badge")
                            .clickable(enabled = !isReviewer) {
                                showCloudReauthDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(roleDotColor)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = roleLabel,
                                color = roleTextColor,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            if (showCloudReauthDialog) {
                AdminLoginDialog(
                    onDismiss = { showCloudReauthDialog = false },
                    onLoginSuccess = {
                        showCloudReauthDialog = false
                        sessionExpiredNotice = null
                        cloudAuthCheckRevision++
                    }
                )
            }

            // Category-Scoped Sub-Section Strip (one authoritative screen & sub-tab per feature)
            if (activeCategoryGroup.destinations.size > 1) {
                Surface(
                    color = activeCategoryGroup.activeBg.copy(alpha = 0.72f),
                    border = BorderStroke(0.8.dp, activeCategoryGroup.activeBorder.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(activeCategoryGroup.destinations, key = { it.id }) { dest ->
                            val isSelected = !dest.opensAnimationStudio &&
                                activeTab == dest.tabIndex &&
                                (dest.subTabArg == null || activeSubTabArg == dest.subTabArg ||
                                    (activeSubTabArg == null && dest == activeCategoryGroup.destinations.firstOrNull { it.tabIndex == dest.tabIndex })) &&
                                (if (dest.legalDocType != null) activeLegalDocType == dest.legalDocType
                                 else (dest.id != "legal_docs" || activeLegalDocType == null))
                            val locked = dest.requiresSuperAdmin && !isSingleAdminAuthorized
                            Surface(
                                onClick = { openDestination(dest) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) activeCategoryGroup.activeBorder else Color(0xFFFFFBF4),
                                border = BorderStroke(
                                    if (isSelected) 1.5.dp else 1.dp,
                                    if (isSelected) activeCategoryGroup.activeBorder else Color(0xFFDFCEB4)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .testTag("admin_tab_${dest.tabIndex}${dest.subTabArg?.let { "_sub_$it" }.orEmpty()}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else activeCategoryGroup.activeBorder,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = dest.label,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        color = if (isSelected) Color.White else Color(0xFF1F2937),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (locked) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Super Admin only",
                                            tint = if (isSelected) Color(0xFFFDE68A) else Color(0xFFB45309),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Keep only the selected module composed; inactive admin modules can hold large lists and listeners.
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val activeTabPermitted = AdminSessionManager.canAccessAdminTab(context, activeTab)
                if (sessionExpiredNotice != null || !AdminSessionManager.isAdminLoggedIn(context)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp)
                            .testTag("admin_session_expired_guard"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockClock,
                            contentDescription = "Session Expired",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Admin Session Expired",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = sessionExpiredNotice ?: "Please sign in with an authorized Firebase Admin account to continue.",
                            fontSize = 13.sp,
                            color = Color(0xFF475569),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showCloudReauthDialog = true },
                                modifier = Modifier.testTag("admin_reauth_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                            ) {
                                Text("Sign In Again", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = onLogoutToLogin) {
                                Text("Return to Login")
                            }
                        }
                    }
                } else if (!activeTabPermitted) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .testTag("admin_permission_denied_guard"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Administrator Required",
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Administrator Permission Required",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Read-only Reviewer sessions cannot modify '${tabs.getOrElse(activeTab) { "" }}'. Sign in with the authorized Single Admin account.",
                            fontSize = 13.sp,
                            color = Color(0xFF475569),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                activeTab = 0
                                activeSubTabArg = null
                                activeCategoryId = AdminCategoryId.OVERVIEW
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857))
                        ) {
                            Text("Back to Overview", fontWeight = FontWeight.Bold)
                        }
                    }
                } else key(activeTab, activeSubTabArg) {
                    when (activeTab) {
                        0 -> AdminDashboardTab(
                            onSwitchToUser = requestExitToUserView,
                            onLogoutClick = { showLogoutDialog = true },
                            onGoToPosters = { requestTabChange(6) },
                            onGoToSyllabus = { requestTabChange(1) },
                            onGoToWallpapers = { requestTabChange(7) },
                            onGoToAnimations = { showAnimationStudioDialog = true },
                            onGoToNotifications = { requestTabChange(18) },
                            onGoToAuthSettings = { requestTabChange(17) },
                            onGoToCdnSettings = { requestTabChange(21) },
                            onGoToCardDesign = { requestTabChange(9) },
                            onOpenTab = { tabIdx -> requestTabChange(tabIdx) },
                            onOpenDestination = openDestination,
                            isSingleAdminAuthorized = isSingleAdminAuthorized
                        )
                        1 -> AdminSyllabusTab(
                            onOpenUnifiedContentUpload = { appId, subjId, uId, tId, level ->
                                unifiedUploadPreselect = UnifiedUploadPreselect(
                                    appId = appId,
                                    subjectId = subjId,
                                    unitId = uId,
                                    topicId = tId,
                                    level = level,
                                    requestToken = System.currentTimeMillis()
                                )
                                requestTabChange(2, subTabArg = 0, categoryId = AdminCategoryId.CONTENT_MGMT)
                            }
                        )
                        2 -> UnifiedContentUploadTab(
                            preselect = unifiedUploadPreselect,
                            initialSectionMode = activeSubTabArg ?: 0
                        )
                        3 -> AdminCurrentAffairsTab()
                        4 -> AdminQuestionReportsTab()
                        5 -> AdminFilterVisibilityTab()
                        6 -> AdminPosterManagement(
                            onNavigateToSubscription = onNavigateToSubscription,
                            onSwitchToUserHome = onSwitchToUserPage
                        )
                        7 -> AdminWallpaperManagementTab()
                        8 -> AdminCulturalCarouselTab()
                        9 -> AdminThemeAndAppearanceTab()
                        10 -> AdminHeaderAndNavigationTab(
                            initialStudioTab = activeSubTabArg ?: 0
                        )
                        11 -> AdminLeftMenuManagerTab()
                        12 -> AdminUsersTab()
                        13 -> AdminSubscriptionTab()
                        14 -> AdminPaymentGatewayManagementTab()
                        15 -> AdminAppsManagementTab(
                            onNavigateToTenantGenerator = { requestTabChange(16) }
                        )
                        16 -> AdminTenantGeneratorTab()
                        17 -> AdminAuthenticationSettingsTab()
                        18 -> AdminNotificationsTab()
                        19 -> AdminLiveDashboardTab()
                        20 -> AdminLegalSupportTab(
                            initialSubTab = activeSubTabArg ?: 1,
                            initialLegalDocType = activeLegalDocType
                        )
                        21 -> AdminCdnSettingsTab()
                        22 -> AdminMultilingualStudioTab()
                        23 -> AdminCentralizedConfigTab()
                        24 -> AdminVoiceStudioTab(
                            onBack = { requestTabChange(0) },
                            onNavigateToSubscription = onNavigateToSubscription
                        )
                        25 -> AdminFirebaseProjectManagerTab()
                        26 -> AdminAppIconManagementTab()
                        27 -> AdminContentDesignStudioTab()
                        28 -> AdminContentVisibilityTab()
                        29 -> AdminGooglePlayBillingTab()
                        else -> AdminDashboardTab(
                            onSwitchToUser = onSwitchToUserPage,
                            onLogoutClick = { showLogoutDialog = true },
                            onGoToPosters = { requestTabChange(6) },
                            onGoToSyllabus = { requestTabChange(1) },
                            onGoToWallpapers = { requestTabChange(7) },
                            onGoToAnimations = { showAnimationStudioDialog = true },
                            onGoToNotifications = { requestTabChange(18) },
                            onGoToAuthSettings = { requestTabChange(17) },
                            onGoToCdnSettings = { requestTabChange(21) },
                            onGoToCardDesign = { requestTabChange(9) },
                            onOpenTab = { tabIdx -> requestTabChange(tabIdx) },
                            onOpenDestination = openDestination,
                            isSingleAdminAuthorized = isSingleAdminAuthorized
                        )
                    }
                }
                val imageUploadStatus by ImageStorageManager.uploadStatusState
                imageUploadStatus?.let { status ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(10.dp)
                            .fillMaxWidth(0.96f),
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            status.isError -> Color(0xFFFFECEF)
                            status.isComplete -> Color(0xFFECFDF5)
                            else -> Color.White
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                status.isError -> Color(0xFFFDA4AF)
                                status.isComplete -> Color(0xFF86EFAC)
                                else -> Color(0xFFBFDBFE)
                            }
                        ),
                        shadowElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = status.message,
                                color = when {
                                    status.isError -> Color(0xFF9F1239)
                                    status.isComplete -> Color(0xFF047857)
                                    else -> Color(0xFF1D4ED8)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!status.isError) {
                                LinearProgressIndicator(
                                    progress = { status.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Logout Confirmation Dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFEE2E2)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Logout,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(24.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Logout of Admin Session?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "This will end your administrative session and clear the persistent login token.",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = "Admin: ${AdminSessionManager.getAdminEmail(context)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1E293B),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "Where would you like to be redirected?",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF334155),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            showLogoutDialog = false
                            dashboardScope.launch {
                                AdminFirebaseAuthManager.signOutAdminSession(context, reason = "Admin logout to Home")
                                Toast.makeText(context, "Admin Logged Out. Redirecting to Home Screen...", Toast.LENGTH_SHORT).show()
                                onLogoutToHome()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Logout & Return to Home Screen", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            showLogoutDialog = false
                            dashboardScope.launch {
                                AdminFirebaseAuthManager.signOutAdminSession(context, reason = "Admin logout to Primary Login")
                                Toast.makeText(context, "Admin Logged Out. Opening Login Screen...", Toast.LENGTH_SHORT).show()
                                onLogoutToLogin()
                            }
                        },
                        border = BorderStroke(1.dp, Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Login, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Logout & Return to Primary Login", color = Color(0xFF2563EB), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogoutDialog = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel", color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
    }
}

/**
 * Tab 1: Admin Dashboard & Metrics
 */
private data class AdminDashboardMetrics(
    val subjects: Int = 0,
    val units: Int = 0,
    val topics: Int = 0,
    val questions: Int = 0,
    val sets: Int = 0,
    val subjectsWithImages: Int = 0,
    val unitsWithImages: Int = 0,
    val topicsWithImages: Int = 0,
    val imageCards: Int = 0
)

@Composable
private fun AdminDashboardTab(
    onSwitchToUser: () -> Unit,
    onLogoutClick: () -> Unit,
    onGoToPosters: () -> Unit,
    onGoToSyllabus: () -> Unit,
    onGoToWallpapers: () -> Unit,
    onGoToAnimations: () -> Unit = {},
    onGoToNotifications: () -> Unit = {},
    onGoToAuthSettings: () -> Unit = {},
    onGoToCdnSettings: () -> Unit = {},
    onGoToCardDesign: () -> Unit = {},
    onOpenTab: (Int) -> Unit = {},
    onOpenDestination: (AdminNavDestination) -> Unit = {},
    isSingleAdminAuthorized: Boolean = true
) {
    val context = LocalContext.current
    val activeAppId = SampleData.currentActiveAppId.value
    val subjectsSize = SampleData.subjectsState.size
    val subjectRevision = SampleData.subjectUpdateRevision.intValue
    val cardImagesRevision = SampleData.cardImagesUpdateRevision.intValue
    val uploadedMediaCount = SampleData.uploadedMediaCountState.intValue
    val activeQuestionSig = SampleData.activeQuestionSignature()
    val monthlyCaSize = SampleData.monthlyCurrentAffairsState.size
    val caItemsSize = SampleData.currentAffairsState.size

    val dashboardMetrics by produceState(
        initialValue = AdminDashboardMetrics(),
        key1 = activeAppId to cardImagesRevision,
        key2 = Triple(subjectsSize, subjectRevision, uploadedMediaCount),
        key3 = Triple(activeQuestionSig, monthlyCaSize, caItemsSize)
    ) {
        val subjectsSnapshot = SampleData.subjectsState.toList()
        val questionsSnapshot = SampleData.questionsState.toList()
        val monthlyCaSnapshot = SampleData.monthlyCurrentAffairsState.toList()
        val caItemsSnapshot = SampleData.currentAffairsState.toList()
        value = withContext(Dispatchers.Default) {
            val calculated = SampleData.calculateContentDashboardMetrics(
                subjects = subjectsSnapshot,
                questions = questionsSnapshot,
                monthlyCurrentAffairs = monthlyCaSnapshot,
                currentAffairsItems = caItemsSnapshot,
                appId = activeAppId
            )
            AdminDashboardMetrics(
                subjects = calculated.totalSubjects,
                units = calculated.totalUnits,
                topics = calculated.totalTopics,
                questions = calculated.totalMcqs,
                sets = calculated.totalSets,
                subjectsWithImages = calculated.subjectsWithImages,
                unitsWithImages = calculated.unitsWithImages,
                topicsWithImages = calculated.topicsWithImages,
                imageCards = calculated.totalImageCards
            )
        }
    }
    val totalSubjects = dashboardMetrics.subjects
    val totalUnits = dashboardMetrics.units
    val totalTopics = dashboardMetrics.topics
    val totalQuestions = dashboardMetrics.questions
    val totalSets = dashboardMetrics.sets
    val subjectsWithImages = dashboardMetrics.subjectsWithImages
    val topicsWithImages = dashboardMetrics.topicsWithImages
    val totalImageCards = dashboardMetrics.imageCards + dashboardMetrics.subjectsWithImages + dashboardMetrics.unitsWithImages + dashboardMetrics.topicsWithImages

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF6EE)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Top Action & System Status Strip (No Dark Banners, No Duplicate Lists)
        item {
            val oneTapConfig by com.example.util.GoogleOneTapAuthManager.configFlow.collectAsStateWithLifecycle()
            val cdnConfig by com.example.util.CdnConfigManager.configFlow.collectAsStateWithLifecycle()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Student View Switcher Card (Soft Teal)
                    Surface(
                        onClick = onSwitchToUser,
                        color = Color(0xFFE4F4F0),
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.2.dp, Color(0xFFADD9CE)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0F766E)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Student View",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF064E3B),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Switch to User App",
                                    fontSize = 10.sp,
                                    color = Color(0xFF0F766E),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Motion & Animation Studio Card (Pastel Lavender — replaces dark navy banner)
                    Surface(
                        onClick = onGoToAnimations,
                        color = Color(0xFFF2EEFC),
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.2.dp, Color(0xFFD5C8F2)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF6D28D9)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.AutoAwesomeMotion, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Motion Studio",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF4C1D95),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "12 Presets • Sandbox",
                                    fontSize = 10.sp,
                                    color = Color(0xFF6D28D9),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Live Infrastructure Health Strip (Auth & CDN)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onGoToAuthSettings,
                        color = if (oneTapConfig.isGloballyEnabled) Color(0xFFEBF5EA) else Color(0xFFFDECF0),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.1.dp,
                            if (oneTapConfig.isGloballyEnabled) Color(0xFFBBDDB8) else Color(0xFFF2BFD0)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.Fingerprint,
                                    contentDescription = null,
                                    tint = if (oneTapConfig.isGloballyEnabled) Color(0xFF166534) else Color(0xFFBE185D),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "One Tap Auth",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1F2937),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (oneTapConfig.isGloballyEnabled) Color(0xFF166534) else Color(0xFFBE185D)
                            ) {
                                Text(
                                    text = if (oneTapConfig.isGloballyEnabled) "ON" else "OFF",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onGoToCdnSettings,
                        color = Color(0xFFFFEFE2),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.1.dp, Color(0xFFF3C69F)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_cdn_config_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.CloudQueue,
                                    contentDescription = null,
                                    tint = Color(0xFFC25E1A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "CDN Engine",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1F2937),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFC25E1A)
                            ) {
                                Text(
                                    text = "v${cdnConfig.configVersion}",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Platform Metrics Grid (Pastel-Tinted Cards)
        item {
            Text(
                text = "Live Platform Metrics",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1F2937)
            )
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isExpanded = maxWidth >= 600.dp
                val usersSize = SampleData.adminUsersState.size
                val (totalUsersCount, activeUsersCount, premiumUsersCount) = remember(usersSize) {
                    val snapshot = SampleData.adminUsersState.toList()
                    Triple(
                        snapshot.size,
                        snapshot.count { it.status == com.example.model.UserAccountStatus.ACTIVE },
                        snapshot.count { it.isPremium }
                    )
                }

                if (isExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard("Total Users", "$totalUsersCount", "Registered", Icons.Default.People, Color(0xFF0F766E), Modifier.weight(1f), Color(0xFFE4F4F0), Color(0xFFADD9CE)) { onOpenTab(12) }
                            MetricCard("Active Users", "$activeUsersCount", "Online Recently", Icons.Default.Group, Color(0xFF166534), Modifier.weight(1f), Color(0xFFEBF5EA), Color(0xFFBBDDB8)) { onOpenTab(12) }
                            MetricCard("Premium", "$premiumUsersCount", "Subscriptions", Icons.Default.Star, Color(0xFFC25E1A), Modifier.weight(1f), Color(0xFFFFEFE2), Color(0xFFF3C69F)) { onOpenTab(13) }
                            MetricCard("Subject Cards", "$totalSubjects", "$subjectsWithImages with Image", Icons.Default.MenuBook, com.example.ui.theme.EntityColorScheme.Subjects.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Subjects.softBg, com.example.ui.theme.EntityColorScheme.Subjects.border, onClick = onGoToSyllabus)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard("Units", "$totalUnits", "${dashboardMetrics.unitsWithImages} with Image", Icons.Default.LibraryBooks, com.example.ui.theme.EntityColorScheme.Units.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Units.softBg, com.example.ui.theme.EntityColorScheme.Units.border, onClick = onGoToSyllabus)
                            MetricCard("Topic Cards", "$totalTopics", "$topicsWithImages with Image", Icons.Default.Topic, com.example.ui.theme.EntityColorScheme.Topics.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Topics.softBg, com.example.ui.theme.EntityColorScheme.Topics.border, onClick = onGoToSyllabus)
                            MetricCard("Image Cards", "$totalImageCards", "${dashboardMetrics.imageCards} Promo + Media", Icons.Default.Image, Color(0xFF2563EB), Modifier.weight(1f), Color(0xFFEFF6FF), Color(0xFFBFDBFE)) { onOpenTab(7) }
                            MetricCard("MCQs / Sets", "$totalQuestions", "$totalSets Sets", Icons.Default.Quiz, com.example.ui.theme.EntityColorScheme.Mcqs.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Mcqs.softBg, com.example.ui.theme.EntityColorScheme.Mcqs.border, customIconContent = {
                                com.example.ui.components.PremiumMcqSheetIcon(tint = Color.White, modifier = Modifier.size(15.dp))
                            }, onClick = onGoToSyllabus)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard("Total Users", "$totalUsersCount", "Registered", Icons.Default.People, Color(0xFF0F766E), Modifier.weight(1f), Color(0xFFE4F4F0), Color(0xFFADD9CE)) { onOpenTab(12) }
                            MetricCard("Active Users", "$activeUsersCount", "Online", Icons.Default.Group, Color(0xFF166534), Modifier.weight(1f), Color(0xFFEBF5EA), Color(0xFFBBDDB8)) { onOpenTab(12) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard("Premium", "$premiumUsersCount", "Subscriptions", Icons.Default.Star, Color(0xFFC25E1A), Modifier.weight(1f), Color(0xFFFFEFE2), Color(0xFFF3C69F)) { onOpenTab(13) }
                            MetricCard("Subject Cards", "$totalSubjects", "$subjectsWithImages with Image", Icons.Default.MenuBook, com.example.ui.theme.EntityColorScheme.Subjects.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Subjects.softBg, com.example.ui.theme.EntityColorScheme.Subjects.border, onClick = onGoToSyllabus)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard("Units", "$totalUnits", "${dashboardMetrics.unitsWithImages} with Image", Icons.Default.LibraryBooks, com.example.ui.theme.EntityColorScheme.Units.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Units.softBg, com.example.ui.theme.EntityColorScheme.Units.border, onClick = onGoToSyllabus)
                            MetricCard("Topic Cards", "$totalTopics", "$topicsWithImages with Image", Icons.Default.Topic, com.example.ui.theme.EntityColorScheme.Topics.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Topics.softBg, com.example.ui.theme.EntityColorScheme.Topics.border, onClick = onGoToSyllabus)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard("Image Cards", "$totalImageCards", "${dashboardMetrics.imageCards} Promo + Media", Icons.Default.Image, Color(0xFF2563EB), Modifier.weight(1f), Color(0xFFEFF6FF), Color(0xFFBFDBFE)) { onOpenTab(7) }
                            MetricCard("MCQs / Sets", "$totalQuestions", "$totalSets Sets", Icons.Default.Quiz, com.example.ui.theme.EntityColorScheme.Mcqs.border, Modifier.weight(1f), com.example.ui.theme.EntityColorScheme.Mcqs.softBg, com.example.ui.theme.EntityColorScheme.Mcqs.border, customIconContent = {
                                com.example.ui.components.PremiumMcqSheetIcon(tint = Color.White, modifier = Modifier.size(15.dp))
                            }, onClick = onGoToSyllabus)
                        }
                    }
                }
            }
        }

        // Executive Summary Dashboard & Category Analytics Charts
        item {
            AdminSummaryDashboardCharts(
                modifier = Modifier.fillMaxWidth(),
                onNavigateToAppsManagement = { onOpenTab(15) }
            )
        }

        // Consolidated Settings & Feature Directory (Expandable Hubs — One Authoritative Source of Truth)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Consolidated Settings Hubs",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1F2937)
                )
                Text(
                    text = "9 Categories • Search above",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0F766E)
                )
            }
        }

        item {
            AdminExpandableCategoryDirectory(
                isSingleAdminAuthorized = isSingleAdminAuthorized,
                onOpenDestination = { dest ->
                    onOpenDestination(dest)
                }
            )
        }

        // Admin Session & Security (Compact Blush Card)
        item {
            Surface(
                color = Color(0xFFFDECF0),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, Color(0xFFF2BFD0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFBE185D)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Admin Session & Security",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF831843),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Active: ${AdminSessionManager.getAdminEmail(context)}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF9F1239),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Button(
                            onClick = onLogoutClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFBE185D),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Logout", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}



/**
 * Tab 3: Syllabus and Subjects
 */
@Composable
private fun AdminSyllabusTab(
    onOpenUnifiedContentUpload: (String, String, String, String, com.example.model.ContentLevel) -> Unit
) {
    AdminSyllabusManagementView(
        onOpenUnifiedContentUpload = onOpenUnifiedContentUpload
    )
}

/**
 * Pastel-Premium Metric Card Component
 */
@Composable
private fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    cardBg: Color = Color(0xFFFAF3E6),
    cardBorder: Color = Color(0xFFE0D1B8),
    customIconContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        color = cardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.2.dp, cardBorder),
        modifier = modifier.clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(vertical = 7.dp, horizontal = 9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(color),
                    contentAlignment = Alignment.Center
                ) {
                    if (customIconContent != null) {
                        customIconContent()
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ArrowForward,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = value,
                fontWeight = FontWeight.Black,
                fontSize = 16.5.sp,
                color = Color(0xFF1F2937),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = Color(0xFF1F2937),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = Color(0xFF57534E),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


/**
 * Clearly Visible Search & Fast Switch Dialog for Admin Panel Exam Apps
 * Allows Admin to quickly find and switch to any Exam App without scrolling through a long list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAppSearchDialog(
    onDismiss: () -> Unit,
    onAppSelected: (AppTenantModel) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedRegion by remember { mutableStateOf("All States") }
    val rawApps = SampleData.appsListState
    val allApps = remember(rawApps.size) {
        rawApps.filter { app ->
            val binding = TenantAuthManager.resolveBindingForAppModel(app)
            AdminSessionManager.canSwitchToApp(context, app.id, binding.firebaseAuthTenantId)
        }
    }
    val activeApp = SampleData.getActiveApp()

    var currentPage by remember { mutableIntStateOf(0) }
    val pageSize = 25

    val regions = remember(allApps.size) {
        listOf("All States") + allApps.map { it.region }.filter { it.isNotBlank() }.distinct()
    }

    val categories = remember(allApps.size) {
        listOf("All") + allApps.map { it.category }.filter { it.isNotBlank() }.distinct()
    }

    val filteredApps = remember(searchQuery, selectedCategory, selectedRegion, allApps.size) {
        allApps.filter { app ->
            val matchesRegion = selectedRegion == "All States" || app.region.equals(selectedRegion, ignoreCase = true)
            val matchesCategory = selectedCategory == "All" || app.category.equals(selectedCategory, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                app.name.lowercase().contains(q) ||
                app.shortName.lowercase().contains(q) ||
                app.examName.lowercase().contains(q) ||
                app.id.lowercase().contains(q) ||
                app.category.lowercase().contains(q) ||
                app.region.lowercase().contains(q)
            matchesRegion && matchesCategory && matchesQuery
        }
    }

    val totalPages = ((filteredApps.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, totalPages - 1)
    val pagedApps = remember(filteredApps, safePage) {
        filteredApps.drop(safePage * pageSize).take(pageSize)
    }

    com.example.ui.components.AdminLightTheme {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFFFFDF5),
        title = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFE8F3EE)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = Color(0xFF047857),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Search & Switch Exam App",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF062C22),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Quick switcher (${allApps.size} Total Apps)",
                                fontSize = 11.sp,
                                color = Color(0xFF4D5E56),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF062C22))
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Search Input Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        currentPage = 0
                    },
                    placeholder = { Text("Search by name, state, exam (e.g. APPSC, TSPSC, UPSC)...", fontSize = 13.sp, color = Color(0xFF4D5E56)) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(20.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = ""; currentPage = 0 }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFF062C22), modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF047857),
                        unfocusedBorderColor = Color(0xFFE2D8C3),
                        focusedContainerColor = Color(0xFFFFFDF5),
                        unfocusedContainerColor = Color(0xFFFFFDF5),
                        focusedTextColor = Color(0xFF062C22),
                        unfocusedTextColor = Color(0xFF062C22)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // State / Region Filter Chips
                if (regions.size > 2) {
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(regions) { reg ->
                            val isSelected = selectedRegion == reg
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) Color(0xFF0284C7) else Color(0xFFE0F2FE),
                                modifier = Modifier.clickable {
                                    selectedRegion = reg
                                    currentPage = 0
                                }
                            ) {
                                Text(
                                    text = reg,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFF0369A1),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Category Filter Chips
                if (categories.size > 2) {
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(categories) { cat ->
                            val isSelected = selectedCategory == cat
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) Color(0xFF047857) else Color(0xFFE8F3EE),
                                modifier = Modifier.clickable {
                                    selectedCategory = cat
                                    currentPage = 0
                                }
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFF062C22),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Results Counter
                Text(
                    text = "${filteredApps.size} apps found • Page ${safePage + 1} of $totalPages",
                    fontSize = 11.5.sp,
                    color = Color(0xFF1C2D27),
                    fontWeight = FontWeight.Medium
                )

                // Apps List
                if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.SearchOff, contentDescription = null, tint = Color(0xFF4D5E56), modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No Exam Apps match \"$searchQuery\"", color = Color(0xFF1C2D27), fontSize = 13.sp)
                        }
                    }
                } else {
                    val appRowPastels = listOf(
                        Color(0xFFFAF3E6) to Color(0xFFE0D1B8), // Champagne
                        Color(0xFFFFEFE2) to Color(0xFFF3C69F), // Peach
                        Color(0xFFF2EEFC) to Color(0xFFD5C8F2), // Lavender
                        Color(0xFFEBF5EA) to Color(0xFFBBDDB8), // Sage
                        Color(0xFFFDECF0) to Color(0xFFF2BFD0), // Blush
                        Color(0xFFFFECE8) to Color(0xFFF5BDB0)  // Soft Coral
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(pagedApps.size, key = { idx -> pagedApps[idx].id }) { idx ->
                            val app = pagedApps[idx]
                            val isActive = app.id == activeApp.id
                            val (rowBg, rowBorder) = appRowPastels[idx % appRowPastels.size]
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = if (isActive) Color(0xFFDDF3EC) else rowBg,
                                border = BorderStroke(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) Color(0xFF0F766E) else rowBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAppSelected(app) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (isActive) Color(0xFF0F766E) else Color(app.primaryColorHex)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = (app.shortName.ifBlank { app.name }).take(3).uppercase(),
                                                color = Color.White,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = app.name,
                                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = if (isActive) Color(0xFF064E3B) else Color(0xFF1F2937),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${app.examName} • ${app.category}",
                                                fontSize = 10.5.sp,
                                                color = if (isActive) Color(0xFF0F766E) else Color(0xFF57534E),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = { onAppSelected(app) },
                                        color = if (isActive) Color(0xFF0F766E) else Color(0xFFFFFBF4),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, if (isActive) Color(0xFF0F766E) else rowBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            if (isActive) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                            Text(
                                                text = if (isActive) "Active" else "Switch",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isActive) Color.White else Color(0xFF1F2937),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredApps.size > pageSize) {
                        com.example.ui.components.AdminPaginationControls(
                            currentPage = safePage,
                            totalItems = filteredApps.size,
                            pageSize = pageSize,
                            onPageChange = { currentPage = it }
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF062C22), fontWeight = FontWeight.SemiBold)
            }
        }
    )
    }
}

@Composable
private fun AdminAnimationStudioDialog(
    onDismiss: () -> Unit
) {
    com.example.ui.components.AdminMotionStudioDialog(onDismiss = onDismiss)
}
