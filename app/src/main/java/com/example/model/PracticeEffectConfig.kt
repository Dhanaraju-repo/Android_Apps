package com.example.model

data class PracticeEffectConfig(
    val effectType: PracticeEffectType,
    val durationMs: Long = 1000L,
    val intensity: Float = 1.0f
)
