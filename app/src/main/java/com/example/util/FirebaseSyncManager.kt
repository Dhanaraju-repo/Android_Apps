package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.example.data.SampleData
import com.example.model.AdminNotificationModel
import com.example.model.AnimationEngineConfig
import com.example.model.AppWallpaperModel
import com.example.model.CardBorderConfig
import com.example.model.CardImageConfigModel
import com.example.model.CategoryContentCounts
import com.example.model.CurrentAffair
import com.example.model.CurrentAffairsAuditLog
import com.example.model.CurrentAffairsDepartmentConfig
import com.example.model.DrawerConfig
import com.example.model.DynamicThemeConfigModel
import com.example.model.LegalDocument
import com.example.model.LiveDashboardConfig
import com.example.model.LoginHeaderConfigModel
import com.example.model.LegalDocStatus
import com.example.model.LegalDocType
import com.example.model.MonthlyCaCardAppearanceConfig
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.PdfCardAppearanceConfig
import com.example.model.PdfCardDesignAuthGuard
import com.example.model.PdfDocumentModel
import com.example.model.PlanStatus
import com.example.model.PromotionalPosterModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.SubscriptionPlan
import com.example.model.SupportFaq
import com.example.model.TenantAuthBinding
import com.example.model.ExamContentSourceModel
import com.example.model.TopBarConfig
import com.example.model.TranslationVisibilityConfig
import com.example.model.UserProfileModel
import com.example.model.LinkedPageVersion
import com.example.model.WebUrlContentModel
import com.example.repository.AppRepository
import com.example.repository.toEntity
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Central Firebase Authentication, Named-Database Firestore, and Cloud Storage synchronization
 * engine for multi-tenant APPSC / competitive exam apps.
 */
object FirebaseSyncManager {
    private const val TAG = "FirebaseSyncManager"

    const val ADMIN_EMAIL: String = "sobhadhanaraju2@gmail.com"
    const val FIRESTORE_DATABASE_ID: String = "(default)"

    val masterSyncScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gson = Gson()

    private val _isSyncingState = mutableStateOf(false)
    val isSyncingState: State<Boolean> get() = _isSyncingState

    private val _lastSyncStatusState = mutableStateOf("Synced")
    val lastSyncStatusState: State<String> get() = _lastSyncStatusState

    private val activeListeners = ConcurrentHashMap<String, ListenerRegistration>()
    private val categoryCountsFlows = ConcurrentHashMap<String, SharedFlow<CategoryContentCounts>>()
    private val initializedCategoryCountApps = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var activeAdminConfigAppId: String? = null
    @Volatile
    private var activeAdminConfigIsAdmin: Boolean = false
    @Volatile
    private var activeAdminConfigUid: String? = null

    data class StorageExceptionDiagnosis(
        val userFriendlyMessage: String,
        val isBucketMissing: Boolean = false,
        val errorCode: Int = 0
    )

    data class ValidatedPdfMetadata(
        val isValid: Boolean,
        val fileName: String = "",
        val sizeBytes: Long = 0L,
        val errorMessage: String? = null
    )

    data class UploadedCloudMediaMetadata(
        val downloadUrl: String,
        val storagePath: String,
        val verifiedSizeBytes: Long = 0L
    )

    private fun ensureFirebaseInitialized(context: Context? = null): FirebaseApp? {
        val ctx = context ?: SampleData.getAppContext()
        return try {
            FirebaseApp.getInstance()
        } catch (_: IllegalStateException) {
            if (ctx != null) {
                try {
                    FirebaseApp.initializeApp(ctx.applicationContext)
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    val auth: FirebaseAuth
        get() {
            val app = ensureFirebaseInitialized()
            return if (app != null) FirebaseAuth.getInstance(app) else FirebaseAuth.getInstance()
        }

    val firestore: FirebaseFirestore
        get() {
            val app = ensureFirebaseInitialized()
            return if (app != null) {
                FirebaseFirestore.getInstance(app, FIRESTORE_DATABASE_ID)
            } else {
                FirebaseFirestore.getInstance(FIRESTORE_DATABASE_ID)
            }
        }

    val storage: FirebaseStorage
        get() {
            val app = ensureFirebaseInitialized()
            return if (app != null) FirebaseStorage.getInstance(app) else FirebaseStorage.getInstance()
        }

    fun getTenantAuth(appId: String, context: Context? = null): FirebaseAuth {
        ensureFirebaseInitialized(context)
        val instance = auth
        TenantAuthManager.configureAuthForTenant(
            auth = instance,
            appIdOverride = appId,
            context = context
        )
        return instance
    }

    fun getCentralAuth(context: Context? = null): FirebaseAuth {
        ensureFirebaseInitialized(context)
        return CentralIdentityAuthManager.getAuth(context)
    }

    fun getLegacyTenantAuth(appId: String, context: Context? = null): FirebaseAuth {
        ensureFirebaseInitialized(context)
        val instance = auth
        TenantAuthManager.configureAuthForTenant(
            auth = instance,
            appIdOverride = appId,
            context = context
        )
        return instance
    }

    private val LEGACY_EMAIL_FALLBACK_CODES = setOf(
        "ERROR_USER_NOT_FOUND",
        "USER_NOT_FOUND",
        "ERROR_WRONG_PASSWORD",
        "WRONG_PASSWORD",
        "ERROR_INVALID_CREDENTIAL",
        "INVALID_CREDENTIAL",
        "ERROR_INVALID_LOGIN_CREDENTIALS",
        "INVALID_LOGIN_CREDENTIALS"
    )

    fun signInWithEmailThenLegacy(
        appId: String,
        context: Context?,
        email: String,
        password: String,
        primaryAuth: FirebaseAuth,
        onSuccess: (FirebaseUser?) -> Unit,
        onFailure: (Exception?) -> Unit
    ) {
        primaryAuth.signInWithEmailAndPassword(email, password).addOnCompleteListener { task ->
            if (task.isSuccessful) {
                onSuccess(task.result?.user ?: primaryAuth.currentUser)
                return@addOnCompleteListener
            }
            val code = FirebaseAuthErrorHandler.extractErrorCode(task.exception)
            if (code !in LEGACY_EMAIL_FALLBACK_CODES) {
                onFailure(task.exception as? Exception)
                return@addOnCompleteListener
            }
            val legacy = try {
                getLegacyTenantAuth(appId, context)
            } catch (error: Exception) {
                onFailure(task.exception as? Exception ?: error)
                return@addOnCompleteListener
            }
            legacy.signInWithEmailAndPassword(email, password).addOnCompleteListener { legacyTask ->
                if (legacyTask.isSuccessful) {
                    onSuccess(legacyTask.result?.user ?: legacy.currentUser)
                } else {
                    onFailure(legacyTask.exception as? Exception ?: task.exception as? Exception)
                }
            }
        }
    }

    fun signInWithCredentialThenLegacy(
        appId: String,
        context: Context?,
        credential: com.google.firebase.auth.AuthCredential,
        primaryAuth: FirebaseAuth,
        knownLocalUser: Boolean,
        skipPrimaryAttempt: Boolean = false,
        onSuccess: (FirebaseUser?) -> Unit,
        onFailure: (Exception?) -> Unit
    ) {
        fun tryLegacyAuth(primaryException: Exception?) {
            val legacy = try {
                getLegacyTenantAuth(appId, context)
            } catch (error: Exception) {
                onFailure(primaryException ?: error)
                return
            }
            legacy.signInWithCredential(credential).addOnCompleteListener { legacyTask ->
                val user = legacyTask.result?.user ?: legacy.currentUser
                if (!legacyTask.isSuccessful || user == null) {
                    onFailure(legacyTask.exception as? Exception ?: primaryException)
                    return@addOnCompleteListener
                }
                val createdAt = user.metadata?.creationTimestamp ?: 0L
                val justCreated = createdAt > 0L && System.currentTimeMillis() - createdAt < 20_000L
                if (justCreated && !knownLocalUser) {
                    user.delete().addOnCompleteListener {
                        try {
                            legacy.signOut()
                        } catch (_: Exception) {
                        }
                        onFailure(IllegalStateException("New accounts must use the shared identity project. Email registration does not create a per-app account."))
                    }
                    return@addOnCompleteListener
                }
                onSuccess(user)
            }
        }

        if (skipPrimaryAttempt) {
            tryLegacyAuth(null)
            return
        }

        primaryAuth.signInWithCredential(credential).addOnCompleteListener { task ->
            if (task.isSuccessful) {
                onSuccess(task.result?.user ?: primaryAuth.currentUser)
                return@addOnCompleteListener
            }
            tryLegacyAuth(task.exception as? Exception)
        }
    }

    fun isCurrentSessionSingleAdmin(context: Context? = SampleData.getAppContext()): Boolean {
        return try {
            AdminAuthorizationManager.isAuthorizedAdminSession(context)
        } catch (_: Exception) {
            false
        }
    }

    fun diagnoseStorageException(
        exception: Throwable,
        bucket: String?,
        storagePath: String?
    ): StorageExceptionDiagnosis {
        val storageEx = (exception as? StorageException)
            ?: (exception.cause as? StorageException)
        val code = storageEx?.errorCode ?: 0
        val httpCode = storageEx?.httpResultCode ?: 0
        val rawMsg = exception.message.orEmpty()
        val isBucketMissing = httpCode == 404 &&
            (rawMsg.contains("bucket", ignoreCase = true) ||
                code == StorageException.ERROR_BUCKET_NOT_FOUND ||
                code == StorageException.ERROR_PROJECT_NOT_FOUND)
        val friendly = when {
            isBucketMissing ->
                "Firebase Storage bucket '${bucket.orEmpty()}' is not provisioned or could not be found."
            code == StorageException.ERROR_NOT_AUTHORIZED || httpCode == 403 ->
                "Permission denied uploading to '${storagePath.orEmpty()}'. Sign in with the authorized Single-Admin account."
            code == StorageException.ERROR_NOT_AUTHENTICATED || httpCode == 401 ->
                "Authentication required before uploading to Firebase Storage."
            code == StorageException.ERROR_QUOTA_EXCEEDED ->
                "Firebase Storage quota exceeded for bucket '${bucket.orEmpty()}'."
            code == StorageException.ERROR_CANCELED ->
                "Upload was cancelled."
            else ->
                rawMsg.ifBlank { "Firebase Storage operation failed." }
        }
        return StorageExceptionDiagnosis(
            userFriendlyMessage = friendly,
            isBucketMissing = isBucketMissing,
            errorCode = code
        )
    }

    fun validateCurrentAffairsPdfUri(context: Context, uri: Uri): ValidatedPdfMetadata {
        return try {
            var resolvedName = uri.lastPathSegment?.substringAfterLast('/') ?: "current_affairs.pdf"
            var resolvedSize = -1L

            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val file = File(uri.path!!)
                if (!file.exists() || !file.isFile) {
                    return ValidatedPdfMetadata(
                        isValid = false,
                        fileName = resolvedName,
                        sizeBytes = 0L,
                        errorMessage = "Selected PDF file does not exist."
                    )
                }
                resolvedName = file.name
                resolvedSize = file.length()
            } else {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx != -1) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { resolvedName = it }
                        }
                        if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) {
                            resolvedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }

            val headerBytes = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                File(uri.path!!).inputStream().use { stream ->
                    val buf = ByteArray(64)
                    val read = stream.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArray(64)
                    val read = stream.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                } ?: ByteArray(0)
            }

            if (resolvedSize <= 0L) {
                resolvedSize = headerBytes.size.toLong()
            }
            if (headerBytes.size < 5) {
                return ValidatedPdfMetadata(
                    isValid = false,
                    fileName = resolvedName,
                    sizeBytes = resolvedSize.coerceAtLeast(0L),
                    errorMessage = "Selected file is empty or too small to be a valid PDF."
                )
            }
            val headerPrefix = String(headerBytes, 0, minOf(headerBytes.size, 16), StandardCharsets.US_ASCII)
            if (!headerPrefix.startsWith("%PDF-")) {
                return ValidatedPdfMetadata(
                    isValid = false,
                    fileName = resolvedName,
                    sizeBytes = resolvedSize.coerceAtLeast(0L),
                    errorMessage = "Invalid PDF file: missing required '%PDF-' magic header."
                )
            }
            ValidatedPdfMetadata(
                isValid = true,
                fileName = resolvedName,
                sizeBytes = resolvedSize.coerceAtLeast(1L),
                errorMessage = null
            )
        } catch (e: Exception) {
            ValidatedPdfMetadata(
                isValid = false,
                fileName = uri.lastPathSegment.orEmpty(),
                sizeBytes = 0L,
                errorMessage = e.message ?: "Unable to read PDF file."
            )
        }
    }

