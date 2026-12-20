package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.model.LoginHeaderConfigModel
import com.example.repository.CulturalCarouselRepository
import kotlin.math.cos
import kotlin.math.sin

internal const val LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS = 5_000L

internal fun loginScreenCarouselHeight(maxWidth: Dp, viewportHeight: Dp): Dp = when {
    maxWidth >= 900.dp -> 300.dp
    maxWidth >= 600.dp -> 284.dp
    viewportHeight < 700.dp -> 212.dp
    else -> 246.dp
}

internal fun loginScreenMaxContentWidth(maxWidth: Dp): Dp = when {
    maxWidth >= 900.dp -> 540.dp
    maxWidth >= 600.dp -> 500.dp
    else -> 460.dp
}

internal fun loginScreenHorizontalPadding(maxWidth: Dp): Dp = when {
    maxWidth >= 900.dp -> 32.dp
    maxWidth >= 600.dp -> 24.dp
    else -> 16.dp
}

internal fun loginScreenCarouselWidth(maxWidth: Dp): Dp =
    (maxWidth - loginScreenHorizontalPadding(maxWidth) * 2)
        .coerceAtLeast(0.dp)
        .coerceAtMost(loginScreenMaxContentWidth(maxWidth))

/**
 * Top right-aligned slogan: "Knowledge is the Path to Success"
 * with white bold italic serif typography and thin gold underline.
 */
@Composable
fun AppscTopSlogan(
    modifier: Modifier = Modifier
) {
    AppscTopSlogan(config = LoginHeaderConfigModel(), modifier = modifier)
}

private val OFFICIAL_WORD_REGEX = Regex("\\bofficial\\b", RegexOption.IGNORE_CASE)

private fun sanitizeLoginDisplayText(raw: String): String =
    raw.replace(OFFICIAL_WORD_REGEX, "")
        .replace(Regex("\\s{2,}"), " ")
        .replace(Regex("\\s+([•|,-])"), " $1")
        .trim()

@Composable
fun AppscTopSlogan(
    config: LoginHeaderConfigModel,
    modifier: Modifier = Modifier
) {
    if (!config.showSlogan) return
    val sanitizedSlogan = sanitizeLoginDisplayText(config.sloganText)
        .ifBlank { "Knowledge is the Path to Success" }
    val resolvedFontFamily = remember(config.fontFamily, config.useCustomStyling) {
        if (config.useCustomStyling) getTopBarFontFamilyByName(config.fontFamily) else FontFamily.Serif
    }
    val resolvedWeight = remember(config.sloganFontWeight, config.useCustomStyling) {
        if (config.useCustomStyling) getTopBarFontWeightByName(config.sloganFontWeight) else FontWeight.Bold
    }
    val resolvedBg = if (config.sloganBgColorHex.isNotBlank()) {
        parseHexColor(config.sloganBgColorHex, Color.Transparent)
    } else Color.Transparent

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = when (config.sloganAlignment.uppercase()) {
            "START", "LEFT" -> Alignment.Start
            "CENTER" -> Alignment.CenterHorizontally
            else -> Alignment.End
        }
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(resolvedBg)
                .padding(horizontal = if (resolvedBg != Color.Transparent) 10.dp else 0.dp, vertical = if (resolvedBg != Color.Transparent) 3.dp else 0.dp)
        ) {
            Text(
                text = sanitizedSlogan,
                style = TextStyle(
                    color = parseHexColor(config.sloganColorHex, Color.White),
                    fontSize = if (config.useCustomStyling) config.sloganFontSizeSp.coerceIn(11, 24).sp else 18.5.sp,
                    fontFamily = resolvedFontFamily,
                    fontWeight = resolvedWeight,
                    fontStyle = if (config.isSloganItalic) FontStyle.Italic else FontStyle.Normal,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.25f),
                        offset = Offset(1f, 1f),
                        blurRadius = 2f
                    )
                ),
                textAlign = when (config.sloganAlignment.uppercase()) {
                    "START", "LEFT" -> TextAlign.Start
                    "CENTER" -> TextAlign.Center
                    else -> TextAlign.End
                }
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(260.dp)
                .height(1.8.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFFF3B0).copy(alpha = 0.1f),
                            Color(0xFFFDE047),
                            Color(0xFFFFFBEB),
                            Color(0xFFF59E0B)
                        )
                    )
                )
        )
    }
}

