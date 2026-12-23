package com.example.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.voice.model.VoicePlaybackStatus
import java.util.Locale

class VoiceMediaPlaybackService : Service() {

    companion object {
        private const val TAG = "VoiceMediaService"
        const val CHANNEL_ID = "voice_media_playback_channel"
        const val NOTIFICATION_ID = 2026
        const val ACTION_PLAY = "com.example.voice.ACTION_PLAY"
        const val ACTION_PAUSE = "com.example.voice.ACTION_PAUSE"
        const val ACTION_NEXT = "com.example.voice.ACTION_NEXT"
        const val ACTION_PREV = "com.example.voice.ACTION_PREV"
        const val ACTION_STOP = "com.example.voice.ACTION_STOP"
        const val ACTION_SYNC = "com.example.voice.ACTION_SYNC"
    }

    private var mediaSession: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var noisyReceiverRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                VoiceLearningManager.onHeadphonesDisconnected()
                updateMediaSessionAndNotification()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        setupMediaSession()
        registerNoisyReceiver()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LearningAcademy:VoiceStudioWakeLock")
                ?.apply { setReferenceCounted(false) }
        } catch (_: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> VoiceLearningManager.pause(abandonFocus = false)
            ACTION_PLAY -> VoiceLearningManager.resume(this)
            ACTION_NEXT -> VoiceLearningManager.next()
            ACTION_PREV -> VoiceLearningManager.previous()
            ACTION_STOP -> {
                VoiceLearningManager.stop()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SYNC -> Unit
        }

        val state = VoiceLearningManager.playbackState.value
        if (state.status == VoicePlaybackStatus.PLAYING) {
            acquireWakeLock()
        } else {
            releaseWakeLock()
        }

        updateMediaSession()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (e: Exception) {
            Log.w(TAG, "Foreground service start skipped: ${e.message}")
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        unregisterNoisyReceiver()
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
        } catch (_: Exception) {}
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun setupMediaSession() {
        try {
            mediaSession = MediaSession(this, "LearningAcademyVoiceStudio").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        VoiceLearningManager.resume(this@VoiceMediaPlaybackService)
                        updateMediaSessionAndNotification()
                    }

                    override fun onPause() {
                        VoiceLearningManager.pause(abandonFocus = false)
                        updateMediaSessionAndNotification()
                    }

                    override fun onSkipToNext() {
                        VoiceLearningManager.next()
                        updateMediaSessionAndNotification()
                    }

                    override fun onSkipToPrevious() {
                        VoiceLearningManager.previous()
                        updateMediaSessionAndNotification()
                    }

                    override fun onStop() {
                        VoiceLearningManager.stop()
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                })
                isActive = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaSession setup warning: ${e.message}")
        }
    }

    private fun updateMediaSessionAndNotification() {
        updateMediaSession()
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification())
        } catch (_: Exception) {}
    }

    private fun updateMediaSession() {
        val session = mediaSession ?: return
        val state = VoiceLearningManager.playbackState.value
        val pbState = when (state.status) {
            VoicePlaybackStatus.PLAYING -> PlaybackState.STATE_PLAYING
            VoicePlaybackStatus.PAUSED -> PlaybackState.STATE_PAUSED
            VoicePlaybackStatus.PREPARING -> PlaybackState.STATE_BUFFERING
            VoicePlaybackStatus.COMPLETED -> PlaybackState.STATE_STOPPED
            VoicePlaybackStatus.ERROR -> PlaybackState.STATE_ERROR
            VoicePlaybackStatus.IDLE -> PlaybackState.STATE_NONE
        }
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_STOP

        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(pbState, PlaybackState.PLAYBACK_POSITION_UNKNOWN, state.speechSpeed)
                .build()
        )
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, state.activeTitle.ifBlank { state.appDisplayName })
                .putString(MediaMetadata.METADATA_KEY_ARTIST, state.activeSubjectName.ifBlank { state.appDisplayName })
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "${state.activeLanguageCode.uppercase(Locale.ROOT)} • ${state.status.name}")
                .build()
        )
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        try {
            ContextCompat.registerReceiver(
                this,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        } catch (_: Exception) {}
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        try {
            unregisterReceiver(noisyReceiver)
        } catch (_: Exception) {}
        noisyReceiverRegistered = false
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(30L * 60L * 1000L) // Safe 30-min cap
            }
        } catch (_: Exception) {}
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Voice Learning Media Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls background audio reading for Learning Academy"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val state = VoiceLearningManager.playbackState.value
        val isPlaying = state.status == VoicePlaybackStatus.PLAYING
        val langLabel = state.activeLanguageCode.uppercase(Locale.ROOT)
        val title = state.activeTitle.ifBlank { state.appDisplayName }
        val statusLabel = if (isPlaying) "Playing" else state.status.name.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase() }
        val subtitle = buildString {
            if (state.activeSubjectName.isNotBlank()) append(state.activeSubjectName).append(" • ")
            if (state.queue.isNotEmpty()) append("${state.currentIndex + 1}/${state.queue.size} • ")
            append(statusLabel).append(" • ").append(langLabel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevPending = servicePendingIntent(ACTION_PREV, 1)
        val toggleAction = if (isPlaying) ACTION_PAUSE else ACTION_PLAY
        val toggleIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (isPlaying) "Pause" else "Play"
        val togglePending = servicePendingIntent(toggleAction, 2)
        val nextPending = servicePendingIntent(ACTION_NEXT, 3)
        val stopPending = servicePendingIntent(ACTION_STOP, 4)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText(state.appDisplayName)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(contentPending)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(state.activeText.ifBlank { subtitle })
            )
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevPending)
            .addAction(toggleIcon, toggleLabel, togglePending)
            .addAction(android.R.drawable.ic_media_next, "Next", nextPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .setOngoing(isPlaying)
            .build()
    }

    private fun servicePendingIntent(actionName: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, VoiceMediaPlaybackService::class.java).apply { action = actionName }
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
