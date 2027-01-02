package com.example.util

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.model.ArticleImageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

/**
 * Handles local device image inspection (JPEG/PNG/WebP), compression, metadata extraction,
 * and upload to Cloudflare R2 ASSETS_BUCKET via existing ImageStorageManager.
 */
object ArticleImageUploadHelper {

    val SUPPORTED_IMAGE_MIME_TYPES = arrayOf("image/jpeg", "image/png", "image/webp")

    data class LocalImageMetadata(
        val width: Int,
        val height: Int,
        val format: String,
        val mimeType: String
    ) {
        val dimensionsLabel: String
            get() = if (width > 0 && height > 0) "${width}x${height}" else ""
    }

    fun inspectLocalImage(context: Context, uri: Uri): LocalImageMetadata {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri).orEmpty().lowercase(Locale.US)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
        }
        val detectedMime = options.outMimeType?.lowercase(Locale.US).orEmpty().ifBlank { rawMime }
        val format = when {
            detectedMime.contains("png") -> "PNG"
            detectedMime.contains("webp") -> "WEBP"
            else -> "JPEG"
        }
        val normalizedMime = when (format) {
            "PNG" -> "image/png"
            "WEBP" -> "image/webp"
            else -> "image/jpeg"
        }
        return LocalImageMetadata(
            width = options.outWidth.coerceAtLeast(0),
            height = options.outHeight.coerceAtLeast(0),
            format = format,
            mimeType = normalizedMime
        )
    }

    fun validateSupportedFormat(metadata: LocalImageMetadata): Boolean {
        return metadata.format in setOf("JPEG", "PNG", "WEBP")
    }

    /**
     * Uploads a local device image (gallery or file picker) to Cloudflare R2 ASSETS_BUCKET
     * and returns a complete ArticleImageItem with CDN URL, storagePath, dimensions, format, and size.
     */
    suspend fun uploadLocalArticleImage(
        context: Context,
        appId: String,
        uri: Uri,
        displayOrder: Int = 0,
        caption: String = "",
        altText: String = "",
        onProgress: (Float) -> Unit = {}
    ): Result<ArticleImageItem> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.10f)
            val meta = inspectLocalImage(context, uri)
            require(validateSupportedFormat(meta)) {
                "Unsupported image format. Please choose JPEG, PNG, or WebP."
            }
            onProgress(0.25f)
            val preparedBytes = ImageStorageManager.prepareImageBytes(context, uri)
            val decodedSizeOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(preparedBytes, 0, preparedBytes.size, decodedSizeOpts)
            val finalWidth = decodedSizeOpts.outWidth.takeIf { it > 0 } ?: meta.width
            val finalHeight = decodedSizeOpts.outHeight.takeIf { it > 0 } ?: meta.height
            val dims = if (finalWidth > 0 && finalHeight > 0) "${finalWidth}x${finalHeight}" else meta.dimensionsLabel

            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val assetId = "article_img_${UUID.randomUUID().toString().take(12)}"

            onProgress(0.45f)
            val uploadedUrl = ImageStorageManager.persistPickedImage(
                context = context,
                sourceUri = uri,
                entityType = "article_image",
                awaitCloudSync = true,
                appId = cleanAppId,
                contentRelationId = assetId
            )
            onProgress(1.0f)

            val resolvedStoragePath = runCatching {
                Uri.parse(uploadedUrl).path?.trimStart('/').orEmpty()
            }.getOrDefault("").ifBlank { "apps/$cleanAppId/media_assets/$assetId.jpg" }

            ArticleImageItem(
                id = assetId,
                url = uploadedUrl,
                storagePath = resolvedStoragePath,
                caption = caption.trim(),
                altText = altText.trim(),
                dimensions = dims,
                format = "JPEG",
                sizeBytes = preparedBytes.size.toLong(),
                displayOrder = displayOrder,
                localizedCaptions = if (caption.isNotBlank()) mapOf("en" to caption.trim()) else emptyMap()
            )
        }
    }

    /**
     * Deletes an article image object from Cloudflare R2 ASSETS_BUCKET when removed or replaced,
     * and evicts its URL from Coil caches.
     */
    suspend fun deleteArticleImageFromStorage(
        context: Context?,
        item: ArticleImageItem,
        appId: String? = null
    ) = withContext(Dispatchers.IO) {
        runCatching {
            ImageStorageManager.evictFromCoil(context, item.url)
            if (item.storagePath.isNotBlank()) {
                val resolvedAppId = appId?.takeIf { it.isNotBlank() }
                    ?: Regex("^apps/([^/]+)/").find(item.storagePath)?.groupValues?.getOrNull(1)
                CloudflareR2Client.deleteObject(
                    CloudflareR2Client.BUCKET_ASSETS,
                    item.storagePath,
                    appId = resolvedAppId
                )
            }
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
