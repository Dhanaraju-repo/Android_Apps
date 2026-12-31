package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.SampleData
import com.example.repository.AppConfigRepository

// Ultra-Luxurious Royal Midnight & Obsidian Palette
val MidnightObsidianDeep = Color(0xFF080C18)
val MidnightRoyalSapphire = Color(0xFF0C1427)
val MidnightElevatedSlate = Color(0xFF0E1A36)
val MidnightAbyssalBase = Color(0xFF060913)

val RoyalGoldRadiance = Color(0xFFF59E0B)
val AmberAuraGlow = Color(0xFFD97706)
val GoldenSunBeam = Color(0xFFFBBF24)
val EtherealGoldLight = Color(0xFFFDE68A)

val ElectricCyanGlow = Color(0xFF0284C7)
val SkyCyanLuminous = Color(0xFF38BDF8)
val SapphireAura = Color(0xFF2563EB)
val RoyalIndigoAura = Color(0xFF4F46E5)
val EmeraldPrestigeGlow = Color(0xFF0D9488)

// Classic warm tones for light themes
val LuminousCreamTop = Color(0xFFFFFDF9)
val LuminousCreamCenter = Color(0xFFFFF7ED)
val LuminousTealTopLeft = Color(0xFF7EE8FA)

/**
 * App-wide dynamic wallpaper background supporting customizable wallpapers per-screen,
 * rendering an ultra-premium executive luminous atmosphere with golden radiance,
 * deep obsidian sapphire depth, ethereal ribbon waves, and subtle star dust.
 */
