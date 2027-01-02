package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import coil.map.Mapper
import coil.request.Options
import com.example.data.SampleData
import com.example.model.CdnStorageConfig
import com.example.model.CdnUrlValidationResult
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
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
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Centralized, real-time CDN Base URL configuration manager shared safely across all Android apps.
 *
 * Responsibilities:
 * 1. Observe Firestore `global_config/storage` in real time using the existing named-database
 *    [FirebaseSyncManager.firestore] instance without blocking app startup or UI threads.
 * 2. Maintain the active CDN Base URL in memory and persist the last valid configuration in
 *    SharedPreferences for instant offline/startup recovery.
 * 3. Fall back safely to [CdnStorageConfig.DEFAULT_CDN_BASE_URL] whenever Firebase is unreachable,
 *    the document does not exist yet, or the remote override is disabled.
 * 4. Validate and normalize HTTPS-only CDN URLs before saving from the Admin Panel.
 * 5. Resolve stored R2 public asset URLs and relative object keys to the currently active CDN Base
 *    URL while preserving all existing R2 object paths, filenames, and non-CDN external URLs.
 */
object CdnConfigManager {
    private const val TAG = "CdnConfigManager"
    private const val PREFS_NAME = "central_cdn_storage_config_prefs"

    private const val KEY_CDN_BASE_URL = "cdn_base_url"
    private const val KEY_CONFIG_VERSION = "config_version"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_UPDATED_AT_MS = "updated_at_ms"
    private const val KEY_UPDATED_BY = "updated_by"
    private const val KEY_IS_FROM_REMOTE = "is_from_remote"
    private const val KEY_KNOWN_BASE_URLS = "known_cdn_base_urls"

    private const val MAX_URL_LENGTH = 512

    // Matches firestore.rules isValidGlobalStorageConfig() exactly:
    // HTTPS only, valid dotted domain, optional port, optional clean path segments without trailing slash.
    private val STRICT_CDN_BASE_URL_REGEX = Regex(
        "^https://[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(:[0-9]{1,5})?(/[A-Za-z0-9._~-]+)*$"
    )

    // Matches any Cloudflare R2 public dev subdomain (e.g. https://pub-xxxx.r2.dev)
    private val R2_DEV_ORIGIN_REGEX = Regex(
        "^https://pub-[a-z0-9]+\\.r2\\.dev$",
        RegexOption.IGNORE_CASE
    )

    // Matches our app-scoped public R2 object paths regardless of which custom CDN domain was active during upload
    private val MANAGED_APP_ASSET_PATH_REGEX = Regex(
        "^apps/[A-Za-z0-9._-]+/(media_assets|current_affairs|pdf_card_artwork|card_artwork|gateway_artwork|default_profile|users|images|posters|wallpapers|card_images|carousel|login_carousel|login_screen_bg|top_bar_bg|app-icons)/.+",
        RegexOption.IGNORE_CASE
    )

    private val NON_MANAGED_HOSTS = setOf(
        "firebasestorage.googleapis.com",
        "storage.googleapis.com",
        "images.unsplash.com",
        "lh3.googleusercontent.com",
        "lh4.googleusercontent.com",
        "lh5.googleusercontent.com",
        "lh6.googleusercontent.com",
        "graph.facebook.com"
    )

    // SPA / static website hosts serve index.html (HTTP 200 text/html) for missing paths and MUST
    // never be used as the R2 public asset CDN base URL.
    private val NON_ASSET_SPA_HOSTS = setOf(
        "learning-academy.in",
        "www.learning-academy.in",
        "privacy.learning-academy.in"
    )
    private const val LEGACY_MISCONFIGURED_SPA_BASE_URL = "https://learning-academy.in"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _configFlow = MutableStateFlow(CdnStorageConfig.defaultFallback())
    val configFlow: StateFlow<CdnStorageConfig> = _configFlow.asStateFlow()

    private val _configState = mutableStateOf(CdnStorageConfig.defaultFallback())
    val configState: State<CdnStorageConfig> = _configState

    @Volatile
    private var activeEffectiveBaseUrl: String = CdnStorageConfig.DEFAULT_CDN_BASE_URL

    @Volatile
    private var isInitialized: Boolean = false

    private var snapshotListener: ListenerRegistration? = null

