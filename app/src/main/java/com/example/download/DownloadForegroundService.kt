package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.RedFlowApplication
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground Service (dataSync), що підтримує роботу менеджера завантажень у фоні
 * та відображає живий прогрес, швидкість і швидкі дії у шторці сповіщень Android.
 */
class DownloadForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "redflow_downloads_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START_MONITOR = "com.example.action.START_MONITOR"
        const val ACTION_PAUSE_ALL = "com.example.action.PAUSE_ALL"
        const val ACTION_CANCEL_ALL = "com.example.action.CANCEL_ALL"
        const val EXTRA_OPEN_DOWNLOADS = "extra_open_downloads"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var isForegroundStarted = false

    private val notificationManager: NotificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val coordinator = (application as RedFlowApplication).container.downloadCoordinator

        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                coordinator.pauseAll()
                stopSelfSafely()
                return START_NOT_STICKY
            }
            ACTION_CANCEL_ALL -> {
                coordinator.cancelAllActive()
                stopSelfSafely()
                return START_NOT_STICKY
            }
        }

        if (!isForegroundStarted) {
            val initialNotification = buildNotification(
                activeList = emptyList(),
                queuedCount = 0
            )
            startForegroundCompat(initialNotification)
            isForegroundStarted = true
        }

        if (monitorJob == null) {
            monitorJob = serviceScope.launch {
                coordinator.allDownloads.collectLatest { allItems ->
                    val downloading = allItems.filter { it.status == DownloadStatus.DOWNLOADING }
                    val queued = allItems.filter { it.status == DownloadStatus.QUEUED }

                    if (downloading.isEmpty() && queued.isEmpty()) {
                        stopSelfSafely()
                    } else {
                        val notification = buildNotification(downloading, queued.size)
                        notificationManager.notify(NOTIFICATION_ID, notification)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        activeList: List<DownloadEntity>,
        queuedCount: Int
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, DownloadForegroundService::class.java).apply {
            action = ACTION_PAUSE_ALL
        }
        val pausePending = PendingIntent.getService(
            this,
            101,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, DownloadForegroundService::class.java).apply {
            action = ACTION_CANCEL_ALL
        }
        val cancelPending = PendingIntent.getService(
            this,
            102,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val totalActiveCount = activeList.size + queuedCount
        val totalSpeed = activeList.sumOf { it.speedBytesPerSec }
        val knownTotals = activeList.filter { it.totalBytes > 0L }
        val overallProgress = if (knownTotals.isNotEmpty()) {
            val done = knownTotals.sumOf { it.downloadedBytes }
            val total = knownTotals.sumOf { it.totalBytes }.coerceAtLeast(1L)
            ((done * 100L) / total).toInt().coerceIn(0, 100)
        } else {
            -1
        }

        val title = if (totalActiveCount > 0) {
            getString(R.string.notif_title_active, totalActiveCount)
        } else {
            getString(R.string.notif_title_done)
        }

        val firstTitle = activeList.firstOrNull()?.fileName ?: ""
        val speedText = if (totalSpeed > 0L) FormatUtils.formatSpeed(totalSpeed) else "підготовка…"
        val subtitle = buildString {
            if (overallProgress >= 0) append("$overallProgress% • ")
            append(speedText)
            if (queuedCount > 0) append(" • у черзі: $queuedCount")
            if (firstTitle.isNotBlank()) append("\n$firstTitle")
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.notif_action_pause_all),
                pausePending
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notif_action_cancel_all),
                cancelPending
            )

        if (overallProgress >= 0) {
            builder.setProgress(100, overallProgress, false)
        } else {
            builder.setProgress(100, 0, true)
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun stopSelfSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        isForegroundStarted = false
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
