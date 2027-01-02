package com.example.util

import com.example.model.PracticeEffectType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object PracticeEffectController {
    private val _effectTrigger = MutableSharedFlow<PracticeEffectType>(extraBufferCapacity = 1)
    val effectTrigger: SharedFlow<PracticeEffectType> = _effectTrigger.asSharedFlow()

    fun triggerEffect(effectType: PracticeEffectType) {
        if (effectType != PracticeEffectType.NONE) {
            _effectTrigger.tryEmit(effectType)
        }
    }
}
