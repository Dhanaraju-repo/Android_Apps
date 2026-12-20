package com.example.util

import android.content.Context
import android.util.Log
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles asynchronous preloading and caching of premium background assets,
 * ensuring all heavy network fetching and bitmap decoding occur entirely off
 * the UI thread to guarantee 60/120 FPS buttery smooth launch performance.
 */
object PremiumBackgroundAssetLoader {

    private const val TAG = "PremiumAssetLoader"

    // Default auto-generated Unsplash background URLs are disabled; only Admin-approved assets are preloaded
    val DEFAULT_PREMIUM_BACKGROUND_URLS: List<String> = emptyList()

    private val preloaderScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * Preloads and decodes premium background assets asynchronously on Dispatchers.IO.
     * Moving bitmap decoding to background coroutines ensures the main thread remains
     * completely free during the splash screen transition.
     */
    fun preloadAssetsAsync(context: Context, additionalUrls: List<String> = emptyList()) {
        preloaderScope.launch {
            try {
                val loader = Coil.imageLoader(context)
                val allUrls = (DEFAULT_PREMIUM_BACKGROUND_URLS + additionalUrls).distinct()
                allUrls.forEach { rawUrl ->
                    if (rawUrl.isNotBlank()) {
                        val resolvedUrl = CdnConfigManager.resolveImageUrl(rawUrl) ?: rawUrl
                        val request = ImageRequest.Builder(context)
                            .data(resolvedUrl)
                            .memoryCacheKey(resolvedUrl)
                            .diskCacheKey(resolvedUrl)
                            .dispatcher(Dispatchers.IO)
                            .fetcherDispatcher(Dispatchers.IO)
                            .decoderDispatcher(Dispatchers.IO)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .networkCachePolicy(CachePolicy.ENABLED)
                            .allowHardware(true)
                            .crossfade(true)
                            .build()
                        // execute() decodes the bitmap directly on the background IO thread
                        loader.execute(request)
                    }
                }
                Log.d(TAG, "Asynchronously preloaded and decoded ${allUrls.size} premium background assets.")
            } catch (t: Throwable) {
                Log.w(TAG, "Async preload non-fatal warning: ${t.message}")
            }
        }
    }
}
