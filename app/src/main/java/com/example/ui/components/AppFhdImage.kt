package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.example.model.MockTestModel
import com.example.model.PromotionalPosterModel
import com.example.model.Subject
import com.example.model.TopicModel
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.model.UnitModel
import com.example.util.CardAssetRegistry

/**
 * Universal FHD Image Engine for APPSC Prep Platform
 * Guarantees zero blank images, high-speed cached loading, crossfade transitions,
 * and high-fidelity thematic vector artworks for Subjects, Units, Topics, and Posters.
 */

private val drawableResCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

@Composable
fun rememberSafeDrawablePainter(resId: Int): androidx.compose.ui.graphics.painter.Painter? {
    if (resId == 0) return null
    val context = LocalContext.current
    val drawableKind = remember(resId, context) {
        try {
            val drawable = androidx.core.content.ContextCompat.getDrawable(context, resId)
            when {
                drawable == null -> 0
                drawable is android.graphics.drawable.VectorDrawable ||
                    drawable is androidx.vectordrawable.graphics.drawable.VectorDrawableCompat ||
                    drawable is android.graphics.drawable.BitmapDrawable -> 1
                else -> 2
            }
        } catch (_: Throwable) {
            0
        }
    }
    return when (drawableKind) {
        1 -> painterResource(id = resId)
        2 -> remember(resId, context) {
            runCatching {
                val drawable = androidx.core.content.ContextCompat.getDrawable(context, resId)
                drawable?.let {
                    val w = it.intrinsicWidth.takeIf { d -> d > 0 } ?: 128
                    val h = it.intrinsicHeight.takeIf { d -> d > 0 } ?: 128
                    androidx.compose.ui.graphics.painter.BitmapPainter(
                        it.toBitmap(width = w, height = h).asImageBitmap()
                    )
                }
            }.getOrNull()
        }
        else -> null
    }
}

/**
 * Optimizes remote image URLs (e.g., Unsplash CDN parameters) to deliver crisp, full high-definition
 * resolution (1200px width with 85% WebP quality) avoiding downscaled or blurry rendering on high-DPI displays.
 * Keeps the exact photo ID, composition, aspect ratio, and framing completely intact.
 */
fun optimizeImageUrlForFhd(url: String?, preserveAspectRatio: Boolean = false, rewriteCdn: Boolean = true): String? {
    if (url.isNullOrBlank()) return null
    val trimmed = if (rewriteCdn) {
        com.example.util.CdnConfigManager.resolveImageUrl(url.trim()) ?: url.trim()
    } else {
        url.trim()
    }
    if (trimmed.contains("images.unsplash.com")) {
        val base = trimmed.substringBefore("?")
        val fit = if (preserveAspectRatio) "max" else "crop"
        return "$base?auto=format&fit=$fit&w=1200&q=85"
    }
    return trimmed
}

/**
 * Resolves any stored image reference (https, relative R2 path, file:// URI with URL-encoding,
 * raw filesystem path, or content:// URI) into the most reliable Coil model object.
 */
fun resolveCoilImageData(url: String?, preserveAspectRatio: Boolean = false): Any? {
    val optimized = optimizeImageUrlForFhd(url, preserveAspectRatio) ?: return null
    return when {
        optimized.startsWith("file://", ignoreCase = true) -> {
            val decodedPath = runCatching { android.net.Uri.parse(optimized).path }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: runCatching {
                    java.net.URLDecoder.decode(optimized.removePrefix("file://"), "UTF-8")
                }.getOrElse { optimized.removePrefix("file://") }
            val file = java.io.File(decodedPath)
            if (file.exists()) file else optimized
        }
        optimized.startsWith("/") -> {
            val file = java.io.File(optimized)
            if (file.exists()) file else "file://$optimized"
        }
        else -> optimized
    }
}

