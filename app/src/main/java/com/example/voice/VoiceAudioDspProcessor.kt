package com.example.voice

import com.example.voice.model.VoiceAudioProfile
import com.example.voice.model.VoiceEqualizerBands
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class VoiceDspResult(
    val file: File,
    val durationMs: Long,
    val spectrumFrames: List<FloatArray>
)

object VoiceAudioDspProcessor {
    private data class WavLayout(
        val dataOffset: Long,
        val dataSize: Long,
        val format: Int,
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int
    )

    private class Biquad(
        frequency: Float,
        gainDb: Float,
        sampleRate: Int
    ) {
        private val b0: Float
        private val b1: Float
        private val b2: Float
        private val a1: Float
        private val a2: Float
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        init {
            val safeFrequency = frequency.coerceIn(20f, sampleRate * 0.48f)
            val amplitude = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * safeFrequency / sampleRate
            val alpha = sin(omega) / (2.0 * 1.0)
            val a0 = 1.0 + alpha / amplitude
            b0 = ((1.0 + alpha * amplitude) / a0).toFloat()
            b1 = ((-2.0 * cos(omega)) / a0).toFloat()
            b2 = ((1.0 - alpha * amplitude) / a0).toFloat()
            a1 = ((-2.0 * cos(omega)) / a0).toFloat()
            a2 = ((1.0 - alpha / amplitude) / a0).toFloat()
        }

        fun process(input: Float): Float {
            val output = b0 * input + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = input
            y2 = y1
            y1 = output
            return output
        }
    }

    fun process(input: File, output: File, profile: VoiceAudioProfile): VoiceDspResult {
        val layout = readWavLayout(input)
        require(layout.format == 1 && layout.bitsPerSample == 16) {
            "The installed speech engine returned an unsupported WAV format."
        }
        require(layout.channels in 1..2 && layout.sampleRate > 0) {
            "The installed speech engine returned unsupported audio dimensions."
        }

        input.copyTo(output, overwrite = true)
        val normalized = profile.normalized()
        val enhancements = normalized.enhancements
        val bandGains = normalized.bandGainsDb.toMutableList()
        bandGains[0] = (bandGains[0] + enhancements.bassDb * 0.65f).coerceIn(-12f, 12f)
        bandGains[1] = (bandGains[1] + enhancements.bassDb * 0.35f).coerceIn(-12f, 12f)
        bandGains[8] = (bandGains[8] + enhancements.trebleDb * 0.35f).coerceIn(-12f, 12f)
        bandGains[9] = (bandGains[9] + enhancements.trebleDb * 0.65f).coerceIn(-12f, 12f)
        if (enhancements.speechClarity) {
            bandGains[6] = (bandGains[6] + 2f).coerceIn(-12f, 12f)
        }

        val filters = List(layout.channels) { channel ->
            bandGains.mapIndexedNotNull { index, gain ->
                if (gain == 0f) null
                else Biquad(VoiceEqualizerBands[index].toFloat(), gain, layout.sampleRate)
            }
        }
        val framesPerWindow = (layout.sampleRate / 20).coerceAtLeast(256)
        val bytesPerFrame = layout.channels * 2
        val frameCount = layout.dataSize / bytesPerFrame
        val spectrum = ArrayList<FloatArray>()
        var agcGain = 1f
        var framePosition = 0L

        RandomAccessFile(output, "rw").use { file ->
            file.seek(layout.dataOffset)
            while (framePosition < frameCount) {
                val count = min(framesPerWindow.toLong(), frameCount - framePosition).toInt()
                val blockOffset = file.filePointer
                val samples = Array(count) { FloatArray(layout.channels) }
                for (frame in 0 until count) {
                    for (channel in 0 until layout.channels) {
                        val low = file.readUnsignedByte()
                        val high = file.readByte().toInt()
                        samples[frame][channel] = ((high shl 8) or low).toShort() / 32768f
                    }
                }

                var blockSquareSum = 0.0
                var blockPeak = 0f
                for (frame in 0 until count) {
                    if (layout.channels == 2 && enhancements.stereoEnhancement) {
                        val mid = (samples[frame][0] + samples[frame][1]) * 0.5f
                        val side = (samples[frame][0] - samples[frame][1]) * 0.575f
                        samples[frame][0] = mid + side
                        samples[frame][1] = mid - side
                    }
                    for (channel in 0 until layout.channels) {
                        var sample = samples[frame][channel]
                        filters[channel].forEach { sample = it.process(sample) }
                        if (enhancements.noiseReduction && abs(sample) < 0.0012f) sample *= 0.12f
                        if (enhancements.dynamicRangeCompression && abs(sample) > 0.22f) {
                            sample = sample.sign() * (0.22f + (abs(sample) - 0.22f) * 0.45f)
                        }
                        samples[frame][channel] = sample
                        blockSquareSum += sample * sample
                        blockPeak = max(blockPeak, abs(sample))
                    }
                }

                if (enhancements.automaticGainControl && count > 0) {
                    val rms = sqrt(blockSquareSum / (count * layout.channels)).toFloat()
                    val targetGain = if (rms > 0.0001f) (0.22f / rms).coerceIn(0.5f, 2.5f) else 1f
                    agcGain = agcGain * 0.8f + targetGain * 0.2f
                }

                val mono = FloatArray(count)
                file.seek(blockOffset)
                for (frame in 0 until count) {
                    var sum = 0f
                    for (channel in 0 until layout.channels) {
                        var sample = samples[frame][channel] * agcGain
                        sample = if (enhancements.clippingProtection && abs(sample) > 0.78f) {
                            sample.sign() * (0.78f + 0.20f * kotlin.math.tanh((abs(sample) - 0.78f) / 0.20f))
                        } else {
                            sample.coerceIn(-0.98f, 0.98f)
                        }.coerceIn(-0.98f, 0.98f)
                        samples[frame][channel] = sample
                        sum += sample
                        val pcm = (sample * 32767f).toInt().coerceIn(-32768, 32767)
                        file.write(pcm and 0xFF)
                        file.write((pcm shr 8) and 0xFF)
                    }
                    mono[frame] = sum / layout.channels
                }
                spectrum += analyzeSpectrum(mono, layout.sampleRate)
                framePosition += count
            }
        }

        return VoiceDspResult(
            file = output,
            durationMs = frameCount * 1_000L / layout.sampleRate,
            spectrumFrames = spectrum
        )
    }