/**
 * Wide horizontal Header Card for the Login Screen:
 * Supports both default luxury ivory/maroon styling and full Admin Header & Navigation Studio customization.
 */
@Composable
fun AppscGroup2HeaderCard(
    modifier: Modifier = Modifier
) {
    AppscGroup2HeaderCard(config = LoginHeaderConfigModel(), modifier = modifier)
}

@Composable
fun AppscGroup2HeaderCard(
    config: LoginHeaderConfigModel,
    modifier: Modifier = Modifier
) {
    val isCustom = config.useCustomStyling
    val outerGoldBrush = remember {
        Brush.linearGradient(
            listOf(
                Color(0xFFFFF3B0),
                Color(0xFFFDE047),
                Color(0xFFD4AF37),
                Color(0xFFFFF3B0)
            )
        )
    }
    val resolvedOuterCorner = if (isCustom) config.cardCornerRadiusDp.coerceIn(8, 34).dp else 24.dp
    val resolvedInnerCorner = (resolvedOuterCorner - 4.dp).coerceAtLeast(6.dp)
    val resolvedOuterBg = if (isCustom) parseHexColor(config.cardBgColorHex, Color(0xFF4A0E38)) else Color(0xFF4A0E38)
    val resolvedBorderColor = parseHexColor(config.cardBorderColorHex, Color(0xFFD4AF37))
    val resolvedBorderWidth = if (isCustom) config.cardBorderThicknessDp.coerceIn(0, 4).dp else 1.8.dp
    val resolvedInnerBg = if (isCustom) parseHexColor(config.headerInnerBgColorHex, Color(0xFFFCF3E2)) else Color(0xFFFCF3E2)
    val resolvedTitleColor = if (isCustom) parseHexColor(config.headerTitleColorHex, Color(0xFF520935)) else Color(0xFF520935)
    val resolvedSubtitleColor = if (isCustom) parseHexColor(config.headerSubtitleColorHex, Color(0xFF520935)) else Color(0xFF520935)
    val resolvedDescColor = if (isCustom) parseHexColor(config.descriptionColorHex, Color(0xFF475569)) else Color(0xFF475569)
    val resolvedFontFamily = remember(config.fontFamily, isCustom) {
        if (isCustom) getTopBarFontFamilyByName(config.fontFamily) else FontFamily.Serif
    }
    val resolvedTitleWeight = remember(config.titleFontWeight, isCustom) {
        if (isCustom) getTopBarFontWeightByName(config.titleFontWeight) else FontWeight.ExtraBold
    }
    val resolvedSubtitleWeight = remember(config.subtitleFontWeight, isCustom) {
        if (isCustom) getTopBarFontWeightByName(config.subtitleFontWeight) else FontWeight.ExtraBold
    }
    val colAlignment = when (config.contentAlignment.uppercase()) {
        "LEFT", "START" -> Alignment.Start
        "RIGHT", "END" -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val textAlign = when (config.contentAlignment.uppercase()) {
        "LEFT", "START" -> TextAlign.Start
        "RIGHT", "END" -> TextAlign.End
        else -> TextAlign.Center
    }
    val textHighlightBg = if (isCustom && config.textHighlightBgColorHex.isNotBlank() && config.textHighlightOpacity > 0f) {
        parseHexColor(config.textHighlightBgColorHex, Color.Transparent)
            .copy(alpha = config.textHighlightOpacity.coerceIn(0f, 1f))
    } else Color.Transparent

    // Outer Frame
    Surface(
        shape = RoundedCornerShape(resolvedOuterCorner),
        color = resolvedOuterBg,
        border = if (resolvedBorderWidth > 0.dp) {
            if (isCustom) BorderStroke(resolvedBorderWidth, resolvedBorderColor)
            else BorderStroke(1.8.dp, outerGoldBrush)
        } else null,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Surface(
            shape = RoundedCornerShape(resolvedInnerCorner),
            color = resolvedInnerBg,
            border = BorderStroke(1.dp, resolvedBorderColor.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.5.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(resolvedInnerBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.isLogoEnabled) {
                    val logoSize = if (isCustom) config.logoSizeDp.coerceIn(48, 88).dp else 72.dp
                    if (config.logoImageUrl.isNotBlank()) {
                        AppFhdImage(
                            imageUrl = config.logoImageUrl,
                            contentDescription = "App Logo",
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                            preserveAspectRatio = true,
                            cacheBustKey = "login_logo_${config.logoImageUrl.hashCode()}",
                            modifier = Modifier
                                .size(logoSize)
                                .clip(RoundedCornerShape(14.dp))
                                .background(parseHexColor(config.logoBgColorHex, Color.White))
                        )
                    } else {
                        AcademicBooksCapDiplomaIllustration(
                            modifier = Modifier.size(logoSize)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .width(1.2.dp)
                            .height(48.dp)
                            .background(resolvedTitleColor.copy(alpha = 0.45f))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }

                val activeApp = com.example.data.SampleData.getActiveApp()
                val resolvedCardTitle = sanitizeLoginDisplayText(
                    config.cardTitle.ifBlank {
                        activeApp.name.ifBlank { "Exam Prep Portal" }
                    }
                ).ifBlank { "Exam Prep Portal" }
                val resolvedCardSubtitle = sanitizeLoginDisplayText(
                    config.cardSubtitle.ifBlank {
                        "${activeApp.medium.ifBlank { "English" }} • Preparation Portal"
                    }
                ).ifBlank { "Preparation Portal" }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(textHighlightBg)
                        .padding(
                            horizontal = if (textHighlightBg != Color.Transparent) 8.dp else 0.dp,
                            vertical = if (textHighlightBg != Color.Transparent) 4.dp else 0.dp
                        )
                        .padding(end = if (config.isLogoEnabled) 4.dp else 0.dp),
                    horizontalAlignment = colAlignment,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = resolvedCardTitle,
                        color = resolvedTitleColor,
                        fontSize = if (isCustom) config.titleFontSizeSp.coerceIn(14, 28).sp else 21.sp,
                        fontFamily = resolvedFontFamily,
                        fontWeight = resolvedTitleWeight,
                        fontStyle = if (isCustom && config.isTitleItalic) FontStyle.Italic else FontStyle.Normal,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    GoldOrnamentalFlourishDivider(
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .height(10.dp)
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = resolvedCardSubtitle,
                        color = resolvedSubtitleColor,
                        fontSize = if (isCustom) config.subtitleFontSizeSp.coerceIn(10, 18).sp else 13.5.sp,
                        fontFamily = resolvedFontFamily,
                        fontWeight = resolvedSubtitleWeight,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (config.showDescription && config.cardDescription.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = config.cardDescription,
                            color = resolvedDescColor,
                            fontSize = config.descriptionFontSizeSp.coerceIn(10, 15).sp,
                            fontFamily = resolvedFontFamily,
                            textAlign = textAlign,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Golden Ornamental Flourish Divider between "APPSC Group-2" and "Executive & Non Executive"
 */
@Composable
fun GoldOrnamentalFlourishDivider(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h * 0.5f
        val goldMain = Color(0xFFD97706)
        val goldLight = Color(0xFFF59E0B)

        // Left tapering line
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, goldLight, goldMain),
                startX = 0f,
                endX = w * 0.42f
            ),
            start = Offset(0f, cy),
            end = Offset(w * 0.42f, cy),
            strokeWidth = 2f
        )

        // Right tapering line
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(goldMain, goldLight, Color.Transparent),
                startX = w * 0.58f,
                endX = w
            ),
            start = Offset(w * 0.58f, cy),
            end = Offset(w, cy),
            strokeWidth = 2f
        )

        // Center diamond & scrollwork motif
        val cx = w * 0.5f
        val diamond = Path().apply {
            moveTo(cx, cy - h * 0.42f)
            lineTo(cx + 5.5f, cy)
            lineTo(cx, cy + h * 0.42f)
            lineTo(cx - 5.5f, cy)
            close()
        }
        drawPath(diamond, color = goldMain)

        // Flanking small gold petals/curls
        drawCircle(color = goldMain, radius = 2.6f, center = Offset(cx - 10f, cy - 2f))
        drawCircle(color = goldMain, radius = 2.6f, center = Offset(cx - 10f, cy + 2f))
        drawCircle(color = goldMain, radius = 2.6f, center = Offset(cx + 10f, cy - 2f))
        drawCircle(color = goldMain, radius = 2.6f, center = Offset(cx + 10f, cy + 2f))
        drawCircle(color = goldLight, radius = 2f, center = Offset(cx - 16f, cy))
        drawCircle(color = goldLight, radius = 2f, center = Offset(cx + 16f, cy))
    }
}

/**
 * High-Detail Education Illustration matching the uploaded reference image:
 * - Left & right golden laurel wreath branches framing the illustration
 * - Dark navy/slate Graduation Cap (Mortarboard) at the top with golden tassel
 * - Middle Blue hardcover book with cream pages & gold spine accents
 * - Lower Red hardcover book with cream pages & gold spine accents
 * - Bottom rolled cream Diploma scroll tied with a crimson red ribbon
 */
@Composable
fun AcademicBooksCapDiplomaIllustration(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // 1. Left & Right Golden Laurel Wreath Framing the Books
        drawLaurelBranch(
            centerX = w * 0.46f,
            centerY = h * 0.52f,
            radiusX = w * 0.40f,
            radiusY = h * 0.36f,
            isLeft = true
        )
        drawLaurelBranch(
            centerX = w * 0.54f,
            centerY = h * 0.52f,
            radiusX = w * 0.40f,
            radiusY = h * 0.36f,
            isLeft = false
        )

        // 2. LOWER RED BOOK (Stacked below blue book)
        val redBookCover = Path().apply {
            moveTo(w * 0.16f, h * 0.64f)
            lineTo(w * 0.52f, h * 0.72f)
            lineTo(w * 0.84f, h * 0.63f)
            lineTo(w * 0.84f, h * 0.73f)
            lineTo(w * 0.52f, h * 0.82f)
            lineTo(w * 0.16f, h * 0.74f)
            close()
        }
        drawPath(
            path = redBookCover,
            brush = Brush.linearGradient(
                listOf(Color(0xFFDC2626), Color(0xFF991B1B)),
                start = Offset(w * 0.16f, h * 0.64f),
                end = Offset(w * 0.84f, h * 0.80f)
            )
        )
        // Red book cream pages block on right side
        val redBookPages = Path().apply {
            moveTo(w * 0.52f, h * 0.72f)
            lineTo(w * 0.82f, h * 0.64f)
            lineTo(w * 0.82f, h * 0.71f)
            lineTo(w * 0.52f, h * 0.79f)
            close()
        }
        drawPath(
            path = redBookPages,
            brush = Brush.verticalGradient(listOf(Color(0xFFFFFBEB), Color(0xFFFDE68A)))
        )
        // Gold spine ridges on red book
        drawLine(
            color = Color(0xFFFBBF24),
            start = Offset(w * 0.24f, h * 0.66f),
            end = Offset(w * 0.24f, h * 0.75f),
            strokeWidth = 2f
        )
        drawLine(
            color = Color(0xFFFBBF24),
            start = Offset(w * 0.36f, h * 0.69f),
            end = Offset(w * 0.36f, h * 0.78f),
            strokeWidth = 2f
        )

        // 3. MIDDLE BLUE BOOK (Stacked above red book)
        val blueBookTop = Path().apply {
            moveTo(w * 0.18f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.42f)
            lineTo(w * 0.82f, h * 0.49f)
            lineTo(w * 0.50f, h * 0.58f)
            close()
        }
        drawPath(
            path = blueBookTop,
            brush = Brush.linearGradient(
                listOf(Color(0xFF2563EB), Color(0xFF1D4ED8))
            )
        )
        val blueBookSpine = Path().apply {
            moveTo(w * 0.18f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.58f)
            lineTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.18f, h * 0.60f)
            close()
        }
        drawPath(
            path = blueBookSpine,
            brush = Brush.verticalGradient(
                listOf(Color(0xFF1D4ED8), Color(0xFF1E3A8A))
            )
        )
        // Cream pages of blue book
        val blueBookPages = Path().apply {
            moveTo(w * 0.50f, h * 0.58f)
            lineTo(w * 0.80f, h * 0.50f)
            lineTo(w * 0.80f, h * 0.59f)
            lineTo(w * 0.50f, h * 0.67f)
            close()
        }
        drawPath(
            path = blueBookPages,
            brush = Brush.verticalGradient(listOf(Color(0xFFFFFDF6), Color(0xFFFDE68A)))
        )
        // Gold trim on blue book
        drawLine(
            color = Color(0xFFFBBF24),
            start = Offset(w * 0.26f, h * 0.52f),
            end = Offset(w * 0.26f, h * 0.62f),
            strokeWidth = 2f
        )

        // 4. TOP GRADUATION CAP (MORTARBOARD)
        // Skull cap base sitting on the blue book
        val capSkull = Path().apply {
            moveTo(w * 0.30f, h * 0.30f)
            lineTo(w * 0.70f, h * 0.30f)
            lineTo(w * 0.68f, h * 0.44f)
            quadraticBezierTo(w * 0.50f, h * 0.51f, w * 0.32f, h * 0.44f)
            close()
        }
        drawPath(
            path = capSkull,
            brush = Brush.verticalGradient(
                listOf(Color(0xFF334155), Color(0xFF0F172A))
            )
        )
        // Gold band along bottom rim of skull cap
        val capGoldRim = Path().apply {
            moveTo(w * 0.32f, h * 0.42f)
            quadraticBezierTo(w * 0.50f, h * 0.49f, w * 0.68f, h * 0.42f)
        }
        drawPath(
            path = capGoldRim,
            color = Color(0xFFF59E0B),
            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
        )

        // Mortarboard Diamond Top
        val capDiamond = Path().apply {
            moveTo(w * 0.14f, h * 0.24f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.86f, h * 0.24f)
            lineTo(w * 0.50f, h * 0.38f)
            close()
        }
        drawPath(
            path = capDiamond,
            brush = Brush.linearGradient(
                listOf(Color(0xFF475569), Color(0xFF1E293B), Color(0xFF0F172A)),
                start = Offset(w * 0.14f, h * 0.12f),
                end = Offset(w * 0.86f, h * 0.36f)
            )
        )
        // Subtle highlight edge on Mortarboard
        drawPath(
            path = capDiamond,
            color = Color(0xFF94A3B8).copy(alpha = 0.45f),
            style = Stroke(width = 1.2f)
        )

        // Center Gold Button & Hanging Gold Tassel on Left-Front
        drawCircle(
            color = Color(0xFFFBBF24),
            radius = w * 0.032f,
            center = Offset(w * 0.50f, h * 0.24f)
        )
        val tasselPath = Path().apply {
            moveTo(w * 0.50f, h * 0.24f)
            lineTo(w * 0.72f, h * 0.31f)
            lineTo(w * 0.73f, h * 0.45f)
        }
        drawPath(
            path = tasselPath,
            color = Color(0xFFF59E0B),
            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
        )
        drawOval(
            color = Color(0xFFFBBF24),
            topLeft = Offset(w * 0.705f, h * 0.43f),
            size = Size(w * 0.05f, h * 0.07f)
        )

        // 5. BOTTOM ROLLED DIPLOMA SCROLL IN FRONT
        val scrollPath = Path().apply {
            moveTo(w * 0.22f, h * 0.81f)
            lineTo(w * 0.78f, h * 0.73f)
            lineTo(w * 0.81f, h * 0.84f)
            lineTo(w * 0.25f, h * 0.92f)
            close()
        }
        drawPath(
            path = scrollPath,
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFFFDF5), Color(0xFFFDE68A), Color(0xFFD97706))
            )
        )
        drawPath(
            path = scrollPath,
            color = Color(0xFFB45309).copy(alpha = 0.55f),
            style = Stroke(width = 1.2f)
        )
        // Left rolled spiral end of the diploma
        drawOval(
            color = Color(0xFFFEF3C7),
            topLeft = Offset(w * 0.18f, h * 0.80f),
            size = Size(w * 0.10f, h * 0.12f)
        )
        drawOval(
            color = Color(0xFF92400E),
            topLeft = Offset(w * 0.21f, h * 0.83f),
            size = Size(w * 0.045f, h * 0.06f)
        )

        // Red Ribbon tied around center of Diploma
        val ribbonBand = Path().apply {
            moveTo(w * 0.48f, h * 0.77f)
            lineTo(w * 0.55f, h * 0.76f)
            lineTo(w * 0.57f, h * 0.88f)
            lineTo(w * 0.50f, h * 0.89f)
            close()
        }
        drawPath(ribbonBand, color = Color(0xFFDC2626))
        // Hanging red ribbon tails
        val ribbonTail = Path().apply {
            moveTo(w * 0.52f, h * 0.87f)
            lineTo(w * 0.48f, h * 0.95f)
            lineTo(w * 0.54f, h * 0.93f)
            lineTo(w * 0.58f, h * 0.96f)
            lineTo(w * 0.56f, h * 0.87f)
            close()
        }
        drawPath(ribbonTail, color = Color(0xFFB91C1C))
    }
}

