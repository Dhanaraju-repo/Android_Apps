package com.example.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Data-sync Foreground Service keeping active large PDF uploads (up to 3 GB) alive reliably
 * during backgrounding or screen-off periods with a live transfer progress notification.
 */
class PdfUploadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_OR_UPDATE, null -> {
                val fileName = intent?.getStringExtra(EXTRA_FILE_NAME) ?: "Uploading PDF"
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0)?.coerceIn(0, 100) ?: 0
                val statusText = intent?.getStringExtra(EXTRA_STATUS_TEXT) ?: "Streaming to Firebase Storage..."
                val notification = buildNotification(fileName, progress, statusText)
                ensureChannel()
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "startForeground note: ${e.message}")
                }
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun stopForegroundCompat() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "PDF Document Uploads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress for active large PDF uploads to Firebase Storage"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(fileName: String, progress: Int, statusText: String): Notification {
        ensureChannel()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(fileName)
            .setContentText(statusText)
            .setProgress(100, progress, progress <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val TAG = "PdfUploadFgService"
        private const val CHANNEL_ID = "large_pdf_upload_channel"
        private const val NOTIFICATION_ID = 4108
        private const val ACTION_START_OR_UPDATE = "com.example.action.PDF_UPLOAD_START_UPDATE"
        private const val ACTION_STOP = "com.example.action.PDF_UPLOAD_STOP"
        private const val EXTRA_FILE_NAME = "extra_file_name"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_STATUS_TEXT = "extra_status_text"

        fun startOrUpdate(context: Context, fileName: String, progressPercent: Float, statusText: String) {
            try {
                val appCtx = context.applicationContext
                val intent = Intent(appCtx, PdfUploadForegroundService::class.java).apply {
                    action = ACTION_START_OR_UPDATE
                    putExtra(EXTRA_FILE_NAME, fileName)
                    putExtra(EXTRA_PROGRESS, progressPercent.toInt().coerceIn(0, 100))
                    putExtra(EXTRA_STATUS_TEXT, statusText)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to update foreground upload service: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                val appCtx = context.applicationContext
                val intent = Intent(appCtx, PdfUploadForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                appCtx.stopService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to stop foreground upload service: ${e.message}")
            }
        }
    }
}
