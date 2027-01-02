package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PremiumBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 40,
    iconSize: Int = 20,
    backgroundColor: Color = Color.White,
    iconColor: Color = Color(0xFF0F172A)
) {
    Surface(
        shape = CircleShape,
        color = backgroundColor,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
            .size(size.dp)
            .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                onClick()
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = iconColor,
                modifier = Modifier.size(iconSize.dp)
            )
        }
    }
}

@Composable
fun PremiumHomeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 40,
    iconSize: Int = 20,
    backgroundColor: Color = Color.White,
    iconColor: Color = Color(0xFF2563EB)
) {
    Surface(
        shape = CircleShape,
        color = backgroundColor,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, Color(0xFFDBEAFE)),
        modifier = modifier
            .size(size.dp)
            .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                onClick()
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Home,
                contentDescription = "Home",
                tint = iconColor,
                modifier = Modifier.size(iconSize.dp)
            )
        }
    }
}

@Composable
fun BackAndHomeTopActions(
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    size: Int = 38,
    iconSize: Int = 19,
    backBgColor: Color = Color.White,
    backIconColor: Color = Color(0xFF0F172A),
    homeBgColor: Color = Color.White,
    homeIconColor: Color = Color(0xFF2563EB)
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PremiumBackButton(
            onClick = onBack,
            size = size,
            iconSize = iconSize,
            backgroundColor = backBgColor,
            iconColor = backIconColor
        )
        if (onNavigateToHome != null) {
            PremiumHomeButton(
                onClick = onNavigateToHome,
                size = size,
                iconSize = iconSize,
                backgroundColor = homeBgColor,
                iconColor = homeIconColor
            )
        }
    }
}

/**
 * Standardized top-left adjacent Home & Back navigation cluster shared by
 * Leaderboard and Performance screens so both actions stay in the exact same
 * top-left corner with consistent spacing, contrast, and touch targets.
 */
@Composable
fun UnifiedTopLeftNavButtons(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    modifier: Modifier = Modifier,
    backBgColor: Color = Color(0xFFFCE4EC),
    backBorderColor: Color = Color(0xFFF4B4C9),
    backTintColor: Color = Color(0xFF9D174D),
    homeBgColor: Color = Color(0xFFEDE8FC),
    homeBorderColor: Color = Color(0xFFCBBBF7),
    homeTintColor: Color = Color(0xFF5B21B6)
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            onClick = onBack,
            shape = RoundedCornerShape(12.dp),
            color = backBgColor,
            border = BorderStroke(1.dp, backBorderColor),
            shadowElevation = 1.dp,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .testTag("top_nav_back_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = backTintColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Surface(
            onClick = onNavigateToHome,
            shape = RoundedCornerShape(12.dp),
            color = homeBgColor,
            border = BorderStroke(1.dp, homeBorderColor),
            shadowElevation = 1.dp,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .testTag("top_nav_home_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "Home",
                    tint = homeTintColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun UnifiedLuxuryScreenTopBar(
    title: String,
    subtitle: String,
    emblemIcon: ImageVector,
    emblemBgColor: Color,
    emblemBorderColor: Color,
    emblemTintColor: Color,
    titleColor: Color,
    subtitleColor: Color,
    topBarBgColor: Color,
    topBarBorderColor: Color,
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    modifier: Modifier = Modifier,
    headerTheme: PremiumHeaderTheme? = null,
    trailingContent: @Composable () -> Unit = {}
) {
    val resolvedTheme = headerTheme ?: PremiumHeaderTheme(
        startColor = topBarBgColor,
        midColor = topBarBgColor,
        endColor = emblemBgColor,
        borderColor = topBarBorderColor,
        inkColor = titleColor,
        subtitleColor = subtitleColor,
        accentColor = emblemTintColor,
        buttonBgColor = emblemBgColor,
        buttonBorderColor = emblemBorderColor,
        emblemBgColor = emblemBgColor,
        emblemBorderColor = emblemBorderColor
    )

    PremiumPastelHeaderSurface(
        theme = resolvedTheme,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnifiedTopLeftNavButtons(
                onBack = onBack,
                onNavigateToHome = onNavigateToHome,
                backBgColor = resolvedTheme.buttonBgColor,
                backBorderColor = resolvedTheme.buttonBorderColor,
                backTintColor = resolvedTheme.inkColor,
                homeBgColor = resolvedTheme.buttonBgColor,
                homeBorderColor = resolvedTheme.buttonBorderColor,
                homeTintColor = resolvedTheme.accentColor
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = resolvedTheme.emblemBgColor,
                border = BorderStroke(1.dp, resolvedTheme.emblemBorderColor),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = emblemIcon,
                        contentDescription = null,
                        tint = resolvedTheme.accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = resolvedTheme.inkColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = resolvedTheme.subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            trailingContent()
        }
    }
}