@Composable
fun AppFhdImage(
    imageUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    imageRes: Int? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    cacheBustKey: String? = null,
    themeCategory: String = "general",
    title: String = "",
    subtitle: String = "",
    tagBadge: String? = null,
    preserveAspectRatio: Boolean = false,
    onImageDimensions: ((Int, Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val cdnConfig by com.example.util.CdnConfigManager.configState
    val activeCdnBaseUrl = cdnConfig.effectiveBaseUrl
    var cloudMediaRevision by remember(imageUrl, cacheBustKey, activeCdnBaseUrl) { mutableIntStateOf(0) }
    val cleanUrl = remember(imageUrl, cloudMediaRevision, activeCdnBaseUrl, context) {
        val raw = imageUrl?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedRaw = com.example.util.CdnConfigManager.resolveImageUrl(raw)
        val fhd = optimizeImageUrlForFhd(resolvedRaw, preserveAspectRatio)
        if (fhd != null && fhd.contains("/exam_media/")) {
            com.example.util.ImageStorageManager.resolveAndSyncLocalMediaUrl(context, fhd) {
                cloudMediaRevision++
            }
        } else {
            fhd
        }
    }

    val resolvedResId: Int? = remember(cleanUrl, imageRes, themeCategory, title, context) {
        if (imageRes != null && imageRes != 0) {
            imageRes
        } else if (cleanUrl != null) {
            if (cleanUrl.contains("cropped_poster_only")) {
                val id = context.resources.getIdentifier("cropped_poster_only", "drawable", context.packageName)
                if (id != 0) return@remember id
            }
            if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://") && !cleanUrl.startsWith("file://") && !cleanUrl.startsWith("content://") && !cleanUrl.startsWith("/")) {
                val resName = cleanUrl.substringBeforeLast(".")
                    .lowercase()
                    .replace("\\s+".toRegex(), "_")
                val cachedId = drawableResCache[resName]
                if (cachedId != null) {
                    if (cachedId != 0) cachedId else null
                } else {
                    val id = context.resources.getIdentifier(resName, "drawable", context.packageName)
                    drawableResCache[resName] = id
                    if (id != 0) id else null
                }
            } else null
        } else {
            null
        }
    }

    LaunchedEffect(resolvedResId) {
        if (resolvedResId != null && resolvedResId != 0) {
            try {
                val d = androidx.core.content.ContextCompat.getDrawable(context, resolvedResId)
                if (d != null && d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                    onImageDimensions?.invoke(d.intrinsicWidth, d.intrinsicHeight)
                }
            } catch (_: Exception) {}
        }
    }

    val candidateUrls = remember(imageUrl, cloudMediaRevision, activeCdnBaseUrl, preserveAspectRatio, context) {
        val raw = imageUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (raw == null) {
            emptyList()
        } else {
            val baseCandidates = com.example.util.CdnConfigManager.buildFallbackCandidateUrls(raw)
            val mapped = baseCandidates.mapNotNull { candidate ->
                val fhd = optimizeImageUrlForFhd(candidate, preserveAspectRatio, rewriteCdn = false) ?: candidate
                if (fhd.contains("/exam_media/")) {
                    com.example.util.ImageStorageManager.resolveAndSyncLocalMediaUrl(context, fhd) {
                        cloudMediaRevision++
                    }
                } else {
                    fhd
                }
            }.distinct()
            if (mapped.isNotEmpty()) mapped else listOfNotNull(cleanUrl)
        }
    }
    var candidateIndex by remember(imageUrl, cacheBustKey, activeCdnBaseUrl, cloudMediaRevision) { mutableIntStateOf(0) }
    val activeUrl = candidateUrls.getOrNull(candidateIndex) ?: cleanUrl

    val isLoadableUrl = remember(activeUrl) {
        activeUrl != null && (
            activeUrl.startsWith("http://") ||
            activeUrl.startsWith("https://") ||
            activeUrl.startsWith("file://") ||
            activeUrl.startsWith("content://") ||
            activeUrl.startsWith("/")
        )
    }

    Box(modifier = modifier) {
        var isRemoteLoaded by remember(activeUrl, cacheBustKey) { mutableStateOf(false) }

        // 1. Instant local drawable rendering if available and remote hasn't replaced it yet
        if (resolvedResId != null && resolvedResId != 0 && !isRemoteLoaded) {
            val safePainter = rememberSafeDrawablePainter(resolvedResId)
            if (safePainter != null) {
                Image(
                    painter = safePainter,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    alignment = alignment,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 2. Remote / local URI image layer loaded asynchronously via Coil with automatic fallback retry
        if (isLoadableUrl && activeUrl != null) {
            val effectiveCacheKey = remember(activeUrl, cacheBustKey, cloudMediaRevision, candidateIndex) {
                val suffix = cacheBustKey?.trim().orEmpty()
                val base = if (suffix.isNotEmpty()) "$activeUrl#v=$suffix" else activeUrl
                val revBase = if (cloudMediaRevision > 0) "$base#dl=$cloudMediaRevision" else base
                if (candidateIndex > 0) "$revBase#fb=$candidateIndex" else revBase
            }
            val effectiveData = remember(activeUrl, preserveAspectRatio) {
                // When retrying a fallback candidate (candidateIndex > 0), pass it directly without re-mapping via CdnConfigManager
                when {
                    activeUrl.startsWith("file://", ignoreCase = true) || activeUrl.startsWith("/") ->
                        resolveCoilImageData(activeUrl, preserveAspectRatio) ?: activeUrl
                    else -> activeUrl
                }
            }
            val isHttpSource = remember(activeUrl) {
                activeUrl.startsWith("http://", ignoreCase = true) || activeUrl.startsWith("https://", ignoreCase = true)
            }
            val isFallbackAttempt = candidateIndex > 0
            val imageRequest = remember(activeUrl, effectiveCacheKey, isHttpSource, isFallbackAttempt, context) {
                ImageRequest.Builder(context)
                    .data(effectiveData)
                    .memoryCacheKey(effectiveCacheKey)
                    .diskCacheKey(effectiveCacheKey)
                    .precision(coil.size.Precision.INEXACT)
                    .allowRgb565(false)
                    .allowHardware(true)
                    .crossfade(120)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .apply {
                        if (isFallbackAttempt) {
                            setParameter("bypass_cdn_rewrite", true, null)
                        }
                        if (isHttpSource) {
                            addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                        }
                    }
                    .build()
            }

            var isLoading by remember(activeUrl, cacheBustKey) { mutableStateOf(resolvedResId == null) }
            var isError by remember(activeUrl, cacheBustKey) { mutableStateOf(false) }

            coil.compose.AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = contentScale,
                alignment = alignment,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
                onState = { state ->
                    when (state) {
                        is coil.compose.AsyncImagePainter.State.Success -> {
                            isRemoteLoaded = true
                            isLoading = false
                            isError = false
                            val drawable = state.result.drawable
                            if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                                onImageDimensions?.invoke(drawable.intrinsicWidth, drawable.intrinsicHeight)
                            }
                        }
                        is coil.compose.AsyncImagePainter.State.Loading -> {
                            isRemoteLoaded = false
                            isLoading = resolvedResId == null
                            isError = false
                        }
                        is coil.compose.AsyncImagePainter.State.Error -> {
                            isRemoteLoaded = false
                            android.util.Log.w(
                                "AppFhdImage",
                                "Failed loading image '$activeUrl' (candidate ${candidateIndex + 1}/${candidateUrls.size}): ${state.result.throwable.message}"
                            )
                            if (candidateIndex + 1 < candidateUrls.size) {
                                candidateIndex += 1
                            } else {
                                isLoading = false
                                isError = true
                            }
                        }
                        else -> Unit
                    }
                }
            )

            if (isLoading && resolvedResId == null) {
                FhdImageShimmer(modifier = Modifier.fillMaxSize())
            }

            if (isError && resolvedResId == null) {
                FhdThematicArtwork(
                    category = themeCategory,
                    title = title.ifBlank { contentDescription.orEmpty() },
                    subtitle = subtitle,
                    tagBadge = tagBadge,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else if (resolvedResId == null) {
            // High-definition vibrant thematic artwork banner with jewel tones and glowing emblem
            FhdThematicArtwork(
                category = themeCategory,
                title = title.ifBlank { contentDescription.orEmpty() },
                subtitle = subtitle,
                tagBadge = tagBadge,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Shimmer Loading Placeholder
 */
@Composable
fun FhdImageShimmer(modifier: Modifier = Modifier) {
    val loadingSpec = com.example.util.AnimationConfigManager.resolveSpec(
        com.example.model.AnimatableTarget.LOADING_STATES
    )
    val slowMo by com.example.util.AnimationConfigManager.sandboxSlowMoFactor
    val shimmerColors = remember {
        listOf(
            Color(0xFFE2E8F0),
            Color(0xFFF8FAFC),
            Color(0xFFE2E8F0)
        )
    }

    if (!loadingSpec.enabled ||
        loadingSpec.loadingAnimationType == com.example.model.LoadingStateAnimationType.NONE
    ) {
        Box(
            modifier = modifier
                .background(Color(0xFFE2E8F0))
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = "Loading image",
                tint = Color.White.copy(alpha = 0.25f),
                modifier = Modifier.size(32.dp)
            )
        }
        return
    }

    val cycleDuration = ((loadingSpec.durationMs.coerceIn(400, 3000)) / slowMo.coerceIn(0.15f, 2f))
        .toInt()
        .coerceIn(250, 4500)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )

    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim - 500f, translateAnim - 500f),
        end = Offset(translateAnim, translateAnim)
    )

    Box(
        modifier = modifier
            .background(brush)
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Image,
            contentDescription = "Loading image",
            tint = Color.White.copy(alpha = 0.25f),
            modifier = Modifier.size(32.dp)
        )
    }
}

/**
 * Rich Thematic Vector Graphic Fallback for FHD Displays
 */
@Composable
fun FhdThematicArtwork(
    category: String,
    title: String,
    subtitle: String,
    tagBadge: String?,
    modifier: Modifier = Modifier
) {
    val theme = remember(category, title) { resolveThemePalette(category, title) }

    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = theme.gradientColors,
                    start = Offset(0f, 0f),
                    end = Offset(1000f, 1000f)
                )
            )
            .fillMaxSize()
    ) {
        // Decorative geometric mesh on canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            // Abstract ambient glow circles
            drawCircle(
                color = theme.accentGlow.copy(alpha = 0.18f),
                radius = width * 0.45f,
                center = Offset(width * 0.85f, height * 0.15f)
            )
            drawCircle(
                color = theme.secondaryGlow.copy(alpha = 0.14f),
                radius = width * 0.35f,
                center = Offset(width * 0.15f, height * 0.85f)
            )

            // Dynamic diagonal light streak
            val path = Path().apply {
                moveTo(0f, height * 0.65f)
                cubicTo(
                    width * 0.35f, height * 0.35f,
                    width * 0.65f, height * 0.85f,
                    width, height * 0.2f
                )
            }
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.10f),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        // Center / Corner Thematic Emblem
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // Icon Watermark in background right
            Icon(
                imageVector = theme.icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .size(96.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 10.dp, y = 10.dp)
            )

            // Content Info overlay removed to prevent duplicate text.
            // The enclosing screens (HomeScreen, etc.) provide much better styled overlays.
            // Centered glowing thematic emblem
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
                    .align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = theme.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

private data class ThematicStyle(
    val gradientColors: List<Color>,
    val accentGlow: Color,
    val secondaryGlow: Color,
    val icon: ImageVector
)

private fun resolveThemePalette(category: String, title: String): ThematicStyle {
    val lower = "$category $title".lowercase()
    return when {
        lower.contains("andhra") || lower.contains("satavahana") || lower.contains("kakatiya") || lower.contains("vijayanagara") || lower.contains("ikshvaku") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFFF43F5E), Color(0xFFEC4899), Color(0xFFFB923C)),
                accentGlow = Color(0xFFFFD700),
                secondaryGlow = Color(0xFFFDA4AF),
                icon = Icons.Default.AccountBalance
            )
        }
        lower.contains("mental") || lower.contains("reasoning") || lower.contains("aptitude") || lower.contains("deductive") || lower.contains("numeracy") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF0EA5E9), Color(0xFF38BDF8), Color(0xFF6366F1)),
                accentGlow = Color(0xFFBAE6FD),
                secondaryGlow = Color(0xFF7DD3FC),
                icon = Icons.Default.Psychology
            )
        }
        lower.contains("history") || lower.contains("ancient") || lower.contains("vedic") || lower.contains("indus") || lower.contains("buddhism") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFFF59E0B), Color(0xFFFB923C), Color(0xFFEA580C)),
                accentGlow = Color(0xFFFEF08A),
                secondaryGlow = Color(0xFFFED7AA),
                icon = Icons.Default.AccountBalance
            )
        }
        lower.contains("medieval") || lower.contains("sultanate") || lower.contains("mughal") || lower.contains("monument") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFFEA580C), Color(0xFFF97316), Color(0xFFFBBF24)),
                accentGlow = Color(0xFFFDE68A),
                secondaryGlow = Color(0xFFFDBA74),
                icon = Icons.Default.Fort
            )
        }
        lower.contains("modern") || lower.contains("freedom") || lower.contains("1857") || lower.contains("movement") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF2563EB), Color(0xFF3B82F6), Color(0xFF06B6D4)),
                accentGlow = Color(0xFFBAE6FD),
                secondaryGlow = Color(0xFF93C5FD),
                icon = Icons.Default.Flag
            )
        }
        lower.contains("geo") || lower.contains("climate") || lower.contains("river") || lower.contains("earth") || lower.contains("physical") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF059669), Color(0xFF10B981), Color(0xFF38BDF8)),
                accentGlow = Color(0xFFA7F3D0),
                secondaryGlow = Color(0xFF6EE7B7),
                icon = Icons.Default.Public
            )
        }
        lower.contains("polity") || lower.contains("constitution") || lower.contains("article") || lower.contains("governance") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFF3B82F6)),
                accentGlow = Color(0xFFDDD6FE),
                secondaryGlow = Color(0xFFC4B5FD),
                icon = Icons.Default.Gavel
            )
        }
        lower.contains("economy") || lower.contains("finance") || lower.contains("budget") || lower.contains("planning") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF16A34A), Color(0xFF22C55E), Color(0xFF14B8A6)),
                accentGlow = Color(0xFFBBF7D0),
                secondaryGlow = Color(0xFF86EFAC),
                icon = Icons.Default.TrendingUp
            )
        }
        lower.contains("science") || lower.contains("tech") || lower.contains("space") || lower.contains("isro") || lower.contains("it") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF0891B2), Color(0xFF06B6D4), Color(0xFF3B82F6)),
                accentGlow = Color(0xFFA5F3FC),
                secondaryGlow = Color(0xFF67E8F9),
                icon = Icons.Default.Biotech
            )
        }
        lower.contains("society") || lower.contains("welfare") || lower.contains("tribe") || lower.contains("caste") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFFD946EF), Color(0xFFA855F7), Color(0xFFEC4899)),
                accentGlow = Color(0xFFF5D0FE),
                secondaryGlow = Color(0xFFF0ABFC),
                icon = Icons.Default.Groups
            )
        }
        lower.contains("affair") || lower.contains("current") || lower.contains("news") || lower.contains("daily") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFFE11D48), Color(0xFFF43F5E), Color(0xFFF59E0B)),
                accentGlow = Color(0xFFFECDD3),
                secondaryGlow = Color(0xFFFDA4AF),
                icon = Icons.Default.Bolt
            )
        }
        lower.contains("mock") || lower.contains("test") || lower.contains("grand") || lower.contains("series") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF4F46E5), Color(0xFF6366F1), Color(0xFF0EA5E9)),
                accentGlow = Color(0xFFFDE68A),
                secondaryGlow = Color(0xFFA5B4FC),
                icon = Icons.Default.EmojiEvents
            )
        }
        lower.contains("pro") || lower.contains("plan") || lower.contains("vip") || lower.contains("subscription") || lower.contains("poster") -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFFD97706), Color(0xFFF59E0B), Color(0xFFFBBF24)),
                accentGlow = Color(0xFFFEF3C7),
                secondaryGlow = Color(0xFFFDE68A),
                icon = Icons.Default.WorkspacePremium
            )
        }
        else -> {
            ThematicStyle(
                gradientColors = listOf(Color(0xFF0EA5E9), Color(0xFF3B82F6), Color(0xFF6366F1)),
                accentGlow = Color(0xFFBAE6FD),
                secondaryGlow = Color(0xFF93C5FD),
                icon = Icons.Default.MenuBook
            )
        }
    }
}

