package com.example.util

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.SampleData
import com.example.data.UserMetadataDataStoreRepository
import com.google.firebase.firestore.ListenerRegistration
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

data class AppDefaultProfilePictureConfig(
    val appId: String = "",
    val tenantId: String = "",
    val imageUrl: String = "",
    val storagePath: String = "",
    val updatedAt: Long = 0L,
    val updatedByUid: String = ""
)

data class ValidatedProfileImage(
    val bytes: ByteArray,
    val contentType: String,
    val extension: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long
) {
    val formattedSize: String
        get() {
            val kb = sizeBytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format(java.util.Locale.US, "%.2f MB", mb)
                kb >= 1.0 -> String.format(java.util.Locale.US, "%.0f KB", kb)
                else -> "$sizeBytes B"
            }
        }
}

/**
 * Manages per-app Admin Default Profile Pictures and per-user Custom Profile Picture overrides
 * with strict multi-app & multi-tenant isolation, format/size validation, and priority resolution.
 */
object AppProfilePictureManager {
    private const val TAG = "AppProfilePictureMgr"
    private const val SETTING_ID = "default_profile_picture"
    private const val PREFS_NAME = "app_default_profile_prefs"
    private const val KEY_PREFIX_URL = "default_url_"
    const val MAX_PROFILE_IMAGE_BYTES = 5L * 1024L * 1024L // 5 MB

    private val ALLOWED_MIME_TYPES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listeners = ConcurrentHashMap<String, ListenerRegistration>()

    private val _appDefaultsMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val appDefaultsMap: StateFlow<Map<String, String>> = _appDefaultsMap.asStateFlow()

    fun getDefaultProfileUrlForApp(
        appId: String,
        context: Context? = SampleData.getAppContext()
    ): String {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val mem = _appDefaultsMap.value[cleanAppId]
        if (mem != null) return mem
        val fromAppList = SampleData.appsListState.find { it.id == cleanAppId }?.defaultProfileImageUrl
        if (!fromAppList.isNullOrBlank()) return fromAppList
        val cached = readCachedUrl(context, cleanAppId)
        if (!cached.isNullOrBlank()) {
            updateInMemoryDefault(cleanAppId, cached)
            return cached
        }
        return ""
    }

    fun startObservingAppDefault(
        appId: String,
        context: Context? = SampleData.getAppContext()
    ) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        if (cleanAppId.isBlank()) return

        // Restore local cached URL immediately for fast UI render
        val cached = readCachedUrl(context, cleanAppId)
        if (!cached.isNullOrBlank() && _appDefaultsMap.value[cleanAppId].isNullOrBlank()) {
            updateInMemoryDefault(cleanAppId, cached)
        }

