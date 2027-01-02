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
import android.graphics.Color
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.voice.model.VoicePlaybackState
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
        const val ACTION_DISMISS = "com.example.voice.ACTION_DISMISS"
        const val ACTION_SYNC = "com.example.voice.ACTION_SYNC"

        private const val BRAND_COLOR_INT = 0xFF4F46E5.toInt() // Royal Indigo
        private const val MAX_HEADER_TITLE_CHARS = 48

        /**
         * Builds strictly compact, spoiler-free Media Player notification copy.
         * NEVER exposes full Theory paragraphs, explanations, or MCQ question text.
         */
        internal fun buildSafeMediaNotificationCopy(state: VoicePlaybackState): Pair<String, String> {
            val isPlaying = state.status == VoicePlaybackStatus.PLAYING
            val statusLabel = when (state.status) {
                VoicePlaybackStatus.PLAYING -> "Playing"
                VoicePlaybackStatus.PAUSED -> "Paused"
                VoicePlaybackStatus.PREPARING -> "Loading audio..."
                VoicePlaybackStatus.COMPLETED -> "Completed"
                VoicePlaybackStatus.ERROR -> "Audio paused"
                VoicePlaybackStatus.IDLE -> "Ready"
            }
            val rawTitle = state.activeTitle
                .replace('\n', ' ')
                .replace('\r', ' ')
                .replace(Regex("""\s+"""), " ")
                .trim()
                .ifBlank { state.appDisplayName.ifBlank { "Learning Academy Audio" } }
            val safeTitle = if (rawTitle.length > MAX_HEADER_TITLE_CHARS) {
                rawTitle.take(MAX_HEADER_TITLE_CHARS - 1).trimEnd() + "…"
            } else {
                rawTitle
            }
            val langLabel = state.activeLanguageCode.ifBlank { "en" }.uppercase(Locale.ROOT)
            val safeSubtitle = buildString {
                append(statusLabel)
                if (state.queue.size > 1) {
                    append(" • ").append(state.currentIndex + 1).append("/").append(state.queue.size)
                }
                append(" • ").append(langLabel)
                if (state.speechSpeed != 1.0f) {
                    append(" • ").append(String.format(Locale.US, "%.1fx", state.speechSpeed))
                }
            }
            return safeTitle to safeSubtitle
        }

        internal fun shouldRunAsForeground(status: VoicePlaybackStatus): Boolean =
            status == VoicePlaybackStatus.PLAYING || status == VoicePlaybackStatus.PREPARING
    }

    private var mediaSession: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var noisyReceiverRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                VoiceLearningManager.onHeadphonesDisconnected()
                syncNotificationLifecycle()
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
            ACTION_DISMISS -> {
                // Allow dismissing notification cleanly while paused without forcing Stop
                // or clearing reading progress.
                val currentStatus = VoiceLearningManager.playbackState.value.status
                if (currentStatus == VoicePlaybackStatus.PLAYING) {
                    VoiceLearningManager.pause(abandonFocus = false)
                }
                releaseWakeLock()
                detachAndRemoveNotification()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                VoiceLearningManager.stop()
                releaseWakeLock()
                detachAndRemoveNotification()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SYNC -> Unit
        }

        syncNotificationLifecycle()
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
                        syncNotificationLifecycle()
                    }

                    override fun onPause() {
                        VoiceLearningManager.pause(abandonFocus = false)
                        syncNotificationLifecycle()
                    }

                    override fun onSkipToNext() {
                        VoiceLearningManager.next()
                        syncNotificationLifecycle()
                    }

                    override fun onSkipToPrevious() {
                        VoiceLearningManager.previous()
                        syncNotificationLifecycle()
                    }

                    override fun onStop() {
                        VoiceLearningManager.stop()
                        releaseWakeLock()
                        detachAndRemoveNotification()
                        stopSelf()
                    }
                })
                isActive = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaSession setup warning: ${e.message}")
        }
    }

    /**
     * Proper foreground-service notification lifecycle:
     * - PLAYING / PREPARING: foreground service + WakeLock + ongoing media notification.
     * - PAUSED: detach foreground (`STOP_FOREGROUND_DETACH`) and post a swipe-dismissible
     *   notification (`setOngoing(false)` + `setDeleteIntent(ACTION_DISMISS)`).
     * - IDLE / COMPLETED / ERROR: remove notification and stop service cleanly.
     */
    private fun syncNotificationLifecycle() {
        val state = VoiceLearningManager.playbackState.value
        updateMediaSession()
        val notification = buildNotification(state)
        val nm = getSystemService(NotificationManager::class.java)

        when {
            shouldRunAsForeground(state.status) -> {
                acquireWakeLock()
                try {
                    startForeground(NOTIFICATION_ID, notification)
                } catch (e: Exception) {
                    Log.w(TAG, "Foreground service start skipped: ${e.message}")
                    try { nm?.notify(NOTIFICATION_ID, notification) } catch (_: Exception) {}
                }
            }
            state.status == VoicePlaybackStatus.PAUSED -> {
                releaseWakeLock()
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        stopForeground(STOP_FOREGROUND_DETACH)
                    } else {
                        @Suppress("DEPRECATION")
                        stopForeground(false)
                    }
                } catch (_: Exception) {}
                try {
                    nm?.notify(NOTIFICATION_ID, notification)
                } catch (_: Exception) {}
            }
            else -> {
                releaseWakeLock()
                detachAndRemoveNotification()
                stopSelf()
            }
        }
    }

    private fun detachAndRemoveNotification() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {}
        try {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        } catch (_: Exception) {}
    }

    private fun updateMediaSession() {
        val session = mediaSession ?: return
        val state = VoiceLearningManager.playbackState.value
        val (safeTitle, safeSubtitle) = buildSafeMediaNotificationCopy(state)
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
                .putString(MediaMetadata.METADATA_KEY_TITLE, safeTitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, state.appDisplayName.ifBlank { "Learning Academy" })
                .putString(MediaMetadata.METADATA_KEY_ALBUM, safeSubtitle)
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
                "Voice Learning Media Player",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Compact media controls for Voice Learning Studio"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: VoicePlaybackState): Notification {
        val isPlaying = shouldRunAsForeground(state.status)
        val (safeTitle, safeSubtitle) = buildSafeMediaNotificationCopy(state)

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
        val toggleLabel = if (isPlaying) "Pause" else "Resume"
        val togglePending = servicePendingIntent(toggleAction, 2)
        val nextPending = servicePendingIntent(ACTION_NEXT, 3)
        val stopPending = servicePendingIntent(ACTION_STOP, 4)
        val dismissPending = servicePendingIntent(ACTION_DISMISS, 5)

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setColorized(true)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle(safeTitle)
            .setContentText(safeSubtitle)
            .setSubText("Voice Learning Studio")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setColor(Color.parseColor("#4F46E5").let { if (it == 0) BRAND_COLOR_INT else it })
            .setContentIntent(contentPending)
            .setDeleteIntent(dismissPending)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setStyle(mediaStyle)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(isPlaying)
            .setAutoCancel(false)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", prevPending).build())
            .addAction(Notification.Action.Builder(toggleIcon, toggleLabel, togglePending).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", nextPending).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending).build())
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