@Composable
fun AppLuminousBackground(
    modifier: Modifier = Modifier,
    screenName: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val wallpapers = SampleData.appWallpapersState
    val activeWallpaper by remember(screenName) {
        derivedStateOf {
            resolveActiveWallpaperForScreen(
                wallpapers = wallpapers,
                rawAppId = SampleData.currentActiveAppId.value,
                screenName = screenName
            )
        }
    }

    val configRepository = remember { AppConfigRepository.getInstance() }
    val currentConfig by configRepository.currentAppConfig.collectAsState()
    val themeName = currentConfig.advancedFontSettings.backgroundWallpaperTheme

    val isDark = when (themeName.lowercase()) {
        "royal parchment", "subtle heritage", "emerald breeze", "golden glow", "clean slate" -> false
        else -> true // Midnight Royal Prestige, Twilight Slate, Deep Azure are dark luxury themes
    }

    val themeColors = when (themeName.lowercase()) {
        "midnight royal prestige", "imperial obsidian gold" -> listOf(
            MidnightObsidianDeep,
            MidnightRoyalSapphire,
            MidnightElevatedSlate,
            MidnightAbyssalBase
        )
        "twilight slate" -> listOf(
            Color(0xFF0B0F19),
            Color(0xFF111827),
            Color(0xFF1F2937),
            Color(0xFF030712)
        )
        "deep azure" -> listOf(
            Color(0xFF0A192F),
            Color(0xFF0D2342),
            Color(0xFF13325B),
            Color(0xFF071120)
        )
        "royal parchment" -> listOf(
            Color(0xFFFAF7F2),
            Color(0xFFF5EFE6),
            Color(0xFFEADBCE),
            Color(0xFFDFCEBC).copy(alpha = 0.35f)
        )
        "golden glow" -> listOf(
            Color(0xFFFFFBEB),
            Color(0xFFFEF3C7),
            Color(0xFFFDE68A),
            Color(0xFFF59E0B).copy(alpha = 0.25f)
        )
        "emerald breeze" -> listOf(
            Color(0xFFF0FDF4),
            Color(0xFFDCFCE7),
            Color(0xFFBBF7D0),
            Color(0xFF86EFAC).copy(alpha = 0.3f)
        )
        "deep purple majesty" -> listOf(
            Color(0xFF2E1065), // Deepest Purple
            Color(0xFF4C1D95), // Royal Purple
            Color(0xFF6D28D9), // Vibrant Purple
            Color(0xFF0F172A)  // Dark Blue Base
        )
        "subtle heritage" -> listOf(
            Color(0xFFFFFBEB),
            Color(0xFFF3E8FF),
            Color(0xFFE9D5FF),
            Color(0xFFDDD6FE)
        )
        "clean slate" -> listOf(
            Color(0xFFF8FAFC),
            Color(0xFFF1F5F9),
            Color(0xFFE2E8F0),
            Color(0xFFCBD5E1).copy(alpha = 0.3f)
        )
        else -> listOf(
            MidnightObsidianDeep,
            MidnightRoyalSapphire,
            MidnightElevatedSlate,
            MidnightAbyssalBase
        ) // Default to Midnight Royal Prestige
    }

    // Deterministic constellation stardust particles for an elite executive ambiance
    val stardustParticles = remember {
        listOf(
            floatArrayOf(0.12f, 0.05f, 1.6f, 0.45f),
            floatArrayOf(0.86f, 0.09f, 2.2f, 0.50f),
            floatArrayOf(0.70f, 0.03f, 1.4f, 0.35f),
            floatArrayOf(0.26f, 0.20f, 1.5f, 0.30f),
            floatArrayOf(0.92f, 0.26f, 2.0f, 0.40f),
            floatArrayOf(0.06f, 0.38f, 1.3f, 0.28f),
            floatArrayOf(0.88f, 0.62f, 1.8f, 0.35f),
            floatArrayOf(0.14f, 0.74f, 2.0f, 0.32f),
            floatArrayOf(0.80f, 0.85f, 1.6f, 0.40f),
            floatArrayOf(0.48f, 0.08f, 1.2f, 0.30f),
            floatArrayOf(0.35f, 0.92f, 1.7f, 0.35f)
        )
    }

    val activeWallpaperUrl = remember(activeWallpaper?.id, activeWallpaper?.url, activeWallpaper?.updatedAt, screenName) {
        activeWallpaper?.url ?: com.example.R.drawable.premium_pink_wallpaper
    }

    val cdnConfig by com.example.util.CdnConfigManager.configState
    val activeCdnBaseUrl = cdnConfig.effectiveBaseUrl

    val wallpaperModel: Any? = remember(activeWallpaperUrl, activeCdnBaseUrl, activeWallpaper?.updatedAt) {
        when (activeWallpaperUrl) {
            is Int -> activeWallpaperUrl
            is String -> activeWallpaperUrl.toIntOrNull()
                ?: com.example.util.CdnConfigManager.resolveImageUrl(activeWallpaperUrl)
                ?: activeWallpaperUrl
            else -> activeWallpaperUrl
        }
    }

    val view = LocalView.current
    val activityContext = LocalContext.current
    val useDarkStatusBarBackdrop = isDark || wallpaperModel != null
    if (!view.isInEditMode) {
        SideEffect {
            val window = (activityContext as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = !useDarkStatusBarBackdrop
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        if (wallpaperModel != null) {
            if (wallpaperModel is Int) {
                val wallpaperPainter = com.example.ui.components.rememberSafeDrawablePainter(wallpaperModel)
                if (wallpaperPainter != null) {
                    // High-performance direct native Compose Image with ContentScale.Crop
                    Image(
                        painter = wallpaperPainter,
                        contentDescription = "Background Wallpaper",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFFFFF1F2),
                                        Color(0xFFFCE7F3),
                                        Color(0xFFFAE8FF)
                                    )
                                )
                            )
                    )
                }
            } else {
                // Render Custom Wallpaper background asynchronously via AppFhdImage (with R2/CDN fallback retry)
                com.example.ui.components.AppFhdImage(
                    imageUrl = wallpaperModel.toString(),
                    contentDescription = "Background Wallpaper",
                    contentScale = ContentScale.Crop,
                    cacheBustKey = "screen_wp_${activeWallpaper?.id ?: "default"}_${activeWallpaper?.updatedAt ?: 0L}_${wallpaperModel.hashCode()}",
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (wallpaperModel != com.example.R.drawable.premium_pink_wallpaper) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isDark) Color.Black.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.18f))
                )
            }
        } else {
            // Render breathtaking luxury luminous canvas with cached Paths and Brushes
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val width = size.width
                        val height = size.height

                        val baseBrush = Brush.verticalGradient(colors = themeColors)
                        val goldCoronaCenter = Offset(width * 0.88f, height * 0.08f)
                        val goldCoronaRadius = width * 0.85f
                        val goldCoronaBrush = Brush.radialGradient(
                            colors = listOf(
                                RoyalGoldRadiance.copy(alpha = if (isDark) 0.26f else 0.18f),
                                AmberAuraGlow.copy(alpha = if (isDark) 0.14f else 0.10f),
                                GoldenSunBeam.copy(alpha = if (isDark) 0.06f else 0.04f),
                                Color.Transparent
                            ),
                            center = goldCoronaCenter,
                            radius = goldCoronaRadius.coerceAtLeast(1f)
                        )

                        val cyanGlowCenter = Offset(width * 0.10f, height * 0.18f)
                        val cyanGlowRadius = width * 0.75f
                        val cyanGlowBrush = Brush.radialGradient(
                            colors = listOf(
                                ElectricCyanGlow.copy(alpha = if (isDark) 0.22f else 0.15f),
                                SkyCyanLuminous.copy(alpha = if (isDark) 0.12f else 0.08f),
                                SapphireAura.copy(alpha = if (isDark) 0.06f else 0.03f),
                                Color.Transparent
                            ),
                            center = cyanGlowCenter,
                            radius = cyanGlowRadius.coerceAtLeast(1f)
                        )

                        val bottomAuraCenter = Offset(width * 0.50f, height * 0.94f)
                        val bottomAuraRadius = width * 0.95f
                        val bottomAuraBrush = Brush.radialGradient(
                            colors = listOf(
                                RoyalIndigoAura.copy(alpha = if (isDark) 0.20f else 0.10f),
                                EmeraldPrestigeGlow.copy(alpha = if (isDark) 0.12f else 0.06f),
                                Color.Transparent
                            ),
                            center = bottomAuraCenter,
                            radius = bottomAuraRadius.coerceAtLeast(1f)
                        )

                        val upperWavePath = Path().apply {
                            moveTo(-50f, height * 0.32f)
                            cubicTo(
                                width * 0.25f, height * 0.22f,
                                width * 0.40f, height * 0.10f,
                                width * 0.48f, -20f
                            )
                            lineTo(-50f, -20f)
                            close()
                        }
                        val upperWaveFillBrush = Brush.linearGradient(
                            colors = listOf(
                                RoyalGoldRadiance.copy(alpha = if (isDark) 0.08f else 0.06f),
                                SkyCyanLuminous.copy(alpha = if (isDark) 0.04f else 0.02f),
                                Color.Transparent
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(width * 0.48f, height * 0.32f)
                        )

                        val upperWaveEdge = Path().apply {
                            moveTo(-50f, height * 0.32f)
                            cubicTo(
                                width * 0.25f, height * 0.22f,
                                width * 0.40f, height * 0.10f,
                                width * 0.48f, -20f
                            )
                        }
                        val upperWaveEdgeBrush = Brush.linearGradient(
                            colors = listOf(
                                EtherealGoldLight.copy(alpha = if (isDark) 0.70f else 0.50f),
                                RoyalGoldRadiance.copy(alpha = if (isDark) 0.85f else 0.65f),
                                SkyCyanLuminous.copy(alpha = if (isDark) 0.40f else 0.30f)
                            ),
                            start = Offset(-50f, height * 0.32f),
                            end = Offset(width * 0.48f, -20f)
                        )

                        val midWavePath = Path().apply {
                            moveTo(-50f, height * 0.70f)
                            cubicTo(
                                width * 0.20f, height * 0.55f,
                                width * 0.48f, height * 0.50f,
                                width * 0.80f, height * 0.64f
                            )
                            cubicTo(
                                width * 0.94f, height * 0.70f,
                                width * 0.99f, height * 0.78f,
                                width + 50f, height * 0.86f
                            )
                            lineTo(width + 50f, height + 50f)
                            lineTo(-50f, height + 50f)
                            close()
                        }
                        val midWaveFillBrush = Brush.verticalGradient(
                            colors = listOf(
                                if (isDark) Color(0xFF1E293B).copy(alpha = 0.25f) else SkyCyanLuminous.copy(alpha = 0.12f),
                                if (isDark) Color(0xFF0F172A).copy(alpha = 0.45f) else ElectricCyanGlow.copy(alpha = 0.20f),
                                if (isDark) Color(0xFF080C18).copy(alpha = 0.75f) else SapphireAura.copy(alpha = 0.30f)
                            ),
                            startY = height * 0.50f,
                            endY = height
                        )

                        val midWaveEdge = Path().apply {
                            moveTo(-50f, height * 0.70f)
                            cubicTo(
                                width * 0.20f, height * 0.55f,
                                width * 0.48f, height * 0.50f,
                                width * 0.80f, height * 0.64f
                            )
                            cubicTo(
                                width * 0.94f, height * 0.70f,
                                width * 0.99f, height * 0.78f,
                                width + 50f, height * 0.86f
                            )
                        }
                        val midWaveEdgeBrush = Brush.linearGradient(
                            colors = listOf(
                                GoldenSunBeam.copy(alpha = if (isDark) 0.80f else 0.60f),
                                SkyCyanLuminous.copy(alpha = if (isDark) 0.75f else 0.55f),
                                ElectricCyanGlow.copy(alpha = if (isDark) 0.60f else 0.45f),
                                RoyalGoldRadiance.copy(alpha = if (isDark) 0.85f else 0.65f)
                            ),
                            start = Offset(-50f, height * 0.70f),
                            end = Offset(width + 50f, height * 0.86f)
                        )

                        val vignetteBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                if (isDark) Color(0xFF04060C).copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.05f)
                            )
                        )

                        val upperStroke = Stroke(width = 2.5f, cap = StrokeCap.Round)
                        val midStroke = Stroke(width = 3.0f, cap = StrokeCap.Round)

                        onDrawBehind {
                            drawRect(brush = baseBrush)
                            drawCircle(brush = goldCoronaBrush, radius = goldCoronaRadius, center = goldCoronaCenter)
                            drawCircle(brush = cyanGlowBrush, radius = cyanGlowRadius, center = cyanGlowCenter)
                            drawCircle(brush = bottomAuraBrush, radius = bottomAuraRadius, center = bottomAuraCenter)
                            drawPath(path = upperWavePath, brush = upperWaveFillBrush, style = Fill)
                            drawPath(path = upperWaveEdge, brush = upperWaveEdgeBrush, style = upperStroke)
                            drawPath(path = midWavePath, brush = midWaveFillBrush, style = Fill)
                            drawPath(path = midWaveEdge, brush = midWaveEdgeBrush, style = midStroke)

                            if (isDark) {
                                stardustParticles.forEach { p ->
                                    val px = width * p[0]
                                    val py = height * p[1]
                                    val pr = p[2] * density
                                    val pa = p[3]
                                    drawCircle(
                                        color = EtherealGoldLight.copy(alpha = pa),
                                        radius = pr,
                                        center = Offset(px, py)
                                    )
                                    drawCircle(
                                        color = RoyalGoldRadiance.copy(alpha = pa * 0.4f),
                                        radius = pr * 2.2f,
                                        center = Offset(px, py)
                                    )
                                }
                            }

                            drawRect(brush = vignetteBrush)
                        }
                    }
            )
        }
        if (useDarkStatusBarBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.45f),
                                Color.Black.copy(alpha = 0.15f)
                            )
                        )
                    )
            )
        }
        // Render the child components cleanly above the luxury background & status bar scrim
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

