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
import android.os.SystemClock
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
        private const val NOTIFY_MIN_INTERVAL_MS = 500L
    }

    private data class ActiveSnapshot(
        val downloading: List<DownloadEntity>,
        val queuedCount: Int
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var isForegroundStarted = false
    private var lastNotifyElapsedMs = 0L
    private var lastActiveCount = -1
    private var lastQueuedCount = -1

    private val notificationManager: NotificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    private val openPendingIntent: PendingIntent by lazy {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
        PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val pausePendingIntent: PendingIntent by lazy {
        val pauseIntent = Intent(this, DownloadForegroundService::class.java).apply {
            action = ACTION_PAUSE_ALL
        }
        PendingIntent.getService(
            this,
            101,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val cancelPendingIntent: PendingIntent by lazy {
        val cancelIntent = Intent(this, DownloadForegroundService::class.java).apply {
            action = ACTION_CANCEL_ALL
        }
        PendingIntent.getService(
            this,
            102,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val coordinator = (application as RedFlowApplication).container.downloadCoordinator

        // Гарантовано переводимо сервіс у foreground до будь-якої зупинки,
        // щоб унеможливити ForegroundServiceDidNotStartInTimeException на Android 8+.
        if (!isForegroundStarted) {
            val initialNotification = buildNotification(
                activeList = emptyList(),
                queuedCount = 0
            )
            startForegroundCompat(initialNotification)
            isForegroundStarted = true
        }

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

        if (monitorJob == null || monitorJob?.isActive != true) {
            monitorJob = serviceScope.launch {
                coordinator.activeDownloads
                    .map { activeItems ->
                        ActiveSnapshot(
                            downloading = activeItems.filter { it.status == DownloadStatus.DOWNLOADING },
                            queuedCount = activeItems.count { it.status == DownloadStatus.QUEUED }
                        )
                    }
                    .flowOn(Dispatchers.Default)
                    .collectLatest { snapshot ->
                        if (snapshot.downloading.isEmpty() && snapshot.queuedCount == 0) {
                            stopSelfSafely()
                        } else {
                            val now = SystemClock.elapsedRealtime()
                            val countChanged = snapshot.downloading.size != lastActiveCount ||
                                snapshot.queuedCount != lastQueuedCount
                            if (countChanged || now - lastNotifyElapsedMs >= NOTIFY_MIN_INTERVAL_MS) {
                                lastNotifyElapsedMs = now
                                lastActiveCount = snapshot.downloading.size
                                lastQueuedCount = snapshot.queuedCount
                                val notification = buildNotification(
                                    activeList = snapshot.downloading,
                                    queuedCount = snapshot.queuedCount
                                )
                                notificationManager.notify(NOTIFICATION_ID, notification)
                            }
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
            .setContentIntent(openPendingIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.notif_action_pause_all),
                pausePendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notif_action_cancel_all),
                cancelPendingIntent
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
        monitorJob?.cancel()
        monitorJob = null
        lastActiveCount = -1
        lastQueuedCount = -1
        if (isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            isForegroundStarted = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        monitorJob = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
