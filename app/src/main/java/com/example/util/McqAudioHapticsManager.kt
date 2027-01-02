package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.sin

enum class McqSoundStyle(
    val id: String,
    val displayName: String,
    val description: String,
    val frequencies: FloatArray,
    val durationsMs: LongArray
) {
    NONE(
        id = "NONE",
        displayName = "None",
        description = "No sound effect",
        frequencies = floatArrayOf(),
        durationsMs = longArrayOf()
    ),
    ELEGANT_SUCCESS(
        id = "ELEGANT_SUCCESS",
        displayName = "Elegant Success",
        description = "Soft premium success chime",
        frequencies = floatArrayOf(523.25f, 659.25f, 783.99f), // C5 -> E5 -> G5
        durationsMs = longArrayOf(80, 80, 160)
    ),
    CRYSTAL_BELL(
        id = "CRYSTAL_BELL",
        displayName = "Crystal Bell",
        description = "Clear, delicate bell sound",
        frequencies = floatArrayOf(1046.50f, 1318.51f), // C6 -> E6
        durationsMs = longArrayOf(100, 220)
    ),
    ROYAL_VICTORY(
        id = "ROYAL_VICTORY",
        displayName = "Royal Victory",
        description = "Short luxurious achievement tone",
        frequencies = floatArrayOf(440.0f, 554.37f, 659.25f, 880.0f), // A4 -> C#5 -> E5 -> A5
        durationsMs = longArrayOf(70, 70, 70, 200)
    ),
    SOFT_POP(
        id = "SOFT_POP",
        displayName = "Soft Pop",
        description = "Smooth, pleasant pop sound",
        frequencies = floatArrayOf(350.0f, 600.0f),
        durationsMs = longArrayOf(30, 70)
    ),
    MAGIC_SPARKLE(
        id = "MAGIC_SPARKLE",
        displayName = "Magic Sparkle",
        description = "Gentle sparkling sound",
        frequencies = floatArrayOf(880.0f, 1108.73f, 1318.51f, 1760.0f),
        durationsMs = longArrayOf(50, 50, 50, 150)
    ),
    DIGITAL_SUCCESS(
        id = "DIGITAL_SUCCESS",
        displayName = "Digital Success",
        description = "Modern, clean confirmation tone",
        frequencies = floatArrayOf(750.0f, 1000.0f),
        durationsMs = longArrayOf(60, 120)
    ),
    PIANO_NOTE(
        id = "PIANO_NOTE",
        displayName = "Piano Note",
        description = "Soft, elegant musical confirmation",
        frequencies = floatArrayOf(523.25f, 659.25f),
        durationsMs = longArrayOf(120, 240)
    ),
    CELEBRATION(
        id = "CELEBRATION",
        displayName = "Celebration",
        description = "Short, subtle success effect",
        frequencies = floatArrayOf(587.33f, 739.99f, 880.0f), // D5 -> F#5 -> A5
        durationsMs = longArrayOf(80, 80, 180)
    );

    companion object {
        fun fromId(id: String): McqSoundStyle {
            if (id.equals("None", ignoreCase = true) || id.equals("NONE", ignoreCase = true)) return NONE
            return values().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ELEGANT_SUCCESS
        }
    }
}

enum class McqVibrationIntensity(
    val id: String,
    val displayName: String,
    val durationMs: Long,
    val amplitude: Int
) {
    NONE(id = "NONE", displayName = "None", durationMs = 0L, amplitude = 0),
    LIGHT(id = "LIGHT", displayName = "Light", durationMs = 15L, amplitude = 60),
    MEDIUM(id = "MEDIUM", displayName = "Medium", durationMs = 35L, amplitude = 130),
    STRONG(id = "STRONG", displayName = "Strong", durationMs = 65L, amplitude = 255);

    companion object {
        fun fromId(id: String): McqVibrationIntensity {
            if (id.equals("None", ignoreCase = true) || id.equals("NONE", ignoreCase = true)) return NONE
            return values().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MEDIUM
        }
    }
}

object McqAudioHapticsManager {
    private const val TAG = "McqAudioHapticsManager"
    private const val PREF_NAME = "mcq_audio_haptics_prefs"

