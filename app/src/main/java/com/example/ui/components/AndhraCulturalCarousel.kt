package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.Coil
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.model.CulturalCarouselItem
import kotlinx.coroutines.delay

@Composable
fun AndhraCulturalCarousel(
    items: List<CulturalCarouselItem>,
    modifier: Modifier = Modifier,
    height: Dp = 242.dp,
    compactMode: Boolean = false,
    autoScrollDelayMs: Long = 5000L,
    initialPageIndex: Int = 7,
    referenceStyle: Boolean = false,
    onItemClick: ((CulturalCarouselItem) -> Unit)? = null
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val safeSize = items.size
    val startIndex = remember(safeSize, initialPageIndex) {
        if (safeSize > initialPageIndex && initialPageIndex >= 0) initialPageIndex else (safeSize - 1).coerceAtLeast(0)
    }

    val loadedSlides = remember(items) {
        mutableStateMapOf<Int, Boolean>().apply {
            items.forEachIndexed { idx, _ -> put(idx, true) }
        }
    }

    LaunchedEffect(items) {
        val imageLoader = Coil.imageLoader(context)
        items.forEachIndexed { index, item ->
            if (item.imageUrl.isNotBlank()) {
                val resolvedModel = resolveCoilImageData(item.imageUrl) ?: item.imageUrl
                val request = ImageRequest.Builder(context)
                    .data(resolvedModel)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .allowRgb565(false)
                    .allowHardware(true)
                    .precision(Precision.EXACT)
                    .listener(
                        onSuccess = { _, _ -> loadedSlides[index] = true },
                        onError = { _, _ -> loadedSlides[index] = true }
                    )
                    .build()
                imageLoader.enqueue(request)
            } else {
                loadedSlides[index] = true
            }
        }
    }

    var requestedPage by remember(safeSize) { mutableIntStateOf(startIndex) }
    var currentVisiblePage by remember(safeSize) { mutableIntStateOf(startIndex) }
    var backdropPage by remember(safeSize) { mutableIntStateOf(startIndex) }
    var isUserDragging by remember { mutableStateOf(false) }

    LaunchedEffect(safeSize) {
        val maxIdx = (safeSize - 1).coerceAtLeast(0)
        if (currentVisiblePage > maxIdx) currentVisiblePage = maxIdx
        if (requestedPage > maxIdx) requestedPage = maxIdx
        if (backdropPage > maxIdx) backdropPage = maxIdx
    }

    val fadeAlpha = remember { Animatable(1f) }

    LaunchedEffect(requestedPage) {
        val target = requestedPage.coerceIn(0, (safeSize - 1).coerceAtLeast(0))
        if (target != currentVisiblePage) {
            backdropPage = currentVisiblePage
            currentVisiblePage = target
            fadeAlpha.snapTo(0f)
            fadeAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 380,
                    easing = FastOutSlowInEasing
                )
            )
            backdropPage = currentVisiblePage
        }
    }

    LaunchedEffect(isUserDragging, safeSize, currentVisiblePage) {
        if (!isUserDragging && safeSize > 1) {
            delay(autoScrollDelayMs.coerceAtLeast(6000L))
            requestedPage = (currentVisiblePage + 1) % safeSize
        }
    }

    val cardCornerRadius = when {
        referenceStyle -> 24.dp
        compactMode -> 18.dp
        else -> 22.dp
    }
    val goldBorderBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFF3B0),
                Color(0xFFD4AF37),
                Color(0xFFF59E0B),
                Color(0xFFFDE68A),
                Color(0xFFD4AF37)
            )
        )
    }

    if (referenceStyle) {
        var accumulatedDrag by remember { mutableFloatStateOf(0f) }

        Column(
            modifier = modifier
                .fillMaxWidth()
                .testTag("andhra_cultural_carousel"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(cardCornerRadius),
                        spotColor = Color(0xFF9A3412).copy(alpha = 0.24f),
                        ambientColor = Color(0xFF9A3412).copy(alpha = 0.14f)
                    )
                    .testTag("carousel_card_surface"),
                shape = RoundedCornerShape(cardCornerRadius),
                color = Color(0xFFFFF7ED),
                border = BorderStroke(width = 2.6.dp, color = Color.White)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(cardCornerRadius))
                        .background(Color(0xFFFDE6CC))
                        .pointerInput(safeSize) {
                            if (safeSize <= 1) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isUserDragging = true
                                    accumulatedDrag = 0f
                                },
                                onDragEnd = {
                                    if (accumulatedDrag < -40f) {
                                        requestedPage = (currentVisiblePage + 1) % safeSize
                                    } else if (accumulatedDrag > 40f) {
                                        requestedPage = if (currentVisiblePage > 0) currentVisiblePage - 1 else safeSize - 1
                                    }
                                    isUserDragging = false
                                    accumulatedDrag = 0f
                                },
                                onDragCancel = {
                                    isUserDragging = false
                                    accumulatedDrag = 0f
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    accumulatedDrag += dragAmount
                                }
                            )
                        }
                ) {
                    items.forEachIndexed { index, slideItem ->
                        val isTopVisible = index == currentVisiblePage
                        val isBackdrop = index == backdropPage && backdropPage != currentVisiblePage
                        val layerAlpha = when {
                            isTopVisible -> fadeAlpha.value
                            isBackdrop -> 1f
                            else -> 0f
                        }
                        val layerZIndex = when {
                            isTopVisible -> 2f
                            isBackdrop -> 1f
                            else -> 0f
                        }

                        val scale = remember(slideItem.id) { Animatable(1.0f) }
                        LaunchedEffect(isTopVisible, slideItem.id) {
                            if (isTopVisible) {
                                scale.snapTo(1.0f)
                                scale.animateTo(
                                    targetValue = 1.03f,
                                    animationSpec = tween(
                                        durationMillis = autoScrollDelayMs.toInt().coerceAtLeast(3000),
                                        easing = LinearEasing
                                    )
                                )
                            } else if (!isBackdrop) {
                                scale.snapTo(1.0f)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(layerZIndex)
                                .graphicsLayer { alpha = layerAlpha }
                                .clickable(enabled = isTopVisible && onItemClick != null) {
                                    onItemClick?.invoke(slideItem)
                                }
                        ) {
                            if (slideItem.imageUrl.isNotBlank()) {
                                AppFhdImage(
                                    imageUrl = slideItem.imageUrl,
                                    contentDescription = slideItem.title.ifBlank { "Learning Academy Student Slide" },
                                    contentScale = ContentScale.Crop,
                                    cacheBustKey = "carousel_ref_${slideItem.id}_${slideItem.imageUrl.hashCode()}_${slideItem.updatedAt}",
                                    title = slideItem.title,
                                    subtitle = slideItem.subtitle,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val s = scale.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .testTag("carousel_slide_image_$index")
                                )
                            } else {
                                AndhraArtisticGradientFallback()
                            }
                        }
                    }

                    if (safeSize > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .zIndex(4f)
                                .padding(start = 6.dp)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    requestedPage = if (currentVisiblePage > 0) currentVisiblePage - 1 else safeSize - 1
                                }
                                .testTag("carousel_prev_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.94f),
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.ChevronLeft,
                                        contentDescription = "Previous Slide",
                                        tint = Color(0xFF0A2B7E),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .zIndex(4f)
                                .padding(end = 6.dp)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    requestedPage = (currentVisiblePage + 1) % safeSize
                                }
                                .testTag("carousel_next_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.94f),
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = "Next Slide",
                                        tint = Color(0xFF0A2B7E),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (safeSize > 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("carousel_page_indicators")
                ) {
                    items.forEachIndexed { index, _ ->
                        val isSelected = currentVisiblePage == index
                        val dotSize by animateDpAsState(
                            targetValue = if (isSelected) 11.dp else 9.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "ref_carousel_dot_size"
                        )
                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) Color(0xFFEF6A1F) else Color.White.copy(alpha = 0.92f)
                                )
                                .clickable { requestedPage = index }
                                .testTag("carousel_indicator_$index")
                        )
                    }
                }
            }
        }
        return
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compactMode) 182.dp else height)
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(cardCornerRadius),
                spotColor = Color(0xFF3E1F0D).copy(alpha = 0.35f),
                ambientColor = Color(0xFF3E1F0D).copy(alpha = 0.25f)
            )
            .testTag("andhra_cultural_carousel"),
        shape = RoundedCornerShape(cardCornerRadius),
        color = Color(0xFFFCF7EB),
        border = BorderStroke(
            width = 2.2.dp,
            brush = goldBorderBrush
        )
    ) {
        var accumulatedDrag by remember { mutableFloatStateOf(0f) }
        val activeItem = items.getOrNull(currentVisiblePage) ?: items.first()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cardCornerRadius))
                .pointerInput(safeSize) {
                    if (safeSize <= 1) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isUserDragging = true
                            accumulatedDrag = 0f
                        },
                        onDragEnd = {
                            if (accumulatedDrag < -40f) {
                                requestedPage = (currentVisiblePage + 1) % safeSize
                            } else if (accumulatedDrag > 40f) {
                                requestedPage = if (currentVisiblePage > 0) currentVisiblePage - 1 else safeSize - 1
                            }
                            isUserDragging = false
                            accumulatedDrag = 0f
                        },
                        onDragCancel = {
                            isUserDragging = false
                            accumulatedDrag = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            accumulatedDrag += dragAmount
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF1E293B))
            ) {
                items.forEachIndexed { index, slideItem ->
                    val isTopVisible = index == currentVisiblePage
                    val isBackdrop = index == backdropPage && backdropPage != currentVisiblePage
                    val layerAlpha = when {
                        isTopVisible -> fadeAlpha.value
                        isBackdrop -> 1f
                        else -> 0f
                    }
                    val layerZIndex = when {
                        isTopVisible -> 2f
                        isBackdrop -> 1f
                        else -> 0f
                    }

                    val scale = remember(slideItem.id) { Animatable(1.0f) }
                    LaunchedEffect(isTopVisible, slideItem.id) {
                        if (isTopVisible) {
                            scale.snapTo(1.0f)
                            scale.animateTo(
                                targetValue = 1.035f,
                                animationSpec = tween(
                                    durationMillis = autoScrollDelayMs.toInt().coerceAtLeast(3000),
                                    easing = LinearEasing
                                )
                            )
                        } else if (!isBackdrop) {
                            scale.snapTo(1.0f)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(layerZIndex)
                            .graphicsLayer { alpha = layerAlpha }
                            .clickable(enabled = isTopVisible && onItemClick != null) {
                                onItemClick?.invoke(slideItem)
                            }
                    ) {
                        if (slideItem.imageUrl.isNotBlank()) {
                            AppFhdImage(
                                imageUrl = slideItem.imageUrl,
                                contentDescription = slideItem.title,
                                contentScale = ContentScale.Crop,
                                cacheBustKey = "carousel_${slideItem.id}_${slideItem.imageUrl.hashCode()}_${slideItem.updatedAt}",
                                title = slideItem.title,
                                subtitle = slideItem.subtitle,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(scale.value)
                            )
                        } else {
                            AndhraArtisticGradientFallback()
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .zIndex(3f)
                        .padding(
                            horizontal = if (compactMode) 10.dp else 12.dp,
                            vertical = if (compactMode) 7.dp else 9.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFFFFDF8).copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, Color(0xFFE6C687)),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (compactMode) 9.dp else 11.dp,
                                vertical = if (compactMode) 3.dp else 4.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF97316))
                            )
                            Text(
                                text = activeItem.badgeText.uppercase(),
                                fontSize = if (compactMode) 9.5.sp else 10.5.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                                letterSpacing = 0.3.sp
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFFFFDF8).copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, Color(0xFFE6C687)),
                        shadowElevation = 2.dp
                    ) {
                        Text(
                            text = "${currentVisiblePage + 1}/$safeSize",
                            fontSize = if (compactMode) 10.sp else 11.5.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.5.dp)
                        )
                    }
                }

                if (safeSize > 1) {
                    val navBtnSize = if (compactMode) 30.dp else 36.dp
                    val navIconSize = if (compactMode) 18.dp else 22.dp

                    Surface(
                        onClick = {
                            requestedPage = if (currentVisiblePage > 0) currentVisiblePage - 1 else safeSize - 1
                        },
                        shape = CircleShape,
                        color = Color(0xFFFFFDF8).copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, Color(0xFFE6C687)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .zIndex(4f)
                            .padding(start = 8.dp)
                            .size(navBtnSize)
                            .testTag("carousel_prev_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Previous Slide",
                                tint = Color(0xFF4A0E4E),
                                modifier = Modifier.size(navIconSize)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            requestedPage = (currentVisiblePage + 1) % safeSize
                        },
                        shape = CircleShape,
                        color = Color(0xFFFFFDF8).copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, Color(0xFFE6C687)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .zIndex(4f)
                            .padding(end = 8.dp)
                            .size(navBtnSize)
                            .testTag("carousel_next_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Next Slide",
                                tint = Color(0xFF4A0E4E),
                                modifier = Modifier.size(navIconSize)
                            )
                        }
                    }
                }
            }

            Surface(
                color = Color(0xFFFCF7EB),
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (compactMode) 11.dp else 14.dp,
                            vertical = if (compactMode) 7.dp else 9.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = activeItem.title,
                            fontSize = if (compactMode) 13.5.sp else 16.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (activeItem.subtitle.isNotBlank()) {
                            Text(
                                text = activeItem.subtitle,
                                fontSize = if (compactMode) 10.sp else 12.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF334155),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEachIndexed { index, _ ->
                            val isSelected = currentVisiblePage == index
                            val targetWidth = if (isSelected) (if (compactMode) 15.dp else 21.dp) else (if (compactMode) 5.5.dp else 7.dp)
                            val dotHeight = if (compactMode) 5.5.dp else 7.dp
                            val animatedWidth by animateDpAsState(
                                targetValue = targetWidth,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "pill_indicator_width"
                            )

                            Box(
                                modifier = Modifier
                                    .height(dotHeight)
                                    .width(animatedWidth)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) Color(0xFFF97316) else Color(0xFFD8C3A5)
                                    )
                                    .clickable {
                                        requestedPage = index
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AndhraArtisticGradientFallback() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF93C5FD),
                        Color(0xFFFDBA74),
                        Color(0xFF1E3A8A)
                    )
                )
            )
    )
}