    /**
     * Bumps the Firestore live content version on /apps/{appId} so connected Student devices
     * receive real-time refresh signals whenever Admin publishes R2 assets, MCQ JSON, or PDFs.
     */
    fun bumpLiveContentVersion(
        appId: String,
        section: String,
        contentKey: String = "",
        contentUrl: String = ""
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                val now = System.currentTimeMillis()
                val versionPayload = hashMapOf<String, Any>(
                    "liveContentVersion" to now,
                    "liveContentUpdatedAt" to now,
                    "liveContentSection" to section,
                    "storageProvider" to "cloudflare_r2"
                ).apply {
                    if (contentKey.isNotBlank()) put("latestContentKey", contentKey)
                    if (contentUrl.isNotBlank()) put("latestContentUrl", contentUrl)
                }
                firestore.collection("apps")
                    .document(cleanAppId)
                    .set(versionPayload, SetOptions.merge())
                    .await()
                Log.d(TAG, "Bumped Firestore liveContentVersion=$now ($section) for $cleanAppId")
            } catch (e: Exception) {
                Log.w(TAG, "Unable to bump liveContentVersion for $appId: ${e.message}")
            }
        }
    }

    suspend fun uploadCurrentAffairsImageAndAwait(
        appId: String,
        imageUri: Uri,
        folderSegment: String = "articles",
        fileName: String = "ca_image.jpg",
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedCloudMediaMetadata> = withContext(Dispatchers.IO) {
        try {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
            val requestedName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "ca_image.jpg" }
            val safeName = "${requestedName.substringBeforeLast('.', requestedName)}.jpg"
            val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(8)
            val storagePath = "apps/$cleanAppId/current_affairs/$folderSegment/${System.currentTimeMillis()}_${uniqueSuffix}_$safeName"
            val appContext = SampleData.getAppContext() ?: firestore.app.applicationContext
            val imageBytes = ImageStorageManager.prepareImageBytes(appContext, imageUri)
            val mimeType = "image/jpeg"

            val uploaded = CloudflareR2Client.uploadAssetBytes(
                objectKey = storagePath,
                bytes = imageBytes,
                contentType = mimeType,
                appId = cleanAppId,
                tenantId = tenantId,
                onProgress = onProgress
            )
            bumpLiveContentVersion(cleanAppId, "current_affairs_image", storagePath, uploaded.url)
            onProgress(100f)
            Result.success(UploadedCloudMediaMetadata(
                downloadUrl = uploaded.url,
                storagePath = storagePath,
                verifiedSizeBytes = uploaded.sizeBytes.coerceAtLeast(0L)
            ))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun uploadCurrentAffairsModulePdfAndAwait(
        context: Context,
        appId: String,
        month: String,
        year: String,
        pdfUri: Uri,
        folderSegment: String = "monthly",
        targetScope: String = "",
        targetAppIds: List<String> = emptyList(),
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedCloudMediaMetadata> = withContext(Dispatchers.IO) {
        val validation = validateCurrentAffairsPdfUri(context, pdfUri)
        if (!validation.isValid) {
            return@withContext Result.failure(
                IllegalArgumentException(validation.errorMessage ?: "Invalid PDF file.")
            )
        }
        runCatching {
            val appContext = context.applicationContext
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
            val safeFile = validation.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "module.pdf" }
            val safeMonth = month.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
            val safeYear = year.trim().replace(Regex("[^0-9]"), "").ifBlank { "2026" }
            val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(8)
            val uniqueKey = "${safeYear}_${safeMonth}_${System.currentTimeMillis()}_${uniqueSuffix}_$safeFile"
            val storagePath = "apps/$cleanAppId/current_affairs/$folderSegment/$uniqueKey"

            // Persist durable local copy first so SAF permissions never expire during upload/viewing
            val localCopy = com.example.data.CatalogPersistenceStore.saveLocalPdfFromUri(
                context = appContext,
                docId = "ca_$uniqueKey",
                sourceUri = pdfUri
            )
            val effectiveUri = localCopy?.let { Uri.fromFile(it) } ?: pdfUri
            val effectiveSize = localCopy?.length()?.takeIf { it > 0L } ?: validation.sizeBytes

            val uploaded = CloudflareR2Client.uploadPrivatePdfUri(
                context = appContext,
                objectKey = storagePath,
                pdfUri = effectiveUri,
                totalBytes = effectiveSize,
                appId = cleanAppId,
                tenantId = tenantId,
                targetScope = targetScope,
                targetAppIds = targetAppIds,
                onProgress = { transferred, total ->
                    if (total > 0L) {
                        onProgress(((transferred.toFloat() / total.toFloat()) * 100f).coerceIn(0f, 100f))
                    }
                }
            )
            bumpLiveContentVersion(cleanAppId, "current_affairs_pdf", storagePath, uploaded.url)
            onProgress(100f)
            UploadedCloudMediaMetadata(
                downloadUrl = uploaded.url,
                storagePath = storagePath,
                verifiedSizeBytes = uploaded.sizeBytes.takeIf { it > 0L } ?: effectiveSize
            )
        }
    }

    suspend fun uploadCurrentAffairsPdfStreamingAndAwait(
        context: Context,
        appId: String,
        month: String,
        year: Int,
        pdfUri: Uri,
        isMultiApp: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedCloudMediaMetadata> {
        return uploadCurrentAffairsModulePdfAndAwait(
            context = context,
            appId = appId,
            month = month,
            year = year.toString(),
            pdfUri = pdfUri,
            folderSegment = if (isMultiApp) "universal_monthly" else "monthly",
            targetScope = if (isMultiApp) "ALL_264" else "",
            onProgress = onProgress
        )
    }

    fun uploadPdfCardArtworkToStorage(
        context: Context,
        appId: String,
        tenantId: String,
        imageUri: Uri,
        fileName: String,
        onProgress: (Float) -> Unit = {},
        onSuccess: (downloadUrl: String, storagePath: String, verifiedBytes: Long) -> Unit = { _, _, _ -> },
        onFailure: (StorageExceptionDiagnosis) -> Unit = {}
    ) {
        masterSyncScope.launch {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val safeFile = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "pdf_card_artwork.jpg" }
            val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(8)
            val storagePath = "apps/$cleanAppId/pdf_card_artwork/${System.currentTimeMillis()}_${uniqueSuffix}_$safeFile"
            try {
                if (!PdfCardDesignAuthGuard.isAuthorizedAdmin(context)) {
                    throw SecurityException("Only the authorized Single-Admin account can upload PDF card artwork.")
                }
                val persistedUrl = ImageStorageManager.persistPickedImage(
                    context = context.applicationContext,
                    sourceUri = imageUri,
                    entityType = "pdf_card_artwork",
                    awaitCloudSync = true,
                    appId = cleanAppId
                )
                val actualStoragePath = CdnConfigManager.extractManagedAssetPath(persistedUrl)
                    ?.takeIf { it.isNotBlank() }
                    ?: storagePath
                bumpLiveContentVersion(cleanAppId, "pdf_card_artwork", actualStoragePath, persistedUrl)
                val verifiedBytes = runCatching {
                    context.contentResolver.openAssetFileDescriptor(imageUri, "r")?.use { it.length } ?: 1024L
                }.getOrDefault(1024L).coerceAtLeast(1024L)
                withContext(Dispatchers.Main) {
                    onProgress(100f)
                    onSuccess(persistedUrl, actualStoragePath, verifiedBytes)
                }
            } catch (e: Exception) {
                val diag = StorageExceptionDiagnosis(
                    userFriendlyMessage = e.localizedMessage ?: "Artwork upload failed.",
                    isBucketMissing = false
                )
                withContext(Dispatchers.Main) {
                    onFailure(diag)
                }
            }
        }
    }

    fun uploadProfilePictureToStorage(
        context: Context,
        fileUri: Uri,
        onProgress: (Float) -> Unit = {},
        onSuccess: (String) -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
                val binding = TenantAuthManager.resolveBindingForAppId(appId)
                val tenantId = binding.firebaseAuthTenantId
                val uid = auth.currentUser?.uid
                    ?: throw SecurityException("Please sign in to upload your profile picture.")
                val validated = AppProfilePictureManager.validatePickedImage(context, fileUri).getOrThrow()
                val profileFileName = "profile_${System.currentTimeMillis()}.${validated.extension}"
                val r2StoragePath = "apps/$appId/users/$uid/$profileFileName"
                val finalUrl = CloudflareR2Client.uploadAssetBytes(
                    objectKey = r2StoragePath,
                    bytes = validated.bytes,
                    contentType = validated.contentType,
                    appId = appId,
                    tenantId = tenantId,
                    onProgress = onProgress
                ).url
                withContext(Dispatchers.Main) {
                    onSuccess(finalUrl)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun posterToMap(poster: PromotionalPosterModel): Map<String, Any> {
        val targetAppId = poster.appId.ifBlank { SampleData.currentActiveAppId.value }
        return mapOf(
            "id" to poster.id,
            "appId" to targetAppId,
            "mappedAppIds" to poster.mappedAppIds,
            "posterType" to poster.posterType,
            "title" to poster.title,
            "imageUrl" to poster.imageUrl,
            "promotionalText" to poster.promotionalText,
            "ctaText" to poster.ctaText,
            "offerDetails" to poster.offerDetails,
            "destinationPage" to poster.destinationPage,
            "redirectEnabled" to poster.redirectEnabled,
            "targetPages" to poster.targetPages,
            "targetPlans" to poster.targetPlans,
            "targetUserTypes" to poster.targetUserTypes,
            "startDate" to poster.startDate,
            "startTime" to poster.startTime,
            "endDate" to poster.endDate,
            "endTime" to poster.endTime,
            "priorityOrder" to poster.priorityOrder,
            "isActive" to poster.isActive,
            "isSharedMultiApp" to poster.isSharedMultiApp,
            "showFooter" to poster.showFooter,
            "footerBackgroundEnabled" to poster.footerBackgroundEnabled,
            "footerBackgroundColorHex" to poster.footerBackgroundColorHex,
            "footerBackgroundOpacity" to poster.footerBackgroundOpacity,
            "footerGradientEnabled" to poster.footerGradientEnabled,
            "footerGradientEndColorHex" to poster.footerGradientEndColorHex,
            "footerTextColorHex" to poster.footerTextColorHex,
            "footerAccentColorHex" to poster.footerAccentColorHex,
            "footerButtonTextColorHex" to poster.footerButtonTextColorHex,
            "footerBorderColorHex" to poster.footerBorderColorHex,
            "footerBorderThicknessDp" to poster.footerBorderThicknessDp,
            "footerCornerRadiusDp" to poster.footerCornerRadiusDp,
            "footerPaddingDp" to poster.footerPaddingDp,
            "showFooterLabel" to poster.showFooterLabel,
            "showFooterTitle" to poster.showFooterTitle,
            "showFooterDescription" to poster.showFooterDescription,
            "showFooterButton" to poster.showFooterButton,
            "posterImageBackgroundColorHex" to poster.posterImageBackgroundColorHex,
            "posterImageAspectRatio" to poster.posterImageAspectRatio,
            "posterImageAlignment" to poster.posterImageAlignment,
            "showBottomHeadlines" to poster.showBottomHeadlines,
            "headlineStripBackgroundColorHex" to poster.headlineStripBackgroundColorHex,
            "headlineStripBackgroundOpacity" to poster.headlineStripBackgroundOpacity,
            "headlineSeparatorText" to poster.headlineSeparatorText,
            "updatedAt" to System.currentTimeMillis()
        )
    }

    fun syncPosterToFirestore(poster: PromotionalPosterModel) {
        masterSyncScope.launch {
            try {
                syncPosterToFirestoreAndAwait(poster)
            } catch (e: Exception) {
                Log.w(TAG, "syncPosterToFirestore notice: ${e.message}")
            }
        }
    }

    suspend fun syncPosterToFirestoreAndAwait(poster: PromotionalPosterModel) = withContext(Dispatchers.IO) {
        val appId = TenantAuthManager.normalizeInternalAppId(poster.appId.ifBlank { SampleData.currentActiveAppId.value })
        val payload = posterToMap(poster.copy(appId = appId))
        firestore.collection("apps").document(appId)
            .collection("posters").document(poster.id)
            .set(payload, SetOptions.merge())
            .await()
    }

    fun deletePosterFromFirestore(id: String, appId: String = SampleData.currentActiveAppId.value) {
        masterSyncScope.launch {
            try {
                deletePosterFromFirestoreAndAwait(id, appId)
            } catch (e: Exception) {
                Log.w(TAG, "deletePosterFromFirestore notice: ${e.message}")
            }
        }
    }

    suspend fun deletePosterFromFirestoreAndAwait(
        id: String,
        appId: String = SampleData.currentActiveAppId.value
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        firestore.collection("apps").document(cleanAppId)
            .collection("posters").document(id)
            .delete()
            .await()
    }

    fun syncWallpaperToFirestore(wallpaper: AppWallpaperModel) {
        masterSyncScope.launch {
            try {
                syncWallpaperToFirestoreAndAwait(wallpaper)
            } catch (e: Exception) {
                Log.w(TAG, "syncWallpaperToFirestore notice: ${e.message}")
            }
        }
    }

    suspend fun syncWallpaperToFirestoreAndAwait(wallpaper: AppWallpaperModel) = withContext(Dispatchers.IO) {
        val payload = wallpaper.toFirestoreMap()
        val normalizedTargets = wallpaper.mappedAppIds
            .map { TenantAuthManager.normalizeInternalAppId(it) }
            .filter { it.isNotBlank() }
            .distinct()

        if (normalizedTargets.isEmpty()) {
            // "All Apps": publish to top-level global wallpapers collection FIRST so
            // globalWallpapersReg delivers immediately across all 264 apps.
            firestore.collection("wallpapers").document(wallpaper.id)
                .set(payload, SetOptions.merge())
                .await()
            val allAppIds = SampleData.appsListState
                .map { TenantAuthManager.normalizeInternalAppId(it.id) }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf(TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)) }
                .distinct()
            allAppIds.chunked(400).forEach { chunk ->
                try {
                    val batch = firestore.batch()
                    chunk.forEach { targetId ->
                        batch.set(
                            firestore.collection("apps").document(targetId)
                                .collection("wallpapers").document(wallpaper.id),
                            payload,
                            SetOptions.merge()
                        )
                    }
                    batch.commit().await()
                } catch (mirrorErr: Exception) {
                    Log.w(TAG, "Global wallpaper mirror batch notice (global doc already live): ${mirrorErr.message}")
                }
            }
        } else {
            normalizedTargets.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { targetId ->
                    batch.set(
                        firestore.collection("apps").document(targetId)
                            .collection("wallpapers").document(wallpaper.id),
                        payload,
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
        }
    }

    fun deleteWallpaperFromFirestore(id: String) {
        masterSyncScope.launch {
            try {
                deleteWallpaperFromFirestoreAndAwait(id)
            } catch (e: Exception) {
                Log.w(TAG, "deleteWallpaperFromFirestore notice: ${e.message}")
            }
        }
    }

    suspend fun deleteWallpaperFromFirestoreAndAwait(
        id: String,
        appId: String = SampleData.currentActiveAppId.value
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val existing = SampleData.appWallpapersState.find { it.id == id }
        val targetAppIds = when {
            existing == null -> listOf(cleanAppId)
            existing.mappedAppIds.isEmpty() -> SampleData.appsListState
                .map { TenantAuthManager.normalizeInternalAppId(it.id) }
                .filter { it.isNotBlank() }
                .plus(cleanAppId)
                .distinct()
            else -> existing.mappedAppIds
                .map { TenantAuthManager.normalizeInternalAppId(it) }
                .filter { it.isNotBlank() }
                .plus(cleanAppId)
                .distinct()
        }
        try {
            firestore.collection("wallpapers").document(id).delete().await()
        } catch (_: Exception) {}
        targetAppIds.chunked(400).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { targetId ->
                batch.delete(
                    firestore.collection("apps").document(targetId)
                        .collection("wallpapers").document(id)
                )
            }
            batch.commit().await()
        }
    }

    suspend fun syncCardImageToFirestoreAndAwait(
        config: CardImageConfigModel,
        appId: String = SampleData.currentActiveAppId.value
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val payload = mapOf(
            "id" to config.id,
            "appId" to cleanAppId,
            "cardType" to config.cardType,
            "cardTitle" to config.cardTitle,
            "imageUrl" to config.imageUrl,
            "isEnabled" to config.isEnabled,
            "order" to config.order,
            "mappedAppIds" to config.mappedAppIds,
            "updatedAt" to System.currentTimeMillis()
        )
        firestore.collection("apps").document(cleanAppId)
            .collection("card_images").document(config.id)
            .set(payload, SetOptions.merge())
            .await()
    }

    suspend fun deleteCardImageFromFirestoreAndAwait(
        id: String,
        appId: String = SampleData.currentActiveAppId.value
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        firestore.collection("apps").document(cleanAppId)
            .collection("card_images").document(id)
            .delete()
            .await()
    }

    fun syncSubjectToFirestore(subject: Subject) {
        masterSyncScope.launch {
            try {
                syncSubjectToFirestoreAndAwait(subject)
            } catch (e: Exception) {
                Log.w(TAG, "syncSubjectToFirestore notice: ${e.message}")
            }
        }
    }

    suspend fun syncSubjectToFirestoreAndAwait(subject: Subject) = withContext(Dispatchers.IO) {
        val appId = TenantAuthManager.normalizeInternalAppId(subject.appId.ifBlank { SampleData.currentActiveAppId.value })
        val scoped = subject.copy(appId = appId)
        firestore.collection("apps").document(appId)
            .collection("syllabus").document(scoped.id)
            .set(scoped, SetOptions.merge())
            .await()
    }

    fun deleteSubjectFromFirestore(appId: String, subjectId: String) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("apps").document(cleanAppId)
                    .collection("syllabus").document(subjectId)
                    .delete()
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "deleteSubjectFromFirestore notice: ${e.message}")
            }
        }
    }

    fun syncQuestionModelToFirestore(question: Question) {
        masterSyncScope.launch {
            try {
                val appId = TenantAuthManager.normalizeInternalAppId(question.appId.ifBlank { SampleData.currentActiveAppId.value })
                val scoped = question.copy(appId = appId)
                firestore.collection("apps").document(appId)
                    .collection("questions").document(scoped.id)
                    .set(scoped, SetOptions.merge())
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "syncQuestionModelToFirestore notice: ${e.message}")
            }
        }
    }

    fun deleteQuestionFromFirestore(appId: String, questionId: String) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("apps").document(cleanAppId)
                    .collection("questions").document(questionId)
                    .delete()
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "deleteQuestionFromFirestore notice: ${e.message}")
            }
        }
    }

    fun deleteQuestionsForHierarchyFromFirestore(
        appId: String,
        subjectId: String,
        unitId: String = "",
        topicId: String = ""
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                var query: com.google.firebase.firestore.Query = firestore.collection("apps").document(cleanAppId)
                    .collection("questions")
                    .whereEqualTo("subjectId", subjectId)
                if (unitId.isNotBlank()) {
                    query = query.whereEqualTo("unitId", unitId)
                }
                if (topicId.isNotBlank()) {
                    query = query.whereEqualTo("topicId", topicId)
                }
                val snapshot = query.get(com.google.firebase.firestore.Source.SERVER).await()
                if (!snapshot.isEmpty) {
                    var deletedCount = 0
                    // Firestore WriteBatch supports at most 500 writes; chunk at 400 to avoid silent batch failures.
                    snapshot.documents.chunked(400).forEach { chunk ->
                        val batch = firestore.batch()
                        chunk.forEach { doc ->
                            batch.delete(doc.reference)
                        }
                        batch.commit().await()
                        deletedCount += chunk.size
                    }
                    Log.d(TAG, "Deleted $deletedCount Firestore question(s) for $cleanAppId ($subjectId/$unitId/$topicId)")
                }
            } catch (e: Exception) {
                Log.w(TAG, "deleteQuestionsForHierarchyFromFirestore notice: ${e.message}")
            }
        }
    }

    fun syncQuestionsBatchToFirestore(appId: String, questions: List<Question>) {
        masterSyncScope.launch {
            syncQuestionsBatchToFirestoreAndAwait(appId, questions)
        }
    }

    suspend fun syncQuestionsBatchToFirestoreAndAwait(
        appId: String,
        questions: List<Question>
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (questions.isEmpty()) return@withContext Result.success(0)
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val col = firestore.collection("apps").document(cleanAppId).collection("questions")
            var written = 0
            questions.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { q ->
                    val scoped = q.copy(appId = cleanAppId)
                    batch.set(col.document(scoped.id), scoped, SetOptions.merge())
                }
                batch.commit().await()
                written += chunk.size
            }
            written
        }
    }

    fun syncCategoryContentCountsToFirestore(
        appId: String,
        counts: CategoryContentCounts,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            val res = syncCategoryContentCountsToFirestoreAndAwait(appId, counts)
            withContext(Dispatchers.Main) {
                res.fold(
                    onSuccess = { onSuccess() },
                    onFailure = { onFailure(it as? Exception ?: Exception(it.message, it)) }
                )
            }
        }
    }

    suspend fun syncCategoryContentCountsToFirestoreAndAwait(
        appId: String,
        counts: CategoryContentCounts
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val payload = counts.copy(lastUpdated = System.currentTimeMillis())
            firestore.collection("content_counts").document(cleanAppId)
                .set(payload, SetOptions.merge())
                .await()
            Unit
        }
    }

    fun observeCategoryContentCounts(appId: String): Flow<CategoryContentCounts> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        return categoryCountsFlows.computeIfAbsent(cleanAppId) {
            callbackFlow {
        val reg = try {
            firestore.collection("content_counts").document(cleanAppId)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeCategoryContentCounts notice: ${err.message}")
                        return@addSnapshotListener
                    }
                    val parsed = snap?.toObject(CategoryContentCounts::class.java)
                    if (parsed != null) {
                        trySend(parsed)
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "observeCategoryContentCounts setup error: ${e.message}")
            null
        }
                awaitClose { reg?.remove() }
            }.shareIn(masterSyncScope, SharingStarted.Eagerly, replay = 1)
        }
    }

    fun ensureCategoryCountsInitialized(appId: String, defaultCounts: CategoryContentCounts) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        if (!initializedCategoryCountApps.add(cleanAppId)) return
        masterSyncScope.launch {
            try {
                val ref = firestore.collection("content_counts").document(cleanAppId)
                val snap = ref.get().await()
                if (!snap.exists()) {
                    ref.set(defaultCounts).await()
                }
            } catch (_: Exception) {
                initializedCategoryCountApps.remove(cleanAppId)
            }
        }
    }

    fun fetchCategoryContentCounts(
        appId: String,
        onResult: (CategoryContentCounts) -> Unit
    ) {
        masterSyncScope.launch {
            val result = try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("content_counts").document(cleanAppId)
                    .get()
                    .await()
                    .toObject(CategoryContentCounts::class.java)
            } catch (_: Exception) {
                null
            }
            if (result != null) {
                withContext(Dispatchers.Main) {
                    onResult(result)
                }
            }
        }
    }

    fun observeSyllabusForApp(appId: String): Flow<List<Subject>> = callbackFlow {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val reg = try {
            firestore.collection("apps").document(cleanAppId)
                .collection("syllabus")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeSyllabusForApp notice: ${err.message}")
                        return@addSnapshotListener
                    }
                    if (snap != null && !snap.isEmpty) {
                        val subjects = snap.documents.mapNotNull { doc ->
                            try {
                                doc.toObject(Subject::class.java)?.copy(appId = cleanAppId)
                            } catch (_: Exception) {
                                null
                            }
                        }
                        if (subjects.isNotEmpty()) {
                            trySend(subjects)
                        }
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "observeSyllabusForApp setup error: ${e.message}")
            null
        }
        awaitClose { reg?.remove() }
    }

    fun observeQuestionsForApp(appId: String): Flow<List<Question>> = callbackFlow {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val reg = try {
            firestore.collection("apps").document(cleanAppId)
                .collection("questions")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeQuestionsForApp notice: ${err.message}")
                        return@addSnapshotListener
                    }
                    if (snap != null && !snap.isEmpty) {
                        val list = snap.documents.mapNotNull { doc ->
                            try {
                                doc.toObject(Question::class.java)?.copy(appId = cleanAppId)
                            } catch (_: Exception) {
                                null
                            }
                        }.filterNot(::isQuestionDeleted)
                        trySend(list)
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "observeQuestionsForApp setup error: ${e.message}")
            null
        }
        awaitClose { reg?.remove() }
    }

    fun mergeQuestionsIntoSampleDataFast(remoteQuestions: List<Question>): Pair<Int, Int> {
        val activeRemoteQuestions = remoteQuestions.filterNot(::isQuestionDeleted)
        if (activeRemoteQuestions.isEmpty()) return 0 to 0
        val existingIndexByKey = HashMap<String, Int>(SampleData.questionsState.size)
        SampleData.questionsState.forEachIndexed { idx, q ->
            existingIndexByKey["${q.appId}|${q.id}"] = idx
        }
        var added = 0
        var updated = 0
        val toAdd = mutableListOf<Question>()
        val changedForRoom = mutableListOf<Question>()
        for (q in activeRemoteQuestions) {
            val key = "${q.appId}|${q.id}"
            val existingIdx = existingIndexByKey[key]
            if (existingIdx != null) {
                val existing = SampleData.questionsState[existingIdx]
                val merged = q.copy(
                    imageUrl = SampleData.preservePermanentCloudUrlNullable(q.imageUrl, existing.imageUrl)
                )
                if (existing != merged) {
                    SampleData.questionsState[existingIdx] = merged
                    changedForRoom.add(merged)
                    updated++
                }
            } else {
                added++
                toAdd.add(q)
                changedForRoom.add(q)
            }
        }
        if (toAdd.isNotEmpty()) {
            SampleData.questionsState.addAll(toAdd)
        }
        if (toAdd.isNotEmpty() || updated > 0) {
            SampleData.invalidateQuestionIndex()
            val ctx = SampleData.getAppContext()
            if (ctx != null && changedForRoom.isNotEmpty()) {
                masterSyncScope.launch {
                    try {
                        val dao = com.example.db.AppDatabase.getDatabase(ctx).questionDao()
                        val entities = changedForRoom.map { q -> q.toEntity(q.appId) }
                        dao.insertQuestions(entities)
                    } catch (e: Exception) {
                        Log.w(TAG, "Room question cache persist notice: ${e.message}")
                    }
                }
            }
        }
        return added to updated
    }

    private fun isQuestionDeleted(question: Question): Boolean {
        val context = SampleData.getAppContext()
        return listOf(
            question.id,
            question.importBatchId.orEmpty(),
            question.source.orEmpty()
        ).any { ContentFileRegistryEngine.isTombstoned(it, context) }
    }

    fun reconcileSubjectsFromRemoteQuestions(appId: String, remoteQuestions: List<Question>) {
        if (remoteQuestions.isEmpty()) return
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val appQuestions = remoteQuestions.filter { it.appId == cleanAppId && it.isActive }
        if (appQuestions.isEmpty()) return
        SampleData.invalidateQuestionIndex()
    }

    fun publishLocalAdminContentToGlobalFirestore(appId: String) {
        if (!isCurrentSessionSingleAdmin()) return
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                val subjects = SampleData.getSubjectsForApp(cleanAppId)
                subjects.forEach { subj ->
                    syncSubjectToFirestoreAndAwait(subj)
                }
            } catch (e: Exception) {
                Log.w(TAG, "publishLocalAdminContentToGlobalFirestore notice: ${e.message}")
            }
        }
    }

    fun fetchQuestionsAndSyncMetrics(
        appId: String,
        context: Context? = null,
        onComplete: (success: Boolean, count: Int, message: String) -> Unit = { _, _, _ -> }
    ) {
        masterSyncScope.launch {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val isAdmin = isCurrentSessionSingleAdmin(context ?: SampleData.getAppContext())
            val hasFullReadAccess = isAdmin || SampleData.hasPremiumEntitlementForApp(cleanAppId)
            try {
                val questionsBase = firestore.collection("apps").document(cleanAppId)
                    .collection("questions")
                val questionsQuery = if (hasFullReadAccess) {
                    questionsBase
                } else {
                    questionsBase
                        .whereEqualTo("status", "published")
                        .whereEqualTo("active", true)
                        .whereEqualTo("isFree", true)
                }
                // Force live server fetch so manual refresh never reports stale cached question documents.
                val snap = questionsQuery
                    .get(com.google.firebase.firestore.Source.SERVER)
                    .await()
                val rawRemoteQuestions = snap.documents.mapNotNull { doc ->
                    try {
                        val parsed = doc.toObject(Question::class.java) ?: return@mapNotNull null
                        val qId = if (doc.id.isNotBlank()) doc.id else parsed.id
                        parsed.copy(id = qId, appId = cleanAppId)
                    } catch (_: Exception) {
                        null
                    }
                }

                // Best-effort live syllabus check so orphaned questions from deleted subjects/units/topics
                // are excluded from the synchronized active state and never inflate the dashboard refresh toast.
                val authoritativeSubjects = runCatching {
                    firestore.collection("apps").document(cleanAppId)
                        .collection("syllabus")
                        .get(com.google.firebase.firestore.Source.SERVER)
                        .await()
                        .documents
                        .mapNotNull { doc ->
                            try {
                                val parsed = doc.toObject(Subject::class.java) ?: return@mapNotNull null
                                val sId = if (doc.id.isNotBlank()) doc.id else parsed.id
                                parsed.copy(id = sId, appId = cleanAppId)
                            } catch (_: Exception) {
                                null
                            }
                        }
                        .filterNot { SampleData.isExcludedFromSubjectCount(it) }
                }.getOrNull()

                val remoteQuestions = if (authoritativeSubjects != null) {
                    // Merge live syllabus FIRST so newly uploaded subjects/units/topics exist locally
                    // before question index reconciliation runs (prevents silent orphan dropping!).
                    withContext(Dispatchers.Main) {
                        if (authoritativeSubjects.isNotEmpty()) {
                            SampleData.mergeRemoteSubjectsForApp(
                                appId = cleanAppId,
                                remoteSubjects = authoritativeSubjects,
                                preserveLocalDirty = true
                            )
                        }
                    }
                    val subjectsById = authoritativeSubjects.associateBy { it.id }
                    val validQuestions = rawRemoteQuestions.filter { q ->
                        if (q.subjectId.isBlank()) return@filter true
                        val subj = subjectsById[q.subjectId] ?: return@filter false
                        if (q.unitId.isBlank()) return@filter true
                        val unit = subj.units.find { it.id == q.unitId } ?: return@filter false
                        if (q.topicId.isBlank()) return@filter true
                        unit.topics.any { it.id == q.topicId }
                    }
                    val orphanCount = rawRemoteQuestions.size - validQuestions.size
                    if (orphanCount > 0) {
                        Log.w(TAG, "Excluded $orphanCount orphaned question doc(s) for $cleanAppId whose subject/unit/topic no longer exists.")
                    }
                    validQuestions
                } else {
                    rawRemoteQuestions
                }

                withContext(Dispatchers.Main) {
                    SampleData.reconcileRemoteQuestionsForApp(
                        appId = cleanAppId,
                        remoteQuestions = remoteQuestions,
                        context = context,
                        isAuthoritativeServerSnapshot = hasFullReadAccess
                    )
                    reconcileSubjectsFromRemoteQuestions(cleanAppId, remoteQuestions)
                    SampleData.syncCategoryCountsForApp(cleanAppId)
                    // Use the exact same Live Content Dashboard metrics calculator so toast count always matches the UI.
                    val dashboardTotal = SampleData.calculateContentDashboardMetricsForApp(cleanAppId).totalMcqs
                    onComplete(true, dashboardTotal, "Synchronized $dashboardTotal active MCQs.")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val localDashboardTotal = SampleData.calculateContentDashboardMetricsForApp(cleanAppId).totalMcqs
                    onComplete(false, localDashboardTotal, e.message ?: "Offline cache active ($localDashboardTotal MCQs).")
                }
            }
        }
    }

    fun fetchTenantAuthConfigsFromFirestore(appId: String) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                val doc = firestore.collection("tenant_auth_configs").document(cleanAppId).get().await()
                if (doc.exists()) {
                    val binding = doc.toObject(TenantAuthBinding::class.java)
                    if (binding != null && binding.internalAppTenantId.isNotBlank()) {
                        TenantAuthManager.updateAdminOverride(binding, isRemoteSync = true)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun syncTenantAuthConfigToFirestore(
        binding: TenantAuthBinding,
        adminEmail: String = ADMIN_EMAIL,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(binding.internalAppTenantId)
                val payload = mapOf(
                    "internalAppTenantId" to cleanAppId,
                    "appName" to binding.appName,
                    "packageName" to binding.packageName,
                    "firebaseProjectId" to binding.firebaseProjectId,
                    "firebaseAuthTenantId" to binding.firebaseAuthTenantId,
                    "firebaseAuthTenantDisplayName" to binding.firebaseAuthTenantDisplayName,
                    "isIdentityPlatformEnabled" to binding.isIdentityPlatformEnabled,
                    "isTenantAuthEnabled" to binding.isTenantAuthEnabled,
                    "identityPlatformProvisioned" to binding.identityPlatformProvisioned,
                    "updatedByAdminEmail" to adminEmail,
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("apps").document(cleanAppId)
                    .collection("configs").document("tenant_auth_binding")
                    .set(payload, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    private fun registerAdminListener(key: String, registration: ListenerRegistration) {
        activeListeners.remove(key)?.let { prev ->
            try { prev.remove() } catch (_: Throwable) {}
        }
        activeListeners[key] = registration
    }

    /**
     * Removes every admin-config listener, including global listeners whose callbacks capture
     * the previously active tenant. This prevents tenant switches from retaining old Firestore
     * streams and applying stale configuration to the newly selected app.
     */
    @Synchronized
    fun stopMasterAdminConfigSync() {
        val previousAppId = activeAdminConfigAppId
        if (activeListeners.isNotEmpty()) {
            activeListeners.values.toList().forEach { registration ->
                runCatching { registration.remove() }
            }
            activeListeners.clear()
        }
        activeAdminConfigAppId = null
        activeAdminConfigIsAdmin = false
        activeAdminConfigUid = null
        previousAppId?.let { appId ->
            runCatching { AppProfilePictureManager.stopObservingAppDefault(appId) }
            runCatching { FirebaseAdminSettingsStore.stopObservingApp(appId) }
        }
    }

    @Synchronized
    fun startMasterAdminConfigSync(
        appId: String,
        coroutineScope: CoroutineScope = masterSyncScope
    ) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        if (cleanAppId.isBlank()) return
        val appContext = SampleData.getAppContext()
        val isAdminSession = isCurrentSessionSingleAdmin(appContext)
        val currentUid = runCatching { auth.currentUser?.uid }.getOrNull()
        if (activeAdminConfigAppId == cleanAppId &&
            activeAdminConfigIsAdmin == isAdminSession &&
            activeAdminConfigUid == currentUid &&
            activeListeners.isNotEmpty()
        ) return

        // The listener callbacks are tenant-specific even for global documents, so all old
        // registrations must be removed before attaching the new tenant's set.
        stopMasterAdminConfigSync()
        activeAdminConfigAppId = cleanAppId
        activeAdminConfigIsAdmin = isAdminSession
        activeAdminConfigUid = currentUid

        // 0. Real-time per-app Admin Default Profile Picture listener
        try {
            AppProfilePictureManager.startObservingAppDefault(cleanAppId, appContext)
        } catch (t: Throwable) {
            Log.w(TAG, "Default profile picture listener notice: ${t.message}")
        }

        // 1. Real-time Admin Card Design & Borders listener (per-app + global with updatedAt resolution)
        try {
            val appCardBorderReg = firestore.collection("card_border_configs")
                .document(cleanAppId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        val cfg = parseCardBorderFromFirestoreSnapshot(snapshot)
                        if (cfg != null) {
                            SampleData.updateCardBorderConfig(cfg, listOf(cleanAppId))
                        }
                    } else {
                        // Fall back to global doc when no app-specific doc exists
                        firestore.collection("card_border_configs")
                            .document("global")
                            .get()
                            .addOnSuccessListener { globalSnap ->
                                if (globalSnap.exists()) {
                                    parseCardBorderFromFirestoreSnapshot(globalSnap)?.let { globalCfg ->
                                        SampleData.updateCardBorderConfig(globalCfg, listOf(cleanAppId))
                                    }
                                }
                            }
                    }
                }
            registerAdminListener("admin_card_border_$cleanAppId", appCardBorderReg)

            val globalCardBorderReg = firestore.collection("card_border_configs")
                .document("global")
                .addSnapshotListener { globalSnap, error ->
                    if (error != null || globalSnap == null || !globalSnap.exists()) return@addSnapshotListener
                    val globalCfg = parseCardBorderFromFirestoreSnapshot(globalSnap) ?: return@addSnapshotListener
                    firestore.collection("card_border_configs")
                        .document(cleanAppId)
                        .get()
                        .addOnSuccessListener { appSnap ->
                            val appCfg = if (appSnap.exists()) parseCardBorderFromFirestoreSnapshot(appSnap) else null
                            if (appCfg == null || globalCfg.updatedAt >= appCfg.updatedAt) {
                                SampleData.updateCardBorderConfig(globalCfg, listOf("global", cleanAppId))
                            }
                        }
                }
            registerAdminListener("admin_card_border_global", globalCardBorderReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Card border realtime listener notice: ${t.message}")
        }

        // 2. Real-time Admin Dynamic Theme & Colors listener (per-app + global fallback)
        try {
            val appThemeReg = firestore.collection("dynamic_theme_configs")
                .document(cleanAppId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        val cfg = snapshot.toObject(DynamicThemeConfigModel::class.java)
                        if (cfg != null) {
                            SampleData.updateDynamicThemeConfig(
                                config = cfg,
                                scope = com.example.model.TargetScopeType.SINGLE_APP,
                                selectedAppIds = listOf(cleanAppId)
                            )
                        }
                    } else {
                        firestore.collection("dynamic_theme_configs")
                            .document("global")
                            .get()
                            .addOnSuccessListener { globalSnap ->
                                if (globalSnap.exists()) {
                                    globalSnap.toObject(DynamicThemeConfigModel::class.java)?.let { globalCfg ->
                                        SampleData.updateDynamicThemeConfig(
                                            config = globalCfg,
                                            scope = com.example.model.TargetScopeType.SINGLE_APP,
                                            selectedAppIds = listOf(cleanAppId)
                                        )
                                    }
                                }
                            }
                    }
                }
            registerAdminListener("admin_dynamic_theme_$cleanAppId", appThemeReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Dynamic theme realtime listener notice: ${t.message}")
        }

        // 3. Real-time Admin Animation Engine listener (per-app + global live sync)
        try {
            val parseAnimSnapshot: (com.google.firebase.firestore.DocumentSnapshot) -> AnimationEngineConfig? = { snap ->
                AnimationConfigManager.parseFromFirestoreMap(snap.data)
                    ?: try { snap.toObject(AnimationEngineConfig::class.java) } catch (_: Exception) { null }
            }

            val appAnimReg = firestore.collection("animation_engine_configs")
                .document(cleanAppId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        parseAnimSnapshot(snapshot)?.let { cfg ->
                            AnimationConfigManager.applyRemoteSyncedConfig(
                                appId = cleanAppId,
                                remoteConfig = cfg,
                                isFromGlobalDoc = false,
                                context = appContext
                            )
                        }
                    } else {
                        firestore.collection("animation_engine_configs")
                            .document("global")
                            .get()
                            .addOnSuccessListener { globalSnap ->
                                if (globalSnap.exists()) {
                                    parseAnimSnapshot(globalSnap)?.let { globalCfg ->
                                        AnimationConfigManager.applyRemoteSyncedConfig(
                                            appId = cleanAppId,
                                            remoteConfig = globalCfg,
                                            isFromGlobalDoc = true,
                                            context = appContext
                                        )
                                    }
                                }
                            }
                    }
                }
            registerAdminListener("admin_anim_engine_$cleanAppId", appAnimReg)

            val globalAnimReg = firestore.collection("animation_engine_configs")
                .document("global")
                .addSnapshotListener { globalSnap, error ->
                    if (error != null || globalSnap == null || !globalSnap.exists()) return@addSnapshotListener
                    parseAnimSnapshot(globalSnap)?.let { globalCfg ->
                        AnimationConfigManager.applyRemoteSyncedConfig(
                            appId = cleanAppId,
                            remoteConfig = globalCfg,
                            isFromGlobalDoc = true,
                            context = appContext
                        )
                    }
                }
            registerAdminListener("admin_anim_engine_global", globalAnimReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Animation engine realtime listener notice: ${t.message}")
        }

        // 4. Real-time Admin Practice Appearance defaults listener (per section)
        try {
            com.example.model.PracticeSectionType.entries.forEach { section ->
                val practiceReg = firestore.collection("apps").document(cleanAppId)
                    .collection("configs").document("appearance_${section.id}")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) return@addSnapshotListener
                        if (snapshot != null && snapshot.exists()) {
                            val data = snapshot.data ?: return@addSnapshotListener
                            val parsed = PracticeAppearanceManager.parseSettingsFromFirestoreMap(section, data)
                            PracticeAppearanceManager.applyRemoteAdminDefault(appContext, section, parsed)
                        }
                    }
                registerAdminListener("admin_practice_${cleanAppId}_${section.id}", practiceReg)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Practice appearance realtime listener notice: ${t.message}")
        }

        // 5. PDF Card Appearance sync
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val pdfAppearanceDoc = firestore.collection("apps").document(cleanAppId)
                    .collection("configs").document("pdf_card_appearance")
                    .get()
                    .await()
                if (pdfAppearanceDoc.exists()) {
                    val cfg = pdfAppearanceDoc.toObject(PdfCardAppearanceConfig::class.java)
                    if (cfg != null && cfg.appId == cleanAppId) {
                        withContext(Dispatchers.Main) {
                            SampleData.appPdfCardAppearanceConfigsState[cleanAppId] = cfg
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 6. Real-time per-app Home Header (TopBarConfig) listener
        try {
            val topBarSettingsReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("admin_settings")
                .document("top_bar_config")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        val json = snapshot.getString("settingsJson")
                        if (!json.isNullOrBlank()) {
                            try {
                                val cfg = com.google.gson.Gson().fromJson(json, TopBarConfig::class.java)
                                if (cfg != null) {
                                    SampleData.updateTopBarConfig(
                                        config = cfg,
                                        scope = com.example.model.TargetScopeType.SINGLE_APP,
                                        selectedAppIds = listOf(cleanAppId)
                                    )
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed parsing TopBarConfig JSON: ${e.message}")
                            }
                        }
                    } else {
                        // Fallback to legacy top_bar_configs/{cleanAppId}
                        firestore.collection("top_bar_configs")
                            .document(cleanAppId)
                            .get()
                            .addOnSuccessListener { legacySnap ->
                                if (legacySnap.exists()) {
                                    legacySnap.toObject(TopBarConfig::class.java)?.let { legacyCfg ->
                                        SampleData.updateTopBarConfig(
                                            config = legacyCfg,
                                            scope = com.example.model.TargetScopeType.SINGLE_APP,
                                            selectedAppIds = listOf(cleanAppId)
                                        )
                                    }
                                }
                            }
                    }
                }
            registerAdminListener("admin_top_bar_$cleanAppId", topBarSettingsReg)
        } catch (t: Throwable) {
            Log.w(TAG, "TopBar realtime listener notice: ${t.message}")
        }

        // 7. Real-time per-app Login Screen (LoginHeaderConfigModel) listener
        try {
            val loginSettingsReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("admin_settings")
                .document("login_screen_config")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        val json = snapshot.getString("settingsJson")
                        if (!json.isNullOrBlank()) {
                            try {
                                val cfg = com.google.gson.Gson().fromJson(json, LoginHeaderConfigModel::class.java)
                                if (cfg != null) {
                                    SampleData.updateLoginHeaderConfig(
                                        config = cfg,
                                        scope = com.example.model.TargetScopeType.SINGLE_APP,
                                        selectedAppIds = listOf(cleanAppId)
                                    )
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed parsing LoginHeaderConfigModel JSON: ${e.message}")
                            }
                        }
                    }
                }
            registerAdminListener("admin_login_screen_$cleanAppId", loginSettingsReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Login screen realtime listener notice: ${t.message}")
        }

        // 8. Real-time PDF Documents listener (apps/{cleanAppId}/pdf_documents)
        try {
            val pdfCollection = firestore.collection("apps")
                .document(cleanAppId)
                .collection("pdf_documents")
            val pdfQuery = if (isAdminSession) pdfCollection else pdfCollection.whereEqualTo("isPublished", true)
            val pdfReg = pdfQuery
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "PDF documents listener error for $cleanAppId (admin=$isAdminSession): ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    val docs = snapshot.documents.mapNotNull { doc ->
                        try {
                            doc.toObject(PdfDocumentModel::class.java)?.copy(id = doc.id, appId = cleanAppId)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (docs.isNotEmpty() || !snapshot.metadata.isFromCache) {
                        SampleData.syncPdfDocumentsFromRemote(docs)
                    }
                    if (!snapshot.metadata.isFromCache) {
                        snapshot.documentChanges
                            .filter { it.type == DocumentChange.Type.REMOVED }
                            .forEach { change ->
                                SampleData.removePdfDocumentFromLocalState(change.document.id)
                            }
                        // Only prune missing local docs on full authoritative admin snapshots, never on filtered student queries.
                        if (isAdminSession) {
                            val serverIds = docs.map { it.id }.toSet()
                            SampleData.pdfDocumentsState.toList()
                                .filter {
                                    TenantAuthManager.normalizeInternalAppId(it.appId) == cleanAppId &&
                                        it.id !in serverIds
                                }
                                .forEach { SampleData.removePdfDocumentFromLocalState(it.id) }
                        }
                    }
                }
            registerAdminListener("admin_pdfs_$cleanAppId", pdfReg)
        } catch (t: Throwable) {
            Log.w(TAG, "PDF documents realtime listener notice: ${t.message}")
        }

        // 9. Real-time Promotional Posters listener (apps/{cleanAppId}/posters)
        try {
            val postersReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("posters")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Posters listener error for $cleanAppId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    snapshot.documents.forEach { doc ->
                        try {
                            doc.toObject(PromotionalPosterModel::class.java)?.copy(id = doc.id)?.let { poster ->
                                SampleData.upsertPosterLocalOnly(poster)
                            }
                        } catch (_: Exception) {}
                    }
                    if (!snapshot.metadata.isFromCache) {
                        snapshot.documentChanges
                            .filter { it.type == DocumentChange.Type.REMOVED }
                            .forEach { change ->
                                SampleData.removePosterLocalOnly(change.document.id)
                            }
                    }
                }
            registerAdminListener("admin_posters_$cleanAppId", postersReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Posters realtime listener notice: ${t.message}")
        }

        // 10. Real-time Card Images listener (apps/{cleanAppId}/card_images)
        try {
            val cardImagesReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("card_images")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Card images listener error for $cleanAppId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    snapshot.documents.forEach { doc ->
                        try {
                            doc.toObject(CardImageConfigModel::class.java)?.copy(id = doc.id)?.let { cfg ->
                                SampleData.upsertCardImageLocalOnly(cfg)
                            }
                        } catch (_: Exception) {}
                    }
                    if (!snapshot.metadata.isFromCache) {
                        snapshot.documentChanges
                            .filter { it.type == DocumentChange.Type.REMOVED }
                            .forEach { change ->
                                SampleData.deleteCardImage(change.document.id)
                            }
                    }
                }
            registerAdminListener("admin_card_images_$cleanAppId", cardImagesReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Card images realtime listener notice: ${t.message}")
        }

        // 11. Real-time Wallpapers listener (apps/{cleanAppId}/wallpapers + global wallpapers)
        try {
            val wallpapersReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("wallpapers")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Wallpapers listener error for $cleanAppId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    snapshot.documents.forEach { doc ->
                        try {
                            val wp = AppWallpaperModel.fromFirestoreMap(doc.id, doc.data)
                                ?: doc.toObject(AppWallpaperModel::class.java)?.copy(id = doc.id)
                            if (wp != null && wp.url.isNotBlank()) {
                                SampleData.upsertAppWallpaperLocalOnly(wp)
                            }
                        } catch (_: Exception) {}
                    }
                    if (!snapshot.metadata.isFromCache) {
                        snapshot.documentChanges
                            .filter { it.type == DocumentChange.Type.REMOVED }
                            .forEach { change ->
                                SampleData.removeAppWallpaperLocalOnly(change.document.id)
                            }
                    }
                }
            registerAdminListener("admin_wallpapers_$cleanAppId", wallpapersReg)

            val globalWallpapersReg = firestore.collection("wallpapers")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Global wallpapers listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    snapshot.documents.forEach { doc ->
                        try {
                            val wp = AppWallpaperModel.fromFirestoreMap(doc.id, doc.data)
                                ?: doc.toObject(AppWallpaperModel::class.java)?.copy(id = doc.id)
                            if (wp != null && wp.url.isNotBlank()) {
                                val normalizedMapped = wp.mappedAppIds.map { TenantAuthManager.normalizeInternalAppId(it) }
                                if (normalizedMapped.isEmpty() || normalizedMapped.contains(cleanAppId)) {
                                    SampleData.upsertAppWallpaperLocalOnly(wp)
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    if (!snapshot.metadata.isFromCache) {
                        snapshot.documentChanges
                            .filter { it.type == DocumentChange.Type.REMOVED }
                            .forEach { change ->
                                SampleData.removeAppWallpaperLocalOnly(change.document.id)
                            }
                    }
                }
            registerAdminListener("admin_wallpapers_global", globalWallpapersReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Wallpapers realtime listener notice: ${t.message}")
        }

        // 12. Real-time External Articles & Current Affairs Articles listener (apps/{cleanAppId}/current_affairs_articles)
        try {
            val articlesReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("current_affairs_articles")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Current affairs articles listener error for $cleanAppId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    snapshot.documents.forEach { doc ->
                        try {
                            doc.toObject(CurrentAffair::class.java)?.copy(id = doc.id, appId = cleanAppId)?.let { article ->
                                SampleData.upsertCurrentAffairLocalOnly(article)
                            }
                        } catch (_: Exception) {}
                    }
                    if (!snapshot.metadata.isFromCache) {
                        snapshot.documentChanges
                            .filter { it.type == DocumentChange.Type.REMOVED }
                            .forEach { change ->
                                SampleData.deleteCurrentAffairLocalOnly(change.document.id)
                            }
                    }
                }
            registerAdminListener("admin_ca_articles_$cleanAppId", articlesReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Current affairs articles realtime listener notice: ${t.message}")
        }

        // 12b. Real-time Global Translation Visibility Config listener (global_admin_configs/translation_visibility)
        try {
            val visReg = firestore.collection("global_admin_configs")
                .document("translation_visibility")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                    val json = snapshot.getString("configJson")
                    if (!json.isNullOrBlank()) {
                        try {
                            val parsed = gson.fromJson(json, TranslationVisibilityConfig::class.java)
                            if (parsed != null) {
                                MultilingualExamManager.applyRemoteTranslationVisibilityConfig(
                                    config = parsed,
                                    context = appContext
                                )
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed parsing translation visibility config: ${e.message}")
                        }
                    }
                }
            registerAdminListener("global_translation_visibility", visReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Translation visibility realtime listener notice: ${t.message}")
        }

        // 13. Real-time Monthly Current Affairs listener (apps/{cleanAppId}/monthly_current_affairs)
        try {
            val monthlyCaReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("monthly_current_affairs")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Monthly current affairs listener error for $cleanAppId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    snapshot.documents.forEach { doc ->
                        try {
                            doc.toObject(MonthlyCurrentAffairsModel::class.java)?.copy(id = doc.id, appId = cleanAppId)?.let { edition ->
                                SampleData.upsertMonthlyCurrentAffairsLocalOnly(edition)
                            }
                        } catch (_: Exception) {}
                    }
                    if (!snapshot.metadata.isFromCache) {
                        snapshot.documentChanges
                            .filter { it.type == DocumentChange.Type.REMOVED }
                            .forEach { change ->
                                SampleData.deleteMonthlyCurrentAffairsLocalOnly(change.document.id)
                            }
                    }
                }
            registerAdminListener("admin_monthly_ca_$cleanAppId", monthlyCaReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Monthly current affairs realtime listener notice: ${t.message}")
        }

        // 13b. Real-time Syllabus listener (apps/{cleanAppId}/syllabus) — ensures user devices always
        // receive newly uploaded Subjects, Units, and Topics before/alongside question snapshots.
        try {
            val syllabusReg = firestore.collection("apps")
                .document(cleanAppId)
                .collection("syllabus")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Syllabus listener error for $cleanAppId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    val remoteSubjects = snapshot.documents.mapNotNull { doc ->
                        try {
                            val parsed = doc.toObject(Subject::class.java) ?: return@mapNotNull null
                            val sId = if (doc.id.isNotBlank()) doc.id else parsed.id
                            parsed.copy(id = sId, appId = cleanAppId)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed parsing syllabus doc ${doc.id}: ${e.message}")
                            null
                        }
                    }
                    if (remoteSubjects.isNotEmpty()) {
                        SampleData.mergeRemoteSubjectsForApp(
                            appId = cleanAppId,
                            remoteSubjects = remoteSubjects,
                            preserveLocalDirty = true
                        )
                    }
                }
            registerAdminListener("admin_syllabus_$cleanAppId", syllabusReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Syllabus realtime listener notice: ${t.message}")
        }

        // 14. Real-time MCQs listener (apps/{cleanAppId}/questions) — non-destructive merge + Room cache persistence
        // Option 1 strict server-side Freemium: non-admin, non-VIP users query only published, active, free-subject MCQs
        // so Firestore rules never fail with PERMISSION_DENIED on the free first Subject.
        try {
            val hasFullReadAccess = isAdminSession || SampleData.hasPremiumEntitlementForApp(cleanAppId)
            val questionsBase = firestore.collection("apps")
                .document(cleanAppId)
                .collection("questions")
            val questionsQuery = if (hasFullReadAccess) {
                questionsBase
            } else {
                questionsBase
                    .whereEqualTo("status", "published")
                    .whereEqualTo("active", true)
                    .whereEqualTo("isFree", true)
            }
            val questionsReg = questionsQuery
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Questions listener error for $cleanAppId (admin=$isAdminSession, fullAccess=$hasFullReadAccess): ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    val remoteQuestions = snapshot.documents.mapNotNull { doc ->
                        try {
                            val parsed = doc.toObject(Question::class.java) ?: return@mapNotNull null
                            val qId = if (doc.id.isNotBlank()) doc.id else parsed.id
                            parsed.copy(id = qId, appId = cleanAppId)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    SampleData.reconcileRemoteQuestionsForApp(
                        appId = cleanAppId,
                        remoteQuestions = remoteQuestions,
                        isAuthoritativeServerSnapshot = hasFullReadAccess && !snapshot.metadata.isFromCache
                    )
                    reconcileSubjectsFromRemoteQuestions(cleanAppId, remoteQuestions)
                    SampleData.syncCategoryCountsForApp(cleanAppId)
                }
            registerAdminListener("admin_questions_$cleanAppId", questionsReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Questions realtime listener notice: ${t.message}")
        }

        // 15. Real-time Syllabus Website URLs listener (apps/{cleanAppId}/web_url_contents)
        try {
            val webUrlsCollection = firestore.collection("apps")
                .document(cleanAppId)
                .collection("web_url_contents")
            val webUrlsQuery = if (isAdminSession) webUrlsCollection else webUrlsCollection.whereEqualTo("isPublished", true)
            val webUrlsReg = webUrlsQuery
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Web URLs listener error for $cleanAppId (admin=$isAdminSession): ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    val parsedUrls = snapshot.documents.mapNotNull { doc ->
                        parseWebUrlContentDoc(doc, defaultAppId = cleanAppId)
                    }
                    SampleData.syncWebUrlContentsFromRemote(cleanAppId, parsedUrls)
                }
            registerAdminListener("admin_web_urls_$cleanAppId", webUrlsReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Web URLs realtime listener notice: ${t.message}")
        }

        // 16. Real-time Centralized Current Affairs Website URLs listener (universal_ca_web_urls)
        try {
            val caWebUrlsReg = firestore.collection("universal_ca_web_urls")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Universal CA Web URLs listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    val parsedUrls = snapshot.documents.mapNotNull { doc ->
                        parseWebUrlContentDoc(doc, defaultAppId = "ALL")
                    }
                    UniversalCurrentAffairsManager.syncUniversalCaWebUrlsFromRemote(appContext, parsedUrls)
                }
            registerAdminListener("admin_universal_ca_web_urls", caWebUrlsReg)
        } catch (t: Throwable) {
            Log.w(TAG, "Universal CA Web URLs realtime listener notice: ${t.message}")
        }

    }

    /**
     * Immediately fetches the latest Admin Card Design & Theme defaults from Firestore.
     * Called when a user selects "Reset to Admin Default".
     */
    fun refreshAdminCardAndThemeDefaults(appId: String = SampleData.currentActiveAppId.value) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        masterSyncScope.launch(Dispatchers.IO) {
            try {
                val appBorderDoc = firestore.collection("card_border_configs")
                    .document(cleanAppId)
                    .get()
                    .await()
                val globalBorderDoc = firestore.collection("card_border_configs")
                    .document("global")
                    .get()
                    .await()
                val appCfg = if (appBorderDoc.exists()) parseCardBorderFromFirestoreSnapshot(appBorderDoc) else null
                val globalCfg = if (globalBorderDoc.exists()) parseCardBorderFromFirestoreSnapshot(globalBorderDoc) else null
                val resolvedBorder = when {
                    appCfg != null && globalCfg != null ->
                        if (globalCfg.updatedAt > appCfg.updatedAt) globalCfg else appCfg
                    appCfg != null -> appCfg
                    else -> globalCfg
                }
                if (resolvedBorder != null) {
                    withContext(Dispatchers.Main) {
                        SampleData.updateCardBorderConfig(resolvedBorder, listOf(cleanAppId))
                    }
                }
            } catch (_: Exception) {
            }

            try {
                val appThemeDoc = firestore.collection("dynamic_theme_configs")
                    .document(cleanAppId)
                    .get()
                    .await()
                val resolvedTheme = when {
                    appThemeDoc.exists() -> appThemeDoc.toObject(DynamicThemeConfigModel::class.java)
                    else -> {
                        val globalThemeDoc = firestore.collection("dynamic_theme_configs")
                            .document("global")
                            .get()
                            .await()
                        if (globalThemeDoc.exists()) globalThemeDoc.toObject(DynamicThemeConfigModel::class.java) else null
                    }
                }
                if (resolvedTheme != null) {
                    withContext(Dispatchers.Main) {
                        SampleData.updateDynamicThemeConfig(
                            config = resolvedTheme,
                            scope = com.example.model.TargetScopeType.SINGLE_APP,
                            selectedAppIds = listOf(cleanAppId)
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Immediately fetches the latest Admin Animation Studio defaults from Firestore.
     */
    fun refreshAdminAnimationDefaults(appId: String = SampleData.currentActiveAppId.value) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val appContext = SampleData.getAppContext()
        masterSyncScope.launch(Dispatchers.IO) {
            try {
                val appAnimDoc = firestore.collection("animation_engine_configs")
                    .document(cleanAppId)
                    .get()
                    .await()
                val globalDoc = firestore.collection("animation_engine_configs")
                    .document("global")
                    .get()
                    .await()
                val appCfg = if (appAnimDoc.exists()) {
                    AnimationConfigManager.parseFromFirestoreMap(appAnimDoc.data)
                        ?: appAnimDoc.toObject(AnimationEngineConfig::class.java)
                } else null
                val globalCfg = if (globalDoc.exists()) {
                    AnimationConfigManager.parseFromFirestoreMap(globalDoc.data)
                        ?: globalDoc.toObject(AnimationEngineConfig::class.java)
                } else null

                val (resolved, isGlobal) = when {
                    appCfg != null && globalCfg != null -> {
                        if (globalCfg.updatedAt > appCfg.updatedAt) globalCfg to true else appCfg to false
                    }
                    appCfg != null -> appCfg to false
                    globalCfg != null -> globalCfg to true
                    else -> null to false
                }
                if (resolved != null) {
                    withContext(Dispatchers.Main) {
                        AnimationConfigManager.applyRemoteSyncedConfig(
                            appId = cleanAppId,
                            remoteConfig = resolved,
                            isFromGlobalDoc = isGlobal,
                            context = appContext
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Immediately fetches the latest Admin Practice Appearance default for [section] from Firestore.
     */
    fun refreshAdminPracticeDefaults(
        appId: String = SampleData.currentActiveAppId.value,
        section: com.example.model.PracticeSectionType
    ) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val appContext = SampleData.getAppContext()
        masterSyncScope.launch(Dispatchers.IO) {
            try {
                val appDoc = firestore.collection("apps").document(cleanAppId)
                    .collection("configs").document("appearance_${section.id}")
                    .get()
                    .await()
                val rawMap = when {
                    appDoc.exists() -> appDoc.data
                    else -> {
                        val globalDoc = firestore.collection("practice_appearance_configs")
                            .document(section.id)
                            .get()
                            .await()
                        if (globalDoc.exists()) globalDoc.data else null
                    }
                }
                if (rawMap != null) {
                    val parsed = PracticeAppearanceManager.parseSettingsFromFirestoreMap(section, rawMap)
                    withContext(Dispatchers.Main) {
                        PracticeAppearanceManager.applyRemoteAdminDefault(appContext, section, parsed)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun triggerManualAdminSync(
        appId: String = SampleData.currentActiveAppId.value,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        _isSyncingState.value = true
        _lastSyncStatusState.value = "Syncing..."
        masterSyncScope.launch {
            try {
                startMasterAdminConfigSync(cleanAppId, this)
                fetchQuestionsAndSyncMetrics(cleanAppId) { ok, count, _ ->
                    _isSyncingState.value = false
                    _lastSyncStatusState.value = if (ok) "Synced ($count MCQs)" else "Local cache active"
                    onComplete(ok, if (ok) "Cloud synchronization completed ($count MCQs)." else "Using local cache.")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _isSyncingState.value = false
                    _lastSyncStatusState.value = "Sync notice"
                    onComplete(false, "Sync notice: ${e.message}")
                }
            }
        }
    }

    fun saveAppCardVisibility(
        appId: String,
        isPrelims: Boolean,
        isMains: Boolean,
        isAll: Boolean,
        isGeneral: Boolean,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                val payload = mapOf(
                    "appId" to cleanAppId,
                    "isPrelims" to isPrelims,
                    "isMains" to isMains,
                    "isAll" to isAll,
                    "isGeneral" to isGeneral,
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("apps").document(cleanAppId)
                    .collection("configs").document("filter_visibility")
                    .set(payload, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncAnimationEngineConfigToFirestore(
        appId: String,
        config: AnimationEngineConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                val payload = AnimationConfigManager.buildFirestorePayload(config)
                val scope = config.targetScope.uppercase()
                val col = firestore.collection("animation_engine_configs")
                when (scope) {
                    "ALL" -> {
                        col.document("global").set(payload, SetOptions.merge()).await()
                        val allTargetIds = SampleData.appsListState
                            .map { TenantAuthManager.normalizeInternalAppId(it.id) }
                            .filter { it.isNotBlank() }
                            .plus(cleanAppId)
                            .distinct()
                        allTargetIds.chunked(400).forEach { chunk ->
                            val batch = firestore.batch()
                            chunk.forEach { targetId ->
                                batch.set(col.document(targetId), payload, SetOptions.merge())
                            }
                            batch.commit().await()
                        }
                    }
                    "SELECTED" -> {
                        val selectedIds = config.selectedAppIds
                            .map { TenantAuthManager.normalizeInternalAppId(it) }
                            .filter { it.isNotBlank() }
                            .ifEmpty { listOf(cleanAppId) }
                            .distinct()
                        selectedIds.chunked(400).forEach { chunk ->
                            val batch = firestore.batch()
                            chunk.forEach { targetId ->
                                batch.set(col.document(targetId), payload, SetOptions.merge())
                            }
                            batch.commit().await()
                        }
                    }
                    else -> {
                        col.document(cleanAppId).set(payload, SetOptions.merge()).await()
                    }
                }
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncAnnouncementToFirestore(appId: String, noticeText: String) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                val payload = mapOf(
                    "appId" to cleanAppId,
                    "noticeText" to noticeText,
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("announcements").document(cleanAppId)
                    .set(payload, SetOptions.merge())
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "syncAnnouncementToFirestore notice: ${e.message}")
            }
        }
    }

    fun buildCardBorderFirestorePayload(config: CardBorderConfig): Map<String, Any> {
        val stamped = if (config.updatedAt > 0L) config else config.copy(updatedAt = System.currentTimeMillis())
        return mapOf(
            "configJson" to com.google.gson.Gson().toJson(stamped),
            "targetScope" to stamped.targetScope,
            "selectedAppIds" to stamped.selectedAppIds,
            "updatedAt" to stamped.updatedAt,
            "topBorderColorHex" to stamped.topBorderColorHex,
            "otherBorderColorHex" to stamped.otherBorderColorHex,
            "topBorderWidthDp" to stamped.topBorderWidthDp,
            "otherBorderWidthDp" to stamped.otherBorderWidthDp,
            "cornerRadiusDp" to stamped.cornerRadiusDp
        )
    }

    fun parseCardBorderFromFirestoreMap(data: Map<String, Any>?): CardBorderConfig? {
        if (data == null) return null
        val json = data["configJson"] as? String
        if (!json.isNullOrBlank()) {
            val parsed = runCatching {
                com.google.gson.Gson().fromJson(json, CardBorderConfig::class.java)
            }.getOrNull()
            if (parsed != null) {
                val remoteUpdatedAt = (data["updatedAt"] as? Number)?.toLong() ?: parsed.updatedAt
                return if (parsed.updatedAt >= remoteUpdatedAt) parsed else parsed.copy(updatedAt = remoteUpdatedAt)
            }
        }
        return null
    }

    private fun parseCardBorderFromFirestoreSnapshot(
        snapshot: com.google.firebase.firestore.DocumentSnapshot
    ): CardBorderConfig? {
        parseCardBorderFromFirestoreMap(snapshot.data)?.let { return it }
        return runCatching { snapshot.toObject(CardBorderConfig::class.java) }.getOrNull()
    }

    fun syncCardBorderConfigToFirestore(
        appId: String,
        config: CardBorderConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val stamped = if (config.updatedAt > 0L) config else config.copy(updatedAt = System.currentTimeMillis())
                val payload = buildCardBorderFirestorePayload(stamped)
                val targetDocIds = when {
                    appId.equals("global", ignoreCase = true) || stamped.targetScope.equals("ALL", ignoreCase = true) -> {
                        val allApps = SampleData.appsListState
                            .map { TenantAuthManager.normalizeInternalAppId(it.id) }
                            .filter { it.isNotBlank() }
                        (listOf("global") + allApps + if (!appId.equals("global", ignoreCase = true)) listOf(TenantAuthManager.normalizeInternalAppId(appId)) else emptyList()).distinct()
                    }
                    stamped.targetScope.equals("SELECTED", ignoreCase = true) && stamped.selectedAppIds.isNotEmpty() -> {
                        (stamped.selectedAppIds + appId)
                            .map { TenantAuthManager.normalizeInternalAppId(it) }
                            .filter { it.isNotBlank() }
                            .distinct()
                    }
                    else -> listOf(TenantAuthManager.normalizeInternalAppId(appId))
                }
                targetDocIds.forEach { docId ->
                    firestore.collection("card_border_configs").document(docId)
                        .set(payload, SetOptions.merge())
                        .await()
                }
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncDynamicThemeConfigToFirestore(
        appId: String,
        config: DynamicThemeConfigModel,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("dynamic_theme_configs").document(cleanAppId)
                    .set(config, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncDrawerConfigToFirestore(
        appId: String,
        config: DrawerConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("drawer_configs").document(cleanAppId)
                    .set(config, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncTopBarConfigToFirestore(
        appId: String,
        config: TopBarConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        syncTopBarConfigsForTargetApps(
            targetAppIds = listOf(appId),
            config = config,
            onSuccess = onSuccess,
            onFailure = onFailure
        )
    }

    fun syncTopBarConfigsForTargetApps(
        targetAppIds: List<String>,
        config: TopBarConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val gson = com.google.gson.Gson()
                val jsonPayload = gson.toJson(config)
                val normalizedIds = targetAppIds
                    .map { TenantAuthManager.normalizeInternalAppId(it) }
                    .filter { it.isNotBlank() && it != "ALL" }
                    .distinct()
                var firstError: Exception? = null
                normalizedIds.forEach { cleanAppId ->
                    try {
                        val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
                        firestore.collection("top_bar_configs").document(cleanAppId)
                            .set(config, SetOptions.merge())
                            .await()
                        if (tenantId.isNotBlank()) {
                            firestore.collection("apps").document(cleanAppId)
                                .collection("admin_settings").document("top_bar_config")
                                .set(
                                    mapOf(
                                        "appId" to cleanAppId,
                                        "tenantId" to tenantId,
                                        "settingId" to "top_bar_config",
                                        "settingsJson" to jsonPayload,
                                        "updatedAt" to System.currentTimeMillis()
                                    )
                                )
                                .await()
                        }
                    } catch (e: Exception) {
                        if (firstError == null) firstError = e
                    }
                }
                withContext(Dispatchers.Main) {
                    if (firstError == null) onSuccess() else onFailure(firstError)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncLoginHeaderConfigsForTargetApps(
        targetAppIds: List<String>,
        config: LoginHeaderConfigModel,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val gson = com.google.gson.Gson()
                val jsonPayload = gson.toJson(config)
                val normalizedIds = targetAppIds
                    .map { TenantAuthManager.normalizeInternalAppId(it) }
                    .filter { it.isNotBlank() && it != "ALL" }
                    .distinct()
                var firstError: Exception? = null
                normalizedIds.forEach { cleanAppId ->
                    try {
                        val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
                        if (tenantId.isNotBlank()) {
                            firestore.collection("apps").document(cleanAppId)
                                .collection("admin_settings").document("login_screen_config")
                                .set(
                                    mapOf(
                                        "appId" to cleanAppId,
                                        "tenantId" to tenantId,
                                        "settingId" to "login_screen_config",
                                        "settingsJson" to jsonPayload,
                                        "updatedAt" to System.currentTimeMillis()
                                    )
                                )
                                .await()
                        }
                    } catch (e: Exception) {
                        if (firstError == null) firstError = e
                    }
                }
                withContext(Dispatchers.Main) {
                    if (firstError == null) onSuccess() else onFailure(firstError)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncLiveDashboardConfigToFirestore(
        appId: String,
        config: LiveDashboardConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("live_dashboard_configs").document(cleanAppId)
                    .set(config, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncMonthlyCaAppearanceConfigToFirestore(
        appId: String,
        config: MonthlyCaCardAppearanceConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("monthly_ca_appearance_configs").document(cleanAppId)
                    .set(config, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncPdfCardAppearanceToFirestore(
        appId: String,
        tenantId: String,
        config: PdfCardAppearanceConfig,
        context: Context? = null,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        if (!PdfCardDesignAuthGuard.isAuthorizedAdmin(context)) {
            onFailure(SecurityException("Authorized Single-Admin session is required to modify PDF card appearance."))
            return
        }
        val validation = PdfCardDesignAuthGuard.validateAppAndTenantMatch(
            expectedAppId = appId,
            expectedTenantId = tenantId,
            config = config
        )
        if (validation.isFailure) {
            val err = validation.exceptionOrNull()
            onFailure(err as? Exception ?: SecurityException(err?.message ?: "Tenant validation failed."))
            return
        }
        val validatedConfig = validation.getOrThrow()
        masterSyncScope.launch {
            try {
                firestore.collection("apps").document(validatedConfig.appId)
                    .collection("configs").document("pdf_card_appearance")
                    .set(validatedConfig, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncLegalDocumentToFirestore(
        doc: LegalDocument,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                firestore.collection("legal_documents").document(doc.id)
                    .set(doc, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun deleteLegalDocumentFromFirestore(id: String) {
        masterSyncScope.launch {
            try {
                firestore.collection("legal_documents").document(id).delete().await()
            } catch (e: Exception) {
                Log.w(TAG, "deleteLegalDocumentFromFirestore notice: ${e.message}")
            }
        }
    }

    fun syncSupportFaqToFirestore(
        faq: SupportFaq,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                firestore.collection("support_faqs").document(faq.id)
                    .set(faq, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun deleteSupportFaqFromFirestore(id: String) {
        masterSyncScope.launch {
            try {
                firestore.collection("support_faqs").document(id).delete().await()
            } catch (e: Exception) {
                Log.w(TAG, "deleteSupportFaqFromFirestore notice: ${e.message}")
            }
        }
    }

    fun fetchAndSyncLegalSupport(
        repository: AppRepository,
        onComplete: (Boolean) -> Unit = {}
    ) {
        masterSyncScope.launch {
            try {
                val remoteDocs = mutableListOf<LegalDocument>()
                val remoteFaqs = mutableListOf<SupportFaq>()
                val docsSnap = firestore.collection("legal_documents").get().await()
                docsSnap.documents.forEach { snap ->
                    try {
                        // LegalDocument has required Kotlin constructor fields, so
                        // DocumentSnapshot.toObject can fail when a document was
                        // written from the admin app. Deserialize the map instead
                        // and always use the Firestore document ID as the fallback.
                        val data = snap.data?.toMutableMap() ?: return@forEach
                        data["id"] = snap.id
                        val rawType = data["type"]?.toString()
                        val normalizedType = LegalDocType.entries.firstOrNull {
                            it.name.equals(rawType, ignoreCase = true) ||
                                it.id.equals(rawType, ignoreCase = true)
                        } ?: return@forEach
                        data["type"] = normalizedType.name
                        data["legalStatus"] = data["legalStatus"]?.toString()?.let {
                            LegalDocStatus.fromCode(it).name
                        } ?: LegalDocStatus.PUBLISHED.name
                        val doc = gson.fromJson(gson.toJson(data), LegalDocument::class.java)
                        if (doc != null) remoteDocs.add(doc)
                    } catch (_: Exception) {
                    }
                }
                val faqsSnap = firestore.collection("support_faqs").get().await()
                faqsSnap.documents.forEach { snap ->
                    try {
                        val data = snap.data?.toMutableMap() ?: return@forEach
                        data["id"] = snap.id
                        val faq = gson.fromJson(gson.toJson(data), SupportFaq::class.java)
                        if (faq != null) remoteFaqs.add(faq)
                    } catch (_: Exception) {
                    }
                }
                repository.replaceLegalDocuments(remoteDocs)
                repository.replaceSupportFaqs(remoteFaqs)
                withContext(Dispatchers.Main) {
                    onComplete(true)
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    onComplete(false)
                }
            }
        }
    }

    fun syncNotificationToFirestore(notification: AdminNotificationModel) {
        masterSyncScope.launch {
            try {
                firestore.collection("notifications").document(notification.id)
                    .set(notification, SetOptions.merge())
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "syncNotificationToFirestore notice: ${e.message}")
            }
        }
    }

    /**
     * Fetches published notifications from Firestore `/notifications`, merges them safely into
     * `SampleData.adminNotificationsState`, and restores persisted per-user read/dismissed receipts.
     */
    fun fetchNotificationsFromFirestore(
        appId: String = SampleData.currentActiveAppId.value,
        context: Context? = SampleData.getAppContext(),
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val userId = SampleData.userProfileState.value.firebaseUid
            .ifBlank { SampleData.userProfileState.value.email.trim().lowercase() }
            .ifBlank { "guest" }
        SampleData.hydrateNotificationStateFromLocal(context, cleanAppId, userId)
        masterSyncScope.launch {
            try {
                val snap = firestore.collection("notifications")
                    .whereArrayContainsAny("targetAppIds", listOf(cleanAppId, "ALL"))
                    .limit(150)
                    .get()
                    .await()
                val fetched = snap.documents.mapNotNull { doc ->
                    try {
                        val model = doc.toObject(AdminNotificationModel::class.java)
                        model?.copy(id = model.id.ifBlank { doc.id })
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipping malformed notification ${doc.id}: ${e.message}")
                        null
                    }
                }
                withContext(Dispatchers.Main) {
                    if (fetched.isNotEmpty()) {
                        SampleData.mergeFetchedNotifications(fetched, cleanAppId, userId)
                    }
                    SampleData.applyNotificationReadStateInMemory(cleanAppId, userId)
                }
                fetchNotificationReadStatesFromFirestore(cleanAppId, context)
                withContext(Dispatchers.Main) { onComplete?.invoke(true) }
            } catch (e: Exception) {
                Log.w(TAG, "fetchNotificationsFromFirestore notice: ${e.message}")
                withContext(Dispatchers.Main) { onComplete?.invoke(false) }
            }
        }
    }

    private fun resolveUserNotificationStateCollection(
        appId: String,
        context: Context?
    ): Triple<com.google.firebase.firestore.CollectionReference, String, String>? {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val centralUser = CentralIdentityAuthManager.currentUserOrNull()
        val legacyUser = try { auth.currentUser?.takeUnless { it.isAnonymous } } catch (_: Exception) { null }
        val uid = centralUser?.uid ?: legacyUser?.uid ?: return null
        val col = if (centralUser != null) {
            CentralIdentityAuthManager.getFirestore(context)
                .collection("examApps").document(cleanAppId)
                .collection("users").document(uid)
                .collection("notification_state")
        } else {
            firestore.collection("apps").document(cleanAppId)
                .collection("users").document(uid)
                .collection("notification_state")
        }
        return Triple(col, cleanAppId, uid)
    }

    fun syncNotificationReadStatesToFirestore(
        appId: String = SampleData.currentActiveAppId.value,
        notificationIds: List<String>,
        isRead: Boolean,
        isDismissed: Boolean,
        readAt: Long = System.currentTimeMillis(),
        context: Context? = SampleData.getAppContext()
    ) {
        if (notificationIds.isEmpty()) return
        masterSyncScope.launch {
            try {
                val (col, cleanAppId, uid) = resolveUserNotificationStateCollection(appId, context) ?: return@launch
                val now = System.currentTimeMillis()
                val batch = col.firestore.batch()
                notificationIds.distinct().forEach { notifId ->
                    val payload = mapOf(
                        "appId" to cleanAppId,
                        "uid" to uid,
                        "notificationId" to notifId,
                        "isRead" to isRead,
                        "readAt" to readAt,
                        "isDismissed" to isDismissed,
                        "updatedAt" to now
                    )
                    batch.set(col.document(notifId), payload, SetOptions.merge())
                }
                batch.commit().await()
            } catch (e: Exception) {
                Log.w(TAG, "syncNotificationReadStatesToFirestore notice: ${e.message}")
            }
        }
    }

    suspend fun fetchNotificationReadStatesFromFirestore(
        appId: String = SampleData.currentActiveAppId.value,
        context: Context? = SampleData.getAppContext()
    ) {
        try {
            val (col, cleanAppId, uid) = resolveUserNotificationStateCollection(appId, context) ?: return
            val snap = col.get().await()
            withContext(Dispatchers.Main) {
                snap.documents.forEach { doc ->
                    val data = doc.data ?: return@forEach
                    val notifId = (data["notificationId"] as? String)?.ifBlank { doc.id } ?: doc.id
                    val isRead = data["isRead"] == true
                    val readAt = (data["readAt"] as? Number)?.toLong()
                    val isDismissed = data["isDismissed"] == true
                    SampleData.applyRemoteNotificationState(
                        notificationId = notifId,
                        isRead = isRead,
                        readAt = readAt,
                        isDismissed = isDismissed,
                        appId = cleanAppId,
                        userId = uid,
                        context = context
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchNotificationReadStatesFromFirestore notice: ${e.message}")
        }
    }

    fun deleteNotificationFromFirestore(id: String) {
        masterSyncScope.launch {
            try {
                firestore.collection("notifications").document(id).delete().await()
            } catch (e: Exception) {
                Log.w(TAG, "deleteNotificationFromFirestore notice: ${e.message}")
            }
        }
    }

    fun syncPdfDocumentToFirestore(pdfDoc: PdfDocumentModel) {
        masterSyncScope.launch {
            syncPdfDocumentToFirestoreAndAwait(pdfDoc)
        }
    }

    suspend fun syncPdfDocumentToFirestoreAndAwait(pdfDoc: PdfDocumentModel): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                    pdfDoc.appId.ifBlank { SampleData.currentActiveAppId.value }
                )
                val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
                val payload = mapOf(
                    "id" to pdfDoc.id,
                    "appId" to cleanAppId,
                    "tenantId" to tenantId,
                    "subjectId" to pdfDoc.subjectId,
                    "unitId" to pdfDoc.unitId,
                    "topicId" to pdfDoc.topicId,
                    "title" to pdfDoc.title,
                    "fileName" to pdfDoc.fileName,
                    "pdfUrl" to pdfDoc.pdfUrl,
                    "storagePath" to pdfDoc.storagePath,
                    "fileSizeBytes" to pdfDoc.fileSizeBytes,
                    "isPublished" to pdfDoc.isPublished,
                    "publicationStatus" to pdfDoc.publicationStatus,
                    "uploadedAt" to pdfDoc.uploadedAt,
                    "updatedAt" to pdfDoc.updatedAt
                )
                firestore.collection("apps").document(cleanAppId)
                    .collection("pdf_documents").document(pdfDoc.id)
                    .set(payload, SetOptions.merge())
                    .await()
                Unit
            }
        }

    fun deletePdfDocumentFromFirestore(
        pdfId: String,
        appId: String = SampleData.currentActiveAppId.value,
        storagePath: String = ""
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                    appId.ifBlank { SampleData.currentActiveAppId.value }
                )
                firestore.collection("apps").document(cleanAppId)
                    .collection("pdf_documents").document(pdfId)
                    .delete()
                    .await()
                if (storagePath.isNotBlank()) {
                    try {
                        val deleted = CloudflareR2Client.deleteObject(
                            CloudflareR2Client.BUCKET_DOCUMENTS,
                            storagePath,
                            appId = cleanAppId
                        )
                        if (!deleted) {
                            Log.w(TAG, "Cloudflare R2 object '$storagePath' was already missing.")
                        }
                    } catch (storageError: Exception) {
                        Log.w(TAG, "Unable to delete Cloudflare R2 PDF '$storagePath'.", storageError)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "deletePdfDocumentFromFirestore notice: ${e.message}")
            }
        }
    }

    private fun webUrlContentToFirestoreMap(
        urlDoc: WebUrlContentModel,
        appIdOverride: String? = null
    ): Map<String, Any> {
        val cleanAppId = (appIdOverride ?: urlDoc.appId).ifBlank { "ALL" }
        val tenantId = if (cleanAppId.equals("ALL", ignoreCase = true)) {
            ""
        } else {
            TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
        }
        return mapOf(
            "id" to urlDoc.id,
            "appId" to cleanAppId,
            "tenantId" to tenantId,
            "subjectId" to urlDoc.subjectId,
            "unitId" to urlDoc.unitId,
            "topicId" to urlDoc.topicId,
            "title" to urlDoc.title,
            "url" to urlDoc.url,
            "normalizedUrl" to urlDoc.normalizedUrl,
            "sourceHost" to urlDoc.sourceHost,
            "isHttps" to urlDoc.isHttps,
            "isPublished" to urlDoc.isPublished,
            "validationStatus" to urlDoc.validationStatus,
            "publicationStatus" to urlDoc.publicationStatus,
            "uploadedAt" to urlDoc.uploadedAt,
            "updatedAt" to urlDoc.updatedAt,
            "summary" to (urlDoc.summary as String?).orEmpty(),
            "content" to (urlDoc.content as String?).orEmpty(),
            "articleImages" to (urlDoc.articleImages as List<String>?).orEmpty(),
            "authorName" to (urlDoc.authorName as String?).orEmpty(),
            "publishedDate" to (urlDoc.publishedDate as String?).orEmpty(),
            "sourceWebsiteName" to (urlDoc.sourceWebsiteName as String?).orEmpty(),
            "localizedTitles" to (urlDoc.localizedTitles as Map<String, String>?).orEmpty(),
            "localizedSummaries" to (urlDoc.localizedSummaries as Map<String, String>?).orEmpty(),
            "localizedContents" to (urlDoc.localizedContents as Map<String, String>?).orEmpty(),
            "approvedLanguages" to ((urlDoc.approvedLanguages as Map<String, Boolean>?) ?: mapOf("en" to true)),
            "translationStatuses" to (urlDoc.translationStatuses as Map<String, String>?).orEmpty(),
            "translationErrors" to (urlDoc.translationErrors as Map<String, String>?).orEmpty(),
            "translationRejectionNotes" to (urlDoc.translationRejectionNotes as Map<String, String>?).orEmpty(),
            "translationHidden" to urlDoc.translationHidden,
            "hiddenAppIdsForTranslation" to (urlDoc.hiddenAppIdsForTranslation as List<String>?).orEmpty(),
            "sourceContentHash" to (urlDoc.sourceContentHash as String?).orEmpty(),
            "fetchedAt" to urlDoc.fetchedAt,
            "hiddenFromAppIds" to (urlDoc.hiddenFromAppIds as List<String>?).orEmpty(),
            "publishedTranslationsAt" to (urlDoc.publishedTranslationsAt as Map<String, Long>?).orEmpty(),
            "isPartialExtraction" to urlDoc.isPartialExtraction,
            "extractionWarning" to urlDoc.extractionWarning,
            "parentUrlId" to urlDoc.parentUrlId,
            "parentUrl" to urlDoc.parentUrl,
            "parentSubLinkDepth" to urlDoc.parentSubLinkDepth,
            "discoveredFromUrl" to urlDoc.discoveredFromUrl,
            "discoveredFromTitle" to urlDoc.discoveredFromTitle,
            "discoveredSubLinks" to urlDoc.discoveredSubLinks.map { link ->
                mapOf(
                    "url" to link.url,
                    "normalizedUrl" to link.normalizedUrl,
                    "title" to link.title,
                    "anchorText" to link.anchorText,
                    "path" to link.path,
                    "isSelected" to link.isSelected,
                    "linkedArticleId" to link.linkedArticleId,
                    "extractionStatus" to link.extractionStatus,
                    "errorMessage" to link.errorMessage,
                    "depth" to link.depth,
                    "discoveredFromUrl" to link.discoveredFromUrl,
                    "discoveredFromTitle" to link.discoveredFromTitle
                )
            },
            "reviewStatus" to urlDoc.reviewStatus,
            "versionHistory" to urlDoc.versionHistory.map { version ->
                mapOf(
                    "id" to version.id,
                    "savedAt" to version.savedAt,
                    "title" to version.title,
                    "summary" to version.summary,
                    "content" to version.content,
                    "localizedTitles" to version.localizedTitles,
                    "localizedSummaries" to version.localizedSummaries,
                    "localizedContents" to version.localizedContents,
                    "articleImages" to version.articleImages,
                    "reviewStatus" to version.reviewStatus,
                    "isPublished" to version.isPublished,
                    "publicationStatus" to version.publicationStatus
                )
            }
        )
    }

    private fun parseWebUrlContentDoc(
        doc: com.google.firebase.firestore.DocumentSnapshot,
        defaultAppId: String
    ): WebUrlContentModel? {
        return try {
            val data = doc.data ?: return null
            val urlStr = (data["url"] as? String).orEmpty()
            if (urlStr.isBlank()) return null
            @Suppress("UNCHECKED_CAST")
            fun strMap(key: String): Map<String, String> =
                (data[key] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                    val ks = k?.toString()?.trim() ?: return@mapNotNull null
                    val vs = v?.toString()?.trim() ?: return@mapNotNull null
                    ks to vs
                }?.toMap().orEmpty()
            fun boolMap(key: String): Map<String, Boolean> =
                (data[key] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                    val ks = k?.toString()?.trim() ?: return@mapNotNull null
                    val vb = (v as? Boolean) ?: v?.toString()?.toBooleanStrictOrNull() ?: return@mapNotNull null
                    ks to vb
                }?.toMap() ?: mapOf("en" to true)
            fun longMap(key: String): Map<String, Long> =
                (data[key] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                    val ks = k?.toString()?.trim() ?: return@mapNotNull null
                    val vl = (v as? Number)?.toLong() ?: return@mapNotNull null
                    ks to vl
                }?.toMap().orEmpty()
            fun strList(key: String): List<String> =
                (data[key] as? List<*>)?.mapNotNull { it?.toString()?.trim() }?.filter { it.isNotBlank() }.orEmpty()

            fun parseVersionHistory(): List<LinkedPageVersion> =
                (data["versionHistory"] as? List<*>)?.mapNotNull { raw ->
                    val version = raw as? Map<*, *> ?: return@mapNotNull null
                    fun versionStr(key: String): String = version[key]?.toString().orEmpty()
                    fun versionStrMap(key: String): Map<String, String> =
                        (version[key] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                            val ks = k?.toString()?.trim() ?: return@mapNotNull null
                            val vs = v?.toString()?.trim() ?: return@mapNotNull null
                            ks to vs
                        }?.toMap().orEmpty()
                    fun versionList(key: String): List<String> =
                        (version[key] as? List<*>)?.mapNotNull { it?.toString()?.trim() }
                            ?.filter { it.isNotBlank() }.orEmpty()
                    LinkedPageVersion(
                        id = versionStr("id"),
                        savedAt = (version["savedAt"] as? Number)?.toLong() ?: 0L,
                        title = versionStr("title"),
                        summary = versionStr("summary"),
                        content = versionStr("content"),
                        localizedTitles = versionStrMap("localizedTitles"),
                        localizedSummaries = versionStrMap("localizedSummaries"),
                        localizedContents = versionStrMap("localizedContents"),
                        articleImages = versionList("articleImages"),
                        reviewStatus = versionStr("reviewStatus").ifBlank { "DRAFT" },
                        isPublished = version["isPublished"] as? Boolean ?: false,
                        publicationStatus = versionStr("publicationStatus").ifBlank { "DRAFT" }
                    )
                }.orEmpty()

            fun parseDiscoveredSubLinks(): List<com.example.model.DiscoveredSubLink> =
                (data["discoveredSubLinks"] as? List<*>)?.mapNotNull { raw ->
                    val m = raw as? Map<*, *> ?: return@mapNotNull null
                    com.example.model.DiscoveredSubLink(
                        url = m["url"]?.toString().orEmpty(),
                        normalizedUrl = m["normalizedUrl"]?.toString().orEmpty(),
                        title = m["title"]?.toString().orEmpty(),
                        anchorText = m["anchorText"]?.toString().orEmpty(),
                        path = m["path"]?.toString().orEmpty(),
                        isSelected = m["isSelected"] as? Boolean ?: true,
                        linkedArticleId = m["linkedArticleId"]?.toString().orEmpty(),
                        extractionStatus = m["extractionStatus"]?.toString().orEmpty().ifBlank { "DISCOVERED" },
                        errorMessage = m["errorMessage"]?.toString().orEmpty(),
                        depth = (m["depth"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1,
                        discoveredFromUrl = m["discoveredFromUrl"]?.toString().orEmpty(),
                        discoveredFromTitle = m["discoveredFromTitle"]?.toString().orEmpty()
                    )
                }.orEmpty()

            val publicationStatus = (data["publicationStatus"] as? String).orEmpty()
            val isPub = (data["isPublished"] as? Boolean)
                ?: publicationStatus.equals("PUBLISHED", ignoreCase = true)
            WebUrlContentModel(
                id = (data["id"] as? String)?.ifBlank { doc.id } ?: doc.id,
                appId = (data["appId"] as? String)?.ifBlank { defaultAppId } ?: defaultAppId,
                subjectId = (data["subjectId"] as? String).orEmpty(),
                unitId = (data["unitId"] as? String).orEmpty(),
                topicId = (data["topicId"] as? String).orEmpty(),
                title = (data["title"] as? String).orEmpty(),
                url = urlStr,
                normalizedUrl = (data["normalizedUrl"] as? String).orEmpty().ifBlank { urlStr },
                sourceHost = (data["sourceHost"] as? String).orEmpty(),
                isHttps = (data["isHttps"] as? Boolean) ?: urlStr.startsWith("https://", ignoreCase = true),
                isPublished = isPub,
                uploadedAt = (data["uploadedAt"] as? Number)?.toLong() ?: 0L,
                updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L,
                tenantId = (data["tenantId"] as? String).orEmpty(),
                validationStatus = (data["validationStatus"] as? String).orEmpty().ifBlank { "VALID" },
                publicationStatus = publicationStatus.ifBlank { if (isPub) "PUBLISHED" else "DRAFT" },
                summary = (data["summary"] as? String).orEmpty(),
                content = (data["content"] as? String).orEmpty(),
                articleImages = strList("articleImages"),
                authorName = (data["authorName"] as? String).orEmpty(),
                publishedDate = (data["publishedDate"] as? String).orEmpty(),
                sourceWebsiteName = (data["sourceWebsiteName"] as? String).orEmpty(),
                localizedTitles = strMap("localizedTitles"),
                localizedSummaries = strMap("localizedSummaries"),
                localizedContents = strMap("localizedContents"),
                approvedLanguages = boolMap("approvedLanguages"),
                translationStatuses = strMap("translationStatuses"),
                translationErrors = strMap("translationErrors"),
                translationRejectionNotes = strMap("translationRejectionNotes"),
                translationHidden = (data["translationHidden"] as? Boolean) ?: false,
                hiddenAppIdsForTranslation = strList("hiddenAppIdsForTranslation"),
                sourceContentHash = (data["sourceContentHash"] as? String).orEmpty(),
                fetchedAt = (data["fetchedAt"] as? Number)?.toLong() ?: 0L,
                hiddenFromAppIds = strList("hiddenFromAppIds"),
                publishedTranslationsAt = longMap("publishedTranslationsAt"),
                isPartialExtraction = (data["isPartialExtraction"] as? Boolean) ?: false,
                extractionWarning = (data["extractionWarning"] as? String).orEmpty(),
                reviewStatus = (data["reviewStatus"] as? String).orEmpty().ifBlank { "APPROVED" },
                versionHistory = parseVersionHistory(),
                parentUrlId = (data["parentUrlId"] as? String).orEmpty(),
                parentUrl = (data["parentUrl"] as? String).orEmpty(),
                discoveredSubLinks = parseDiscoveredSubLinks(),
                parentSubLinkDepth = (data["parentSubLinkDepth"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                discoveredFromUrl = (data["discoveredFromUrl"] as? String).orEmpty(),
                discoveredFromTitle = (data["discoveredFromTitle"] as? String).orEmpty()
            )
        } catch (_: Exception) {
            null
        }
    }

    fun syncWebUrlContentToFirestore(urlDoc: WebUrlContentModel) {
        masterSyncScope.launch {
            syncWebUrlContentToFirestoreAndAwait(urlDoc)
        }
    }

    suspend fun syncWebUrlContentToFirestoreAndAwait(urlDoc: WebUrlContentModel): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                    urlDoc.appId.ifBlank { SampleData.currentActiveAppId.value }
                )
                val payload = webUrlContentToFirestoreMap(urlDoc, appIdOverride = cleanAppId)
                val docRef = firestore.collection("apps").document(cleanAppId)
                    .collection("web_url_contents").document(urlDoc.id)
                docRef
                    .set(payload, SetOptions.merge())
                    .await()
                verifyUrlArticleWrite(docRef.get(com.google.firebase.firestore.Source.SERVER).await(), payload)
                Unit
            }
        }

    fun deleteWebUrlContentFromFirestore(
        urlId: String,
        appId: String = SampleData.currentActiveAppId.value
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                    appId.ifBlank { SampleData.currentActiveAppId.value }
                )
                firestore.collection("apps").document(cleanAppId)
                    .collection("web_url_contents").document(urlId)
                    .delete()
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "deleteWebUrlContentFromFirestore notice: ${e.message}")
            }
        }
    }

    fun syncUniversalCaWebUrlToFirestore(urlDoc: WebUrlContentModel) {
        masterSyncScope.launch {
            syncUniversalCaWebUrlAndAwait(urlDoc)
        }
    }

    suspend fun syncUniversalCaWebUrlAndAwait(urlDoc: WebUrlContentModel): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = webUrlContentToFirestoreMap(urlDoc, appIdOverride = urlDoc.appId.ifBlank { "ALL" })
                val docRef = firestore.collection("universal_ca_web_urls").document(urlDoc.id)
                docRef
                    .set(payload, SetOptions.merge())
                    .await()
                verifyUrlArticleWrite(docRef.get(com.google.firebase.firestore.Source.SERVER).await(), payload)
                Unit
            }
        }

    fun deleteUniversalCaWebUrlFromFirestore(urlId: String) {
        masterSyncScope.launch {
            try {
                firestore.collection("universal_ca_web_urls")
                    .document(urlId)
                    .delete()
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "deleteUniversalCaWebUrlFromFirestore notice: ${e.message}")
            }
        }
    }

    fun syncExamContentSourceModelToFirestore(
        appId: String,
        model: ExamContentSourceModel
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                    appId.ifBlank { SampleData.currentActiveAppId.value }
                )
                val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
                val payload = mapOf(
                    "appId" to cleanAppId,
                    "tenantId" to tenantId,
                    "contentSourceModel" to model.value,
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("apps").document(cleanAppId)
                    .collection("configs").document("content_source_model")
                    .set(payload, SetOptions.merge())
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "syncExamContentSourceModelToFirestore notice: ${e.message}")
            }
        }
    }

    fun syncPdfUploadJobToFirestore(session: PersistedPdfUploadSession) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(session.appId)
                val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
                val payload = mapOf(
                    "sessionId" to session.sessionId,
                    "appId" to cleanAppId,
                    "tenantId" to tenantId,
                    "subjectId" to session.subjectId,
                    "unitId" to session.unitId,
                    "topicId" to session.topicId,
                    "title" to session.title,
                    "fileName" to session.fileName,
                    "storagePath" to session.storagePath,
                    "expectedSizeBytes" to session.expectedSizeBytes,
                    "bytesTransferred" to session.bytesTransferred,
                    "status" to session.status.name,
                    "errorMessage" to (session.errorMessage ?: ""),
                    "updatedAt" to session.updatedAt
                )
                firestore.collection("apps").document(cleanAppId)
                    .collection("pdf_upload_jobs").document(session.sessionId)
                    .set(payload, SetOptions.merge())
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "syncPdfUploadJobToFirestore notice: ${e.message}")
            }
        }
    }

    fun deletePdfUploadJobFromFirestore(appId: String, sessionId: String) {
        masterSyncScope.launch {
            deletePdfUploadJobFromFirestoreAndAwait(appId, sessionId)
        }
    }

    suspend fun deletePdfUploadJobFromFirestoreAndAwait(appId: String, sessionId: String) =
        withContext(Dispatchers.IO) {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                firestore.collection("apps").document(cleanAppId)
                    .collection("pdf_upload_jobs").document(sessionId)
                    .delete()
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "deletePdfUploadJobFromFirestoreAndAwait notice: ${e.message}")
            }
        }

    fun syncMonthlyCurrentAffairsToFirestore(model: MonthlyCurrentAffairsModel) {
        masterSyncScope.launch {
            syncMonthlyCurrentAffairsToFirestoreAndAwait(model)
        }
    }

    suspend fun syncMonthlyCurrentAffairsToFirestoreAndAwait(
        model: MonthlyCurrentAffairsModel
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                model.appId.ifBlank { SampleData.currentActiveAppId.value }
            )
            val scoped = model.copy(appId = cleanAppId)
            firestore.collection("apps").document(cleanAppId)
                .collection("monthly_current_affairs").document(scoped.id)
                .set(scoped, SetOptions.merge())
                .await()
            Unit
        }
    }

    fun deleteMonthlyCurrentAffairsFromFirestore(id: String) {
        masterSyncScope.launch {
            deleteMonthlyCurrentAffairsFromFirestoreAndAwait(id, SampleData.currentActiveAppId.value)
        }
    }

    suspend fun deleteMonthlyCurrentAffairsFromFirestoreAndAwait(
        id: String,
        appId: String = SampleData.currentActiveAppId.value
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            firestore.collection("apps").document(cleanAppId)
                .collection("monthly_current_affairs").document(id)
                .delete()
                .await()
            Unit
        }
    }

    fun deleteLegacyMonthlyCurrentAffairsProjection(compilationId: String) {
        masterSyncScope.launch {
            try {
                firestore.collection("monthly_current_affairs").document(compilationId).delete().await()
            } catch (_: Exception) {
            }
        }
    }

    fun deleteUniversalMonthlyCurrentAffairsFromFirestore(
        compilationId: String,
        appId: String
    ) {
        masterSyncScope.launch {
            try {
                val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
                val docId = "${compilationId}_$cleanAppId"
                firestore.collection("apps").document(cleanAppId)
                    .collection("monthly_current_affairs").document(docId)
                    .delete()
                    .await()
            } catch (_: Exception) {
            }
        }
    }

    fun syncUniversalMonthlyCurrentAffairsToFirestore(
        ca: MonthlyCurrentAffairsModel,
        documentId: String,
        onComplete: (Exception?) -> Unit = {}
    ) {
        masterSyncScope.launch {
            val res = syncUniversalMonthlyCurrentAffairsToFirestoreAndAwait(ca, documentId)
            withContext(Dispatchers.Main) {
                onComplete(res.exceptionOrNull() as? Exception)
            }
        }
    }

    suspend fun syncUniversalMonthlyCurrentAffairsToFirestoreAndAwait(
        ca: MonthlyCurrentAffairsModel,
        documentId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                ca.appId.ifBlank { SampleData.currentActiveAppId.value }
            )
            val scoped = ca.copy(id = documentId, appId = cleanAppId)
            firestore.collection("apps").document(cleanAppId)
                .collection("monthly_current_affairs").document(documentId)
                .set(scoped, SetOptions.merge())
                .await()
            Unit
        }
    }

    suspend fun syncCurrentAffairsArticleToFirestoreAndAwait(
        article: CurrentAffair
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                article.appId.ifBlank { SampleData.currentActiveAppId.value }
            )
            val scoped = article.copy(appId = cleanAppId)
            val docRef = firestore.collection("apps").document(cleanAppId)
                .collection("current_affairs_articles").document(scoped.id)
            docRef
                .set(scoped, SetOptions.merge())
                .await()
            val saved = docRef.get(com.google.firebase.firestore.Source.SERVER).await()
            val savedData = saved.data ?: error("Firestore did not return the saved article.")
            val expectedFields = mapOf(
                "id" to scoped.id,
                "appId" to scoped.appId,
                "status" to scoped.status,
                "externalUrl" to scoped.externalUrl,
                "normalizedExternalUrl" to scoped.normalizedExternalUrl,
                "title" to scoped.title,
                "summary" to scoped.summary,
                "content" to scoped.content,
                "articleImages" to scoped.articleImages,
                "localizedTitles" to scoped.localizedTitles,
                "localizedSummaries" to scoped.localizedSummaries,
                "localizedContents" to scoped.localizedContents,
                "localizedKeyPoints" to scoped.localizedKeyPoints,
                "localizedExplanations" to scoped.localizedExplanations,
                "approvedLanguages" to scoped.approvedLanguages,
                "translationStatuses" to scoped.translationStatuses,
                "translationErrors" to scoped.translationErrors,
                "publishedTranslationsAt" to scoped.publishedTranslationsAt,
                "sourceContentHash" to scoped.sourceContentHash,
                "updatedAt" to scoped.updatedAt
            )
            expectedFields.forEach { (key, value) ->
                check(savedData[key] == value) { "Saved article verification failed for '$key'." }
            }
            Unit
        }
    }

    private fun verifyUrlArticleWrite(
        snapshot: com.google.firebase.firestore.DocumentSnapshot,
        payload: Map<String, Any>
    ) {
        val savedData = snapshot.data ?: error("Firestore did not return the saved URL article.")
        val requiredFields = listOf(
            "id", "appId", "url", "title", "summary", "content", "articleImages",
            "localizedTitles", "localizedSummaries", "localizedContents", "approvedLanguages",
            "translationStatuses", "publishedTranslationsAt", "isPublished", "publicationStatus",
            "sourceContentHash"
        )
        requiredFields.forEach { key ->
            check(savedData[key] == payload[key]) { "Saved URL article verification failed for '$key'." }
        }
    }

    suspend fun deleteCurrentAffairsArticleFromFirestoreAndAwait(
        id: String,
        appId: String = SampleData.currentActiveAppId.value
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            firestore.collection("apps").document(cleanAppId)
                .collection("current_affairs_articles").document(id)
                .delete()
                .await()
            Unit
        }
    }

    suspend fun syncCurrentAffairsDepartmentConfigAndAwait(
        appId: String,
        config: CurrentAffairsDepartmentConfig
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val scoped = config.copy(appId = cleanAppId)
            firestore.collection("apps").document(cleanAppId)
                .collection("configs").document("current_affairs_department")
                .set(scoped, SetOptions.merge())
                .await()
            Unit
        }
    }

    suspend fun hasDuplicateExternalArticleUrlInFirestore(
        appId: String,
        normalizedUrl: String,
        excludeId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val snap = firestore.collection("apps").document(cleanAppId)
                .collection("current_affairs_articles")
                .whereEqualTo("normalizedExternalUrl", normalizedUrl)
                .get()
                .await()
            snap.documents.any { doc -> doc.id != excludeId }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun logCurrentAffairsAuditAndAwait(
        appId: String,
        entry: CurrentAffairsAuditLog
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(
                appId.ifBlank { SampleData.currentActiveAppId.value }
            )
            val scoped = entry.copy(appId = cleanAppId)
            firestore.collection("apps").document(cleanAppId)
                .collection("current_affairs_audit").document(scoped.id)
                .set(scoped, SetOptions.merge())
                .await()
            Unit
        }
    }

    fun observeCurrentAffairsAuditLogs(
        appId: String,
        limit: Long = 40L
    ): Flow<List<CurrentAffairsAuditLog>> = callbackFlow {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val reg = try {
            firestore.collection("apps").document(cleanAppId)
                .collection("current_affairs_audit")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(limit)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        return@addSnapshotListener
                    }
                    val logs = snap?.documents?.mapNotNull { doc ->
                        try {
                            doc.toObject(CurrentAffairsAuditLog::class.java)
                        } catch (_: Exception) {
                            null
                        }
                    }.orEmpty()
                    trySend(logs)
                }
        } catch (_: Exception) {
            null
        }
        awaitClose { reg?.remove() }
    }

    fun syncTranslationVisibilityConfigToFirestore(
        config: TranslationVisibilityConfig,
        onComplete: (Result<Unit>) -> Unit = {}
    ) {
        masterSyncScope.launch {
            val res = runCatching {
                val payload = mapOf(
                    "configJson" to gson.toJson(config),
                    "updatedAt" to config.updatedAt
                )
                firestore.collection("global_admin_configs")
                    .document("translation_visibility")
                    .set(payload, SetOptions.merge())
                    .await()
                Unit
            }
            withContext(Dispatchers.Main) {
                onComplete(res)
            }
        }
    }

    fun fetchMediaAssetFromFirestore(
        fileName: String,
        onResult: (ByteArray?) -> Unit
    ) {
        masterSyncScope.launch {
            val bytes = try {
                val snap = firestore.collection("media_assets").document(fileName).get().await()
                val base64 = snap.getString("base64Data") ?: snap.getString("data")
                if (!base64.isNullOrBlank()) {
                    Base64.decode(base64, Base64.DEFAULT)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
            withContext(Dispatchers.Main) {
                onResult(bytes)
            }
        }
    }

    fun fetchUserProfileFromFirestore(
        email: String,
        onSuccess: (UserProfileModel?) -> Unit,
        onFailure: (Exception) -> Unit = {},
        appIdOverride: String? = null
    ) {
        masterSyncScope.launch {
            try {
                val appId = TenantAuthManager.normalizeInternalAppId(
                    appIdOverride ?: SampleData.currentActiveAppId.value
                )
                val centralUser = CentralIdentityAuthManager.currentUserOrNull()
                val legacyUser = try { auth.currentUser?.takeUnless { it.isAnonymous } } catch (_: Exception) { null }
                val uid = centralUser?.uid ?: legacyUser?.uid
                if (uid.isNullOrBlank()) {
                    withContext(Dispatchers.Main) { onSuccess(null) }
                    return@launch
                }
                val profile = if (centralUser != null) {
                    val centralDb = CentralIdentityAuthManager.getFirestore(SampleData.getAppContext())
                    val centralSnap = centralDb.collection("examApps").document(appId)
                        .collection("users").document(uid)
                        .collection("profile").document("main")
                        .get()
                        .await()
                    if (centralSnap.exists()) {
                        centralSnap.toObject(UserProfileModel::class.java)
                    } else {
                        null
                    }
                } else {
                    val snap = firestore.collection("apps").document(appId)
                        .collection("users").document(uid)
                        .get()
                        .await()
                    if (snap.exists()) {
                        snap.toObject(UserProfileModel::class.java)
                    } else {
                        val scopedDocId = TenantAuthManager.getScopedUserDocId(appId, uid)
                        val rootSnap = firestore.collection("users").document(scopedDocId).get().await()
                        if (rootSnap.exists()) rootSnap.toObject(UserProfileModel::class.java) else null
                    }
                }
                withContext(Dispatchers.Main) {
                    onSuccess(profile)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onFailure(e)
                }
            }
        }
    }

    fun syncUserProfileToFirestore(profile: UserProfileModel) {
        masterSyncScope.launch {
            try {
                val centralUser = CentralIdentityAuthManager.currentUserOrNull()
                val legacyUser = try { auth.currentUser?.takeUnless { it.isAnonymous } } catch (_: Exception) { null }
                val currentUser = centralUser ?: legacyUser ?: return@launch
                if (currentUser.isAnonymous) return@launch
                val appId = TenantAuthManager.normalizeInternalAppId(
                    profile.targetAppId.ifBlank { SampleData.currentActiveAppId.value }
                )
                val binding = TenantAuthManager.resolveBindingForAppId(appId)
                val uid = currentUser.uid
                val payload = mapOf(
                    "uid" to uid,
                    "firebaseUid" to uid,
                    "appId" to appId,
                    "internalAppTenantId" to appId,
                    "firebaseAuthTenantId" to binding.firebaseAuthTenantId,
                    "firebaseProjectId" to if (centralUser != null) CentralIdentityAuthManager.PROJECT_ID else binding.firebaseProjectId,
                    "name" to profile.name,
                    "email" to profile.email,
                    "phone" to profile.phone,
                    "district" to profile.district,
                    "profileImageUrl" to (profile.profileImageUrl ?: ""),
                    "customProfileImageUrl" to (profile.customProfileImageUrl ?: ""),
                    "hasResetToAdminDefault" to profile.hasResetToAdminDefault,
                    "targetExam" to profile.targetExam,
                    "targetAppId" to appId,
                    "preferredLanguage" to profile.preferredLanguage,
                    "updatedAt" to System.currentTimeMillis()
                )
                if (centralUser != null) {
                    val centralDb = CentralIdentityAuthManager.getFirestore(SampleData.getAppContext())
                    centralDb.collection("examApps").document(appId)
                        .collection("users").document(uid)
                        .collection("profile").document("main")
                        .set(payload, SetOptions.merge())
                        .await()
                } else {
                    firestore.collection("apps").document(appId)
                        .collection("users").document(uid)
                        .set(payload, SetOptions.merge())
                        .await()
                }
            } catch (e: Exception) {
                Log.w(TAG, "syncUserProfileToFirestore notice: ${e.message}")
            }
        }
    }

    internal fun parseFirestoreSubscriptionPlan(
        docId: String,
        data: Map<String, Any?>,
        expectedAppId: String
    ): SubscriptionPlan? {
        val cleanExpected = TenantAuthManager.normalizeInternalAppId(expectedAppId).ifBlank { expectedAppId.trim() }
        if (cleanExpected.isBlank() || cleanExpected.equals("ALL", ignoreCase = true)) return null

        val rawDocAppId = (data["appId"] as? String)?.trim().orEmpty()
        if (rawDocAppId.isNotBlank()) {
            val normalizedDocAppId = TenantAuthManager.normalizeInternalAppId(rawDocAppId).ifBlank { rawDocAppId }
            if (!normalizedDocAppId.equals(cleanExpected, ignoreCase = true)) {
                return null
            }
        }

        val planId = (data["planId"] as? String)?.trim()?.ifBlank { docId } ?: docId
        if (planId.isBlank() || planId == "1_day_pass") return null
        if (data["isSoftDeleted"] == true) return null

        val priceRupees = (data["priceRupees"] as? Number)?.toInt()
            ?: ((data["amountPaise"] as? Number)?.toInt()?.div(100))
            ?: (data["price"] as? Number)?.toInt()
            ?: 0
        val originalPriceRupees = (data["originalPriceRupees"] as? Number)?.toInt()
            ?: priceRupees
        val durationDays = (data["durationDays"] as? Number)?.toInt()
            ?: com.example.data.SubscriptionRepository.calculateValidityDays(
                planId,
                (data["name"] as? String).orEmpty()
            )
        val isActiveFlag = data["isActive"] as? Boolean ?: true
        val statusName = (data["status"] as? String)?.trim()?.uppercase().orEmpty()
        val status = when {
            !isActiveFlag -> PlanStatus.INACTIVE
            statusName == PlanStatus.SCHEDULED.name -> PlanStatus.SCHEDULED
            statusName == PlanStatus.EXPIRED.name -> PlanStatus.EXPIRED
            statusName == PlanStatus.INACTIVE.name -> PlanStatus.INACTIVE
            else -> PlanStatus.ACTIVE
        }
        val features = (data["features"] as? List<*>)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()
        val productIdRef = (data["productId"] as? String)?.trim()
            ?.ifBlank { (data["productIdReference"] as? String)?.trim().orEmpty() }
            .orEmpty()
        val basePlanIdRef = (data["basePlanId"] as? String)?.trim()
            ?.ifBlank { (data["basePlanIdReference"] as? String)?.trim().orEmpty() }
            .orEmpty()

        return SubscriptionPlan(
            id = planId,
            name = (data["name"] as? String)?.trim()?.ifBlank { planId } ?: planId,
            subtitle = (data["subtitle"] as? String).orEmpty().trim(),
            price = priceRupees,
            originalPrice = originalPriceRupees.coerceAtLeast(priceRupees),
            effectiveMonthly = (data["effectiveMonthly"] as? String).orEmpty(),
            discountText = (data["promotionalLabel"] as? String)
                ?.takeIf { it.isNotBlank() }
                ?: (data["discountText"] as? String).orEmpty(),
            iconEmoji = (data["iconEmoji"] as? String)?.ifBlank { "🎯" } ?: "🎯",
            features = features,
            durationDays = durationDays,
            currency = (data["currency"] as? String)?.ifBlank { "INR" } ?: "INR",
            currencySymbol = (data["currencySymbol"] as? String)?.ifBlank { "₹" } ?: "₹",
            pricingTier = (data["pricingTier"] as? String).orEmpty().trim(),
            billingPeriod = (data["billingPeriod"] as? String).orEmpty().trim(),
            configurationStatus = (data["configurationStatus"] as? String)?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: if (productIdRef.isNotBlank() && basePlanIdRef.isNotBlank()) "CONFIGURED" else "NOT_CONFIGURED",
            productIdReference = productIdRef,
            basePlanIdReference = basePlanIdRef,
            displayOrder = (data["displayOrder"] as? Number)?.toInt() ?: 0,
            status = status,
            isBestValue = data["isBestValue"] == true,
            buttonColorHex = (data["buttonColorHex"] as? String)?.ifBlank { "#2563EB" } ?: "#2563EB",
            cardBgColorHex = (data["cardBgColorHex"] as? String)?.ifBlank { "#EFF6FF" } ?: "#EFF6FF",
            borderColorHex = (data["borderColorHex"] as? String)?.ifBlank { "#BFDBFE" } ?: "#BFDBFE",
            // Strictly scope every fetched plan to the owning appId path.
            targetAppIds = listOf(cleanExpected),
            isSoftDeleted = false,
            version = (data["version"] as? Number)?.toInt() ?: 1,
            updatedAt = (data["updatedAtMs"] as? Number)?.toLong()
                ?: (data["updatedAt"] as? Number)?.toLong()
                ?: System.currentTimeMillis()
        )
    }

    /**
     * Fetches subscription plans strictly belonging to [appId] from
     * `apps/{appId}/subscription_plans` with server-side `whereEqualTo("appId", appId)` filtering
     * plus defensive client-side `appId` verification.
     */
    suspend fun fetchStrictSubscriptionPlansForApp(appId: String): Result<List<SubscriptionPlan>> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        if (cleanAppId.isBlank() || cleanAppId.equals("ALL", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("A specific immutable appId is required."))
        }
        return try {
            val snapshot = firestore
                .collection("apps")
                .document(cleanAppId)
                .collection("subscription_plans")
                .whereEqualTo("appId", cleanAppId)
                .get()
                .await()
            val plans = snapshot.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                parseFirestoreSubscriptionPlan(doc.id, data, cleanAppId)
            }.sortedWith(compareBy<SubscriptionPlan> { it.displayOrder }.thenBy { it.id })
            Result.success(plans)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.w(TAG, "fetchStrictSubscriptionPlansForApp($cleanAppId) notice: ${e.message}")
            Result.failure(e)
        }
    }

    fun syncSubscriptionPlanToFirestore(
        plan: SubscriptionPlan,
        appIdOverride: String? = null
    ) {
        masterSyncScope.launch {
            try {
                val explicitTargets = plan.targetAppIds
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                    .map { TenantAuthManager.normalizeInternalAppId(it).ifBlank { it } }
                val targets = when {
                    !appIdOverride.isNullOrBlank() && !appIdOverride.trim().equals("ALL", ignoreCase = true) -> listOf(
                        TenantAuthManager.normalizeInternalAppId(appIdOverride).ifBlank { appIdOverride.trim() }
                    )
                    explicitTargets.isNotEmpty() -> explicitTargets.distinct()
                    plan.targetAppIds.any { it.trim().equals("ALL", ignoreCase = true) } -> {
                        SampleData.appsListState
                            .map { TenantAuthManager.normalizeInternalAppId(it.id).ifBlank { it.id } }
                            .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                            .distinct()
                    }
                    else -> emptyList()
                }
                if (targets.isEmpty()) {
                    Log.w(TAG, "syncSubscriptionPlanToFirestore skipped: no explicit target appId")
                    return@launch
                }
                val isActiveFlag = !plan.isSoftDeleted && plan.status == PlanStatus.ACTIVE
                for (targetAppId in targets) {
                    val payload = mutableMapOf<String, Any?>(
                        "id" to plan.id,
                        "planId" to plan.id,
                        "appId" to targetAppId,
                        "name" to plan.name,
                        "subtitle" to plan.subtitle,
                        "description" to plan.subtitle,
                        "priceRupees" to plan.price,
                        "amountPaise" to (plan.price * 100),
                        "originalPriceRupees" to plan.originalPrice.coerceAtLeast(plan.price),
                        "effectiveMonthly" to plan.effectiveMonthly,
                        "discountText" to plan.discountText,
                        "promotionalLabel" to plan.discountText,
                        "iconEmoji" to plan.iconEmoji,
                        "features" to plan.features,
                        "durationDays" to plan.durationDays,
                        "currency" to plan.currency.ifBlank { "INR" },
                        "currencySymbol" to plan.currencySymbol.ifBlank { "₹" },
                        "displayOrder" to plan.displayOrder,
                        "status" to plan.status.name,
                        "isActive" to isActiveFlag,
                        "isBestValue" to plan.isBestValue,
                        "isSoftDeleted" to plan.isSoftDeleted,
                        // Every per-app document strictly owns only its own appId.
                        "targetAppIds" to listOf(targetAppId),
                        "buttonColorHex" to plan.buttonColorHex,
                        "cardBgColorHex" to plan.cardBgColorHex,
                        "borderColorHex" to plan.borderColorHex,
                        "version" to plan.version,
                        "updatedAt" to plan.updatedAt,
                        "updatedAtMs" to plan.updatedAt
                    )
                    if (plan.productIdReference.isNotBlank()) {
                        payload["productIdReference"] = plan.productIdReference
                    }
                    if (plan.basePlanIdReference.isNotBlank()) {
                        payload["basePlanIdReference"] = plan.basePlanIdReference
                    }
                    if (plan.pricingTier.isNotBlank()) {
                        payload["pricingTier"] = plan.pricingTier
                    }
                    if (plan.billingPeriod.isNotBlank()) {
                        payload["billingPeriod"] = plan.billingPeriod
                    }
                    firestore.collection("apps").document(targetAppId)
                        .collection("subscription_plans").document(plan.id)
                        .set(payload, SetOptions.merge())
                        .await()
                }
            } catch (e: Exception) {
                Log.w(TAG, "syncSubscriptionPlanToFirestore notice: ${e.message}")
            }
        }
    }
}