        val expectedTenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
        listeners.computeIfAbsent(cleanAppId) {
            FirebaseSyncManager.firestore.collection("apps")
                .document(cleanAppId)
                .collection("admin_settings")
                .document(SETTING_ID)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Default profile listener notice for '$cleanAppId': ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null || !snapshot.exists()) {
                        applySyncedAppDefault(cleanAppId, "", context)
                        return@addSnapshotListener
                    }
                    val snapAppId = snapshot.getString("appId")
                    val snapTenantId = snapshot.getString("tenantId")
                    if (snapAppId != cleanAppId ||
                        (expectedTenantId.isNotBlank() && snapTenantId != expectedTenantId)
                    ) {
                        Log.w(TAG, "Ignored mismatched default profile setting for '$cleanAppId'")
                        return@addSnapshotListener
                    }
                    val json = snapshot.getString("settingsJson") ?: return@addSnapshotListener
                    try {
                        val cfg = gson.fromJson(json, AppDefaultProfilePictureConfig::class.java)
                        if (cfg != null && cfg.appId == cleanAppId) {
                            applySyncedAppDefault(cleanAppId, cfg.imageUrl.trim(), context)
                        }
                    } catch (parseErr: Exception) {
                        Log.w(TAG, "Unable to parse default profile config for '$cleanAppId': ${parseErr.message}")
                    }
                }
        }
    }

    /** Detaches the per-app listener when the active tenant changes or the host is destroyed. */
    fun stopObservingAppDefault(appId: String) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        listeners.remove(cleanAppId)?.let { registration ->
            runCatching { registration.remove() }
        }
    }

    suspend fun fetchAppDefaultUrlOnce(
        appId: String,
        context: Context? = SampleData.getAppContext()
    ): String = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        if (cleanAppId.isBlank()) return@withContext ""
        val cached = readCachedUrl(context, cleanAppId).orEmpty()
        try {
            val expectedTenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
            val snapshot = FirebaseSyncManager.firestore.collection("apps")
                .document(cleanAppId)
                .collection("admin_settings")
                .document(SETTING_ID)
                .get()
                .await()
            if (snapshot != null && snapshot.exists()) {
                val snapAppId = snapshot.getString("appId")
                val snapTenantId = snapshot.getString("tenantId")
                if (snapAppId == cleanAppId && (expectedTenantId.isBlank() || snapTenantId == expectedTenantId)) {
                    val json = snapshot.getString("settingsJson")
                    if (!json.isNullOrBlank()) {
                        val cfg = gson.fromJson(json, AppDefaultProfilePictureConfig::class.java)
                        val url = cfg?.imageUrl?.trim().orEmpty()
                        applySyncedAppDefault(cleanAppId, url, context)
                        return@withContext url
                    }
                }
            } else {
                applySyncedAppDefault(cleanAppId, "", context)
                return@withContext ""
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchAppDefaultUrlOnce note for '$cleanAppId': ${e.message}")
        }
        cached.ifBlank { _appDefaultsMap.value[cleanAppId].orEmpty() }
    }

    fun refreshDefaultsForApps(
        appIds: List<String>,
        context: Context? = SampleData.getAppContext()
    ) {
        scope.launch {
            appIds.distinct().forEach { id ->
                runCatching { fetchAppDefaultUrlOnce(id, context) }
            }
        }
    }

    /**
     * Validates format (JPEG/PNG/WebP MIME + magic bytes + decoded bounds) and size (<= 5 MB).
     */
    fun validatePickedImage(context: Context, uri: Uri): Result<ValidatedProfileImage> {
        return try {
            val resolver = context.applicationContext.contentResolver
            val reportedMime = resolver.getType(uri)?.lowercase()?.trim()
            if (reportedMime != null && reportedMime !in ALLOWED_MIME_TYPES && !reportedMime.startsWith("image/")) {
                return Result.failure(IllegalArgumentException("Only JPEG, PNG, and WebP images are supported."))
            }

            // Pre-check OpenableColumns.SIZE when available to fail fast on huge files
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        val reportedSize = cursor.getLong(sizeIdx)
                        if (reportedSize > MAX_PROFILE_IMAGE_BYTES) {
                            val mb = reportedSize / (1024.0 * 1024.0)
                            return Result.failure(
                                IllegalArgumentException(
                                    String.format(
                                        java.util.Locale.US,
                                        "Image size (%.2f MB) exceeds the 5 MB limit.",
                                        mb
                                    )
                                )
                            )
                        }
                    }
                }
            }

            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(16 * 1024)
                val out = ByteArrayOutputStream()
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > MAX_PROFILE_IMAGE_BYTES) {
                        val mb = total / (1024.0 * 1024.0)
                        return Result.failure(
                            IllegalArgumentException(
                                String.format(
                                    java.util.Locale.US,
                                    "Image exceeds the 5 MB maximum limit (> %.1f MB).",
                                    mb
                                )
                            )
                        )
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: return Result.failure(IllegalArgumentException("Unable to read the selected image file."))

            if (bytes.isEmpty()) {
                return Result.failure(IllegalArgumentException("Selected image file is empty."))
            }

            val detected = detectImageFormat(bytes)
                ?: return Result.failure(IllegalArgumentException("Unsupported format. Please select a valid JPEG, PNG, or WebP image."))

            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                return Result.failure(IllegalArgumentException("Selected file could not be decoded as a valid image."))
            }

            Result.success(
                ValidatedProfileImage(
                    bytes = bytes,
                    contentType = detected.first,
                    extension = detected.second,
                    width = opts.outWidth,
                    height = opts.outHeight,
                    sizeBytes = bytes.size.toLong()
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.localizedMessage ?: "Failed to validate selected image."))
        }
    }

    /**
     * Admin-only: uploads & persists a default profile picture strictly for [targetAppId].
     * Never modifies any other app and never overwrites users who have custom profile pictures.
     */
    suspend fun uploadAndSetAdminDefault(
        context: Context,
        targetAppId: String,
        validated: ValidatedProfileImage,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(targetAppId)
            val authCheck = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                context = appContext,
                appId = cleanAppId
            )
            val authorized = authCheck.getOrElse { err ->
                throw SecurityException(err.message ?: "Admin Firebase authentication required.")
            }
            val appTenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
            require(appTenantId.isNotBlank()) { "Missing tenant binding for app '$cleanAppId'." }

            // Capture any previous default storagePath for best-effort cleanup after update succeeds
            val previousStoragePath = runCatching {
                val prevSnap = FirebaseSyncManager.firestore.collection("apps")
                    .document(cleanAppId)
                    .collection("admin_settings")
                    .document(SETTING_ID)
                    .get()
                    .await()
                val prevJson = prevSnap.getString("settingsJson")
                if (!prevJson.isNullOrBlank()) {
                    gson.fromJson(prevJson, AppDefaultProfilePictureConfig::class.java)?.storagePath.orEmpty()
                } else ""
            }.getOrDefault("")

            val objectKey = "apps/$cleanAppId/default_profile/default_${System.currentTimeMillis()}.${validated.extension}"
            val uploadResult = CloudflareR2Client.uploadAssetBytes(
                objectKey = objectKey,
                bytes = validated.bytes,
                contentType = validated.contentType,
                appId = cleanAppId,
                tenantId = appTenantId,
                onProgress = onProgress
            )
            require(uploadResult.sizeBytes == validated.sizeBytes) {
                "Cloud upload size verification failed."
            }

            val config = AppDefaultProfilePictureConfig(
                appId = cleanAppId,
                tenantId = appTenantId,
                imageUrl = uploadResult.url,
                storagePath = objectKey,
                updatedAt = System.currentTimeMillis(),
                updatedByUid = authorized.uid
            )

            FirebaseSyncManager.firestore.collection("apps")
                .document(cleanAppId)
                .collection("admin_settings")
                .document(SETTING_ID)
                .set(
                    mapOf(
                        "appId" to cleanAppId,
                        "tenantId" to appTenantId,
                        "settingId" to SETTING_ID,
                        "settingsJson" to gson.toJson(config),
                        "updatedAt" to config.updatedAt
                    )
                )
                .await()

            applySyncedAppDefault(cleanAppId, uploadResult.url, appContext)

            // Best-effort cleanup of previous default asset in same app's default_profile folder
            if (previousStoragePath.startsWith("apps/$cleanAppId/default_profile/") && previousStoragePath != objectKey) {
                scope.launch {
                    runCatching {
                        CloudflareR2Client.deleteObject(CloudflareR2Client.BUCKET_ASSETS, previousStoragePath)
                    }
                }
            }

            Result.success(uploadResult.url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Admin default profile upload failed for $targetAppId", e)
            Result.failure(e)
        }
    }

    /**
     * Admin-only: removes/clears the Admin default profile picture strictly for [targetAppId].
     * Never affects any other app or any user's custom uploaded profile picture.
     */
    suspend fun removeAdminDefault(
        context: Context,
        targetAppId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(targetAppId)
            val authorized = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                context = appContext,
                appId = cleanAppId
            ).getOrElse { err ->
                throw SecurityException(err.message ?: "Admin Firebase authentication required.")
            }
            val appTenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
            require(appTenantId.isNotBlank()) { "Missing tenant binding for app '$cleanAppId'." }

            val previousStoragePath = runCatching {
                val prevSnap = FirebaseSyncManager.firestore.collection("apps")
                    .document(cleanAppId)
                    .collection("admin_settings")
                    .document(SETTING_ID)
                    .get()
                    .await()
                val prevJson = prevSnap.getString("settingsJson")
                if (!prevJson.isNullOrBlank()) {
                    gson.fromJson(prevJson, AppDefaultProfilePictureConfig::class.java)?.storagePath.orEmpty()
                } else ""
            }.getOrDefault("")

            val cleared = AppDefaultProfilePictureConfig(
                appId = cleanAppId,
                tenantId = appTenantId,
                imageUrl = "",
                storagePath = "",
                updatedAt = System.currentTimeMillis(),
                updatedByUid = authorized.uid
            )

            FirebaseSyncManager.firestore.collection("apps")
                .document(cleanAppId)
                .collection("admin_settings")
                .document(SETTING_ID)
                .set(
                    mapOf(
                        "appId" to cleanAppId,
                        "tenantId" to appTenantId,
                        "settingId" to SETTING_ID,
                        "settingsJson" to gson.toJson(cleared),
                        "updatedAt" to cleared.updatedAt
                    )
                )
                .await()

            applySyncedAppDefault(cleanAppId, "", appContext)

            if (previousStoragePath.startsWith("apps/$cleanAppId/default_profile/")) {
                scope.launch {
                    runCatching {
                        CloudflareR2Client.deleteObject(CloudflareR2Client.BUCKET_ASSETS, previousStoragePath)
                    }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Admin default profile removal failed for $targetAppId", e)
            Result.failure(e)
        }
    }

    /**
     * Authenticated User: uploads a validated personal profile picture under
     * `apps/{appId}/users/{uid}/profile_{timestamp}.{ext}`, sets user custom override,
     * and preserves it independently from Admin default updates.
     */
    suspend fun uploadAndSaveUserCustomPicture(
        context: Context,
        validated: ValidatedProfileImage,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            val binding = TenantAuthManager.resolveActiveTenantBinding(
                appIdOverride = cleanAppId,
                context = appContext
            )
            val currentUser = FirebaseSyncManager.auth.currentUser
            val identity = TenantAuthManager.currentAccountIdentity(
                appIdOverride = binding.internalAppTenantId,
                context = appContext
            )
            if (currentUser == null || currentUser.isAnonymous || identity == null || identity.uid != currentUser.uid) {
                throw SecurityException("Please sign in to upload a personal profile picture.")
            }

            val previousCustomUrl = SampleData.userProfileState.value.customProfileImageUrl.orEmpty()
            val objectKey = "apps/${identity.appId}/users/${identity.uid}/profile_${System.currentTimeMillis()}.${validated.extension}"

            val uploadResult = CloudflareR2Client.uploadAssetBytes(
                objectKey = objectKey,
                bytes = validated.bytes,
                contentType = validated.contentType,
                appId = identity.appId,
                tenantId = identity.firebaseAuthTenantId,
                onProgress = onProgress
            )
            require(uploadResult.sizeBytes == validated.sizeBytes) {
                "Uploaded image size verification failed."
            }
            val downloadUrl = uploadResult.url

            val updatedProfile = withContext(Dispatchers.Main) {
                val current = SampleData.userProfileState.value
                val next = current.copy(
                    profileImageUrl = downloadUrl,
                    customProfileImageUrl = downloadUrl,
                    hasResetToAdminDefault = false
                )
                SampleData.userProfileState.value = next
                next
            }

            persistUserProfileEverywhere(appContext, updatedProfile, binding.firebaseAuthTenantId, downloadUrl)

            // Best-effort delete of user's prior personal cloud image in same app/uid folder
            extractUserOwnProfileObjectKey(previousCustomUrl, identity.appId, identity.uid)?.let { prevKey ->
                if (prevKey != objectKey) {
                    scope.launch {
                        runCatching { CloudflareR2Client.deleteObject(CloudflareR2Client.BUCKET_ASSETS, prevKey) }
                    }
                }
            }

            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "User custom profile picture upload failed", e)
            Result.failure(e)
        }
    }

    /**
     * Authenticated User: clears custom profile picture and immediately resets to the
     * latest Admin-configured default profile picture for the active app.
     */
    suspend fun removeOrResetUserPictureToDefault(
        context: Context
    ): Result<String?> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            val binding = TenantAuthManager.resolveActiveTenantBinding(
                appIdOverride = cleanAppId,
                context = appContext
            )
            val currentUser = FirebaseSyncManager.auth.currentUser
            val identity = TenantAuthManager.currentAccountIdentity(
                appIdOverride = binding.internalAppTenantId,
                context = appContext
            )
            if (currentUser == null || currentUser.isAnonymous || identity == null || identity.uid != currentUser.uid) {
                throw SecurityException("Please sign in to reset your profile picture.")
            }

            val previousCustomUrl = SampleData.userProfileState.value.customProfileImageUrl.orEmpty()
            val latestAdminDefault = fetchAppDefaultUrlOnce(identity.appId, appContext).takeIf { it.isNotBlank() }

            val updatedProfile = withContext(Dispatchers.Main) {
                val current = SampleData.userProfileState.value
                val next = current.copy(
                    customProfileImageUrl = null,
                    hasResetToAdminDefault = true,
                    profileImageUrl = latestAdminDefault
                )
                SampleData.userProfileState.value = next
                next
            }

            persistUserProfileEverywhere(
                context = appContext,
                profile = updatedProfile,
                firebaseAuthTenantId = binding.firebaseAuthTenantId,
                effectiveAvatarUrl = latestAdminDefault
            )

            // Best-effort cleanup of deleted user profile object in R2
            extractUserOwnProfileObjectKey(previousCustomUrl, identity.appId, identity.uid)?.let { prevKey ->
                scope.launch {
                    runCatching { CloudflareR2Client.deleteObject(CloudflareR2Client.BUCKET_ASSETS, prevKey) }
                }
            }

            Result.success(latestAdminDefault)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Resetting user profile picture to Admin default failed", e)
            Result.failure(e)
        }
    }

    private suspend fun persistUserProfileEverywhere(
        context: Context,
        profile: com.example.model.UserProfileModel,
        firebaseAuthTenantId: String,
        effectiveAvatarUrl: String?
    ) {
        withContext(Dispatchers.Main) {
            SampleData.saveUserProfile(context)
        }
        runCatching {
            UserMetadataDataStoreRepository(context).saveUserProfile(
                profile = profile,
                firebaseAuthTenantId = firebaseAuthTenantId
            )
        }
        runCatching {
            com.example.repository.LeaderboardRepository.getInstance(context)
                .updateCurrentUserAvatarUrl(effectiveAvatarUrl)
        }
    }

    private fun applySyncedAppDefault(
        cleanAppId: String,
        newUrl: String,
        context: Context?
    ) {
        updateInMemoryDefault(cleanAppId, newUrl)
        writeCachedUrl(context, cleanAppId, newUrl)

        scope.launch(Dispatchers.Main) {
            val idx = SampleData.appsListState.indexOfFirst { it.id == cleanAppId }
            if (idx != -1 && SampleData.appsListState[idx].defaultProfileImageUrl != newUrl) {
                SampleData.appsListState[idx] = SampleData.appsListState[idx].copy(
                    defaultProfileImageUrl = newUrl
                )
            }

            // If this is the currently active app and the user has NOT set a custom picture,
            // refresh their in-memory displayed profileImageUrl automatically (without touching any custom photo).
            val activeAppId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            if (activeAppId == cleanAppId) {
                val currentProfile = SampleData.userProfileState.value
                val hasCustom = !currentProfile.customProfileImageUrl.isNullOrBlank()
                if (!hasCustom) {
                    val resolved = currentProfile.resolveEffectiveProfileImageUrl(newUrl)
                    if (currentProfile.profileImageUrl != resolved) {
                        SampleData.userProfileState.value = currentProfile.copy(profileImageUrl = resolved)
                    }
                }
            }
        }
    }

    private fun updateInMemoryDefault(cleanAppId: String, url: String) {
        val current = _appDefaultsMap.value
        if (current[cleanAppId] != url) {
            _appDefaultsMap.value = current + (cleanAppId to url)
        }
    }

    private fun readCachedUrl(context: Context?, cleanAppId: String): String? {
        val ctx = context?.applicationContext ?: return null
        return try {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("$KEY_PREFIX_URL$cleanAppId", null)
        } catch (_: Exception) {
            null
        }
    }

    private fun writeCachedUrl(context: Context?, cleanAppId: String, url: String) {
        val ctx = context?.applicationContext ?: return
        try {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .apply {
                    if (url.isBlank()) remove("$KEY_PREFIX_URL$cleanAppId")
                    else putString("$KEY_PREFIX_URL$cleanAppId", url)
                }
                .apply()
        } catch (_: Exception) {}
    }

    private fun extractUserOwnProfileObjectKey(
        url: String,
        appId: String,
        uid: String
    ): String? {
        if (url.isBlank()) return null
        val marker = "apps/$appId/users/$uid/profile_"
        val idx = url.indexOf(marker)
        if (idx < 0) return null
        val key = url.substring(idx).substringBefore('?').substringBefore('#')
        val suffix = key.removePrefix(marker)
        return if (suffix.isNotBlank() && !suffix.contains("/")) key else null
    }

    private fun detectImageFormat(bytes: ByteArray): Pair<String, String>? {
        if (bytes.size < 12) return null
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return "image/jpeg" to "jpg"
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return "image/png" to "png"
        }
        // WebP: RIFF....WEBP
        if (bytes[0] == 0x52.toByte() &&
            bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() &&
            bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() &&
            bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() &&
            bytes[11] == 0x50.toByte()
        ) {
            return "image/webp" to "webp"
        }
        return null
    }
}