@Composable
fun GoldenAcademicEmblem(modifier: Modifier = Modifier) {
    AcademicBooksCapDiplomaIllustration(modifier = modifier)
}

private fun DrawScope.drawLaurelBranch(
    centerX: Float,
    centerY: Float,
    radiusX: Float,
    radiusY: Float,
    isLeft: Boolean
) {
    val goldColor = Color(0xFFFBBF24)
    val darkGold = Color(0xFFD97706)
    val startAngle = if (isLeft) 115f else -65f
    val sweepAngle = 130f

    // Curved stem
    drawArc(
        color = darkGold,
        startAngle = startAngle,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = Offset(centerX - radiusX, centerY - radiusY),
        size = Size(radiusX * 2f, radiusY * 2f),
        style = Stroke(width = 1.6f, cap = StrokeCap.Round)
    )

    // Leaves along the arc
    val leafSteps = 6
    for (i in 0 until leafSteps) {
        val frac = i.toFloat() / (leafSteps - 1).toFloat()
        val angleDeg = if (isLeft) (235f - frac * 110f) else (-55f + frac * 110f)
        val rad = Math.toRadians(angleDeg.toDouble())
        val lx = centerX + (radiusX * cos(rad)).toFloat()
        val ly = centerY + (radiusY * sin(rad)).toFloat()
        val leafTilt = if (isLeft) (-35f + frac * 70f) else (35f - frac * 70f)
        rotate(degrees = leafTilt, pivot = Offset(lx, ly)) {
            drawOval(
                brush = Brush.verticalGradient(listOf(goldColor, darkGold)),
                topLeft = Offset(lx - 3.2f, ly - 5.5f),
                size = Size(6.4f, 11f)
            )
        }
    }
}