    private val knownBaseUrls = CopyOnWriteArraySet<String>().apply {
        add(CdnStorageConfig.DEFAULT_CDN_BASE_URL)
        add(CdnStorageConfig.LEGACY_R2_DEV_BASE_URL)
        add(LEGACY_MISCONFIGURED_SPA_BASE_URL)
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Initializes local last-valid cached config immediately (non-blocking) and attaches a single
     * Firestore real-time snapshot listener on `global_config/storage` in the background.
     */
    fun initialize(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            if (!isInitialized) {
                val cached = loadFromPrefs(appContext)
                applyConfigInMemory(cached)
                isInitialized = true
            }
            if (snapshotListener == null) {
                scope.launch {
                    attachRealtimeListener(appContext)
                }
            }
        }
    }

    /**
     * Stops the active Firestore snapshot listener if needed (e.g., tests or cleanup).
     */
    @Synchronized
    fun stopListening() {
        try {
            snapshotListener?.remove()
        } catch (e: Exception) {
            Log.w(TAG, "Error detaching CDN config listener: ${e.message}")
        } finally {
            snapshotListener = null
        }
    }

    /**
     * Resets in-memory state to the default fallback (primarily for unit tests).
     */
    internal fun resetForTesting(config: CdnStorageConfig = CdnStorageConfig.defaultFallback()) {
        stopListening()
        knownBaseUrls.clear()
        knownBaseUrls.add(CdnStorageConfig.DEFAULT_CDN_BASE_URL)
        knownBaseUrls.add(CdnStorageConfig.LEGACY_R2_DEV_BASE_URL)
        knownBaseUrls.add(LEGACY_MISCONFIGURED_SPA_BASE_URL)
        isInitialized = false
        applyConfigInMemory(config)
    }

    fun getCurrentConfig(): CdnStorageConfig = _configFlow.value

    /**
     * Returns the currently active CDN Base URL (never blank, never has a trailing slash).
     * Always falls back to [CdnStorageConfig.DEFAULT_CDN_BASE_URL] if disabled or uninitialized.
     */
    fun getActiveCdnBaseUrl(): String = activeEffectiveBaseUrl

    /**
     * Validates and normalizes an Admin-provided CDN Base URL.
     * - Trims whitespace and trailing slashes automatically.
     * - Enforces HTTPS only.
     * - Rejects localhost, loopback, private IP ranges, userinfo, query strings, fragments, and malformed hosts.
     */
    fun validateAndNormalizeCdnBaseUrl(rawInput: String?): CdnUrlValidationResult {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isBlank()) {
            return CdnUrlValidationResult.Invalid("CDN Base URL cannot be empty.")
        }

        val normalized = trimmed.trimEnd('/')
        if (normalized.length > MAX_URL_LENGTH) {
            return CdnUrlValidationResult.Invalid("CDN Base URL is too long (maximum $MAX_URL_LENGTH characters).")
        }
        if (!normalized.startsWith("https://", ignoreCase = true)) {
            return CdnUrlValidationResult.Invalid("Only secure HTTPS URLs (https://...) are allowed.")
        }

        // Canonicalize scheme to lowercase https:// while preserving path case
        val canonicalUrl = "https://" + normalized.substring("https://".length)
        if (canonicalUrl.contains("?") || canonicalUrl.contains("#") || canonicalUrl.any { it.isWhitespace() }) {
            return CdnUrlValidationResult.Invalid("CDN Base URL must not contain spaces, query parameters, or fragments.")
        }
        if (canonicalUrl.contains("..")) {
            return CdnUrlValidationResult.Invalid("CDN Base URL must not contain path traversal segments.")
        }