    private fun readWavLayout(file: File): WavLayout {
        RandomAccessFile(file, "r").use { input ->
            require(input.length() >= 44) { "Speech engine produced an incomplete WAV file." }
            require(readAscii(input, 4) == "RIFF") { "Speech engine output is not a RIFF WAV file." }
            input.skipBytes(4)
            require(readAscii(input, 4) == "WAVE") { "Speech engine output is not a WAV file." }
            var format = 0
            var channels = 0
            var sampleRate = 0
            var bits = 0
            var dataOffset = -1L
            var dataSize = 0L
            while (input.filePointer + 8 <= input.length()) {
                val chunkId = readAscii(input, 4)
                val chunkSize = readIntLe(input).toLong() and 0xFFFFFFFFL
                val chunkStart = input.filePointer
                when (chunkId) {
                    "fmt " -> {
                        format = readShortLe(input)
                        channels = readShortLe(input)
                        sampleRate = readIntLe(input)
                        input.skipBytes(6)
                        bits = readShortLe(input)
                    }
                    "data" -> {
                        dataOffset = chunkStart
                        dataSize = min(chunkSize, input.length() - chunkStart)
                    }
                }
                if (dataOffset >= 0 && format != 0) break
                input.seek(chunkStart + chunkSize + (chunkSize and 1L))
            }
            require(dataOffset >= 0 && dataSize > 0) { "Speech engine output has no audio data." }
            return WavLayout(dataOffset, dataSize, format, channels, sampleRate, bits)
        }
    }

    private fun analyzeSpectrum(samples: FloatArray, sampleRate: Int): FloatArray =
        FloatArray(VoiceEqualizerBands.size) { index ->
            val frequency = VoiceEqualizerBands[index].coerceAtMost(sampleRate / 2)
            val omega = 2.0 * PI * frequency / sampleRate
            val coefficient = 2.0 * cos(omega)
            var previous = 0.0
            var previousPrevious = 0.0
            samples.forEach { sample ->
                val current = sample + coefficient * previous - previousPrevious
                previousPrevious = previous
                previous = current
            }
            val power = max(0.0, previous * previous + previousPrevious * previousPrevious -
                coefficient * previous * previousPrevious)
            (sqrt(power) / samples.size.coerceAtLeast(1) * 2.4).toFloat().coerceIn(0f, 1f)
        }

    private fun readAscii(file: RandomAccessFile, length: Int): String =
        ByteArray(length).also { file.readFully(it) }.toString(Charsets.US_ASCII)

    private fun readShortLe(file: RandomAccessFile): Int =
        file.readUnsignedByte() or (file.readUnsignedByte() shl 8)

    private fun readIntLe(file: RandomAccessFile): Int =
        file.readUnsignedByte() or
            (file.readUnsignedByte() shl 8) or
            (file.readUnsignedByte() shl 16) or
            (file.readUnsignedByte() shl 24)

    private fun Float.sign(): Float = if (this < 0f) -1f else 1f
}