    private const val KEY_SOUND_ENABLED = "mcq_sound_enabled"
    private const val KEY_SOUND_STYLE = "mcq_sound_style"
    private const val KEY_SOUND_VOLUME = "mcq_sound_volume" // 0.0f to 1.0f

    private const val KEY_VIBRATION_ENABLED = "mcq_vibration_enabled"
    private const val KEY_VIBRATION_INTENSITY = "mcq_vibration_intensity"
    private const val KEY_VIBRATION_PERCENT = "mcq_vibration_percent"

    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var prefsLoaded = false
    @Volatile private var cachedSoundEnabled = true
    @Volatile private var cachedSoundStyle = McqSoundStyle.ELEGANT_SUCCESS
    @Volatile private var cachedSoundVolume = 0.8f
    @Volatile private var cachedVibrationEnabled = true
    @Volatile private var cachedVibrationIntensity = McqVibrationIntensity.MEDIUM
    @Volatile private var cachedVibrationPercent = 70

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private fun ensurePrefsLoaded(context: Context) {
        if (prefsLoaded) return
        synchronized(this) {
            if (prefsLoaded) return
            val prefs = getPrefs(context)
            cachedSoundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true)
            val styleId = prefs.getString(KEY_SOUND_STYLE, McqSoundStyle.ELEGANT_SUCCESS.id) ?: McqSoundStyle.ELEGANT_SUCCESS.id
            cachedSoundStyle = McqSoundStyle.fromId(styleId)
            cachedSoundVolume = prefs.getFloat(KEY_SOUND_VOLUME, 0.8f).coerceIn(0f, 1f)
            cachedVibrationEnabled = prefs.getBoolean(KEY_VIBRATION_ENABLED, true)
            val intensityId = prefs.getString(KEY_VIBRATION_INTENSITY, McqVibrationIntensity.MEDIUM.id) ?: McqVibrationIntensity.MEDIUM.id
            cachedVibrationIntensity = McqVibrationIntensity.fromId(intensityId)
            val defaultPercent = when (cachedVibrationIntensity) {
                McqVibrationIntensity.NONE -> 0
                McqVibrationIntensity.LIGHT -> 35
                McqVibrationIntensity.MEDIUM -> 70
                McqVibrationIntensity.STRONG -> 100
            }
            cachedVibrationPercent = prefs.getInt(KEY_VIBRATION_PERCENT, defaultPercent).coerceIn(0, 100)
            prefsLoaded = true
        }
    }

    // --- SOUND PREFERENCES ---
    fun isSoundEnabled(context: Context): Boolean {
        ensurePrefsLoaded(context)
        return cachedSoundEnabled
    }

    fun setSoundEnabled(context: Context, enabled: Boolean) {
        ensurePrefsLoaded(context)
        cachedSoundEnabled = enabled
        audioScope.launch {
            getPrefs(context).edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
        }
    }

    fun getSoundStyle(context: Context): McqSoundStyle {
        ensurePrefsLoaded(context)
        return cachedSoundStyle
    }

    fun setSoundStyle(context: Context, style: McqSoundStyle) {
        ensurePrefsLoaded(context)
        cachedSoundStyle = style
        audioScope.launch {
            getPrefs(context).edit().putString(KEY_SOUND_STYLE, style.id).apply()
        }
    }

    fun getSoundVolume(context: Context): Float {
        ensurePrefsLoaded(context)
        return cachedSoundVolume
    }

    fun setSoundVolume(context: Context, volume: Float) {
        ensurePrefsLoaded(context)
        val clamped = volume.coerceIn(0.0f, 1.0f)
        cachedSoundVolume = clamped
        audioScope.launch {
            getPrefs(context).edit().putFloat(KEY_SOUND_VOLUME, clamped).apply()
        }
    }

    // --- VIBRATION PREFERENCES ---
    fun isVibrationEnabled(context: Context): Boolean {
        ensurePrefsLoaded(context)
        return cachedVibrationEnabled
    }

    fun setVibrationEnabled(context: Context, enabled: Boolean) {
        ensurePrefsLoaded(context)
        cachedVibrationEnabled = enabled
        if (enabled && cachedVibrationPercent == 0) {
            cachedVibrationPercent = 70
            cachedVibrationIntensity = McqVibrationIntensity.MEDIUM
        }
        val pct = cachedVibrationPercent
        val presetId = cachedVibrationIntensity.id
        audioScope.launch {
            getPrefs(context).edit()
                .putBoolean(KEY_VIBRATION_ENABLED, enabled)
                .putInt(KEY_VIBRATION_PERCENT, pct)
                .putString(KEY_VIBRATION_INTENSITY, presetId)
                .apply()
        }
    }

    fun getVibrationIntensity(context: Context): McqVibrationIntensity {
        ensurePrefsLoaded(context)
        return cachedVibrationIntensity
    }

    fun setVibrationIntensity(context: Context, intensity: McqVibrationIntensity) {
        ensurePrefsLoaded(context)
        cachedVibrationIntensity = intensity
        val mappedPercent = when (intensity) {
            McqVibrationIntensity.NONE -> 0
            McqVibrationIntensity.LIGHT -> 35
            McqVibrationIntensity.MEDIUM -> 70
            McqVibrationIntensity.STRONG -> 100
        }
        cachedVibrationPercent = mappedPercent
        audioScope.launch {
            getPrefs(context).edit()
                .putString(KEY_VIBRATION_INTENSITY, intensity.id)
                .putInt(KEY_VIBRATION_PERCENT, mappedPercent)
                .apply()
        }
    }

    fun getVibrationIntensityPercent(context: Context): Int {
        ensurePrefsLoaded(context)
        return cachedVibrationPercent
    }

    fun setVibrationIntensityPercent(context: Context, percent: Int) {
        ensurePrefsLoaded(context)
        val clamped = percent.coerceIn(0, 100)
        cachedVibrationPercent = clamped
        val preset = when {
            clamped == 0 -> McqVibrationIntensity.NONE
            clamped <= 40 -> McqVibrationIntensity.LIGHT
            clamped <= 75 -> McqVibrationIntensity.MEDIUM
            else -> McqVibrationIntensity.STRONG
        }
        cachedVibrationIntensity = preset
        audioScope.launch {
            getPrefs(context).edit()
                .putInt(KEY_VIBRATION_PERCENT, clamped)
                .putString(KEY_VIBRATION_INTENSITY, preset.id)
                .apply()
        }
    }

    // --- PLAYBACK METHODS ---

    /**
     * Plays the selected correct answer sound effect if enabled.
     */
    fun playCorrectSound(context: Context) {
        if (!isSoundEnabled(context)) return
        val style = getSoundStyle(context)
        if (style == McqSoundStyle.NONE) return
        val volume = getSoundVolume(context)
        playSoundEffect(style, volume)
    }

    /**
     * Previews a specific sound style at a given volume.
     */
    fun previewSound(style: McqSoundStyle, volume: Float = 0.5f) {
        if (style == McqSoundStyle.NONE) return
        playSoundEffect(style, volume)
    }

    /**
     * Synthesizes and plays the sound effect on a background thread.
     */
    private fun playSoundEffect(style: McqSoundStyle, volume: Float) {
        if (style == McqSoundStyle.NONE || volume <= 0.01f) return
        audioScope.launch {
            try {
                val sampleRate = 44100
                val totalDurationMs = style.durationsMs.sum()
                val totalSamples = (sampleRate * (totalDurationMs / 1000.0)).toInt()
                if (totalSamples <= 0) return@launch

                val pcmData = ShortArray(totalSamples)
                var currentSampleOffset = 0

                for (i in style.frequencies.indices) {
                    val freq = style.frequencies[i]
                    val durationMs = style.durationsMs[i]
                    val noteSamples = (sampleRate * (durationMs / 1000.0)).toInt()

                    for (s in 0 until noteSamples) {
                        if (currentSampleOffset >= totalSamples) break
                        val t = s.toDouble() / sampleRate
                        val angle = 2.0 * Math.PI * freq * t

                        // Envelope for smooth fade-in and fade-out (prevents audio click/pop)
                        val attackSamples = (sampleRate * 0.005).toInt() // 5ms attack
                        val releaseSamples = (sampleRate * 0.015).toInt() // 15ms release
                        var envelope = 1.0

                        if (s < attackSamples) {
                            envelope = s.toDouble() / attackSamples
                        } else if (s > noteSamples - releaseSamples) {
                            envelope = (noteSamples - s).toDouble() / releaseSamples
                        }

                        // Harmonic overtone for richer musical tone
                        val primary = sin(angle)
                        val overtone = 0.25 * sin(angle * 2.0)
                        val sampleValue = ((primary + overtone) * envelope * volume * 24000.0).toInt().coerceIn(-32768, 32767)

                        pcmData[currentSampleOffset++] = sampleValue.toShort()
                    }
                }

                val bufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(totalSamples * 2)

                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val audioFormat = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(audioAttributes)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(pcmData, 0, currentSampleOffset)
                audioTrack.play()

                // Automatically release track after duration
                kotlinx.coroutines.delay(totalDurationMs + 100L)
                audioTrack.stop()
                audioTrack.release()
            } catch (e: Exception) {
                Log.w(TAG, "Audio effect playback exception: ${e.message}")
            }
        }
    }

    // --- VIBRATION METHODS ---

    /**
     * Triggers option click or answer feedback vibration according to user settings.
     * Guaranteed to never vibrate when vibration is disabled or set to None/0%.
     */
    fun triggerOptionVibration(context: Context) {
        if (!isVibrationEnabled(context)) return
        val percent = getVibrationIntensityPercent(context)
        if (percent <= 0) return
        performVibrationWithPercent(context, percent)
    }

    /**
     * Previews vibration intensity preset, respecting None.
     */
    fun previewVibration(context: Context, intensity: McqVibrationIntensity) {
        if (intensity == McqVibrationIntensity.NONE) return
        performVibration(context, intensity)
    }

    /**
     * Previews vibration intensity percentage (0-100%).
     */
    fun previewVibrationPercent(context: Context, percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        if (clamped <= 0) return
        performVibrationWithPercent(context, clamped)
    }

    /**
     * Explicit test vibration function for settings test buttons.
     */
    fun testVibration(context: Context, intensity: McqVibrationIntensity) {
        if (intensity == McqVibrationIntensity.NONE) return
        performVibration(context, intensity)
    }

    /**
     * Explicit test vibration function for settings test buttons with custom percentage.
     */
    fun testVibrationPercent(context: Context, percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        if (clamped <= 0) return
        performVibrationWithPercent(context, clamped)
    }

    private fun performVibrationWithPercent(context: Context, percent: Int) {
        val clamped = percent.coerceIn(1, 100)
        val durationMs = when {
            clamped <= 40 -> 20L
            clamped <= 75 -> 40L
            else -> 75L
        }
        val targetAmplitude = ((clamped / 100f) * 255f).toInt().coerceIn(30, 255)
        executeDeviceVibration(context, durationMs, targetAmplitude)
    }

    private fun performVibration(context: Context, intensity: McqVibrationIntensity) {
        if (intensity == McqVibrationIntensity.NONE) return
        val durationMs = when (intensity) {
            McqVibrationIntensity.NONE -> 0L
            McqVibrationIntensity.LIGHT -> 20L
            McqVibrationIntensity.MEDIUM -> 40L
            McqVibrationIntensity.STRONG -> 75L
        }
        if (durationMs <= 0L) return
        executeDeviceVibration(context, durationMs, intensity.amplitude)
    }

    private fun executeDeviceVibration(context: Context, durationMs: Long, targetAmplitude: Int) {
        val appContext = context.applicationContext
        audioScope.launch {
            try {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vibratorManager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vibratorManager?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }

                if (vibrator != null && vibrator.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val audioAttributes = AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .build()

                        val effect = if (vibrator.hasAmplitudeControl()) {
                            VibrationEffect.createOneShot(durationMs, targetAmplitude.coerceIn(1, 255))
                        } else {
                            VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                        }
                        vibrator.vibrate(effect, audioAttributes)
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(durationMs)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Device vibration exception: ${e.message}")
            }
        }
    }
}