        val uri = try {
            URI(canonicalUrl)
        } catch (_: Exception) {
            return CdnUrlValidationResult.Invalid("Please enter a valid HTTPS URL (e.g., https://cdn.example.com).")
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return CdnUrlValidationResult.Invalid("Only HTTPS URLs are accepted.")
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return CdnUrlValidationResult.Invalid("CDN Base URL must not include embedded credentials.")
        }

        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.isBlank() || !host.contains('.')) {
            return CdnUrlValidationResult.Invalid("CDN Base URL must contain a valid public domain name.")
        }
        if (isDisallowedHost(host)) {
            return CdnUrlValidationResult.Invalid("Localhost, loopback, and private network hosts are not allowed.")
        }
        if (host in NON_ASSET_SPA_HOSTS) {
            return CdnUrlValidationResult.Invalid(
                "Website domain '$host' serves HTML pages, not R2 media assets. Use ${CdnStorageConfig.DEFAULT_CDN_BASE_URL}."
            )
        }

        val port = uri.port
        if (port != -1 && (port !in 1..65535)) {
            return CdnUrlValidationResult.Invalid("CDN Base URL contains an invalid port number.")
        }

        // Rebuild canonical URL with lowercased host so domain matching is consistent
        val portSegment = if (port != -1) ":$port" else ""
        val pathSegment = uri.rawPath.orEmpty().trimEnd('/')
        val finalUrl = "https://$host$portSegment$pathSegment"

        if (!STRICT_CDN_BASE_URL_REGEX.matches(finalUrl)) {
            return CdnUrlValidationResult.Invalid(
                "Invalid CDN Base URL format. Use https://your-domain.com without query parameters."
            )
        }

        return CdnUrlValidationResult.Valid(finalUrl)
    }

    private fun isDisallowedHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
        if (host == "0.0.0.0" || host == "::1" || host.startsWith("[")) return true
        if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("169.254.") || host.startsWith("192.168.")) {
            return true
        }
        if (host.startsWith("172.")) {
            val secondOctet = host.split('.').getOrNull(1)?.toIntOrNull()
            if (secondOctet != null && secondOctet in 16..31) return true
        }
        return false
    }

    /**
     * Constructs a full public asset URL from an R2 object key using the active CDN Base URL.
     * Preserves existing R2 object paths and filenames while normalizing slashes safely.
     */
    fun buildAssetUrl(objectKey: String): String {
        val cleanKey = objectKey.trim().trimStart('/')
        val base = getActiveCdnBaseUrl().trimEnd('/')
        if (cleanKey.isBlank()) return base
        val encodedPath = cleanKey.split("/")
            .filter { it.isNotEmpty() }
            .joinToString("/") { segment ->
                // Avoid double-encoding segments that are already URL-encoded
                if (segment.contains("%")) {
                    segment
                } else {
                    URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
                }
            }
        return "$base/$encodedPath"
    }

    /**
     * Returns true if [rawPath] is a relative R2 public asset object key (e.g., `apps/<appId>/...`).
     */
    fun isRelativeAssetPath(rawPath: String?): Boolean {
        val trimmed = rawPath?.trim().orEmpty()
        if (trimmed.isBlank()) return false
        if (trimmed.contains("://") || trimmed.startsWith("/")) return false
        return MANAGED_APP_ASSET_PATH_REGEX.matches(trimmed)
    }

    /**
     * Returns true if [url] points to the managed Cloudflare R2 public CDN (current, fallback,
     * historical CDN base URL, or an app-scoped R2 public asset URL).
     * Never matches private Worker `/documents/` or `/content/` URLs or external third-party CDNs.
     */
    fun isManagedCdnUrl(url: String?): Boolean {
        return extractManagedAssetPathAndQuery(url) != null
    }

    /**
     * Extracts the R2 object path (without leading slash) from a managed CDN URL or relative asset key.
     * Returns null if [url] is not a managed public CDN asset URL.
     */
    fun extractManagedAssetPath(url: String?): String? {
        return extractManagedAssetPathAndQuery(url)?.substringBefore("?")?.substringBefore("#")
    }

    /**
     * Resolves any image URL or relative R2 asset path through the currently active CDN Base URL.
     *
     * - Managed R2/CDN URLs (including existing hardcoded `https://pub-ee05...r2.dev/...` URLs stored
     *   in Firestore) are rewritten to `<activeCdnBaseUrl>/<existingObjectPath>` while preserving
     *   exact object paths, filenames, and query strings.
     * - Relative R2 paths (`apps/<appId>/media_assets/...`) are joined onto `<activeCdnBaseUrl>/`.
     * - Private Worker URLs (`/documents/`, `/content/`), local `file://` / `content://` URIs,
     *   drawable names, and third-party URLs (Unsplash, Google profile photos, Firebase Storage)
     *   are returned completely unchanged.
     */
    fun resolveImageUrl(rawUrl: String?): String? {
        if (rawUrl == null) return null
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return trimmed

        // Preserve local URIs, absolute local file paths, and numeric drawable IDs
        if (trimmed.startsWith("file://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("/") ||
            trimmed.toIntOrNull() != null
        ) {
            return trimmed
        }

        // Preserve private Cloudflare Worker document/content endpoints untouched
        if (CloudflareR2Client.isCloudflareDocumentUrl(trimmed) ||
            CloudflareR2Client.isCloudflareContentUrl(trimmed)
        ) {
            return trimmed
        }

        // Relative R2 object key (e.g., apps/app-id/media_assets/poster.jpg)
        if (!trimmed.contains("://")) {
            if (isRelativeAssetPath(trimmed)) {
                return joinBaseAndRelativePath(getActiveCdnBaseUrl(), trimmed)
            }
            return trimmed
        }

        val relativePathAndQuery = extractManagedAssetPathAndQuery(trimmed) ?: return trimmed
        return joinBaseAndRelativePath(getActiveCdnBaseUrl(), relativePathAndQuery)
    }

    /**
     * Builds an ordered, deduplicated list of loadable image URLs for [rawUrl].
     * Tries the resolved active CDN URL first, followed by the original raw URL (if different),
     * and finally alternate managed CDN origins (custom domain / legacy r2.dev) so a stale CDN
     * override or DNS propagation delay never leaves users with empty colored boxes.
     */
    fun buildFallbackCandidateUrls(rawUrl: String?): List<String> {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return emptyList()

        val candidates = LinkedHashSet<String>(4)
        val resolved = resolveImageUrl(trimmed)
        if (!resolved.isNullOrBlank()) {
            candidates.add(resolved)
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("/")
        ) {
            candidates.add(trimmed)
        }
        val relPath = extractManagedAssetPathAndQuery(trimmed)
        if (!relPath.isNullOrBlank()) {
            candidates.add(joinBaseAndRelativePath(CdnStorageConfig.DEFAULT_CDN_BASE_URL, relPath))
            candidates.add(joinBaseAndRelativePath(CdnStorageConfig.LEGACY_R2_DEV_BASE_URL, relPath))
        }
        return candidates.toList()
    }

    private fun joinBaseAndRelativePath(baseUrl: String, relativePathAndQuery: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanRel = relativePathAndQuery.trim().trimStart('/')
        return if (cleanRel.isEmpty()) cleanBase else "$cleanBase/$cleanRel"
    }

    private fun extractManagedAssetPathAndQuery(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isBlank()) return null

        if (isRelativeAssetPath(trimmed)) {
            return trimmed.trimStart('/')
        }

        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return null
        }

        // Never rewrite Cloudflare Worker private/protected endpoints
        val workerBase = CloudflareR2Client.WORKER_BASE_URL.trimEnd('/')
        if (trimmed.startsWith("$workerBase/", ignoreCase = true)) {
            return null
        }

        // 1. Check against known active / fallback / previously configured CDN Base URLs
        // Sort longest-first so base URLs with path prefixes match before bare-host prefixes
        val knownSorted = knownBaseUrls.sortedByDescending { it.length }
        for (knownBase in knownSorted) {
            val cleanKnown = knownBase.trimEnd('/')
            if (trimmed.startsWith("$cleanKnown/", ignoreCase = true)) {
                val remainder = trimmed.substring(cleanKnown.length + 1).trimStart('/')
                if (remainder.isNotBlank()) return remainder
            }
        }

        // 2. Parse URI to check Cloudflare *.r2.dev or migrated custom CDN domain carrying our R2 paths
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.isBlank() || host in NON_MANAGED_HOSTS || host.endsWith(".workers.dev")) {
            return null
        }

        val rawPath = uri.rawPath.orEmpty().trimStart('/')
        if (rawPath.isBlank()) return null

        val queryPart = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
        val origin = "${uri.scheme.lowercase(Locale.ROOT)}://$host"

        // Recognize any Cloudflare R2 public dev URL (pub-*.r2.dev)
        if (R2_DEV_ORIGIN_REGEX.matches(origin)) {
            return rawPath + queryPart
        }

        // Recognize custom CDN domains that host our exact app-scoped R2 public asset paths
        // (supports fresh installs even after multiple custom-domain CDN migrations)
        if (uri.scheme.equals("https", ignoreCase = true) && MANAGED_APP_ASSET_PATH_REGEX.matches(rawPath)) {
            return rawPath + queryPart
        }

        return null
    }

    /**
     * Saves a new CDN Base URL and enabled state to Firestore `global_config/storage`.
     *
     * Guarantees:
     * - Enforces verified Admin session + live Firebase Cloud Admin authorization.
     * - Validates HTTPS-only URL and trims trailing slashes automatically.
     * - Atomically increments `config_version` and writes server timestamp to `updated_at`.
     * - Never moves/modifies existing R2 files or triggers content uploads.
     */
    suspend fun updateCdnConfig(
        context: Context,
        rawCdnBaseUrl: String,
        enabled: Boolean
    ): Result<CdnStorageConfig> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!AdminAuthorizationManager.isAuthorizedAdminSession(appContext)) {
            return@withContext Result.failure(
                SecurityException("Unauthorized: Only the verified Administrator can update CDN settings.")
            )
        }

        val normalizedUrl = when (val validation = validateAndNormalizeCdnBaseUrl(rawCdnBaseUrl)) {
            is CdnUrlValidationResult.Valid -> validation.normalizedUrl
            is CdnUrlValidationResult.Invalid -> {
                return@withContext Result.failure(IllegalArgumentException(validation.errorMessage))
            }
        }

        try {
            val activeAppId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            val cloudAuth = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
                context = appContext,
                appId = activeAppId
            )
            val authorizedAdmin = cloudAuth.getOrElse { err ->
                return@withContext Result.failure(
                    SecurityException(
                        err.message ?: "Admin Firebase authentication is required to update CDN configuration.",
                        err
                    )
                )
            }

            val updatedBy = authorizedAdmin.email.ifBlank {
                AdminSessionManager.getAdminEmail(appContext).ifBlank { authorizedAdmin.uid }
            }.take(320)

            val db = FirebaseSyncManager.firestore
            val docRef = db.collection(CdnStorageConfig.COLLECTION_GLOBAL_CONFIG)
                .document(CdnStorageConfig.DOCUMENT_STORAGE)

            val savedVersion = db.runTransaction { tx ->
                val existing = tx.get(docRef)
                val existingVersion = if (existing.exists()) {
                    (existing.get(CdnStorageConfig.FIELD_CONFIG_VERSION) as? Number)?.toLong() ?: 0L
                } else {
                    0L
                }
                val nextVersion = if (existing.exists()) existingVersion + 1L else 1L
                val payload = hashMapOf<String, Any>(
                    CdnStorageConfig.FIELD_CDN_BASE_URL to normalizedUrl,
                    CdnStorageConfig.FIELD_CONFIG_VERSION to nextVersion,
                    CdnStorageConfig.FIELD_ENABLED to enabled,
                    CdnStorageConfig.FIELD_UPDATED_AT to FieldValue.serverTimestamp(),
                    CdnStorageConfig.FIELD_UPDATED_BY to updatedBy
                )
                tx.set(docRef, payload)
                nextVersion
            }.await()

            val updatedConfig = CdnStorageConfig(
                cdnBaseUrl = normalizedUrl,
                configVersion = savedVersion,
                enabled = enabled,
                updatedAtMs = System.currentTimeMillis(),
                updatedBy = updatedBy,
                isFromRemote = true
            )

            applyConfigInMemory(updatedConfig)
            saveToPrefs(appContext, updatedConfig)
            Log.i(
                TAG,
                "Updated global_config/storage successfully: url=${updatedConfig.cdnBaseUrl}, " +
                    "version=${updatedConfig.configVersion}, enabled=${updatedConfig.enabled}"
            )
            Result.success(updatedConfig)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed updating global_config/storage: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Explicitly refreshes `global_config/storage` from Firestore.
     * Preserves the last valid configuration if Firestore is unreachable.
     */
    suspend fun refreshFromRemote(context: Context): Result<CdnStorageConfig> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        try {
            val snapshot = FirebaseSyncManager.firestore
                .collection(CdnStorageConfig.COLLECTION_GLOBAL_CONFIG)
                .document(CdnStorageConfig.DOCUMENT_STORAGE)
                .get()
                .await()

            if (snapshot != null && snapshot.exists()) {
                val parsed = parseSnapshotSafely(snapshot)
                if (parsed != null) {
                    applyConfigInMemory(parsed)
                    saveToPrefs(appContext, parsed)
                    return@withContext Result.success(parsed)
                }
            }
            Result.success(_configFlow.value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Manual CDN config refresh failed (keeping last valid config): ${e.message}")
            Result.failure(e)
        }
    }

    private fun attachRealtimeListener(appContext: Context) {
        synchronized(this) {
            if (snapshotListener != null) return
            try {
                val docRef = FirebaseSyncManager.firestore
                    .collection(CdnStorageConfig.COLLECTION_GLOBAL_CONFIG)
                    .document(CdnStorageConfig.DOCUMENT_STORAGE)

                snapshotListener = docRef.addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(
                            TAG,
                            "CDN config snapshot listener error (keeping last valid config '${activeEffectiveBaseUrl}'): ${error.message}"
                        )
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        val parsed = parseSnapshotSafely(snapshot)
                        if (parsed != null) {
                            applyConfigInMemory(parsed)
                            saveToPrefs(appContext, parsed)
                            Log.d(
                                TAG,
                                "Synced live CDN config: baseUrl=${parsed.effectiveBaseUrl}, " +
                                    "version=${parsed.configVersion}, enabled=${parsed.enabled}"
                            )
                        }
                    } else {
                        Log.d(TAG, "global_config/storage not created yet; using fallback ${CdnStorageConfig.DEFAULT_CDN_BASE_URL}")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to attach CDN config snapshot listener (using fallback): ${e.message}")
            }
        }
    }

    private fun parseSnapshotSafely(snapshot: DocumentSnapshot): CdnStorageConfig? {
        return try {
            val rawUrl = snapshot.getString(CdnStorageConfig.FIELD_CDN_BASE_URL)
            val validatedUrl = when (val validation = validateAndNormalizeCdnBaseUrl(rawUrl)) {
                is CdnUrlValidationResult.Valid -> validation.normalizedUrl
                is CdnUrlValidationResult.Invalid -> {
                    Log.w(TAG, "Ignoring invalid remote cdn_base_url ('$rawUrl'): ${validation.errorMessage}")
                    return null
                }
            }
            val version = (snapshot.get(CdnStorageConfig.FIELD_CONFIG_VERSION) as? Number)?.toLong()
                ?.takeIf { it >= 1L }
                ?: CdnStorageConfig.DEFAULT_CONFIG_VERSION
            val enabled = snapshot.getBoolean(CdnStorageConfig.FIELD_ENABLED) ?: true
            val updatedAtRaw = snapshot.get(CdnStorageConfig.FIELD_UPDATED_AT, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val updatedAtMs = when (updatedAtRaw) {
                is Timestamp -> updatedAtRaw.toDate().time
                is Number -> updatedAtRaw.toLong()
                else -> 0L
            }
            val updatedBy = snapshot.getString(CdnStorageConfig.FIELD_UPDATED_BY).orEmpty()

            CdnStorageConfig(
                cdnBaseUrl = validatedUrl,
                configVersion = version,
                enabled = enabled,
                updatedAtMs = updatedAtMs,
                updatedBy = updatedBy,
                isFromRemote = true
            )
        } catch (e: Exception) {
            Log.w(TAG, "Error parsing global_config/storage snapshot: ${e.message}")
            null
        }
    }

    private fun applyConfigInMemory(config: CdnStorageConfig) {
        knownBaseUrls.add(CdnStorageConfig.DEFAULT_CDN_BASE_URL)
        knownBaseUrls.add(CdnStorageConfig.LEGACY_R2_DEV_BASE_URL)
        knownBaseUrls.add(LEGACY_MISCONFIGURED_SPA_BASE_URL)
        if (config.cdnBaseUrl.isNotBlank()) {
            knownBaseUrls.add(config.cdnBaseUrl.trim().trimEnd('/'))
        }
        val effectiveCandidate = config.effectiveBaseUrl
        val candidateHost = try { URI(effectiveCandidate).host?.lowercase(Locale.ROOT).orEmpty() } catch (_: Exception) { "" }
        activeEffectiveBaseUrl = if (candidateHost in NON_ASSET_SPA_HOSTS) {
            Log.w(TAG, "Ignoring SPA host '$candidateHost' as active CDN base URL; falling back to ${CdnStorageConfig.DEFAULT_CDN_BASE_URL}")
            CdnStorageConfig.DEFAULT_CDN_BASE_URL
        } else {
            effectiveCandidate
        }
        _configFlow.value = config
        _configState.value = config
    }

    private fun loadFromPrefs(context: Context): CdnStorageConfig {
        return try {
            val prefs = getPrefs(context)
            prefs.getStringSet(KEY_KNOWN_BASE_URLS, emptySet())
                ?.filter { it.startsWith("https://", ignoreCase = true) }
                ?.forEach { knownBaseUrls.add(it.trimEnd('/')) }

            val rawSavedUrl = prefs.getString(KEY_CDN_BASE_URL, CdnStorageConfig.DEFAULT_CDN_BASE_URL)
            val isFromRemote = prefs.getBoolean(KEY_IS_FROM_REMOTE, false)
            val validatedUrl = when (val validation = validateAndNormalizeCdnBaseUrl(rawSavedUrl)) {
                is CdnUrlValidationResult.Valid -> validation.normalizedUrl
                is CdnUrlValidationResult.Invalid -> CdnStorageConfig.DEFAULT_CDN_BASE_URL
            }
            // Migrate stale local-default r2.dev entries automatically to the custom CDN domain
            val safeUrl = if (!isFromRemote && validatedUrl.equals(CdnStorageConfig.LEGACY_R2_DEV_BASE_URL, ignoreCase = true)) {
                CdnStorageConfig.DEFAULT_CDN_BASE_URL
            } else {
                validatedUrl
            }
            val version = prefs.getLong(KEY_CONFIG_VERSION, CdnStorageConfig.DEFAULT_CONFIG_VERSION)
                .coerceAtLeast(1L)
            val enabled = prefs.getBoolean(KEY_ENABLED, true)
            val updatedAtMs = prefs.getLong(KEY_UPDATED_AT_MS, 0L)
            val updatedBy = prefs.getString(KEY_UPDATED_BY, "").orEmpty()

            CdnStorageConfig(
                cdnBaseUrl = safeUrl,
                configVersion = version,
                enabled = enabled,
                updatedAtMs = updatedAtMs,
                updatedBy = updatedBy,
                isFromRemote = isFromRemote
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading cached CDN config (falling back to default): ${e.message}")
            CdnStorageConfig.defaultFallback()
        }
    }

    private fun saveToPrefs(context: Context, config: CdnStorageConfig) {
        try {
            val prefs = getPrefs(context)
            prefs.edit()
                .putString(KEY_CDN_BASE_URL, config.cdnBaseUrl)
                .putLong(KEY_CONFIG_VERSION, config.configVersion)
                .putBoolean(KEY_ENABLED, config.enabled)
                .putLong(KEY_UPDATED_AT_MS, config.updatedAtMs)
                .putString(KEY_UPDATED_BY, config.updatedBy)
                .putBoolean(KEY_IS_FROM_REMOTE, config.isFromRemote)
                .putStringSet(KEY_KNOWN_BASE_URLS, knownBaseUrls.toSet())
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed persisting CDN config to SharedPreferences: ${e.message}")
        }
    }
}

/**
 * Coil [Mapper] registered on the centralized [coil.ImageLoader] in [com.example.AppApplication].
 *
 * Automatically resolves every managed Cloudflare R2 public image URL or relative asset key through
 * [CdnConfigManager.resolveImageUrl] before Coil computes cache keys or performs network fetches.
 * Using the complete resolved URL ensures new CDN domains are recognized as distinct cache entries
 * without clearing unrelated image caches.
 */
class CdnUrlCoilMapper : Mapper<String, String> {
    override fun map(data: String, options: Options): String? {
        if (options.parameters.value<Boolean>("bypass_cdn_rewrite") == true) {
            return null
        }
        val resolved = CdnConfigManager.resolveImageUrl(data) ?: return null
        return if (resolved != data) resolved else null
    }
}
