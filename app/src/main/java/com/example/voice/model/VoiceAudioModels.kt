package com.example.voice.model

enum class VoiceEqualizerPreset(val title: String) {
    NATURAL_VOICE("Natural Voice"),
    CLEAR_SPEECH("Clear Speech"),
    INDIAN_VOICE_OPTIMIZER("Indian Voice Optimizer"),
    DEEP_VOICE("Deep Voice"),
    BRIGHT_VOICE("Bright Voice"),
    SOFT_LISTENING("Soft Listening"),
    PODCAST_STUDIO("Podcast Studio"),
    LECTURE_MODE("Lecture Mode"),
    NIGHT_LISTENING("Night Listening"),
    BLUETOOTH_OPTIMIZED("Bluetooth Optimized"),
    CUSTOM_STUDIO("Custom Studio")
}

enum class VoiceAudioOutputType {
    PHONE_SPEAKER,
    WIRED_HEADPHONES,
    BLUETOOTH,
    OTHER
}

data class VoiceAudioEnhancements(
    val speechClarity: Boolean = false,
    val dynamicRangeCompression: Boolean = false,
    val noiseReduction: Boolean = false,
    val automaticGainControl: Boolean = false,
    val bassDb: Float = 0f,
    val trebleDb: Float = 0f,
    val stereoEnhancement: Boolean = false,
    val clippingProtection: Boolean = false
)

data class VoiceAudioProfile(
    val preset: VoiceEqualizerPreset = VoiceEqualizerPreset.NATURAL_VOICE,
    val bandGainsDb: List<Float> = List(VoiceEqualizerBands.size) { 0f },
    val enhancements: VoiceAudioEnhancements = VoiceAudioEnhancements()
) {
    fun normalized(): VoiceAudioProfile = copy(
        bandGainsDb = VoiceEqualizerBands.indices.map { index ->
            bandGainsDb.getOrNull(index)?.coerceIn(-12f, 12f) ?: 0f
        },
        enhancements = enhancements.copy(
            bassDb = enhancements.bassDb.coerceIn(-12f, 12f),
            trebleDb = enhancements.trebleDb.coerceIn(-12f, 12f)
        )
    )

    val requiresDsp: Boolean
        get() = preset != VoiceEqualizerPreset.NATURAL_VOICE ||
            bandGainsDb.any { it != 0f } ||
            enhancements != VoiceAudioEnhancements()

    companion object {
        fun forPreset(preset: VoiceEqualizerPreset): VoiceAudioProfile {
            val bands = MutableList(VoiceEqualizerBands.size) { 0f }
            val enhancements = when (preset) {
                VoiceEqualizerPreset.NATURAL_VOICE -> VoiceAudioEnhancements()
                VoiceEqualizerPreset.CLEAR_SPEECH -> {
                    bands[0] = -4f; bands[1] = -3f; bands[2] = -2f
                    bands[5] = 2f; bands[6] = 3f; bands[7] = 3f
                    VoiceAudioEnhancements(speechClarity = true, dynamicRangeCompression = true)
                }
                VoiceEqualizerPreset.INDIAN_VOICE_OPTIMIZER -> {
                    bands[0] = -3f; bands[1] = -2f; bands[3] = 1f
                    bands[4] = 2f; bands[5] = 2f; bands[6] = 3f; bands[7] = 2f
                    VoiceAudioEnhancements(speechClarity = true, clippingProtection = true)
                }
                VoiceEqualizerPreset.DEEP_VOICE -> {
                    bands[0] = 3f; bands[1] = 3f; bands[2] = 2f
                    bands[6] = -2f; bands[7] = -2f
                    VoiceAudioEnhancements(bassDb = 2f, dynamicRangeCompression = true)
                }
                VoiceEqualizerPreset.BRIGHT_VOICE -> {
                    bands[4] = 1f; bands[5] = 2f; bands[6] = 3f
                    bands[7] = 3f; bands[8] = 2f
                    VoiceAudioEnhancements(speechClarity = true)
                }
                VoiceEqualizerPreset.SOFT_LISTENING -> {
                    bands[0] = 1f; bands[1] = 1f
                    bands[7] = -2f; bands[8] = -3f; bands[9] = -4f
                    VoiceAudioEnhancements(dynamicRangeCompression = true)
                }
                VoiceEqualizerPreset.PODCAST_STUDIO -> {
                    bands[0] = -2f; bands[1] = -1f; bands[5] = 2f
                    bands[6] = 3f; bands[7] = 2f
                    VoiceAudioEnhancements(speechClarity = true, dynamicRangeCompression = true, automaticGainControl = true)
                }
                VoiceEqualizerPreset.LECTURE_MODE -> {
                    bands[0] = -2f; bands[1] = -1f; bands[4] = 1f
                    bands[5] = 2f; bands[6] = 2f
                    VoiceAudioEnhancements(speechClarity = true, automaticGainControl = true)
                }
                VoiceEqualizerPreset.NIGHT_LISTENING -> {
                    bands[0] = -2f; bands[1] = -1f; bands[7] = -2f
                    bands[8] = -3f; bands[9] = -4f
                    VoiceAudioEnhancements(dynamicRangeCompression = true, clippingProtection = true)
                }
                VoiceEqualizerPreset.BLUETOOTH_OPTIMIZED -> {
                    bands[0] = -1f; bands[1] = 1f; bands[5] = 1f
                    bands[6] = 1f; bands[9] = -1f
                    VoiceAudioEnhancements(dynamicRangeCompression = true, clippingProtection = true)
                }
                VoiceEqualizerPreset.CUSTOM_STUDIO -> VoiceAudioEnhancements()
            }
            return VoiceAudioProfile(preset, bands, enhancements).normalized()
        }
    }
}

data class VoiceAudioDevice(
    val type: VoiceAudioOutputType = VoiceAudioOutputType.PHONE_SPEAKER,
    val displayName: String = "Phone speaker",
    val profileKey: String = "phone_speaker"
)

val VoiceEqualizerBands = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)

fun VoiceAudioProfile.storageKey(
    appId: String,
    languageCode: String,
    voiceName: String,
    deviceProfileKey: String
): String = listOf(appId, languageCode, voiceName.ifBlank { "default_voice" }, deviceProfileKey)
    .joinToString("|") { it.trim().lowercase(java.util.Locale.ROOT) }
