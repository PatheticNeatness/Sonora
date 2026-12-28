package com.sonora.music.download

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sonora.music.MainActivity
import com.sonora.music.SonoraApp
import com.sonora.music.ui.stringsFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps playlist and song downloads alive when Sonora is minimized, unwindowed, or the screen
 * turns off, showing a quiet ongoing progress notification until the download queue empties.
 */
class DownloadForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeLockAcquiredAt = 0L
    private var lastStartId = -1
    private var lastNotifyAt = 0L
    private var lastTrackKey: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val downloads = (application as SonoraApp).container.downloads
        val snapshot = downloads.active.value
        val initialNotif = buildNotification(snapshot)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, initialNotif)
        }

        acquireOrRenewWakeLock()

        if (collectorJob == null || collectorJob?.isActive != true) {
            collectorJob = serviceScope.launch {
                downloads.active.collect { map ->
                    val pending = map.values.filter {
                        it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED
                    }
                    if (pending.isEmpty()) {
                        stopForegroundAndSelf(force = false)
                        return@collect
                    }
                    acquireOrRenewWakeLock()
                    val running = pending.firstOrNull { it.status == DownloadStatus.RUNNING } ?: pending.first()
                    val now = System.currentTimeMillis()
                    if (running.trackKey != lastTrackKey || now - lastNotifyAt >= 450L) {
                        lastTrackKey = running.trackKey
                        lastNotifyAt = now
                        val mgr = getSystemService(NotificationManager::class.java)
                        mgr?.notify(NOTIF_ID, buildNotification(map))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForegroundAndSelf(force = true)
    }

    override fun onDestroy() {
        collectorJob?.cancel()
        collectorJob = null
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopForegroundAndSelf(force: Boolean) {
        collectorJob?.cancel()
        collectorJob = null
        releaseWakeLock()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        if (force || lastStartId == -1) {
            stopSelf()
        } else {
            stopSelf(lastStartId)
        }
    }

    private fun acquireOrRenewWakeLock() {
        val now = System.currentTimeMillis()
        val current = wakeLock
        if (current?.isHeld == true && now - wakeLockAcquiredAt < WAKE_LOCK_RENEW_MS) return
        try {
            val lock = current ?: run {
                val pm = getSystemService(PowerManager::class.java) ?: return
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sonora:downloads").apply {
                    setReferenceCounted(false)
                    wakeLock = this
                }
            }
            lock.acquire(WAKE_LOCK_TIMEOUT_MS)
            wakeLockAcquiredAt = now
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        wakeLockAcquiredAt = 0L
    }

    private fun buildNotification(active: Map<String, DownloadProgress>): Notification {
        val strings = stringsFor((application as SonoraApp).container.prefs.settings.value.language)
        val pending = active.values.filter {
            it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED
        }
        val running = pending.firstOrNull { it.status == DownloadStatus.RUNNING } ?: pending.firstOrNull()
        val remaining = pending.size
        val percent = ((running?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)

        val title = when {
            running != null -> strings.downloadingTitleNotification(running.track.title)
            else -> strings.preparingDownloadsNotification
        }
        val text = buildString {
            if (running != null && running.status == DownloadStatus.RUNNING) {
                append("$percent%")
                if (remaining > 1) append(" · ${strings.moreInQueueNotification(remaining - 1)}")
            } else if (remaining > 0) {
                append(strings.songsQueuedNotification(remaining))
            } else {
                append(strings.finishingUpNotification)
            }
        }

        val openApp = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp)
            .setProgress(100, percent, running == null || running.status == DownloadStatus.QUEUED)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows progress while songs and playlists are downloading in the background."
            setShowBadge(false)
        }
        mgr.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "sonora_downloads"
        private const val NOTIF_ID = 2042
        private const val WAKE_LOCK_TIMEOUT_MS = 30L * 60L * 1000L
        private const val WAKE_LOCK_RENEW_MS = 20L * 60L * 1000L

        fun ensureRunning(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context.applicationContext,
                    Intent(context.applicationContext, DownloadForegroundService::class.java),
                )
            } catch (_: Exception) {
            }
        }
    }
}