/**
 * High-Convenience Composable for Subject Cards
 */
@Composable
fun SubjectFhdCardImage(
    subject: Subject,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val cleanUrl = remember(subject.imageUrl) {
        subject.imageUrl?.trim()?.takeIf {
            it.startsWith("http://") || it.startsWith("https://") ||
                it.startsWith("file://") || it.startsWith("content://") ||
                it.startsWith("/") ||
                com.example.util.CdnConfigManager.isRelativeAssetPath(it)
        }
    }
    val resolvedRes = remember(subject.id, subject.imageRes, subject.name) {
        if (subject.imageRes != null && subject.imageRes != 0) {
            subject.imageRes
        } else {
            CardAssetRegistry.getSubjectDrawable(subject.id, subject.name)
        }
    }
    val effectiveUrl = cleanUrl ?: ""
    val subjectRev = com.example.data.SampleData.subjectUpdateRevision.intValue

    AppFhdImage(
        imageUrl = effectiveUrl,
        imageRes = resolvedRes,
        contentDescription = subject.name,
        modifier = modifier,
        contentScale = contentScale,
        cacheBustKey = "subj_${subject.id}_${subjectRev}_${effectiveUrl.hashCode()}",
        themeCategory = subject.name,
        title = subject.name,
        subtitle = subject.heroQuote.replace("\n", " • ")
    )
}

