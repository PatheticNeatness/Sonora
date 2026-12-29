package com.sonora.music.data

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
 * Keeps manual library and playlist synchronizations alive while Sonora is minimized or the device
 * is locked, displaying a low-priority ongoing progress notification until syncing finishes.
 */
class SyncForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeLockAcquiredAt = 0L
    private var lastStartId = -1
    private var lastNotifyAt = 0L
    private var lastPrimaryKey: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val sync = (application as SonoraApp).container.sync
        val initialNotif = buildNotification(sync.activeTasks.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, initialNotif)
        }
        acquireOrRenewWakeLock()

        if (collectorJob == null || collectorJob?.isActive != true) {
            collectorJob = serviceScope.launch {
                sync.activeTasks.collect { tasks ->
                    if (tasks.isEmpty()) {
                        stopForegroundAndSelf(force = false)
                        return@collect
                    }
                    acquireOrRenewWakeLock()
                    val primary = tasks.values.first()
                    val now = System.currentTimeMillis()
                    if (primary.key != lastPrimaryKey || now - lastNotifyAt >= 350L) {
                        lastPrimaryKey = primary.key
                        lastNotifyAt = now
                        val mgr = getSystemService(NotificationManager::class.java)
                        mgr?.notify(NOTIF_ID, buildNotification(tasks))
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
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sonora:sync").apply {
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
        } finally {
            wakeLock = null
            wakeLockAcquiredAt = 0L
        }
    }

    private fun buildNotification(tasks: Map<String, SyncTaskState>): Notification {
        val language = (application as SonoraApp).container.prefs.settings.value.language
        val strings = stringsFor(language)
        val primary = tasks.values.firstOrNull()
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pct = primary?.progress?.let { (it.coerceIn(0f, 1f) * 100).toInt() }
        val indeterminate = pct == null || pct <= 0
        val title = primary?.label ?: strings.syncNotificationTitle
        val contentText = buildString {
            if (pct != null && pct > 0) append("$pct%")
            if (tasks.size > 1) {
                if (isNotEmpty()) append(" · ")
                append("+${tasks.size - 1}")
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .apply { if (contentText.isNotBlank()) setContentText(contentText) }
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setProgress(100, pct ?: 0, indeterminate)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val strings = stringsFor((application as SonoraApp).container.prefs.settings.value.language)
        val channel = NotificationChannel(
            CHANNEL_ID,
            strings.syncNotificationChannel,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        mgr.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "sonora_sync"
        private const val NOTIF_ID = 4202
        private const val WAKE_LOCK_TIMEOUT_MS = 10 * 60 * 1000L
        private const val WAKE_LOCK_RENEW_MS = 5 * 60 * 1000L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context.applicationContext,
                    Intent(context.applicationContext, SyncForegroundService::class.java),
                )
            } catch (_: Exception) {
            }
        }
    }
}