/**
 * Normalizes wallpaper screen identifiers so minor naming variants
 * (e.g., "Topic Sets" vs "Topic Sets Screen", "Mock Test Series" vs "Mock Tests")
 * reliably resolve the configured wallpaper for the active app.
 */
internal fun normalizeWallpaperScreenKey(rawName: String?): String {
    val clean = rawName.orEmpty().trim().lowercase()
        .replace("_", " ")
        .replace("-", " ")
        .replace(Regex("\\s+"), " ")
    return when (clean) {
        "home", "home screen" -> "home screen"
        "login", "login screen" -> "login screen"
        "otp", "otp screen", "otp verification", "otp verification screen" -> "otp screen"
        "syllabus", "syllabus explorer", "syllabus explorer screen", "unit topics", "unit topics screen" -> "syllabus explorer"
        "mock test", "mock tests", "mock test series", "available mock tests", "mock test screen" -> "mock test series"
        "current affairs", "current affairs screen" -> "current affairs"
        "saved questions", "saved questions screen", "bookmarks" -> "saved questions"
        "performance", "performance board", "performance screen", "analytics" -> "performance board"
        "topic sets", "topic sets screen", "practice sets", "set subtopics", "set subtopics screen" -> "topic sets"
        "practice", "practice arena", "practice arena screen", "practice screen", "quiz", "mcq arena" -> "practice arena"
        "notifications", "notifications screen" -> "notifications"
        "entire app", "all screens" -> "entire app"
        "global default", "default" -> "global default"
        else -> clean
    }
}