/**
 * High-Convenience Composable for Unit Cards & Unit Hero Headers
 */
@Composable
fun UnitFhdCardImage(
    unit: UnitModel,
    subjectName: String = "",
    subjectId: String = "",
    modifier: Modifier = Modifier
) {
    val cleanUrl = remember(unit.imageUrl) {
        unit.imageUrl?.trim()?.takeIf {
            it.startsWith("http://") || it.startsWith("https://") ||
                it.startsWith("file://") || it.startsWith("content://") ||
                it.startsWith("/") ||
                com.example.util.CdnConfigManager.isRelativeAssetPath(it)
        }
    }
    val formattedTitle = remember(unit.unitNumber, unit.name) {
        com.example.data.SampleData.formatUnitTitle(unit.unitNumber, unit.name)
    }
    val resolvedRes = remember(unit.id, unit.imageRes, unit.name, subjectId) {
        if (unit.imageRes != null && unit.imageRes != 0) {
            unit.imageRes
        } else {
            CardAssetRegistry.getUnitDrawable(unit.id, unit.name, subjectId)
        }
    }
    val unitUrl = cleanUrl ?: ""
    val subjectRev = com.example.data.SampleData.subjectUpdateRevision.intValue
    AppFhdImage(
        imageUrl = unitUrl,
        imageRes = resolvedRes,
        contentDescription = unit.name,
        modifier = modifier,
        cacheBustKey = "unit_${unit.id}_${subjectRev}_${unitUrl.hashCode()}",
        themeCategory = "$subjectName ${unit.name}",
        title = formattedTitle,
        subtitle = unit.subtitle ?: unit.tagline ?: "",
        tagBadge = "Unit ${unit.unitNumber}"
    )
}

