package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.util.Patterns
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import coil.size.Precision
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import coil.Coil
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.SampleData
import com.example.model.LoginBgImageModel
import com.example.model.LoginQuotationModel
import com.example.repository.CulturalCarouselRepository
import com.example.ui.components.*
import com.example.ui.theme.LocalAppConfig
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import com.example.util.AuthActionableAlert
import com.example.util.FirebaseAuthErrorHandler
import androidx.credentials.GetCredentialResponse
import com.example.model.LoginHeaderConfigModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.util.GoogleOneTapAuthManager
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onBack: () -> Unit = {},
    onNavigateToAdminDashboard: () -> Unit = {}
) {
    val config = LocalAppConfig.current
    val loginHeaderGlobal = SampleData.loginHeaderConfigState.value
    val appLoginHeaderOverride = SampleData.appLoginHeaderConfigsState[config.appId]
    val loginConfig = remember(config.appId, loginHeaderGlobal, appLoginHeaderOverride) {
        SampleData.getLoginHeaderConfigForApp(config.appId)
    }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var authLoadingPhase by remember { mutableStateOf(AuthLoadingPhase.IDLE) }
    var activeAuthFlow by remember { mutableStateOf(AuthFlowType.ONE_TAP) }
    val authTapLock = remember { AtomicBoolean(false) }
    var useStandardGoogleSignIn by remember(config.appId) { mutableStateOf(false) }
    var loginSuccessVisible by remember { mutableStateOf(false) }
    var activeSubScreen by remember { mutableStateOf(CandidateAuthSubScreen.MAIN_LOGIN) }
    var sharedEmailState by remember { mutableStateOf("") }
    // Keep per-keystroke edits out of parent Compose state so typing never recomposes LoginScreen
    val liveEmailRef = remember { AtomicReference("") }
    val userInteractedWithEmailForm = remember { AtomicBoolean(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var googleAuthAlert by remember { mutableStateOf<AuthActionableAlert?>(null) }
    var inlineGoogleError by remember { mutableStateOf<AuthActionableAlert?>(null) }
    var googleSignInJob by remember { mutableStateOf<Job?>(null) }
    var isAutoOneTapInFlight by remember { mutableStateOf(false) }

    // Pre-warm tenant auth configuration off the main thread so One-Tap & Sign-In stay responsive
    LaunchedEffect(config.appId) {
        withContext(Dispatchers.IO) {
            try {
                TenantAuthManager.ensureInitialized(context.applicationContext ?: context)
            } catch (_: Exception) {
                // Handled explicitly inside launchGoogleSignIn if tenant config fails
            }
        }
    }

    fun resetSignInState() {
        isSigningIn = false
        isAutoOneTapInFlight = false
        authLoadingPhase = AuthLoadingPhase.IDLE
        authTapLock.set(false)
        googleSignInJob = null
    }

    fun syncLiveEmailToState() {
        val current = liveEmailRef.get()
        if (current != sharedEmailState) {
            sharedEmailState = current
        }
    }

    fun dismissGoogleSignIn() {
        googleSignInJob?.cancel()
        useStandardGoogleSignIn = true
        googleAuthAlert = null
        inlineGoogleError = null
        resetSignInState()
    }

    fun cancelAutoOneTapIfRunning() {
        if (isAutoOneTapInFlight) {
            googleSignInJob?.cancel()
            resetSignInState()
        }
    }

    fun completeVerifiedLogin(flowType: AuthFlowType = activeAuthFlow) {
        activeAuthFlow = flowType
        googleAuthAlert = null
        inlineGoogleError = null
        authLoadingPhase = AuthLoadingPhase.SUCCESS
        loginSuccessVisible = true
    }

    fun showGoogleSignInFallback(alert: AuthActionableAlert? = null) {
        useStandardGoogleSignIn = true
        resetSignInState()
        if (alert != null) {
            googleAuthAlert = alert
            inlineGoogleError = alert
        }
    }

    LaunchedEffect(loginSuccessVisible) {
        if (loginSuccessVisible) {
            delay(260L)
            loginSuccessVisible = false
            resetSignInState()
            onLoginSuccess()
        }
    }

    LaunchedEffect(isSigningIn) {
        if (isSigningIn) {
            delay(20_000L)
            if (isSigningIn && !loginSuccessVisible) {
                syncLiveEmailToState()
                showGoogleSignInFallback(
                    AuthActionableAlert(
                        title = "Google Sign-In Timed Out",
                        message = "Google sign-in for ${config.appName} did not finish in time. Check your connection and tap Sign in with Google to retry.",
                        errorCode = "ERROR_AUTH_TIMEOUT",
                        showGoogleSignInAction = true,
                        emailHint = liveEmailRef.get().ifBlank { sharedEmailState }
                    )
                )
            }
        }
    }

    // Background Carousel Images preloading (strictly Admin-uploaded & enabled only; never inject fallback stock images)
    val apBackgroundsState = SampleData.loginBackgroundsState
    val enabledBackgrounds by remember {
        derivedStateOf {
            apBackgroundsState
                .filter { it.isEnabled && it.url.isNotBlank() }
                .sortedBy { it.order }
        }
    }

    val cdnConfig by com.example.util.CdnConfigManager.configState
    val activeCdnBaseUrl = cdnConfig.effectiveBaseUrl

    LaunchedEffect(enabledBackgrounds, activeCdnBaseUrl) {
        val loader = Coil.imageLoader(context)
        // Load only the first background initially to improve performance
        enabledBackgrounds.firstOrNull()?.let { bgItem ->
            val resolvedBgUrl = com.example.util.CdnConfigManager.resolveImageUrl(bgItem.url) ?: bgItem.url
            val request = ImageRequest.Builder(context)
                .data(resolvedBgUrl)
                .memoryCacheKey(resolvedBgUrl)
                .diskCacheKey(resolvedBgUrl)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .allowHardware(true)
                .crossfade(true)
                .build()
            loader.enqueue(request)
        }
    }

    // Centralized Google One Tap authentication switch observer
    val oneTapConfig by GoogleOneTapAuthManager.configFlow.collectAsStateWithLifecycle()
    val isOneTapEnabled = remember(oneTapConfig, config.appId) {
        GoogleOneTapAuthManager.isGoogleOneTapEnabled(config.appId)
    }

    // Plain premium orange, peach, coral, and mint/turquoise gradient (no waves, patterns, or curved artwork)
    val customLoginStyle = loginConfig.useCustomStyling
    val customBackgroundImage = customLoginStyle &&
        loginConfig.screenBgType.equals("IMAGE", ignoreCase = true) &&
        loginConfig.screenBgImageUrl.isNotBlank()
    val wallpapersSnapshot = SampleData.appWallpapersState
    val activeLoginWallpaper by remember(customLoginStyle, config.appId) {
        derivedStateOf {
            if (customLoginStyle) {
                null
            } else {
                com.example.ui.theme.resolveActiveWallpaperForScreen(
                    wallpapers = wallpapersSnapshot.toList(),
                    rawAppId = config.appId.ifBlank { SampleData.currentActiveAppId.value },
                    screenName = "Login Screen"
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (activeLoginWallpaper == null && !customBackgroundImage) {
                    if (customLoginStyle && loginConfig.screenBgType.equals("SOLID", ignoreCase = true)) {
                        drawRect(color = loginConfigColor(loginConfig.screenBgColorHex, Color(0xFFF37000)))
                    } else if (customLoginStyle && loginConfig.screenBgType.equals("GRADIENT", ignoreCase = true)) {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    loginConfigColor(loginConfig.screenBgColorHex, Color(0xFFF37000)),
                                    loginConfigColor(loginConfig.screenBgGradientEndHex, Color(0xFFF59E0B))
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height)
                            )
                        )
                    } else {
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0xFFFF8638),
                                0.24f to Color(0xFFFFA964),
                                0.50f to Color(0xFFFFD3AA),
                                0.74f to Color(0xFFFDBB8A),
                                1.00f to Color(0xFF7ED8C8)
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF56C9BA).copy(alpha = 0.56f),
                                Color(0xFF8BE2D4).copy(alpha = 0.24f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.96f, size.height * 0.08f),
                            radius = size.maxDimension * 0.62f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF4EC7B8).copy(alpha = 0.52f),
                                Color(0xFF8ADFD2).copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.04f, size.height * 0.95f),
                            radius = size.maxDimension * 0.58f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF7A30).copy(alpha = 0.42f),
                                Color(0xFFFF9B63).copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.94f, size.height * 0.90f),
                            radius = size.maxDimension * 0.52f
                        )
                    )
                    }
                }
            }
    ) {
        if (customBackgroundImage) {
            com.example.ui.components.AppFhdImage(
                imageUrl = loginConfig.screenBgImageUrl,
                contentDescription = "Custom Login Screen Background",
                contentScale = ContentScale.Crop,
                cacheBustKey = "login_bg_${loginConfig.id}_${loginConfig.screenBgImageUrl.hashCode()}",
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        loginConfigColor(loginConfig.screenBgOverlayColorHex, Color.Black)
                            .copy(alpha = loginConfig.screenBgOverlayOpacity.coerceIn(0f, 0.85f))
                    )
            )
        } else {
            val currentLoginWallpaper = activeLoginWallpaper
            if (currentLoginWallpaper != null) {
                com.example.ui.components.AppFhdImage(
                    imageUrl = currentLoginWallpaper.url,
                    contentDescription = "Login Screen Wallpaper",
                    contentScale = ContentScale.Crop,
                    cacheBustKey = "wp_login_${currentLoginWallpaper.id}_${currentLoginWallpaper.url.hashCode()}_${currentLoginWallpaper.updatedAt}",
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.16f))
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        fun handleGoogleOneTapResponse(
            response: GetCredentialResponse,
            tenantAuth: FirebaseAuth,
            isOneTapActive: Boolean,
            onFailure: (AuthActionableAlert) -> Unit,
            onCancelled: () -> Unit
        ) {
            val activeTenantId = tenantAuth.tenantId
            val credential = response.credential
            if (!(credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            ) {
                val errorCode = "UNSUPPORTED_CREDENTIAL_TYPE"
                FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                    stage = "CREDENTIAL_TYPE_CHECK",
                    errorCode = errorCode,
                    appId = config.appId,
                    tenantId = activeTenantId,
                    isOneTap = isOneTapActive,
                    detail = "Unexpected credential type: ${credential.type}"
                )
                onFailure(
                    AuthActionableAlert(
                        title = "Unsupported Sign-In Credential",
                        message = if (isOneTapActive) {
                            "Google One Tap returned an unexpected credential. Please tap Sign in with Google to continue."
                        } else {
                            "Google Sign-In returned an unexpected credential format. Please try signing in with Google again."
                        },
                        errorCode = errorCode,
                        showGoogleSignInAction = true
                    )
                )
                return
            }

            val googleIdTokenCredential = try {
                GoogleIdTokenCredential.createFrom(credential.data)
            } catch (parseEx: GoogleIdTokenParsingException) {
                val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                    exception = parseEx,
                    appName = config.appName
                )
                FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                    stage = "ID_TOKEN_PARSE",
                    errorCode = alert.errorCode,
                    appId = config.appId,
                    tenantId = activeTenantId,
                    isOneTap = isOneTapActive,
                    exception = parseEx
                )
                onFailure(alert)
                return
            } catch (ex: Exception) {
                val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                    exception = ex,
                    appName = config.appName
                )
                FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                    stage = "ID_TOKEN_PARSE",
                    errorCode = alert.errorCode,
                    appId = config.appId,
                    tenantId = activeTenantId,
                    isOneTap = isOneTapActive,
                    exception = ex
                )
                onFailure(alert)
                return
            }

            val idToken = googleIdTokenCredential.idToken.trim()
            val resolvedGoogleEmail = googleIdTokenCredential.id.trim()
            liveEmailRef.set(resolvedGoogleEmail)
            sharedEmailState = resolvedGoogleEmail
            if (idToken.isBlank()) {
                val errorCode = "EMPTY_GOOGLE_ID_TOKEN"
                FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                    stage = "ID_TOKEN_VALIDATION",
                    errorCode = errorCode,
                    appId = config.appId,
                    tenantId = activeTenantId,
                    isOneTap = isOneTapActive,
                    detail = "GoogleIdTokenCredential returned a blank ID token."
                )
                onFailure(
                    AuthActionableAlert(
                        title = "Google ID Token Missing",
                        message = "Google returned an empty authentication token for ${config.appName}. Please try again.",
                        errorCode = errorCode,
                        showGoogleSignInAction = true
                    )
                )
                return
            }

            val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)

            fun fallbackGoogleToLegacyOrFail(alert: AuthActionableAlert) {
                val email = googleIdTokenCredential.id.ifBlank { sharedEmailState }
                val knownLocalUser = SampleData.findUserByGmail(email, config.appId) != null
                FirebaseSyncManager.signInWithCredentialThenLegacy(
                    appId = config.appId,
                    context = context,
                    credential = firebaseCredential,
                    primaryAuth = tenantAuth,
                    knownLocalUser = knownLocalUser,
                    skipPrimaryAttempt = true,
                    onSuccess = { user ->
                        if (user?.email.isNullOrBlank()) {
                            onFailure(alert)
                            return@signInWithCredentialThenLegacy
                        }
                        authLoadingPhase = AuthLoadingPhase.PREPARING_WORKSPACE
                        CandidateFirebaseAuthHelper.finalizeAuthenticatedUserSession(
                            firebaseUser = user,
                            fallbackEmail = user?.email.orEmpty(),
                            fallbackName = user?.displayName ?: "Candidate",
                            appId = config.appId,
                            appName = config.appName,
                            onComplete = {
                                completeVerifiedLogin(
                                    if (isOneTapActive) AuthFlowType.ONE_TAP else AuthFlowType.GOOGLE_STANDARD
                                )
                            },
                            onTenantValidationFailed = { err ->
                                onFailure(alert.copy(message = err, errorCode = "ERROR_TENANT_MISMATCH"))
                            }
                        )
                    },
                    onFailure = { onFailure(alert) }
                )
            }

            val boundTenantId = tenantAuth.tenantId
            val currentTenantUser = tenantAuth.currentUser
            val canLinkSameTenant = currentTenantUser != null &&
                TenantAuthManager.isUserValidForActiveTenant(currentTenantUser, config.appId, context) &&
                currentTenantUser.providerData.none { it.providerId == GoogleAuthProvider.PROVIDER_ID }
            val authTask = if (canLinkSameTenant && currentTenantUser != null) {
                currentTenantUser.linkWithCredential(firebaseCredential)
            } else {
                tenantAuth.signInWithCredential(firebaseCredential)
            }

            authTask.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val firebaseUser = task.result?.user ?: tenantAuth.currentUser
                    if (firebaseUser?.email.isNullOrBlank()) {
                        val errorCode = "MISSING_GOOGLE_EMAIL"
                        FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                            stage = "FIREBASE_USER_VALIDATION",
                            errorCode = errorCode,
                            appId = config.appId,
                            tenantId = boundTenantId,
                            isOneTap = isOneTapActive,
                            detail = "FirebaseAuth succeeded but returned no email address."
                        )
                        onFailure(
                            AuthActionableAlert(
                                title = "Google Account Missing Email",
                                message = "Google Sign-In succeeded for ${config.appName}, but no email address was returned by Google. Please select a valid Google account.",
                                errorCode = errorCode,
                                showGoogleSignInAction = true
                            )
                        )
                        return@addOnCompleteListener
                    }
                    authLoadingPhase = AuthLoadingPhase.PREPARING_WORKSPACE
                    CandidateFirebaseAuthHelper.finalizeAuthenticatedUserSession(
                        firebaseUser = firebaseUser,
                        fallbackEmail = firebaseUser?.email.orEmpty(),
                        fallbackName = firebaseUser?.displayName ?: "Candidate",
                        appId = config.appId,
                        appName = config.appName,
                        onComplete = {
                            completeVerifiedLogin(
                                if (isOneTapActive) AuthFlowType.ONE_TAP else AuthFlowType.GOOGLE_STANDARD
                            )
                        },
                        onTenantValidationFailed = { err ->
                            val errorCode = "ERROR_TENANT_MISMATCH"
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "TENANT_SESSION_VALIDATION",
                                errorCode = errorCode,
                                appId = config.appId,
                                tenantId = boundTenantId,
                                isOneTap = isOneTapActive,
                                detail = err
                            )
                            onFailure(
                                AuthActionableAlert(
                                    title = "Tenant Validation Failed",
                                    message = err,
                                    errorCode = errorCode,
                                    showGoogleSignInAction = true,
                                    emailHint = firebaseUser?.email.orEmpty()
                                )
                            )
                        }
                    )
                } else if (canLinkSameTenant) {
                    val linkEx = task.exception
                    val linkErrorCode = FirebaseAuthErrorHandler.extractErrorCode(linkEx)
                    FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                        stage = "FIREBASE_LINK_CREDENTIAL_FALLBACK",
                        errorCode = linkErrorCode,
                        appId = config.appId,
                        tenantId = boundTenantId,
                        isOneTap = isOneTapActive,
                        detail = "linkWithCredential failed; retrying direct signInWithCredential",
                        exception = linkEx,
                        isWarningOnly = true
                    )
                    // Link failure fallback: sign directly into the shared central identity
                    tenantAuth.signInWithCredential(firebaseCredential)
                        .addOnCompleteListener { retryTask ->
                            if (retryTask.isSuccessful) {
                                val fUser = retryTask.result?.user ?: tenantAuth.currentUser
                                if (fUser?.email.isNullOrBlank()) {
                                    val errorCode = "MISSING_GOOGLE_EMAIL"
                                    FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                        stage = "FIREBASE_USER_VALIDATION_RETRY",
                                        errorCode = errorCode,
                                        appId = config.appId,
                                        tenantId = tenantAuth.tenantId,
                                        isOneTap = isOneTapActive,
                                        detail = "FirebaseAuth retry succeeded without an email address."
                                    )
                                    onFailure(
                                        AuthActionableAlert(
                                            title = "Google Account Missing Email",
                                            message = "Google Sign-In failed to provide an email address for ${config.appName}. Please try another Google account.",
                                            errorCode = errorCode,
                                            showGoogleSignInAction = true
                                        )
                                    )
                                    return@addOnCompleteListener
                                }
                                authLoadingPhase = AuthLoadingPhase.PREPARING_WORKSPACE
                                CandidateFirebaseAuthHelper.finalizeAuthenticatedUserSession(
                                    firebaseUser = fUser,
                                    fallbackEmail = fUser?.email.orEmpty(),
                                    fallbackName = fUser?.displayName ?: "Candidate",
                                    appId = config.appId,
                                    appName = config.appName,
                                    onComplete = {
                                        completeVerifiedLogin(
                                            if (isOneTapActive) AuthFlowType.ONE_TAP else AuthFlowType.GOOGLE_STANDARD
                                        )
                                    },
                                    onTenantValidationFailed = { err ->
                                        val errorCode = "ERROR_TENANT_MISMATCH"
                                        FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                            stage = "TENANT_SESSION_VALIDATION_RETRY",
                                            errorCode = errorCode,
                                            appId = config.appId,
                                            tenantId = tenantAuth.tenantId,
                                            isOneTap = isOneTapActive,
                                            detail = err
                                        )
                                        onFailure(
                                            AuthActionableAlert(
                                                title = "Tenant Validation Failed",
                                                message = err,
                                                errorCode = errorCode,
                                                showGoogleSignInAction = true,
                                                emailHint = fUser?.email.orEmpty()
                                            )
                                        )
                                    }
                                )
                            } else {
                                val failureEx = retryTask.exception ?: linkEx
                                val alert = FirebaseAuthErrorHandler.classifyAuthException(
                                    exception = failureEx,
                                    email = googleIdTokenCredential.id.ifBlank { sharedEmailState },
                                    appName = config.appName,
                                    isGoogleAccountKnownInTenant = false,
                                    isSignUpFlow = false,
                                    isGoogleSignInFlow = true
                                )
                                FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                    stage = "FIREBASE_SIGN_IN_RETRY",
                                    errorCode = alert.errorCode,
                                    appId = config.appId,
                                    tenantId = tenantAuth.tenantId,
                                    isOneTap = isOneTapActive,
                                    exception = failureEx
                                )
                                fallbackGoogleToLegacyOrFail(alert)
                            }
                        }
                        .addOnCanceledListener {
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "FIREBASE_SIGN_IN_RETRY",
                                errorCode = "FIREBASE_AUTH_CANCELLED",
                                appId = config.appId,
                                tenantId = tenantAuth.tenantId,
                                isOneTap = isOneTapActive,
                                detail = "Firebase signInWithCredential retry task was cancelled.",
                                isWarningOnly = true
                            )
                            onCancelled()
                        }
                } else {
                    val failureEx = task.exception
                    val alert = FirebaseAuthErrorHandler.classifyAuthException(
                        exception = failureEx,
                        email = googleIdTokenCredential.id.ifBlank { sharedEmailState },
                        appName = config.appName,
                        isGoogleAccountKnownInTenant = false,
                        isSignUpFlow = false,
                        isGoogleSignInFlow = true
                    )
                    FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                        stage = "FIREBASE_SIGN_IN_WITH_CREDENTIAL",
                        errorCode = alert.errorCode,
                        appId = config.appId,
                        tenantId = boundTenantId,
                        isOneTap = isOneTapActive,
                        exception = failureEx
                    )
                    fallbackGoogleToLegacyOrFail(alert)
                }
            }.addOnCanceledListener {
                FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                    stage = "FIREBASE_SIGN_IN_WITH_CREDENTIAL",
                    errorCode = "FIREBASE_AUTH_CANCELLED",
                    appId = config.appId,
                    tenantId = boundTenantId,
                    isOneTap = isOneTapActive,
                    detail = "Firebase signInWithCredential task was cancelled.",
                    isWarningOnly = true
                )
                onCancelled()
            }
        }

        fun launchGoogleSignIn(preferOneTap: Boolean, isAutoPrompt: Boolean = false) {
            if (isSigningIn || loginSuccessVisible) return
            if (isAutoPrompt && userInteractedWithEmailForm.get()) return
            if (!authTapLock.compareAndSet(false, true)) return
            syncLiveEmailToState()
            val willUseOneTap = preferOneTap && GoogleOneTapAuthManager.isGoogleOneTapEnabled(config.appId)
            googleAuthAlert = null
            inlineGoogleError = null
            activeAuthFlow = if (willUseOneTap) AuthFlowType.ONE_TAP else AuthFlowType.GOOGLE_STANDARD
            authLoadingPhase = AuthLoadingPhase.OPENING_PROMPT
            isAutoOneTapInFlight = isAutoPrompt
            isSigningIn = true
            googleSignInJob = coroutineScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        TenantAuthManager.ensureInitialized(context.applicationContext ?: context)
                    }
                    if (isAutoPrompt && userInteractedWithEmailForm.get()) {
                        resetSignInState()
                        return@launch
                    }
                    val clientId = withContext(Dispatchers.IO) {
                        com.example.util.CentralIdentityAuthManager
                            .resolveGoogleSignInWebClientId(context.applicationContext ?: context)
                    }
                    if (clientId.isBlank()) {
                        resetSignInState()
                        val alert = AuthActionableAlert(
                            title = "Google Sign-In Not Configured",
                            message = "OAuth Web Client ID (default_web_client_id) is missing for ${config.appName}. Verify google-services.json includes OAuth client type 3.",
                            errorCode = "MISSING_WEB_CLIENT_ID"
                        )
                        FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                            stage = "CONFIG_VALIDATION",
                            errorCode = alert.errorCode,
                            appId = config.appId,
                            isOneTap = preferOneTap,
                            detail = alert.message
                        )
                        googleAuthAlert = alert
                        inlineGoogleError = alert
                        return@launch
                    }
                    if (!clientId.endsWith(".apps.googleusercontent.com", ignoreCase = true)) {
                        resetSignInState()
                        val alert = AuthActionableAlert(
                            title = "Google Sign-In Not Configured",
                            message = "The configured OAuth Web Client ID for ${config.appName} is invalid. Verify the app's google-services.json has a client type 3 OAuth client.",
                            errorCode = "INVALID_WEB_CLIENT_ID"
                        )
                        FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                            stage = "CONFIG_VALIDATION",
                            errorCode = alert.errorCode,
                            appId = config.appId,
                            isOneTap = preferOneTap,
                            detail = alert.message
                        )
                        googleAuthAlert = alert
                        inlineGoogleError = alert
                        return@launch
                    }

                    val activity = context.findActivity()
                    if (activity == null || activity.isFinishing || activity.isDestroyed) {
                        resetSignInState()
                        if (!isAutoPrompt) {
                            val alert = AuthActionableAlert(
                                title = "Sign-In Unavailable",
                                message = "Unable to launch Google Sign-In because the screen Activity is unavailable. Please reopen the login screen and try again.",
                                errorCode = "MISSING_ACTIVITY_CONTEXT"
                            )
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "ACTIVITY_RESOLUTION",
                                errorCode = alert.errorCode,
                                appId = config.appId,
                                isOneTap = preferOneTap,
                                detail = alert.message
                            )
                            googleAuthAlert = alert
                            inlineGoogleError = alert
                        }
                        return@launch
                    }
                    val credentialManager = try {
                        CredentialManager.create(activity)
                    } catch (createEx: Exception) {
                        resetSignInState()
                        if (!isAutoPrompt) {
                            val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                                exception = createEx,
                                appName = config.appName
                            )
                            googleAuthAlert = alert
                            inlineGoogleError = alert
                        }
                        return@launch
                    }

                    // Configure tenant Auth once before inspecting currentUser so multi-tenant state is accurate
                    val tenantAuth = try {
                        FirebaseSyncManager.getCentralAuth(context)
                    } catch (e: Exception) {
                        val errorCode = FirebaseAuthErrorHandler.extractCredentialErrorCode(e)
                        FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                            stage = "TENANT_AUTH_INIT",
                            errorCode = errorCode,
                            appId = config.appId,
                            isOneTap = preferOneTap,
                            exception = e
                        )
                        resetSignInState()
                        val alert = AuthActionableAlert(
                            title = "Firebase Tenant Configuration Error",
                            message = e.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: "Firebase Authentication could not be configured for ${config.appName}. Verify the app-to-tenant mapping.",
                            errorCode = errorCode
                        )
                        googleAuthAlert = alert
                        inlineGoogleError = alert
                        return@launch
                    }
                    val existingUser = tenantAuth.currentUser
                    val hintEmailClean = sharedEmailState.trim()
                    val existingHasGoogleProvider = existingUser?.providerData
                        ?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true
                    val matchesHintEmail = hintEmailClean.isBlank() ||
                        existingUser?.email.equals(hintEmailClean, ignoreCase = true)
                    if (existingUser != null &&
                        !existingUser.isAnonymous &&
                        !existingUser.email.isNullOrBlank() &&
                        existingHasGoogleProvider &&
                        matchesHintEmail
                    ) {
                        if (TenantAuthManager.isUserValidForActiveTenant(existingUser, config.appId, context)) {
                            sharedEmailState = existingUser.email.orEmpty()
                            authLoadingPhase = AuthLoadingPhase.PREPARING_WORKSPACE
                            CandidateFirebaseAuthHelper.finalizeAuthenticatedUserSession(
                                firebaseUser = existingUser,
                                fallbackEmail = existingUser.email.orEmpty(),
                                fallbackName = existingUser.displayName ?: "Candidate",
                                appId = config.appId,
                                appName = config.appName,
                                onComplete = {
                                    completeVerifiedLogin(activeAuthFlow)
                                },
                                onTenantValidationFailed = { err ->
                                    resetSignInState()
                                    val alert = AuthActionableAlert(
                                        title = "Tenant Validation Failed",
                                        message = err,
                                        errorCode = "ERROR_TENANT_MISMATCH",
                                        emailHint = existingUser.email.orEmpty()
                                    )
                                    FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                        stage = "EXISTING_SESSION_VALIDATION",
                                        errorCode = alert.errorCode,
                                        appId = config.appId,
                                        tenantId = tenantAuth.tenantId,
                                        isOneTap = preferOneTap,
                                        detail = err
                                    )
                                    googleAuthAlert = alert
                                    inlineGoogleError = alert
                                }
                            )
                            return@launch
                        } else {
                            TenantAuthManager.enforceActiveTenantSessionOrSignOut(tenantAuth, context, config.appId)
                        }
                    } else if (existingUser != null && !TenantAuthManager.isUserValidForActiveTenant(existingUser, config.appId, context)) {
                        TenantAuthManager.enforceActiveTenantSessionOrSignOut(tenantAuth, context, config.appId)
                    }

                    val isOneTapActive = preferOneTap && GoogleOneTapAuthManager.isGoogleOneTapEnabled(config.appId)

                    fun handleAuthenticationFailure(alert: AuthActionableAlert) {
                        inlineGoogleError = alert
                        if (isOneTapActive) {
                            showGoogleSignInFallback(alert)
                        } else {
                            resetSignInState()
                            googleAuthAlert = alert
                        }
                    }

                    fun handleAuthenticationCancellation() {
                        if (isOneTapActive) {
                            showGoogleSignInFallback()
                        } else {
                            resetSignInState()
                        }
                    }

                    suspend fun requestStandardGoogleSignIn() = credentialManager.getCredential(
                        context = activity,
                        request = GetCredentialRequest.Builder()
                            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                            .build()
                    )

                    val result = if (isOneTapActive) {
                        val googleIdOption = GetGoogleIdOption.Builder()
                            .setFilterByAuthorizedAccounts(false)
                            .setServerClientId(clientId)
                            .setAutoSelectEnabled(false)
                            .build()

                        val oneTapRequest = GetCredentialRequest.Builder()
                            .addCredentialOption(googleIdOption)
                            .build()

                        try {
                            credentialManager.getCredential(
                                context = activity,
                                request = oneTapRequest
                            )
                        } catch (e: CancellationException) {
                            resetSignInState()
                            throw e
                        } catch (cancelEx: GetCredentialCancellationException) {
                            val cancelCode = FirebaseAuthErrorHandler.extractCredentialErrorCode(cancelEx)
                            val isSystemFailure = cancelCode != "CREDENTIAL_CANCELLED"
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "ONE_TAP_CREDENTIAL_PROMPT",
                                errorCode = cancelCode,
                                appId = config.appId,
                                tenantId = tenantAuth.tenantId,
                                isOneTap = true,
                                exception = cancelEx,
                                isWarningOnly = !isSystemFailure
                            )
                            if (isSystemFailure) {
                                showGoogleSignInFallback(
                                    FirebaseAuthErrorHandler.classifyCredentialManagerException(
                                        exception = cancelEx,
                                        appName = config.appName
                                    )
                                )
                            } else {
                                showGoogleSignInFallback()
                            }
                            return@launch
                        } catch (noCredEx: NoCredentialException) {
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "ONE_TAP_CREDENTIAL_PROMPT",
                                errorCode = "NO_GOOGLE_CREDENTIAL",
                                appId = config.appId,
                                tenantId = tenantAuth.tenantId,
                                isOneTap = true,
                                detail = "No Google accounts are available on this device.",
                                exception = noCredEx,
                                isWarningOnly = true
                            )
                            showGoogleSignInFallback()
                            return@launch
                        } catch (oneTapEx: Exception) {
                            val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                                exception = oneTapEx,
                                appName = config.appName
                            )
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "ONE_TAP_CREDENTIAL_PROMPT",
                                errorCode = alert.errorCode,
                                appId = config.appId,
                                tenantId = tenantAuth.tenantId,
                                isOneTap = true,
                                exception = oneTapEx
                            )
                            showGoogleSignInFallback(alert)
                            return@launch
                        }
                    } else {
                        try {
                            requestStandardGoogleSignIn()
                        } catch (e: CancellationException) {
                            resetSignInState()
                            throw e
                        } catch (cancelEx: GetCredentialCancellationException) {
                            val cancelCode = FirebaseAuthErrorHandler.extractCredentialErrorCode(cancelEx)
                            val isSystemFailure = cancelCode != "CREDENTIAL_CANCELLED"
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "STANDARD_CREDENTIAL_PROMPT",
                                errorCode = cancelCode,
                                appId = config.appId,
                                tenantId = tenantAuth.tenantId,
                                isOneTap = false,
                                exception = cancelEx,
                                isWarningOnly = !isSystemFailure
                            )
                            resetSignInState()
                            if (isSystemFailure) {
                                val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                                    exception = cancelEx,
                                    appName = config.appName
                                )
                                googleAuthAlert = alert
                                inlineGoogleError = alert
                            }
                            return@launch
                        } catch (standardEx: Exception) {
                            val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                                exception = standardEx,
                                appName = config.appName
                            )
                            FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                                stage = "STANDARD_CREDENTIAL_PROMPT",
                                errorCode = alert.errorCode,
                                appId = config.appId,
                                tenantId = tenantAuth.tenantId,
                                isOneTap = false,
                                exception = standardEx
                            )
                            resetSignInState()
                            googleAuthAlert = alert
                            inlineGoogleError = alert
                            return@launch
                        }
                    }

                    // Account selected in Google sheet — transition cleanly into Firebase verification
                    authLoadingPhase = AuthLoadingPhase.VERIFYING
                    handleGoogleOneTapResponse(
                        response = result,
                        tenantAuth = tenantAuth,
                        isOneTapActive = isOneTapActive,
                        onFailure = ::handleAuthenticationFailure,
                        onCancelled = ::handleAuthenticationCancellation
                    )
                } catch (e: CancellationException) {
                    resetSignInState()
                    throw e
                } catch (cancelEx: GetCredentialCancellationException) {
                    val cancelCode = FirebaseAuthErrorHandler.extractCredentialErrorCode(cancelEx)
                    val isSystemFailure = cancelCode != "CREDENTIAL_CANCELLED"
                    FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                        stage = "GOOGLE_SIGN_IN_OUTER",
                        errorCode = cancelCode,
                        appId = config.appId,
                        isOneTap = preferOneTap,
                        exception = cancelEx,
                        isWarningOnly = !isSystemFailure
                    )
                    if (isSystemFailure) {
                        val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                            exception = cancelEx,
                            appName = config.appName
                        )
                        if (preferOneTap && GoogleOneTapAuthManager.isGoogleOneTapEnabled(config.appId)) {
                            showGoogleSignInFallback(alert)
                        } else {
                            resetSignInState()
                            googleAuthAlert = alert
                            inlineGoogleError = alert
                        }
                    } else if (preferOneTap && GoogleOneTapAuthManager.isGoogleOneTapEnabled(config.appId)) {
                        showGoogleSignInFallback()
                    } else {
                        resetSignInState()
                    }
                } catch (e: Exception) {
                    val alert = FirebaseAuthErrorHandler.classifyCredentialManagerException(
                        exception = e,
                        appName = config.appName
                    )
                    FirebaseAuthErrorHandler.logGoogleOneTapFailure(
                        stage = "GOOGLE_SIGN_IN_OUTER",
                        errorCode = alert.errorCode,
                        appId = config.appId,
                        isOneTap = preferOneTap,
                        exception = e
                    )
                    if (preferOneTap && GoogleOneTapAuthManager.isGoogleOneTapEnabled(config.appId)) {
                        showGoogleSignInFallback(alert)
                    } else {
                        resetSignInState()
                        googleAuthAlert = alert
                        inlineGoogleError = alert
                    }
                }
            }
        }

        LaunchedEffect(config.appId) {
            if (isOneTapEnabled) {
                // Allow initial frame, images, and IME/Autofill to settle before attempting automatic One-Tap
                delay(450L)
                if (!userInteractedWithEmailForm.get() && activeSubScreen == CandidateAuthSubScreen.MAIN_LOGIN) {
                    launchGoogleSignIn(preferOneTap = true, isAutoPrompt = true)
                }
            }
        }

            AnimatedContent(
                targetState = activeSubScreen,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                },
                label = "LoginAuthScreenTransition"
            ) { subScreen ->
                when (subScreen) {
                    CandidateAuthSubScreen.MAIN_LOGIN -> {
                    CandidateGmailLoginContent(
                        appId = config.appId,
                        appName = config.appName,
                        initialEmail = sharedEmailState,
                        onEmailChanged = { updated ->
                            userInteractedWithEmailForm.set(true)
                            liveEmailRef.set(updated)
                            cancelAutoOneTapIfRunning()
                        },
                        onFormFieldInteraction = {
                            userInteractedWithEmailForm.set(true)
                            cancelAutoOneTapIfRunning()
                        },
                        isSigningIn = isSigningIn && !isAutoOneTapInFlight,
                        authLoadingPhase = authLoadingPhase,
                        activeAuthFlow = activeAuthFlow,
                        isOneTapEnabled = isOneTapEnabled && !useStandardGoogleSignIn,
                        googleAuthError = inlineGoogleError,
                        onDismissGoogleError = { inlineGoogleError = null },
                        showDismissGoogleSignIn = isSigningIn &&
                            !isAutoOneTapInFlight &&
                            activeAuthFlow == AuthFlowType.ONE_TAP &&
                            !useStandardGoogleSignIn,
                        onDismissGoogleSignIn = ::dismissGoogleSignIn,
                        onGoogleLogin = { launchGoogleSignIn(preferOneTap = true) },
                        onStandardGoogleLogin = { launchGoogleSignIn(preferOneTap = false) },
                        onEmailLoginSuccess = {
                            syncLiveEmailToState()
                            completeVerifiedLogin(AuthFlowType.EMAIL_SIGN_IN)
                        },
                        onEmailLoginClick = {
                            syncLiveEmailToState()
                            activeSubScreen = CandidateAuthSubScreen.EMAIL_LOGIN
                        },
                        onCreateAccountClick = {
                            syncLiveEmailToState()
                            activeSubScreen = CandidateAuthSubScreen.EMAIL_SIGN_UP
                        },
                        onForgotPasswordClick = {
                            syncLiveEmailToState()
                            activeSubScreen = CandidateAuthSubScreen.FORGOT_PASSWORD
                        },
                        onBack = onBack,
                        onAdminPanelClick = onNavigateToAdminDashboard,
                        onSupportClick = { showSupportDialog = true },
                        loginConfig = loginConfig
                    )
                }

                CandidateAuthSubScreen.EMAIL_LOGIN -> {
                    CandidateEmailLoginScreen(
                        appName = config.appName,
                        appId = config.appId,
                        initialEmail = sharedEmailState,
                        onLoginSuccess = { completeVerifiedLogin(AuthFlowType.EMAIL_SIGN_IN) },
                        onNavigateToSignUp = { prefillEmail ->
                            sharedEmailState = prefillEmail
                            activeSubScreen = CandidateAuthSubScreen.EMAIL_SIGN_UP
                        },
                        onNavigateToForgotPassword = { prefillEmail ->
                            sharedEmailState = prefillEmail
                            activeSubScreen = CandidateAuthSubScreen.FORGOT_PASSWORD
                        },
                        onBackToMainLogin = {
                            activeSubScreen = CandidateAuthSubScreen.MAIN_LOGIN
                        },
                        onContinueWithGoogle = { prefillEmail ->
                            sharedEmailState = prefillEmail
                            activeSubScreen = CandidateAuthSubScreen.MAIN_LOGIN
                            launchGoogleSignIn(preferOneTap = false)
                        },
                        onSupportClick = { showSupportDialog = true }
                    )
                }

                CandidateAuthSubScreen.EMAIL_SIGN_UP -> {
                    CandidateEmailSignUpScreen(
                        appName = config.appName,
                        appId = config.appId,
                        initialEmail = sharedEmailState,
                        onSignUpComplete = { completeVerifiedLogin(AuthFlowType.EMAIL_SIGN_UP) },
                        onBackToLogin = { prefillEmail ->
                            sharedEmailState = prefillEmail
                            activeSubScreen = CandidateAuthSubScreen.MAIN_LOGIN
                        },
                        onContinueWithGoogle = { prefillEmail ->
                            sharedEmailState = prefillEmail
                            activeSubScreen = CandidateAuthSubScreen.MAIN_LOGIN
                            launchGoogleSignIn(preferOneTap = false)
                        },
                        onNavigateToForgotPassword = { prefillEmail ->
                            sharedEmailState = prefillEmail
                            activeSubScreen = CandidateAuthSubScreen.FORGOT_PASSWORD
                        },
                        onSupportClick = { showSupportDialog = true }
                    )
                }

                CandidateAuthSubScreen.FORGOT_PASSWORD -> {
                    CandidateForgotPasswordScreen(
                        appId = config.appId,
                        initialEmail = sharedEmailState,
                        onBackToLogin = { prefillEmail ->
                            sharedEmailState = prefillEmail
                            activeSubScreen = CandidateAuthSubScreen.MAIN_LOGIN
                        },
                        appName = config.appName,
                        onSupportClick = { showSupportDialog = true }
                    )
                }
            }
        }

        if (showSupportDialog) {
            LoginHelpDialog(
                onDismiss = { showSupportDialog = false }
            )
        }

        googleAuthAlert?.let { alert ->
            AuthActionableAlertDialog(
                alert = alert,
                onDismiss = { googleAuthAlert = null },
                onSignInWithGoogle = { prefillEmail ->
                    sharedEmailState = prefillEmail
                    googleAuthAlert = null
                    activeSubScreen = CandidateAuthSubScreen.MAIN_LOGIN
                    launchGoogleSignIn(preferOneTap = false)
                },
                onResetPassword = { prefillEmail ->
                    sharedEmailState = prefillEmail
                    googleAuthAlert = null
                    activeSubScreen = CandidateAuthSubScreen.FORGOT_PASSWORD
                }
            )
        }

        // Non-intrusive, floating luxury handoff banner (zero dark dim scrim, zero jarring white modal)
        LuxuryAuthHandoffBanner(
            phase = authLoadingPhase,
            flowType = activeAuthFlow,
            appName = config.appName,
            userEmailHint = sharedEmailState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
        )
        }
    }
}

