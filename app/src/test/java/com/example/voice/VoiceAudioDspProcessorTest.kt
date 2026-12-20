package com.example.voice

import com.example.voice.model.VoiceAudioProfile
import com.example.voice.model.VoiceEqualizerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.sin

class VoiceAudioDspProcessorTest {

    @Test
    fun naturalVoiceIsUnprocessedAndBandGainsAreClamped() {
        val natural = VoiceAudioProfile.forPreset(VoiceEqualizerPreset.NATURAL_VOICE)
        assertFalse(natural.requiresDsp)

        val normalized = natural.copy(
            bandGainsDb = listOf(-20f, 20f),
            enhancements = natural.enhancements.copy(bassDb = 15f, trebleDb = -15f)
        ).normalized()

        assertEquals(-12f, normalized.bandGainsDb.first(), 0.001f)
        assertEquals(12f, normalized.bandGainsDb[1], 0.001f)
        assertEquals(0f, normalized.bandGainsDb[2], 0.001f)
        assertEquals(12f, normalized.enhancements.bassDb, 0.001f)
        assertEquals(-12f, normalized.enhancements.trebleDb, 0.001f)
    }

    @Test
    fun processingKeepsWavDurationAndLimitsPcmOutput() {
        val source = File.createTempFile("voice-audio-input", ".wav")
        val output = File.createTempFile("voice-audio-output", ".wav")
        try {
            writeMonoWav(source, sampleRate = 8_000, frameCount = 4_000)
            val profile = VoiceAudioProfile.forPreset(VoiceEqualizerPreset.BRIGHT_VOICE)
            val result = VoiceAudioDspProcessor.process(source, output, profile)

            assertEquals(500L, result.durationMs)
            assertTrue(result.spectrumFrames.isNotEmpty())
            assertTrue(result.spectrumFrames.all { it.size == 10 })
            assertTrue(readPcmSamples(output).all { it in -32_112..32_111 })
        } finally {
            source.delete()
            output.delete()
        }
    }

    private fun writeMonoWav(file: File, sampleRate: Int, frameCount: Int) {
        val dataSize = frameCount * 2
        RandomAccessFile(file, "rw").use { wav ->
            wav.writeBytes("RIFF")
            wav.writeIntLe(36 + dataSize)
            wav.writeBytes("WAVEfmt ")
            wav.writeIntLe(16)
            wav.writeShortLe(1)
            wav.writeShortLe(1)
            wav.writeIntLe(sampleRate)
            wav.writeIntLe(sampleRate * 2)
            wav.writeShortLe(2)
            wav.writeShortLe(16)
            wav.writeBytes("data")
            wav.writeIntLe(dataSize)
            repeat(frameCount) { index ->
                val value = (sin(2.0 * PI * 440.0 * index / sampleRate) * 32_000).toInt()
                wav.writeShortLe(value)
            }
        }
    }

    private fun readPcmSamples(file: File): List<Int> =
        RandomAccessFile(file, "r").use { wav ->
            wav.seek(44)
            buildList {
                while (wav.filePointer + 1 < wav.length()) {
                    val low = wav.readUnsignedByte()
                    val high = wav.readByte().toInt()
                    add(((high shl 8) or low).toShort().toInt())
                }
            }
        }

    private fun RandomAccessFile.writeShortLe(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    private fun RandomAccessFile.writeIntLe(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }
}