/**
 * Crisp Vector-Accurate Multi-Color Google "G" Logo
 */
@Composable
fun GoogleMultiColorLogo(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        // Red Top Arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -145f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Yellow Left Arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 145f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Green Bottom Arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue Bottom-Right Arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -12f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue Horizontal Bar
        drawRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(size.width * 0.50f, size.height * 0.41f),
            size = Size(size.width * 0.46f, strokeWidth * 0.92f)
        )
    }
}

@Composable
fun GoogleAuthenticLogo(modifier: Modifier = Modifier) {
    GoogleMultiColorLogo(modifier = modifier)
}

/**
 * Gold Sparkle Icon for the CANDIDATE LOGIN badge
 */
@Composable
fun GoldSparkleClusterIcon(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        fun drawFourPointStar(cx: Float, cy: Float, r: Float, color: Color) {
            val star = Path().apply {
                moveTo(cx, cy - r)
                quadraticBezierTo(cx, cy, cx + r, cy)
                quadraticBezierTo(cx, cy, cx, cy + r)
                quadraticBezierTo(cx, cy, cx - r, cy)
                quadraticBezierTo(cx, cy, cx, cy - r)
                close()
            }
            drawPath(star, color = color)
        }

        drawFourPointStar(w * 0.42f, h * 0.52f, w * 0.42f, Color(0xFFEAB308))
        drawFourPointStar(w * 0.78f, h * 0.26f, w * 0.22f, Color(0xFFF59E0B))
        drawFourPointStar(w * 0.78f, h * 0.78f, w * 0.18f, Color(0xFFFACC15))
    }
}

