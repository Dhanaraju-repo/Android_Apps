package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.AppWallpaperModel
import com.example.model.CardImageConfigModel
import com.example.model.CurrentAffair
import com.example.model.LoginBgImageModel
import com.example.model.LoginQuotationModel
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.PdfDocumentModel
import com.example.model.PromotionalPosterModel
import com.example.model.WebUrlContentModel
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.lang.reflect.Type

/**
 * Durable on-device persistence for uploaded admin catalogs and media assets.
 * Stores atomic JSON snapshots and uploaded media backups inside `context.filesDir`
 * so uploaded content survives app restarts, debug rebuilds, cache cleanups, navigation,
 * offline sessions, and user account switches/deletions.
 */
object CatalogPersistenceStore {

    private const val TAG = "CatalogPersistenceStore"
    private const val CATALOG_DIR = "uploaded_catalog"
    private const val MEDIA_DIR = "uploaded_media"
    private const val PDF_DIR = "uploaded_pdfs"
    private const val OFFLINE_PDF_CACHE_DIR = "offline_pdf_cache"

    private const val FILE_PDF_DOCUMENTS = "pdf_documents.json"
    private const val FILE_WEB_URL_CONTENTS = "web_url_contents.json"
    private const val FILE_UNIVERSAL_CA_WEB_URLS = "universal_ca_web_urls.json"
    private const val FILE_APP_CONTENT_SOURCE_MODELS = "app_content_source_models.json"
    private const val FILE_POSTERS = "posters.json"
    private const val FILE_CARD_IMAGES = "card_images.json"
    private const val FILE_WALLPAPERS = "app_wallpapers.json"
    private const val FILE_MONTHLY_CA = "monthly_current_affairs.json"
    private const val FILE_CURRENT_AFFAIRS_ARTICLES = "current_affairs_articles.json"
    private const val FILE_LOGIN_QUOTES = "login_quotations.json"
    private const val FILE_LOGIN_BGS = "login_backgrounds.json"
    private const val FILE_DELETED_SUBJECT_IDS = "deleted_subject_ids.json"
    private const val FILE_DIRTY_SUBJECT_TIMESTAMPS = "dirty_subject_timestamps.json"

    private val gson = Gson()
    private val ioLock = Any()

    private fun catalogDir(context: Context): File =
        File(context.applicationContext.filesDir, CATALOG_DIR).apply { if (!exists()) mkdirs() }

    private fun mediaDir(context: Context): File =
        File(context.applicationContext.filesDir, MEDIA_DIR).apply { if (!exists()) mkdirs() }

    private fun pdfDir(context: Context): File =
        File(context.applicationContext.filesDir, PDF_DIR).apply { if (!exists()) mkdirs() }

    private fun offlinePdfCacheDir(context: Context): File =
        File(context.applicationContext.filesDir, OFFLINE_PDF_CACHE_DIR).apply { if (!exists()) mkdirs() }