/**
 * High-Convenience Composable for Topic Cards
 */
@Composable
fun TopicFhdCardImage(
    topic: TopicModel,
    unitId: String = "",
    subjectId: String = "",
    modifier: Modifier = Modifier
) {
    val cleanUrl = remember(topic.imageUrl) {
        topic.imageUrl?.trim()?.takeIf {
            it.startsWith("http://") || it.startsWith("https://") ||
                it.startsWith("file://") || it.startsWith("content://") ||
                it.startsWith("/") ||
                com.example.util.CdnConfigManager.isRelativeAssetPath(it)
        }
    }
    val resolvedRes = remember(topic.id, topic.imageRes, topic.name, unitId, subjectId) {
        if (topic.imageRes != null && topic.imageRes != 0) {
            topic.imageRes
        } else {
            CardAssetRegistry.getTopicDrawable(topic.id, topic.name, unitId, subjectId)
        }
    }
    val topicUrl = cleanUrl ?: ""
    val subjectRev = com.example.data.SampleData.subjectUpdateRevision.intValue
    AppFhdImage(
        imageUrl = topicUrl,
        imageRes = resolvedRes,
        contentDescription = topic.name,
        modifier = modifier,
        cacheBustKey = "topic_${topic.id}_${subjectRev}_${topicUrl.hashCode()}",
        themeCategory = "${topic.tagBadge} ${topic.name}",
        title = topic.name,
        subtitle = topic.subtitle ?: "",
        tagBadge = topic.tagBadge
    )
}

