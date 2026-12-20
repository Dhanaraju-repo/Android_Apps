package com.example.voice

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Handles private local Personal Voice Note recording (only on explicit user tap)
 * and local MediaPlayer replay. Never auto-uploads private recordings.
 */
class VoiceNoteAudioRecorder(
    context: Context
) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentOutputFile: File? = null
    private var recordingStartMs: Long = 0L

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _playingNoteId = MutableStateFlow<String?>(null)
    val playingNoteId: StateFlow<String?> = _playingNoteId.asStateFlow()

    fun startRecording(outputFile: File): Result<File> {
        stopPlayback()
        stopRecordingInternal()
        return runCatching {
            outputFile.parentFile?.mkdirs()
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(64000)
            mr.setAudioSamplingRate(22050)
            mr.setOutputFile(outputFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            currentOutputFile = outputFile
            recordingStartMs = System.currentTimeMillis()
            _isRecording.value = true
            outputFile
        }.onFailure {
            stopRecordingInternal()
        }
    }

    fun stopRecording(): Pair<File?, Long> {
        val file = currentOutputFile
        val elapsed = if (recordingStartMs > 0L) (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(500L) else 0L
        stopRecordingInternal()
        return Pair(file?.takeIf { it.exists() && it.length() > 0L }, elapsed)
    }

    private fun stopRecordingInternal() {
        _isRecording.value = false
        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        recordingStartMs = 0L
    }

    fun playNote(noteId: String, filePath: String, onFinished: () -> Unit = {}) {
        stopRecordingInternal()
        stopPlayback()
        val f = File(filePath)
        if (!f.exists()) {
            onFinished()
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                setOnCompletionListener {
                    _playingNoteId.value = null
                    stopPlayback()
                    onFinished()
                }
                setOnErrorListener { _, _, _ ->
                    _playingNoteId.value = null
                    stopPlayback()
                    onFinished()
                    true
                }
                prepare()
                start()
            }
            player = mp
            _playingNoteId.value = noteId
        }.onFailure {
            _playingNoteId.value = null
            stopPlayback()
            onFinished()
        }
    }

    fun stopPlayback() {
        _playingNoteId.value = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    fun release() {
        stopRecordingInternal()
        stopPlayback()
    }
}
