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
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Foreground Media Playback Service (foregroundServiceType="mediaPlayback").
 * Supports uninterrupted background audio playback when the screen is locked,
 * the app is minimized, or other apps are running.
 *
 * Implements:
 * - Persistent synchronized media notification with Play/Pause, Previous Question, Next Question, and Stop.
 * - Dynamic topic and question metadata, plus progress tracking.
 * - Android AudioFocus with automatic pause on transient interruptions (calls, alarms) and resume.
 * - Headphone unplug and Bluetooth disconnection noisy pause protection.
 * - Bluetooth headset button handling via MediaSession.
 * - PowerManager partial WakeLock for reliable playback through Doze mode and locked screens.
 */
class VoiceMediaPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "voice_learning_playback_channel"
        const val NOTIFICATION_ID = 4109

        const val ACTION_START_OR_UPDATE = "com.example.voice.ACTION_START_OR_UPDATE"
        const val ACTION_PLAY_PAUSE = "com.example.voice.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.voice.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.example.voice.ACTION_PREVIOUS"
        const val ACTION_STOP = "com.example.voice.ACTION_STOP"
        const val ACTION_SEEK_TO = "com.example.voice.ACTION_SEEK_TO"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_SPEED = "extra_speed"
        const val EXTRA_ITEM_INDEX = "extra_item_index"
        const val EXTRA_TOTAL_ITEMS = "extra_total_items"
        const val EXTRA_CHUNK_INDEX = "extra_chunk_index"
        const val EXTRA_TOTAL_CHUNKS = "extra_total_chunks"
        const val EXTRA_PROGRESS_FRACTION = "extra_progress_fraction"
        const val EXTRA_SUB_TEXT = "extra_sub_text"
        const val EXTRA_DURATION_MS = "extra_duration_ms"

        fun startOrUpdate(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            speed: Float,
            itemIndex: Int = 0,
            totalItems: Int = 1,
            chunkIndex: Int = 0,
            totalChunks: Int = 1,
            progressFraction: Float = 0f,
            subText: String? = null,
            durationMs: Long = 0L
        ) {
            val intent = Intent(context, VoiceMediaPlaybackService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_SPEED, speed)
                putExtra(EXTRA_ITEM_INDEX, itemIndex)
                putExtra(EXTRA_TOTAL_ITEMS, totalItems)
                putExtra(EXTRA_CHUNK_INDEX, chunkIndex)
                putExtra(EXTRA_TOTAL_CHUNKS, totalChunks)
                putExtra(EXTRA_PROGRESS_FRACTION, progressFraction)
                putExtra(EXTRA_SUB_TEXT, subText)
                putExtra(EXTRA_DURATION_MS, durationMs)
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun stopPlaybackService(context: Context) {
            val intent = Intent(context, VoiceMediaPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.applicationContext.stopService(intent)
            }
        }
    }

    private lateinit var audioManager: AudioManager
    private lateinit var powerManager: PowerManager
    private var wakeLock: PowerManager.WakeLock? = null

    private var mediaSession: MediaSession? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var pausedDueToTransientLoss = false

    private var currentTitle: String = "Voice Learning"
    private var currentSubtitle: String = "Learning Academy"
    private var currentIsPlaying: Boolean = false
    private var currentSpeed: Float = 1.0f
    private var currentItemIndex: Int = 0
    private var currentTotalItems: Int = 1
    private var currentChunkIndex: Int = 0
    private var currentTotalChunks: Int = 1
    private var currentProgressFraction: Float = 0f
    private var currentSubText: String = "Voice Learning"
    private var currentDurationMs: Long = 0L

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                VoiceLearningManager.pausePlayback()
            }
        }
    }
    private var noisyReceiverRegistered = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                pausedDueToTransientLoss = false
                VoiceLearningManager.pausePlayback()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // Incoming phone call or critical system alarm
                if (VoiceLearningManager.playbackState.value.status == com.example.voice.model.VoicePlaybackStatus.PLAYING) {
                    pausedDueToTransientLoss = true
                    VoiceLearningManager.pausePlayback()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // For educational speech, pause briefly rather than ducking to prevent missed content
                if (VoiceLearningManager.playbackState.value.status == com.example.voice.model.VoicePlaybackStatus.PLAYING) {
                    pausedDueToTransientLoss = true
                    VoiceLearningManager.pausePlayback()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                if (pausedDueToTransientLoss) {
                    pausedDueToTransientLoss = false
                    VoiceLearningManager.resumePlayback()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        initWakeLock()
        createNotificationChannel()
        initMediaSession()
        registerNoisyReceiver()
    }

    private fun initWakeLock() {
        runCatching {
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "LearningAcademy:VoicePlaybackWakeLock"
            ).apply {
                setReferenceCounted(false)
            }
        }
    }

    private fun updateWakeLock(acquire: Boolean) {
        runCatching {
            if (acquire) {
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire(15 * 60 * 1000L) // 15-minute safety timeout
                }
            } else {
                if (wakeLock?.isHeld == true) {
                    wakeLock?.release()
                }
            }
        }
    }

    private fun registerNoisyReceiver() {
        if (!noisyReceiverRegistered) {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
    }

    private fun initMediaSession() {
        mediaSession = MediaSession(this, "LearningAcademyVoiceSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    if (requestAudioFocus()) {
                        VoiceLearningManager.resumePlayback()
                    }
                }

                override fun onPause() {
                    VoiceLearningManager.pausePlayback()
                }

                override fun onSkipToNext() {
                    VoiceLearningManager.nextItem()
                }

                override fun onSkipToPrevious() {
                    VoiceLearningManager.previousItem()
                }

                override fun onStop() {
                    stopActivePlayback()
                    stopForegroundAndSelf()
                }

                override fun onSeekTo(pos: Long) {
                    val duration = currentDurationMs.takeIf { it > 0 } ?: 60_000L
                    val frac = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    VoiceLearningManager.seekToProgressFraction(frac)
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                if (VoiceLearningManager.playbackState.value.status == com.example.voice.model.VoicePlaybackStatus.PLAYING) {
                    VoiceLearningManager.pausePlayback()
                } else if (requestAudioFocus()) {
                    VoiceLearningManager.resumePlayback()
                }
            }
            ACTION_NEXT -> VoiceLearningManager.nextItem()
            ACTION_PREVIOUS -> VoiceLearningManager.previousItem()
            ACTION_STOP -> {
                stopActivePlayback()
                stopForegroundAndSelf()
            }
            ACTION_START_OR_UPDATE, null -> {
                currentTitle = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: currentTitle
                currentSubtitle = intent?.getStringExtra(EXTRA_SUBTITLE)?.takeIf { it.isNotBlank() } ?: currentSubtitle
                currentIsPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, currentIsPlaying) ?: currentIsPlaying
                currentSpeed = intent?.getFloatExtra(EXTRA_SPEED, currentSpeed) ?: currentSpeed
                currentItemIndex = intent?.getIntExtra(EXTRA_ITEM_INDEX, currentItemIndex) ?: currentItemIndex
                currentTotalItems = intent?.getIntExtra(EXTRA_TOTAL_ITEMS, currentTotalItems)?.coerceAtLeast(1) ?: currentTotalItems
                currentChunkIndex = intent?.getIntExtra(EXTRA_CHUNK_INDEX, currentChunkIndex) ?: currentChunkIndex
                currentTotalChunks = intent?.getIntExtra(EXTRA_TOTAL_CHUNKS, currentTotalChunks)?.coerceAtLeast(1) ?: currentTotalChunks
                currentProgressFraction = intent?.getFloatExtra(EXTRA_PROGRESS_FRACTION, currentProgressFraction) ?: currentProgressFraction
                currentSubText = intent?.getStringExtra(EXTRA_SUB_TEXT)?.takeIf { it.isNotBlank() }
                    ?: if (currentTotalItems > 1) "Q ${currentItemIndex + 1} of $currentTotalItems" else "Voice Learning"
                currentDurationMs = intent?.getLongExtra(EXTRA_DURATION_MS, currentDurationMs) ?: currentDurationMs

                updateWakeLock(currentIsPlaying)

                if (currentIsPlaying && !hasAudioFocus) {
                    requestAudioFocus()
                }
                updateMediaSessionState()
                val notification = buildMediaNotification()
                startForeground(NOTIFICATION_ID, notification)
            }
        }
        return START_STICKY
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            audioFocusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        hasAudioFocus = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
    }

    private fun updateMediaSessionState() {
        val session = mediaSession ?: return
        val stateCode = if (currentIsPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val positionMs = if (currentDurationMs > 0L) {
            (currentProgressFraction * currentDurationMs).toLong().coerceAtLeast(0L)
        } else {
            (currentChunkIndex.toLong() * 3500L)
        }

        val playbackState = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackState.ACTION_STOP or
                    PlaybackState.ACTION_SEEK_TO
            )
            .setState(stateCode, positionMs, currentSpeed)
            .build()
        session.setPlaybackState(playbackState)

        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, currentSubtitle)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, currentSubText)
            .putLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER, (currentItemIndex + 1).toLong())
            .putLong(MediaMetadata.METADATA_KEY_NUM_TRACKS, currentTotalItems.toLong())
            .putLong(MediaMetadata.METADATA_KEY_DURATION, if (currentDurationMs > 0L) currentDurationMs else (currentTotalChunks.toLong() * 3500L))
            .build()
        session.setMetadata(metadata)
    }

    private fun buildMediaNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = servicePendingIntent(ACTION_PREVIOUS, 1)
        val playPauseIntent = servicePendingIntent(ACTION_PLAY_PAUSE, 2)
        val nextIntent = servicePendingIntent(ACTION_NEXT, 3)
        val stopIntent = servicePendingIntent(ACTION_STOP, 4)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val playPauseIcon = if (currentIsPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = if (currentIsPlaying) "Pause" else "Play"

        builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(currentTitle)
            .setContentText(currentSubtitle)
            .setSubText(currentSubText)
            .setContentIntent(openAppIntent)
            .setOngoing(currentIsPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setProgress(100, (currentProgressFraction * 100).toInt().coerceIn(0, 100), false)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous Question", prevIntent).build())
            .addAction(Notification.Action.Builder(playPauseIcon, playPauseLabel, playPauseIntent).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Next Question", nextIntent).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Stop Playback", stopIntent).build())

        mediaSession?.sessionToken?.let { token ->
            builder.style = Notification.MediaStyle()
                .setMediaSession(token)
                .setShowActionsInCompactView(0, 1, 2)
        }

        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, VoiceMediaPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.voice_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.voice_notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun stopForegroundAndSelf() {
        updateWakeLock(false)
        abandonAudioFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun stopActivePlayback() {
        if (VoiceLearningManager.hasActiveVoiceStudioSession()) {
            VoiceLearningManager.stopVoiceStudio()
        } else {
            VoiceLearningManager.stopPlayback()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // If playback is not active, clean up service; if playing, continue background execution
        if (!currentIsPlaying) {
            stopForegroundAndSelf()
        }
    }

    override fun onDestroy() {
        updateWakeLock(false)
        abandonAudioFocus()
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