/**
 * High-Convenience Composable for Promotional Posters
 */
@Composable
fun PosterFhdCardImage(
    poster: PromotionalPosterModel,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fixedAspectRatio: Float? = null,
    useFixedContainerSize: Boolean = false
) {
    val defaultPosterRatio = 16f / 9f
    val context = LocalContext.current
    var imageAspectRatio by remember(poster.id, poster.imageUrl) {
        val initialRatio = if (poster.imageUrl.contains("cropped_poster_only") || poster.imageUrl == "cropped_poster_only") {
            1090f / 454f
        } else {
            val resName = poster.imageUrl.substringBeforeLast(".").lowercase().replace("\\s+".toRegex(), "_")
            val id = context.resources.getIdentifier(resName, "drawable", context.packageName)
            if (id != 0) {
                try {
                    val d = androidx.core.content.ContextCompat.getDrawable(context, id)
                    if (d != null && d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                        (d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()).coerceIn(1.35f, 2.5f)
                    } else defaultPosterRatio
                } catch (_: Exception) {
                    defaultPosterRatio
                }
            } else {
                defaultPosterRatio
            }
        }
        mutableFloatStateOf(initialRatio)
    }
    val configuredAspectRatio = fixedAspectRatio ?: when (poster.posterImageAspectRatio) {
        "1090:454", "2.4:1" -> 1090f / 454f
        "16:9" -> 16f / 9f
        "4:3" -> 4f / 3f
        "1:1" -> 1f
        else -> imageAspectRatio.coerceIn(1.35f, 2.5f)
    }
    val alignment = when (poster.posterImageAlignment) {
        "TOP" -> Alignment.TopCenter
        "BOTTOM" -> Alignment.BottomCenter
        "START" -> Alignment.CenterStart
        "END" -> Alignment.CenterEnd
        else -> Alignment.Center
    }
    val imageBackground = posterColorFromHex(poster.posterImageBackgroundColorHex, Color(0xFF0F172A))
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(imageBackground)
            .then(
                if (useFixedContainerSize) Modifier else Modifier.aspectRatio(configuredAspectRatio)
            )
    ) {
        AppFhdImage(
            imageUrl = poster.imageUrl,
            contentDescription = poster.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            alignment = alignment,
            cacheBustKey = "poster_${poster.id}_${poster.imageUrl.hashCode()}",
            themeCategory = "poster ${poster.title}",
            title = poster.title,
            subtitle = poster.promotionalText,
            tagBadge = poster.posterType,
            preserveAspectRatio = false,
            onImageDimensions = { width, height ->
                if (width > 0 && height > 0) {
                    imageAspectRatio = (width.toFloat() / height.toFloat()).coerceIn(1.35f, 2.5f)
                }
            }
        )
    }
}

fun posterColorFromHex(value: String, fallback: Color): Color {
    val hex = value.removePrefix("#")
    if (hex.length != 6 || hex.any { it.digitToIntOrNull(16) == null }) return fallback
    val rgb = hex.toLongOrNull(16) ?: return fallback
    return Color(
        red = ((rgb shr 16) and 0xFF).toFloat() / 255f,
        green = ((rgb shr 8) and 0xFF).toFloat() / 255f,
        blue = (rgb and 0xFF).toFloat() / 255f
    )
}

/**
 * High-Convenience Composable for Mock Test Cards
 */
@Composable
fun MockTestFhdCardImage(
    mockTest: MockTestModel,
    modifier: Modifier = Modifier
) {
    AppFhdImage(
        imageUrl = "",
        contentDescription = mockTest.title,
        modifier = modifier,
        themeCategory = "mock test ${mockTest.paperType}",
        title = mockTest.title,
        subtitle = "${mockTest.totalQuestions} Questions • ${mockTest.durationMinutes} Mins",
        tagBadge = mockTest.difficulty
    )
}