    private fun <T> writeJsonAtomic(context: Context, fileName: String, value: T) {
        synchronized(ioLock) {
            try {
                val dir = catalogDir(context)
                val target = File(dir, fileName)
                val tmp = File(dir, "$fileName.tmp")
                tmp.writeText(gson.toJson(value), Charsets.UTF_8)
                if (target.exists() && !target.delete()) {
                    target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                    tmp.delete()
                } else if (!tmp.renameTo(target)) {
                    target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                    tmp.delete()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed writing $fileName: ${e.message}")
            }
        }
    }

    private fun <T> readJson(context: Context, fileName: String, type: Type): T? {
        synchronized(ioLock) {
            return try {
                val file = File(catalogDir(context), fileName)
                if (!file.exists() || !file.isFile || file.length() == 0L) return null
                val raw = file.readText(Charsets.UTF_8)
                if (raw.isBlank()) null else gson.fromJson<T>(raw, type)
            } catch (e: Exception) {
                Log.w(TAG, "Failed reading $fileName: ${e.message}")
                null
            }
        }
    }

    fun saveLocalMediaBytes(context: Context, assetId: String, bytes: ByteArray, extension: String = "jpg"): String? {
        if (bytes.isEmpty()) return null
        return synchronized(ioLock) {
            try {
                val safeId = assetId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val target = File(mediaDir(context), "$safeId.$extension")
                target.writeBytes(bytes)
                Uri.fromFile(target).toString()
            } catch (e: Exception) {
                Log.w(TAG, "Failed persisting local media copy: ${e.message}")
                null
            }
        }
    }

    fun saveLocalPdfFromUri(context: Context, docId: String, sourceUri: Uri): File? {
        return try {
            val safeId = docId.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "pdf_${System.currentTimeMillis()}" }
            val target = File(pdfDir(context), if (safeId.endsWith(".pdf", ignoreCase = true)) safeId else "$safeId.pdf")
            val tmp = File(pdfDir(context), "${target.name}.tmp")
            val input = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                val decodedPath = sourceUri.path?.takeIf { it.isNotBlank() }
                if (decodedPath != null) File(decodedPath).inputStream() else context.contentResolver.openInputStream(sourceUri)
            } else {
                context.contentResolver.openInputStream(sourceUri)
            } ?: return null

            input.use { src ->
                tmp.outputStream().use { dst ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = src.read(buf)
                        if (read == -1) break
                        dst.write(buf, 0, read)
                    }
                    dst.flush()
                }
            }
            if (!isValidPdfFile(tmp)) {
                tmp.delete()
                return null
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            target
        } catch (e: Exception) {
            Log.w(TAG, "Failed persisting local PDF copy: ${e.message}")
            null
        }
    }

    fun getOfflinePdfCacheFile(context: Context, pdfUrl: String): File {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(pdfUrl.trim().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(40)
        return File(offlinePdfCacheDir(context), "cached_$digest.pdf")
    }

    fun isValidPdfFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 5L) return false
        return try {
            val header = ByteArray(1024)
            val bytesRead = file.inputStream().use { it.read(header) }
            if (bytesRead < 5) return false
            val prefix = String(header, 0, bytesRead, Charsets.ISO_8859_1)
            prefix.contains("%PDF-")
        } catch (_: Exception) {
            false
        }
    }

    fun savePdfDocuments(context: Context, docs: List<PdfDocumentModel>) {
        writeJsonAtomic(context, FILE_PDF_DOCUMENTS, docs)
    }

    fun loadPdfDocuments(context: Context): List<PdfDocumentModel> {
        val type = object : TypeToken<List<PdfDocumentModel>>() {}.type
        return readJson<List<PdfDocumentModel>>(context, FILE_PDF_DOCUMENTS, type).orEmpty()
    }

    fun saveWebUrlContents(context: Context, items: List<WebUrlContentModel>) {
        writeJsonAtomic(context, FILE_WEB_URL_CONTENTS, items)
    }

    fun loadWebUrlContents(context: Context): List<WebUrlContentModel> {
        val type = object : TypeToken<List<WebUrlContentModel>>() {}.type
        return readJson<List<WebUrlContentModel>>(context, FILE_WEB_URL_CONTENTS, type).orEmpty()
    }

    fun saveUniversalCaWebUrls(context: Context, items: List<WebUrlContentModel>) {
        writeJsonAtomic(context, FILE_UNIVERSAL_CA_WEB_URLS, items)
    }

    fun loadUniversalCaWebUrls(context: Context): List<WebUrlContentModel> {
        val type = object : TypeToken<List<WebUrlContentModel>>() {}.type
        return readJson<List<WebUrlContentModel>>(context, FILE_UNIVERSAL_CA_WEB_URLS, type).orEmpty()
    }

    fun saveAppContentSourceModels(context: Context, models: Map<String, String>) {
        writeJsonAtomic(context, FILE_APP_CONTENT_SOURCE_MODELS, models)
    }

    fun loadAppContentSourceModels(context: Context): Map<String, String> {
        val type = object : TypeToken<Map<String, String>>() {}.type
        return readJson<Map<String, String>>(context, FILE_APP_CONTENT_SOURCE_MODELS, type).orEmpty()
    }

    fun savePosters(context: Context, posters: List<PromotionalPosterModel>) {
        writeJsonAtomic(context, FILE_POSTERS, posters)
    }

    fun loadPosters(context: Context): List<PromotionalPosterModel> {
        val type = object : TypeToken<List<PromotionalPosterModel>>() {}.type
        return readJson<List<PromotionalPosterModel>>(context, FILE_POSTERS, type).orEmpty()
    }

    fun saveCardImages(context: Context, items: List<CardImageConfigModel>) {
        writeJsonAtomic(context, FILE_CARD_IMAGES, items)
    }

    fun loadCardImages(context: Context): List<CardImageConfigModel> {
        val type = object : TypeToken<List<CardImageConfigModel>>() {}.type
        return readJson<List<CardImageConfigModel>>(context, FILE_CARD_IMAGES, type).orEmpty()
    }

    fun saveAppWallpapers(context: Context, items: List<AppWallpaperModel>) {
        writeJsonAtomic(context, FILE_WALLPAPERS, items)
    }

    fun loadAppWallpapers(context: Context): List<AppWallpaperModel> {
        val type = object : TypeToken<List<AppWallpaperModel>>() {}.type
        return readJson<List<AppWallpaperModel>>(context, FILE_WALLPAPERS, type).orEmpty()
    }

    fun saveMonthlyCurrentAffairs(context: Context, items: List<MonthlyCurrentAffairsModel>) {
        writeJsonAtomic(context, FILE_MONTHLY_CA, items)
    }

    fun loadMonthlyCurrentAffairs(context: Context): List<MonthlyCurrentAffairsModel> {
        val type = object : TypeToken<List<MonthlyCurrentAffairsModel>>() {}.type
        return readJson<List<MonthlyCurrentAffairsModel>>(context, FILE_MONTHLY_CA, type).orEmpty()
    }

    fun saveCurrentAffairsArticles(context: Context, items: List<CurrentAffair>) {
        writeJsonAtomic(context, FILE_CURRENT_AFFAIRS_ARTICLES, items)
    }

    fun loadCurrentAffairsArticles(context: Context): List<CurrentAffair> {
        val type = object : TypeToken<List<CurrentAffair>>() {}.type
        return readJson<List<CurrentAffair>>(context, FILE_CURRENT_AFFAIRS_ARTICLES, type).orEmpty()
    }

    fun saveLoginQuotations(context: Context, items: List<LoginQuotationModel>) {
        writeJsonAtomic(context, FILE_LOGIN_QUOTES, items)
    }

    fun loadLoginQuotations(context: Context): List<LoginQuotationModel> {
        val type = object : TypeToken<List<LoginQuotationModel>>() {}.type
        return readJson<List<LoginQuotationModel>>(context, FILE_LOGIN_QUOTES, type).orEmpty()
    }

    fun saveLoginBackgrounds(context: Context, items: List<LoginBgImageModel>) {
        writeJsonAtomic(context, FILE_LOGIN_BGS, items)
    }

    fun loadLoginBackgrounds(context: Context): List<LoginBgImageModel> {
        val type = object : TypeToken<List<LoginBgImageModel>>() {}.type
        return readJson<List<LoginBgImageModel>>(context, FILE_LOGIN_BGS, type).orEmpty()
    }

    fun markSubjectDeleted(context: Context, subjectId: String) {
        val current = loadDeletedSubjectIds(context).toMutableSet()
        if (current.add(subjectId)) {
            writeJsonAtomic(context, FILE_DELETED_SUBJECT_IDS, current.toList())
        }
        val dirty = loadDirtySubjectTimestamps(context).toMutableMap()
        if (dirty.remove(subjectId) != null) {
            writeJsonAtomic(context, FILE_DIRTY_SUBJECT_TIMESTAMPS, dirty)
        }
    }

    fun clearSubjectDeleted(context: Context, subjectId: String) {
        val current = loadDeletedSubjectIds(context).toMutableSet()
        if (current.remove(subjectId)) {
            writeJsonAtomic(context, FILE_DELETED_SUBJECT_IDS, current.toList())
        }
    }

    fun loadDeletedSubjectIds(context: Context): Set<String> {
        val type = object : TypeToken<List<String>>() {}.type
        return readJson<List<String>>(context, FILE_DELETED_SUBJECT_IDS, type)?.toSet() ?: emptySet()
    }

    fun markSubjectModifiedLocally(context: Context, subjectId: String, timestamp: Long = System.currentTimeMillis()) {
        clearSubjectDeleted(context, subjectId)
        val dirty = loadDirtySubjectTimestamps(context).toMutableMap()
        dirty[subjectId] = timestamp
        writeJsonAtomic(context, FILE_DIRTY_SUBJECT_TIMESTAMPS, dirty)
    }

    fun loadDirtySubjectTimestamps(context: Context): Map<String, Long> {
        val type = object : TypeToken<Map<String, Long>>() {}.type
        return readJson<Map<String, Long>>(context, FILE_DIRTY_SUBJECT_TIMESTAMPS, type).orEmpty()
    }
}
