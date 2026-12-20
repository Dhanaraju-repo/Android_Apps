package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reusable press animation for dashboard rectangular cards and interactive boxes:
 * - Scales down to 0.975f when pressed
 * - Immediate 60ms press-down tween + Material ripple indication
 * - Restores smoothly on release in 100ms without bouncing
 */
fun Modifier.dashboardPressAnimation(
    targetScale: Float = 0.975f,
    durationMs: Int = 65,
    interactionSource: MutableInteractionSource? = null,
    target: com.example.model.AnimatableTarget = com.example.model.AnimatableTarget.SUBJECT_CARDS,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val spec = com.example.util.AnimationConfigManager.resolveSpec(target)
    if (!spec.enabled || spec.interactionType == com.example.model.CardInteractionAnimationType.NONE) {
        val src = interactionSource ?: remember { MutableInteractionSource() }
        return@composed if (onClick != null) {
            this.clickable(
                interactionSource = src,
                indication = ripple(),
                onClick = onClick
            )
        } else {
            this
        }
    }
    this.premiumCardInteraction(
        target = target,
        interactionSource = interactionSource,
        onClick = onClick
    )
}

/**
 * State helper holding animated scale and dynamic elevation for Surfaces/Cards.
 */
class CardPressAnimationState(
    val isPressed: Boolean,
    val scale: Float,
    val elevation: Dp,
    val interactionSource: MutableInteractionSource
)

@Composable
fun rememberCardPressAnimationState(
    targetScale: Float = 0.975f,
    defaultElevation: Dp = 2.dp,
    pressedElevation: Dp = 0.5.dp,
    durationMs: Int = 140
): CardPressAnimationState {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) targetScale else 1f,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        label = "cardPressScale"
    )

    val elevation by animateDpAsState(
        targetValue = if (isPressed) pressedElevation else defaultElevation,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        label = "cardPressElevation"
    )

    return remember(isPressed, scale, elevation, interactionSource) {
        CardPressAnimationState(
            isPressed = isPressed,
            scale = scale,
            elevation = elevation,
            interactionSource = interactionSource
        )
    }
}