/**
 * Resolves the highest-priority active [com.example.model.AppWallpaperModel] for a screen and app.
 */
fun resolveActiveWallpaperForScreen(
    wallpapers: List<com.example.model.AppWallpaperModel>,
    rawAppId: String,
    screenName: String?
): com.example.model.AppWallpaperModel? {
    val normalizedAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(rawAppId)
    val enabledList = wallpapers.asSequence()
        .filter { it.isEnabled && it.url.isNotBlank() }
        .filter { wp ->
            wp.mappedAppIds.isEmpty() || wp.mappedAppIds.any { mapped ->
                val cleanMapped = com.example.util.TenantAuthManager.normalizeInternalAppId(mapped)
                cleanMapped.equals(normalizedAppId, ignoreCase = true) ||
                    mapped.equals(rawAppId, ignoreCase = true) ||
                    mapped.equals("ALL", ignoreCase = true)
            }
        }
        .sortedWith(
            compareBy<com.example.model.AppWallpaperModel> { it.order }
                .thenByDescending { it.updatedAt }
        )
        .toList()

    val targetKey = normalizeWallpaperScreenKey(screenName)
    val specific = if (targetKey.isNotBlank()) {
        enabledList.find { normalizeWallpaperScreenKey(it.screenName) == targetKey }
    } else null

    return specific
        ?: enabledList.find { normalizeWallpaperScreenKey(it.screenName) == "entire app" }
        ?: enabledList.find { normalizeWallpaperScreenKey(it.screenName) == "global default" }
}

