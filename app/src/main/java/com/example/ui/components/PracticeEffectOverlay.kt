package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.model.PracticeEffectType
import com.example.util.PracticeEffectController
import kotlinx.coroutines.flow.collectLatest

@Composable
fun PracticeEffectOverlay(
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f
) {
    var activeEffect by remember { mutableStateOf<PracticeEffectType?>(null) }
    val time = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        PracticeEffectController.effectTrigger.collectLatest { effect ->
            if (effect == PracticeEffectType.NONE) {
                activeEffect = null
            } else {
                activeEffect = effect
                time.snapTo(0f)
                time.animateTo(1f, tween(950, easing = LinearEasing))
                activeEffect = null
            }
        }
    }

    val effectToDraw = activeEffect
    if (effectToDraw != null && effectToDraw != PracticeEffectType.NONE) {
        Canvas(modifier = modifier.fillMaxSize()) {
            PracticeEffectRenderer.drawEffect(this, effectToDraw, time.value, intensity)
        }
    }
}