@Composable
private fun PremiumGoogleSignInProgress(modifier: Modifier = Modifier) {
    PremiumRainbowLoader(
        size = RainbowLoaderSize.SMALL,
        customDiameter = 22.dp,
        showHaloBackdrop = false,
        contentDesc = "Signing in with Google",
        testTag = "google_login_loading_spinner",
        modifier = modifier
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

enum class LoginStep {
    ENTER_GMAIL
}

/**
 * Main Learning Academy – APPSC GROUP-2 Login Screen reproducing the reference design:
 * - Clean "Learning Academy" title at top (no decorative symbols) + top-right Login Help icon only
 * - Vibrant orange-red "APPSC GROUP-2" pill badge below title
 * - Larger, prominent student image carousel with white border, nav arrows, and orange/white dots below
 * - Pill-shaped "Continue with Google" button preserving One-Tap & Standard Google Sign-In
 * - Centered circular "or" separator with tapered orange lines
 * - Soft cream login card with "Email Address" input (no mobile login), Password input with show/hide eye toggle,
 *   prominent teal-turquoise gradient "Sign In" button (Firebase Email/Password Auth), and bottom-right
 *   "Create an Account" and "Forgot Password?" links.
 */
private fun loginConfigColor(value: String, fallback: Color): Color {
    val clean = value.trim().removePrefix("#")
    val raw = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        6 -> Color(0xFF000000L or raw)
        8 -> Color(raw)
        else -> fallback
    }
}

@Composable
fun CandidateGmailLoginContent(
    appId: String,
    appName: String = "",
    initialEmail: String = "",
    onEmailChanged: (String) -> Unit = {},
    onFormFieldInteraction: () -> Unit = {},
    isSigningIn: Boolean = false,
    authLoadingPhase: AuthLoadingPhase = AuthLoadingPhase.IDLE,
    activeAuthFlow: AuthFlowType = AuthFlowType.ONE_TAP,
    isOneTapEnabled: Boolean = GoogleOneTapAuthManager.configState.value.isOneTapEnabledForApp(appId),
    googleAuthError: AuthActionableAlert? = null,
    onDismissGoogleError: () -> Unit = {},
    showDismissGoogleSignIn: Boolean = false,
    onDismissGoogleSignIn: () -> Unit = {},
    onGoogleLogin: () -> Unit,
    onStandardGoogleLogin: () -> Unit = onGoogleLogin,
    onEmailLoginSuccess: (() -> Unit)? = null,
    onEmailLoginClick: () -> Unit = {},
    onCreateAccountClick: () -> Unit = {},
    onForgotPasswordClick: () -> Unit = {},
    onBack: () -> Unit = {},
    onAdminPanelClick: () -> Unit = {},
    onSupportClick: () -> Unit = {},
    loginConfig: LoginHeaderConfigModel = LoginHeaderConfigModel()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    // Keep the MutableState instance stable across keystrokes so IME composing state is never reset
    var email by remember { mutableStateOf(initialEmail) }
    LaunchedEffect(initialEmail) {
        if (initialEmail != email) {
            email = initialEmail
        }
    }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isEmailSigningIn by remember { mutableStateOf(false) }
    var emailAuthPhase by remember { mutableStateOf(AuthLoadingPhase.IDLE) }
    val emailSubmitLock = remember { AtomicBoolean(false) }
    var emailErrorMessage by remember { mutableStateOf<String?>(null) }
    var emailActionableAlert by remember { mutableStateOf<AuthActionableAlert?>(null) }
    var emailFieldFocused by remember { mutableStateOf(false) }
    var passwordFieldFocused by remember { mutableStateOf(false) }

    val anyAuthLoading = isSigningIn || isEmailSigningIn

    fun resetEmailSignInState() {
        isEmailSigningIn = false
        emailAuthPhase = AuthLoadingPhase.IDLE
        emailSubmitLock.set(false)
    }

    LaunchedEffect(isEmailSigningIn) {
        if (isEmailSigningIn) {
            delay(15_000L)
            if (isEmailSigningIn && emailAuthPhase != AuthLoadingPhase.SUCCESS) {
                resetEmailSignInState()
                val cleanEmail = email.trim()
                val timeoutAlert = FirebaseAuthErrorHandler.buildTimeoutAlert(
                    cleanEmail,
                    appName.ifBlank { "Learning Academy" }
                )
                emailErrorMessage = timeoutAlert.message
                emailActionableAlert = timeoutAlert
            }
        }
    }

    val resolvedExamBadgeTitle = remember(appId, appName) {
        val activeApp = SampleData.getActiveApp()
        val normalizedId = TenantAuthManager.normalizeInternalAppId(appId)
        val rawTitle = when {
            normalizedId == com.example.model.TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID -> "APPSC GROUP-2"
            appName.contains("APPSC", ignoreCase = true) && appName.contains("Group", ignoreCase = true) -> "APPSC GROUP-2"
            activeApp.shortName.isNotBlank() -> activeApp.shortName.uppercase()
            appName.isNotBlank() -> appName.substringBefore("(").trim().uppercase()
            activeApp.name.isNotBlank() -> activeApp.name.substringBefore("(").trim().uppercase()
            else -> "APPSC GROUP-2"
        }
        rawTitle.ifBlank { "APPSC GROUP-2" }
    }

    fun performInlineEmailSignIn() {
        if (anyAuthLoading) return
        // Preserve standalone caller compatibility when onEmailLoginClick is wired without onEmailLoginSuccess
        if (onEmailLoginSuccess == null && email.isBlank() && password.isBlank()) {
            onEmailLoginClick()
            return
        }
        if (!emailSubmitLock.compareAndSet(false, true)) return
        focusManager.clearFocus()

        val cleanEmail = email.trim()
        val effectiveAppName = appName.ifBlank { resolvedExamBadgeTitle }

        if (cleanEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            emailSubmitLock.set(false)
            emailErrorMessage = "Please enter a valid email address."
            return
        }
        if (password.length < 6) {
            emailSubmitLock.set(false)
            emailErrorMessage = "Please enter your password (at least 6 characters)."
            return
        }

        isEmailSigningIn = true
        emailAuthPhase = AuthLoadingPhase.VERIFYING
        emailErrorMessage = null
        emailActionableAlert = null
        onEmailChanged(cleanEmail)

        val tenantAuth = try {
            FirebaseSyncManager.getCentralAuth(context)
        } catch (e: Exception) {
            resetEmailSignInState()
            val alert = FirebaseAuthErrorHandler.classifyAuthException(e, cleanEmail, effectiveAppName)
            emailErrorMessage = alert.message
            if (alert.showGoogleSignInAction) emailActionableAlert = alert
            return
        }

        val currentUser = tenantAuth.currentUser
        val hasGoogleOnlySameTenant = currentUser != null &&
            currentUser.email.equals(cleanEmail, ignoreCase = true) &&
            TenantAuthManager.isUserValidForActiveTenant(currentUser, appId, context) &&
            currentUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } &&
            currentUser.providerData.none { it.providerId == EmailAuthProvider.PROVIDER_ID }

        if (hasGoogleOnlySameTenant) {
            resetEmailSignInState()
            val alert = FirebaseAuthErrorHandler.buildGoogleLinkedDetectedAlert(cleanEmail, effectiveAppName)
            emailErrorMessage = alert.message
            emailActionableAlert = alert
            return
        }

        try {
            if (tenantAuth.currentUser != null &&
                !com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(context, tenantAuth.currentUser)
            ) {
                try {
                    tenantAuth.signOut()
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            resetEmailSignInState()
            emailErrorMessage = "Unable to configure authentication: ${e.localizedMessage ?: "Please try again."}"
            return
        }

        val taskHandled = AtomicBoolean(false)
        FirebaseSyncManager.signInWithEmailThenLegacy(
            appId = appId,
            context = context,
            email = cleanEmail,
            password = password,
            primaryAuth = tenantAuth,
            onSuccess = { signedInUser ->
                if (!taskHandled.compareAndSet(false, true)) return@signInWithEmailThenLegacy
                emailAuthPhase = AuthLoadingPhase.PREPARING_WORKSPACE
                CandidateFirebaseAuthHelper.finalizeAuthenticatedUserSession(
                    firebaseUser = signedInUser,
                    fallbackEmail = cleanEmail,
                    fallbackName = signedInUser?.displayName ?: "",
                    appId = appId,
                    appName = effectiveAppName,
                    onComplete = {
                        emailAuthPhase = AuthLoadingPhase.SUCCESS
                        isEmailSigningIn = false
                        emailSubmitLock.set(false)
                        onEmailLoginSuccess?.invoke()
                    },
                    onTenantValidationFailed = { err ->
                        resetEmailSignInState()
                        emailErrorMessage = err
                    }
                )
            },
            onFailure = { ex ->
                if (!taskHandled.compareAndSet(false, true)) return@signInWithEmailThenLegacy
                resetEmailSignInState()
                val knownLocalTenantUser = SampleData.findUserByGmail(cleanEmail, appId) != null
                val alert = FirebaseAuthErrorHandler.classifyAuthException(
                    exception = ex,
                    email = cleanEmail,
                    appName = effectiveAppName,
                    isGoogleAccountKnownInTenant = knownLocalTenantUser,
                    isSignUpFlow = false
                )
                emailErrorMessage = alert.message
                if (alert.showGoogleSignInAction || alert.isGoogleAccountConflict) {
                    emailActionableAlert = alert
                }
                if (alert.showGoogleSignInAction && !alert.isGoogleAccountConflict) {
                    try {
                        @Suppress("DEPRECATION")
                        tenantAuth.fetchSignInMethodsForEmail(cleanEmail)
                            .addOnSuccessListener { methodsResult ->
                                val methods = methodsResult.signInMethods.orEmpty()
                                if (GoogleAuthProvider.GOOGLE_SIGN_IN_METHOD in methods &&
                                    EmailAuthProvider.EMAIL_PASSWORD_SIGN_IN_METHOD !in methods
                                ) {
                                    val confirmedAlert = FirebaseAuthErrorHandler.buildGoogleLinkedDetectedAlert(
                                        cleanEmail,
                                        effectiveAppName
                                    )
                                    emailErrorMessage = confirmedAlert.message
                                    emailActionableAlert = confirmedAlert
                                }
                            }
                    } catch (_: Exception) {}
                }
            }
        )
    }

    val customStyle = loginConfig.useCustomStyling
    val royalNavy = if (customStyle) {
        loginConfigColor(loginConfig.headerTitleColorHex, Color(0xFF0A2B7E))
    } else {
        Color(0xFF0A2B7E)
    }
    val vibrantOrange = if (customStyle) {
        loginConfigColor(loginConfig.cardBorderColorHex, Color(0xFFEF6A1F))
    } else {
        Color(0xFFEF6A1F)
    }
    val softDividerOrange = if (customStyle) {
        loginConfigColor(loginConfig.googleBtnBorderColorHex, Color(0xFFF39652))
    } else {
        Color(0xFFF39652)
    }
    val examBadgeGradient = remember {
        Brush.verticalGradient(
            listOf(
                Color(0xFFFA7A1E),
                Color(0xFFE7490E),
                Color(0xFFC82803)
            )
        )
    }
    val signInButtonGradient = remember {
        Brush.verticalGradient(
            listOf(
                Color(0xFF15CBBF),
                Color(0xFF04968F),
                Color(0xFF006B6C)
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val viewportHeight = maxHeight
        val isCompactHeight = maxHeight < 700.dp
        val isTabletOrDesktop = maxWidth >= 600.dp

        val maxContentWidth = loginScreenMaxContentWidth(maxWidth)
        val horizontalPadding = loginScreenHorizontalPadding(maxWidth)
        val verticalPadding = when {
            isTabletOrDesktop -> 20.dp
            isCompactHeight -> 10.dp
            else -> 14.dp
        }
        val sectionGap = when {
            isTabletOrDesktop -> 14.dp
            isCompactHeight -> 10.dp
            else -> 12.dp
        }
        val carouselHeight = loginScreenCarouselHeight(maxWidth, viewportHeight)
        val titleFontSize = when {
            isTabletOrDesktop -> 34.sp
            isCompactHeight -> 27.sp
            else -> 30.sp
        }
        val badgeFontSize = when {
            isTabletOrDesktop -> 23.sp
            isCompactHeight -> 19.sp
            else -> 21.sp
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .testTag("candidate_login_screen"),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = maxContentWidth),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(sectionGap)
                ) {
                    // 1. HEADER: Centered "Learning Academy" (no decorative symbols) + top-right Login Help icon only
                    Box(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (customStyle) {
                                    loginConfig.cardTitle.ifBlank { stringResource(R.string.login_brand_title) }
                                } else {
                                    stringResource(R.string.login_brand_title)
                                },
                                color = royalNavy,
                                fontSize = titleFontSize,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 52.dp)
                                    .testTag("login_brand_title")
                            )

                            Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 9.dp))

                            // APPSC GROUP-2 Vibrant Orange-Red Pill Badge with White Border
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Transparent,
                                border = BorderStroke(2.2.dp, Color.White),
                                shadowElevation = 6.dp,
                                modifier = Modifier.testTag("login_exam_badge")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(examBadgeGradient)
                                        .padding(
                                            horizontal = if (isTabletOrDesktop) 36.dp else 30.dp,
                                            vertical = if (isCompactHeight) 7.dp else 9.dp
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (customStyle) {
                                            loginConfig.loginBadgeText.ifBlank { resolvedExamBadgeTitle }
                                        } else {
                                            resolvedExamBadgeTitle
                                        },
                                        color = Color.White,
                                        fontSize = badgeFontSize,
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.8.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (showDismissGoogleSignIn) {
                            IconButton(
                                onClick = onDismissGoogleSignIn,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("google_one_tap_dismiss_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White,
                                    border = BorderStroke(1.8.dp, vibrantOrange),
                                    shadowElevation = 5.dp,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss Google sign-in",
                                            tint = royalNavy,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Login Help Icon ONLY at Top-Right Corner (48dp accessible touch target)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(CircleShape)
                                .clickable { onSupportClick() }
                                .testTag("login_help_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                border = BorderStroke(1.8.dp, vibrantOrange),
                                shadowElevation = 5.dp,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.SupportAgent,
                                        contentDescription = stringResource(R.string.login_help_content_description),
                                        tint = royalNavy,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2. LARGER, PROMINENT STUDENT IMAGE CAROUSEL (with nav arrows & centered dots below)
                    if (!customStyle || loginConfig.isCarouselEnabled) {
                        AuthHeritageCarouselSection(
                            appId = appId,
                            carouselHeight = if (customStyle) {
                                loginConfig.carouselHeightDp.coerceIn(120, 320).dp
                            } else {
                                carouselHeight
                            },
                            compactMode = false,
                            initialPageIndex = 0,
                            referenceStyle = true,
                            autoScrollDelayMs = if (customStyle) {
                                loginConfig.carouselAutoScrollMs.coerceIn(1500L, 15000L)
                            } else {
                                LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS
                            }
                        )
                    }

                    // 3. CONTINUE WITH GOOGLE BUTTON
                    val googleButtonScale by animateFloatAsState(
                        targetValue = if (isSigningIn) 0.985f else 1f,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                        label = "googleBtnScale"
                    )

                    Surface(
                        onClick = {
                            if (!anyAuthLoading) {
                                if (isOneTapEnabled) {
                                    onGoogleLogin()
                                } else {
                                    onStandardGoogleLogin()
                                }
                            }
                        },
                        enabled = !anyAuthLoading,
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFFFFDF9),
                        border = BorderStroke(1.8.dp, vibrantOrange),
                        shadowElevation = if (isSigningIn) 2.dp else 5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isTabletOrDesktop) 56.dp else 54.dp)
                            .graphicsLayer {
                                scaleX = googleButtonScale
                                scaleY = googleButtonScale
                            }
                            .testTag(if (isOneTapEnabled) "google_one_tap_button" else "google_sign_in_button")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            LuxurySilkShimmerOverlay(
                                active = isSigningIn && authLoadingPhase != AuthLoadingPhase.SUCCESS,
                                shimmerColor = Color(0xFFFFF4E4),
                                modifier = Modifier.matchParentSize()
                            )

                            AnimatedContent(
                                targetState = Pair(isSigningIn, authLoadingPhase),
                                transitionSpec = {
                                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                                },
                                label = "googleButtonLabelTransition"
                            ) { (loading, phase) ->
                                if (loading) {
                                    val activeLabel = when (phase) {
                                        AuthLoadingPhase.OPENING_PROMPT ->
                                            if (isOneTapEnabled) "Opening Google One-Tap…" else "Opening Google Picker…"
                                        AuthLoadingPhase.VERIFYING -> "Verifying with Google…"
                                        AuthLoadingPhase.PREPARING_WORKSPACE -> "Opening workspace…"
                                        AuthLoadingPhase.SUCCESS -> "Signed in securely"
                                        AuthLoadingPhase.IDLE -> "Authenticating with Google..."
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    ) {
                                        if (phase == AuthLoadingPhase.SUCCESS) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Signed in",
                                                tint = Color(0xFF04968F),
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .testTag("google_login_loading_spinner")
                                            )
                                        } else {
                                            PremiumGoogleSignInProgress(modifier = Modifier.size(20.dp))
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = activeLabel,
                                            color = if (phase == AuthLoadingPhase.SUCCESS) Color(0xFF04968F) else royalNavy,
                                            fontSize = 15.sp,
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp)
                                    ) {
                                        GoogleMultiColorLogo(modifier = Modifier.size(26.dp))
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(1.2.dp)
                                                .height(24.dp)
                                                .background(softDividerOrange)
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Text(
                                            text = if (customStyle) {
                                                loginConfig.googleButtonText.ifBlank {
                                                    stringResource(R.string.login_continue_with_google)
                                                }
                                            } else {
                                                stringResource(R.string.login_continue_with_google)
                                            },
                                            color = royalNavy,
                                            fontSize = 17.sp,
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Inline Google Auth error banner (only visible when an error occurs)
                    LuxuryAuthErrorBanner(
                        alert = googleAuthError,
                        onDismiss = onDismissGoogleError
                    )

                    // 4. CENTERED "or" SEPARATOR WITH TAPERED ORANGE LINES
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .testTag("login_or_separator"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, Color(0xFFF06A1A))
                                    )
                                )
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .padding(horizontal = 10.dp)
                                .size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.login_or_separator),
                                    color = royalNavy,
                                    fontSize = 14.5.sp,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFF06A1A), Color.Transparent)
                                    )
                                )
                        )
                    }

                    // 5. SOFT CREAM EMAIL & PASSWORD SIGN-IN CARD
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color(0xFFFFF8EE).copy(alpha = 0.94f),
                        border = BorderStroke(1.6.dp, Color.White.copy(alpha = 0.92f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_email_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (isTabletOrDesktop) 22.dp else 16.dp,
                                    vertical = if (isCompactHeight) 14.dp else 18.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 10.dp else 12.dp)
                        ) {
                            // EMAIL ADDRESS INPUT (Strictly Email Address — NO mobile number login)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White,
                                border = BorderStroke(
                                    width = if (emailFieldFocused) 1.6.dp else 1.2.dp,
                                    color = if (emailFieldFocused) vibrantOrange else Color(0xFFE7D7C4)
                                ),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MailOutline,
                                        contentDescription = stringResource(R.string.login_email_placeholder),
                                        tint = Color(0xFFEF5B14),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(1.2.dp)
                                            .height(24.dp)
                                            .background(softDividerOrange)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (email.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.login_email_placeholder),
                                                color = Color(0xFF7B736A),
                                                fontSize = 15.5.sp,
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = email,
                                            onValueChange = { updated ->
                                                email = updated
                                                onEmailChanged(updated)
                                                emailErrorMessage = null
                                            },
                                            enabled = !anyAuthLoading,
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = Color(0xFF1E293B),
                                                fontSize = 15.5.sp,
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            cursorBrush = SolidColor(vibrantOrange),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Email,
                                                imeAction = ImeAction.Next
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onFocusChanged {
                                                    emailFieldFocused = it.isFocused
                                                    if (it.isFocused) onFormFieldInteraction()
                                                }
                                                .testTag("login_email_input")
                                        )
                                    }
                                }
                            }

                            // PASSWORD INPUT WITH SHOW/HIDE TOGGLE
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White,
                                border = BorderStroke(
                                    width = if (passwordFieldFocused) 1.6.dp else 1.2.dp,
                                    color = if (passwordFieldFocused) vibrantOrange else Color(0xFFE7D7C4)
                                ),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 16.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = stringResource(R.string.login_password_placeholder),
                                        tint = Color(0xFFEF5B14),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(1.2.dp)
                                            .height(24.dp)
                                            .background(softDividerOrange)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (password.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.login_password_placeholder),
                                                color = Color(0xFF7B736A),
                                                fontSize = 15.5.sp,
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = password,
                                            onValueChange = { updated ->
                                                password = updated
                                                emailErrorMessage = null
                                            },
                                            enabled = !anyAuthLoading,
                                            singleLine = true,
                                            visualTransformation = if (showPassword) {
                                                VisualTransformation.None
                                            } else {
                                                PasswordVisualTransformation()
                                            },
                                            textStyle = TextStyle(
                                                color = Color(0xFF1E293B),
                                                fontSize = 15.5.sp,
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            cursorBrush = SolidColor(vibrantOrange),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = { performInlineEmailSignIn() }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onFocusChanged {
                                                    passwordFieldFocused = it.isFocused
                                                    if (it.isFocused) onFormFieldInteraction()
                                                }
                                                .testTag("login_password_input")
                                        )
                                    }
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        enabled = !anyAuthLoading,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("login_password_visibility_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (showPassword) {
                                                stringResource(R.string.login_hide_password_cd)
                                            } else {
                                                stringResource(R.string.login_show_password_cd)
                                            },
                                            tint = Color(0xFF5B6472),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }

                            // Inline Email Sign-In Error Message (if validation or Firebase Auth fails)
                            if (!emailErrorMessage.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_email_error_banner")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = Color(0xFFB91C1C),
                                                modifier = Modifier
                                                    .padding(top = 1.dp)
                                                    .size(16.dp)
                                            )
                                            Text(
                                                text = emailErrorMessage.orEmpty(),
                                                color = Color(0xFF991B1B),
                                                fontSize = 12.5.sp,
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 17.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (emailActionableAlert?.showGoogleSignInAction == true) {
                                            TextButton(
                                                onClick = {
                                                    emailErrorMessage = null
                                                    emailActionableAlert = null
                                                    onStandardGoogleLogin()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.align(Alignment.End)
                                            ) {
                                                Text(
                                                    text = "Use Google Sign-In instead",
                                                    color = royalNavy,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // PROMINENT TEAL-TURQUOISE GRADIENT "Sign In" BUTTON
                            Surface(
                                onClick = { performInlineEmailSignIn() },
                                enabled = !anyAuthLoading,
                                shape = RoundedCornerShape(50),
                                color = Color.Transparent,
                                border = BorderStroke(2.dp, Color.White),
                                shadowElevation = if (isEmailSigningIn) 2.dp else 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isTabletOrDesktop) 56.dp else 54.dp)
                                    .testTag("email_login_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(signInButtonGradient),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isEmailSigningIn) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            PremiumRainbowLoader(
                                                size = RainbowLoaderSize.SMALL,
                                                customDiameter = 22.dp,
                                                showHaloBackdrop = false,
                                                contentDesc = "Signing in",
                                                testTag = "email_login_loading_spinner"
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = stringResource(R.string.login_signing_in_label),
                                                color = Color.White,
                                                fontSize = 16.5.sp,
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Login,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = stringResource(R.string.login_sign_in_button),
                                                color = Color.White,
                                                fontSize = 18.sp,
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.3.sp
                                            )
                                        }
                                    }
                                }
                            }

                            // BOTTOM-RIGHT ALIGNED SMALL LINKS: Create an Account | Forgot Password?
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !anyAuthLoading) {
                                            onEmailChanged(email.trim())
                                            onCreateAccountClick()
                                        }
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 6.dp)
                                        .testTag("create_account_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PersonAddAlt,
                                        contentDescription = null,
                                        tint = royalNavy,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = stringResource(R.string.login_create_account_link),
                                        color = royalNavy,
                                        fontSize = 12.5.sp,
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .width(1.2.dp)
                                        .height(14.dp)
                                        .background(vibrantOrange)
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !anyAuthLoading) {
                                            onEmailChanged(email.trim())
                                            onForgotPasswordClick()
                                        }
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 6.dp)
                                        .testTag("forgot_password_link")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = royalNavy,
                                        modifier = Modifier.size(14.5.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = stringResource(R.string.login_forgot_password_link),
                                        color = royalNavy,
                                        fontSize = 12.5.sp,
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        emailActionableAlert?.let { alert ->
            AuthActionableAlertDialog(
                alert = alert,
                onDismiss = { emailActionableAlert = null },
                onSignInWithGoogle = { prefillEmail ->
                    onEmailChanged(prefillEmail)
                    emailActionableAlert = null
                    emailErrorMessage = null
                    onStandardGoogleLogin()
                },
                onResetPassword = { prefillEmail ->
                    onEmailChanged(prefillEmail)
                    emailActionableAlert = null
                    emailErrorMessage = null
                    onForgotPasswordClick()
                }
            )
        }
    }
}

@Composable
fun FeatureBadgeItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
    }
}