/**
 * Gold Shield Icon with checkmark for "Secure & Reliable" in the Feature Information Strip
 */
@Composable
fun GoldShieldBadgeIcon(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.06f)
            lineTo(w * 0.88f, h * 0.22f)
            lineTo(w * 0.88f, h * 0.52f)
            cubicTo(w * 0.88f, h * 0.76f, w * 0.68f, h * 0.90f, w * 0.50f, h * 0.96f)
            cubicTo(w * 0.32f, h * 0.90f, w * 0.12f, h * 0.76f, w * 0.12f, h * 0.52f)
            lineTo(w * 0.12f, h * 0.22f)
            close()
        }
        drawPath(
            path = shield,
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFBBF24), Color(0xFFF59E0B), Color(0xFFD97706))
            )
        )
        // Checkmark inside shield
        val check = Path().apply {
            moveTo(w * 0.34f, h * 0.52f)
            lineTo(w * 0.46f, h * 0.64f)
            lineTo(w * 0.68f, h * 0.38f)
        }
        drawPath(
            path = check,
            color = Color.White,
            style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Bottom Footer Motto Card matching the reference image:
 * - Wide cream rounded container
 * - Thin gold border
 * - Gold decorative laurel symbols on left & right
 * - Exact text: “Better Governance • A Brighter Tomorrow • Excellence in Education”
 */
@Composable
fun AppscFooterMottoBar(
    modifier: Modifier = Modifier
) {
    val goldBorderBrush = remember {
        Brush.linearGradient(
            listOf(
                Color(0xFFFFF3B0),
                Color(0xFFD4AF37),
                Color(0xFFF59E0B),
                Color(0xFFFDE68A),
                Color(0xFFD4AF37)
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xFFFCF7EB),
        border = BorderStroke(1.8.dp, goldBorderBrush),
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left Gold Laurel Symbol
            Canvas(modifier = Modifier.size(width = 16.dp, height = 24.dp)) {
                drawLaurelBranch(
                    centerX = size.width * 0.65f,
                    centerY = size.height * 0.50f,
                    radiusX = size.width * 0.45f,
                    radiusY = size.height * 0.42f,
                    isLeft = true
                )
            }

            Text(
                text = "“Better Governance • A Brighter Tomorrow • Excellence in Education”",
                color = Color(0xFF1E1B18),
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )

            // Right Gold Laurel Symbol
            Canvas(modifier = Modifier.size(width = 16.dp, height = 24.dp)) {
                drawLaurelBranch(
                    centerX = size.width * 0.35f,
                    centerY = size.height * 0.50f,
                    radiusX = size.width * 0.45f,
                    radiusY = size.height * 0.42f,
                    isLeft = false
                )
            }
        }
    }
}

/**
 * Shared Heritage Carousel section displayed consistently on Login / Sign In,
 * Create Account / Sign Up, Forgot Password, and all authentication screens.
 */
@Composable
fun AuthHeritageCarouselSection(
    appId: String,
    modifier: Modifier = Modifier,
    carouselHeight: Dp = 216.dp,
    compactMode: Boolean = false,
    initialPageIndex: Int = 7,
    referenceStyle: Boolean = false,
    autoScrollDelayMs: Long = LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS
) {
    val context = LocalContext.current
    val culturalRepo = remember(appId) { CulturalCarouselRepository.getInstance(context, appId) }
    DisposableEffect(culturalRepo) {
        culturalRepo.acquire()
        onDispose { culturalRepo.release() }
    }
    val culturalItems by culturalRepo.enabledItems.collectAsState()
    val carouselCdnConfig by com.example.util.CdnConfigManager.configState

    val displayItems = remember(culturalItems) {
        culturalItems.filter { it.isAdminApprovedForDisplay() }
    }

    LaunchedEffect(displayItems, carouselCdnConfig.effectiveBaseUrl) {
        val imageLoader = Coil.imageLoader(context)
        displayItems.take(3).forEach { item ->
            val resolvedUrl = com.example.util.CdnConfigManager.resolveImageUrl(item.imageUrl) ?: item.imageUrl
            val cacheKey = "${item.id}_${item.imageUrl.hashCode()}_${item.updatedAt}"
            val request = ImageRequest.Builder(context)
                .data(resolvedUrl)
                .memoryCacheKey(cacheKey)
                .diskCacheKey(cacheKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .allowHardware(true)
                .build()
            imageLoader.enqueue(request)
        }
    }

    if (displayItems.isEmpty()) return

    AndhraCulturalCarousel(
        items = displayItems,
        modifier = modifier,
        height = carouselHeight,
        compactMode = compactMode,
        initialPageIndex = initialPageIndex,
        referenceStyle = referenceStyle,
        autoScrollDelayMs = autoScrollDelayMs
    )
}

