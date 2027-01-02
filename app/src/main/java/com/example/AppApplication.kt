package com.example

import android.app.Application
import android.util.Log
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.util.ConnectivityObserver
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Custom Application class that sets up a centralized, high-performance Coil ImageLoader
 * with dedicated in-memory and on-disk caching. Non-critical dependencies and background
 * asset preloading/decoding are handled lazily and asynchronously via Coroutines to keep
 * the main thread completely free during the splash screen transition.
 */
class AppApplication : Application(), ImageLoaderFactory {

    init {
        instance = this
    }

    companion object {
        lateinit var instance: AppApplication
            private set
    }

    private val applicationScopeExceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        Log.e("AppApplication", "Uncaught background coroutine exception: ${throwable.message}", throwable)
    }
    private val applicationScope = CoroutineScope(Dispatchers.IO + SupervisorJob() + applicationScopeExceptionHandler)
    private val firebaseServicesStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    // Lazily load ImageLoader to avoid any overhead on the main thread during initial app creation
    private val lazyImageLoader: ImageLoader by lazy {
        buildImageLoader()
    }

    override fun onCreate() {
        super.onCreate()

        // Multiprocess WebView data directory safety initialization (Android 9+)
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                val processName = getProcessName()
                if (packageName != processName) {
                    android.webkit.WebView.setDataDirectorySuffix(processName)
                }
            }
        } catch (e: Exception) {
            Log.w("AppApplication", "WebView setDataDirectorySuffix note: ${e.message}")
        }

        // 0. Ensure FirebaseApp & purely local TenantAuthManager metadata are ready.
        // IMPORTANT: Do NOT initialize Firebase App Check or trigger Firebase Auth/Firestore
        // network requests here. MainActivity.onCreate() must run configureAppCheck(this, intent)
        // first so any FIREBASE_APPCHECK_DEBUG_TOKEN launch extra is committed synchronously.
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
                Log.d("AppApplication", "FirebaseApp initialized synchronously on startup")
            }
            com.example.util.TenantAuthManager.ensureInitialized(this)
        } catch (e: Exception) {
            Log.e("AppApplication", "Synchronous FirebaseApp/TenantAuthManager initialization note: ${e.message}")
        }

        // Register lazy ImageLoaderFactory immediately so any early image requests use the tuned cache
        Coil.setImageLoader(this)
    }

    /**
     * Starts Firebase-backed managers and background sync strictly AFTER MainActivity.onCreate()
     * has called `configureAppCheck(this, intent)` so every Firebase Auth/Firestore request
     * carries a valid App Check token.
     */
    fun startFirebaseServicesAfterAppCheck() {
        if (!firebaseServicesStarted.compareAndSet(false, true)) return

        try {
            com.example.util.GoogleOneTapAuthManager.initialize(this)
            com.example.util.CdnConfigManager.initialize(this)
        } catch (e: Exception) {
            Log.e("AppApplication", "Post-AppCheck Firebase manager initialization note: ${e.message}")
        }

        // Move non-critical dependency initialization completely off the main thread using Coroutines on Dispatchers.IO
        applicationScope.launch(Dispatchers.IO) {
            // 0. Initialize SubscriptionRepository & compact pricing catalog off the main thread
            try {
                com.example.data.SubscriptionRepository.initialize(this@AppApplication)
            } catch (e: Exception) {
                Log.w("AppApplication", "SubscriptionRepository async init note: ${e.message}")
            }

            // 1. Asynchronously verify Firebase Auth tenant isolation & start RealTimeContentManager + Analytics in background thread
            try {
                com.example.data.SampleData.loadAppsConfigJson(this@AppApplication)
                val auth = com.example.util.FirebaseSyncManager.auth
                val isVerifiedAdmin = com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(
                    this@AppApplication,
                    auth.currentUser
                )
                val valid = if (isVerifiedAdmin) {
                    true
                } else {
                    com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(auth = auth, context = this@AppApplication)
                }
                val binding = com.example.util.TenantAuthManager.activeBindingFlow.value
                val resolvedAppId = binding.internalAppTenantId.ifBlank { com.example.data.SampleData.currentActiveAppId.value }
                Log.d("AppApplication", "Firebase tenant auth enforced (internal=${binding.internalAppTenantId}, tenantId=${binding.firebaseAuthTenantId}, sessionValid=$valid, verifiedAdmin=$isVerifiedAdmin, uid=${auth.currentUser?.uid})")

                // Initialize Firebase Analytics (GA4) for active app/project off the main thread
                com.example.util.AnalyticsManager.initialize(this@AppApplication, resolvedAppId)

                // Start centralized RealTimeContentManager sync
                com.example.util.RealTimeContentManager.onStart(this@AppApplication, resolvedAppId)
            } catch (e: Exception) {
                Log.e("AppApplication", "FirebaseApp/TenantAuth/RealTimeContentManager initialization exception: ${e.message}")
            }

            // 2. Lazily start connectivity observer and restore persisted large-PDF upload session state on background thread
            try {
                ConnectivityObserver.startMonitoring(this@AppApplication)
                com.example.util.LargePdfUploadManager.initialize(this@AppApplication)
                Log.d("AppApplication", "ConnectivityObserver & LargePdfUploadManager initialized asynchronously")
            } catch (e: Exception) {
                Log.e("AppApplication", "ConnectivityObserver/LargePdfUploadManager initialization error: ${e.message}")
            }

            // 3. Warm up Coil after the first frame opportunity. Preloading is only a cache
            // optimization, so it must not compete with the initial UI/Firebase work.
            try {
                delay(1_200L)
                val loader = lazyImageLoader
                val activeAppId = com.example.data.SampleData.currentActiveAppId.value
                val posterUrls = com.example.data.SampleData.getPostersForApp(activeAppId)
                    .mapNotNull { it.imageUrl.trim().takeIf { u -> u.startsWith("http") } }
                val subjectUrls = com.example.data.SampleData.getSubjectsForApp(activeAppId)
                    .mapNotNull { it.imageUrl?.trim()?.takeIf { u -> u.startsWith("http") } }
                (posterUrls + subjectUrls).distinct().take(4).forEach { rawUrl ->
                    val cdnUrl = com.example.util.CdnConfigManager.resolveImageUrl(rawUrl) ?: rawUrl
                    val url = com.example.ui.components.optimizeImageUrlForFhd(cdnUrl) ?: cdnUrl
                    val req = coil.request.ImageRequest.Builder(this@AppApplication)
                        .data(url)
                        .memoryCacheKey(url)
                        .diskCacheKey(url)
                        .precision(coil.size.Precision.EXACT)
                        .allowRgb565(false)
                        .allowHardware(true)
                        .build()
                    loader.enqueue(req)
                }
                Log.d("AppApplication", "Coil ImageLoader warmed up and preloaded nearby assets")
            } catch (e: Exception) {
                Log.e("AppApplication", "ImageLoader initialization error: ${e.message}")
            }
        }
    }

    override fun newImageLoader(): ImageLoader = lazyImageLoader

    private fun buildImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            // Perform all network fetching, decoding, and caching on background IO threads
            .dispatcher(Dispatchers.IO)
            .fetcherDispatcher(Dispatchers.IO)
            .decoderDispatcher(Dispatchers.IO)
            .transformationDispatcher(Dispatchers.Default)
            .allowRgb565(false)
            .allowHardware(true)
            .crossfade(true)
            // Keep the memory cache bounded so large FHD posters do not create avoidable heap
            // pressure while preserving disk-backed reuse for all other images.
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .strongReferencesEnabled(true)
                    .build()
            }
            // Disk cache: up to 100 MB stored in internal app cache directory
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024) // 100 MB disk cache limit
                    .build()
            }
            .components {
                add(com.example.util.CdnUrlCoilMapper())
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .respectCacheHeaders(false) // Cache images aggressively even if server headers are absent
            .build()
    }
}
