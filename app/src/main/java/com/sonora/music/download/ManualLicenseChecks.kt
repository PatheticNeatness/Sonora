package com.sonora.music.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.sonora.music.MainActivity
import com.sonora.music.core.NetworkState
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.core.downloadFor
import com.sonora.music.core.downloadIndex
import com.sonora.music.ui.TaktStrings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal class DownloadRemovedException : java.io.IOException("Download removed")

internal data class LicenseEnqueueResult(val queued: Int = 0, val alreadyRunning: Boolean = false)

/** Only directory names and counters are persisted. Song metadata always comes from the live index. */
@Serializable
internal data class LicenseQueue(
    val account: Int,
    val dirs: List<String>,
    val done: Int = 0,
    val failed: Int = 0,
) {
    fun append(entries: List<OfflineTrack>): LicenseQueue =
        copy(dirs = (dirs + entries.map { it.dirName }).distinct())

    fun advance(success: Boolean): LicenseQueue =
        copy(done = done + 1, failed = failed + if (success) 0 else 1)

    fun remaining(saved: List<OfflineTrack>): List<OfflineTrack> {
        val index = saved.associateBy { it.dirName }
        return dirs.drop(done).mapNotNull(index::get)
    }
}

internal enum class LicenseStep { WAITING, QUEUED, CHECKING }

internal class LicenseRows(entries: List<OfflineTrack>, offset: Int = 0) {
    private val byTrack = entries.downloadIndex()
    private val positions = entries.mapIndexed { i, entry -> entry.dirName to (i + offset) }.toMap()
    fun position(track: Track): Int? = byTrack.downloadFor(track)?.let { positions[it.dirName] }
}

internal data class LicenseProgress(
    val rows: LicenseRows,
    val total: Int,
    val done: Int,
    val step: LicenseStep,
    val current: String? = null,
) {
    fun stepFor(track: Track): LicenseStep? {
        val index = rows.position(track) ?: return null
        return when {
            index < done -> null
            step == LicenseStep.WAITING -> step
            index == done -> step
            else -> LicenseStep.QUEUED
        }
    }
}

internal data class LicenseNotificationContent(val title: String, val text: String)

/** Puts the song currently being repaired in the notification title so it stays visible. */
internal fun licenseNotificationContent(state: LicenseProgress, strings: TaktStrings): LicenseNotificationContent {
    val actionTitle = strings.checkOfflineLicenses
    val song = state.current?.takeIf { it.isNotBlank() }
    val progress = "${state.done}/${state.total}"
    val title = if (state.step == LicenseStep.CHECKING && song != null) song else actionTitle
    val text = when (state.step) {
        LicenseStep.WAITING -> "$progress · ${strings.waitingForInternet}"
        LicenseStep.CHECKING -> "$progress · ${if (song != null) actionTitle else strings.checkingOfflineLicenses}"
        LicenseStep.QUEUED -> "$progress · ${strings.queued}"
    }
    return LicenseNotificationContent(title, text)
}

/** One durable manual queue for Downloads and every playlist. The periodic pass uses
 * the same LicenseChecks instance, so both jobs can wait for the same request. */
internal class ManualLicenseChecks(
    private val context: Context,
    private val checks: LicenseChecks,
    private val saved: () -> List<OfflineTrack>,
    private val account: () -> Int?,
    private val strings: () -> TaktStrings,
    private val retry: suspend (OfflineTrack, Int) -> Unit,
) {
    private val storage by lazy { context.getSharedPreferences("manual_license_checks", Context.MODE_PRIVATE) }
    private val lock = Any()
    private val worker = Mutex()
    private var queue: LicenseQueue? = null
    private val _progress = MutableStateFlow<LicenseProgress?>(null)
    val progress = _progress.asStateFlow()
    private val _reports = MutableSharedFlow<LicenseReport>(extraBufferCapacity = 1)
    val reports = _reports.asSharedFlow()
    private var lastNotification = 0L
    private var lastNotificationKey: String? = null

    fun restore() = synchronized(lock) {
        val previous = storage.getString("queue", null)?.let {
            runCatching { Json.decodeFromString<LicenseQueue>(it) }.getOrNull()
        } ?: return@synchronized
        if (previous.account != account()) clear()
        else publish(previous, previous.remaining(saved()), restoring = true)
    }

    fun accountChanged() = synchronized(lock) {
        if (queue != null && queue?.account != account()) clear()
    }

    fun enqueue(tracks: List<Track>?): LicenseEnqueueResult = synchronized(lock) {
        val user = account() ?: return LicenseEnqueueResult()
        val activeQueue = queue
        if (activeQueue != null && activeQueue.account == user) {
            return LicenseEnqueueResult(alreadyRunning = true)
        }
        val items = saved().pendingLicenses(tracks, user)
        if (items.isEmpty()) return LicenseEnqueueResult()
        val previous = LicenseQueue(user, emptyList())
        val next = previous.append(items)
        publish(next, next.remaining(saved()))
        LicenseEnqueueResult(queued = items.size)
    }

    private fun publish(batch: LicenseQueue, remaining: List<OfflineTrack>, restoring: Boolean = false) {
        if (remaining.isEmpty()) return clear()
        val next = batch.copy(dirs = batch.dirs.take(batch.done) + remaining.map { it.dirName })
        val existing = _progress.value
        val step = when {
            !NetworkState.isOnline(context) -> LicenseStep.WAITING
            existing?.step == LicenseStep.CHECKING -> LicenseStep.CHECKING
            else -> LicenseStep.QUEUED
        }
        // A previous job could be between its final queue read and jobFinished().
        // Replace that job only for a fresh request, never while restoring a running job.
        if (!OfflineLicenseJobService.scheduleManual(context, replace = !restoring && queue == null)) {
            if (restoring) return
            throw java.io.IOException("Android could not schedule the license check.")
        }
        queue = next
        save(next)
        val rows = LicenseRows(remaining, next.done)
        _progress.value = LicenseProgress(rows, next.dirs.size, next.done, step, existing?.current)
        notifyProgress(force = true)
    }

    private fun save(batch: LicenseQueue) {
        storage.edit().putString("queue", Json.encodeToString(batch)).apply()
    }

    private fun clear() {
        queue = null
        storage.edit().remove("queue").apply()
        _progress.value = null
        lastNotificationKey = null
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION)
    }

    private class Pause : Exception()

    /** Return true when Android should retry after connectivity is restored. */
    suspend fun drain(): Boolean = worker.withLock {
        try {
            while (true) {
                val batch = synchronized(lock) { queue } ?: break
                val pending = batch.remaining(saved())
                if (batch.account != account() || pending.isEmpty()) {
                    synchronized(lock) { if (queue === batch) clear() }
                    continue
                }
                checks.run(pending, batch.account, { entry ->
                    if (!NetworkState.isOnline(context)) throw Pause()
                    retry(entry, batch.account)
                }, replaceAudio = true, onResult = { entry, result ->
                    val error = result.exceptionOrNull()
                    if (error is Pause || (error != null && !NetworkState.isOnline(context))) throw Pause()
                    val removedByUser = error is DownloadRemovedException
                    synchronized(lock) {
                        val current = queue ?: return@synchronized
                        if (current.account != batch.account) return@synchronized
                        val position = if (current.dirs.getOrNull(current.done) == entry.dirName) current.done
                            else current.dirs.indexOf(entry.dirName)
                        if (position < current.done) return@synchronized
                        val next = current.copy(done = position).advance(result.isSuccess || removedByUser)
                        if (next.done == next.dirs.size) {
                            clear()
                            _reports.tryEmit(LicenseReport(next.done, next.failed))
                            showNotification(strings().checkOfflineLicenses, strings().licenseCheckResult(next.done, next.failed), null)
                        } else {
                            queue = next
                            save(next)
                            _progress.value = _progress.value?.copy(done = next.done, current = null, step = LicenseStep.QUEUED)
                            notifyProgress()
                        }
                    }
                }, onStart = { entry ->
                    synchronized(lock) {
                        val song = listOf(entry.track.title, entry.track.artist)
                            .filter { it.isNotBlank() }
                            .joinToString(" — ")
                        _progress.value = _progress.value?.copy(current = song, step = LicenseStep.CHECKING)
                        notifyProgress()
                    }
                })
            }
            false
        } catch (_: Pause) {
            true
        } finally {
            synchronized(lock) {
                if (queue == null) {
                    _progress.value = null
                } else {
                    val step = if (NetworkState.isOnline(context)) LicenseStep.QUEUED else LicenseStep.WAITING
                    _progress.value = _progress.value?.copy(step = step, current = null)
                    notifyProgress(force = true)
                }
            }
        }
    }

    private fun notifyProgress(force: Boolean = false) {
        val state = _progress.value ?: return
        val now = SystemClock.elapsedRealtime()
        val stateKey = "${state.step}|${state.done}|${state.total}|${state.current}"
        if (!force && stateKey == lastNotificationKey && now - lastNotification < 500) return
        lastNotification = now
        lastNotificationKey = stateKey
        val content = licenseNotificationContent(state, strings())
        showNotification(content.title, content.text, state)
    }

    @Suppress("MissingPermission")
    private fun showNotification(title: String, text: String, state: LicenseProgress?) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        val channel = "offline_licenses"
        manager.createNotificationChannel(NotificationChannel(channel, strings().checkOfflineLicenses, NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, NOTIFICATION,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title).setContentText(text).setContentIntent(open)
            .setOnlyAlertOnce(true).setSilent(true).setOngoing(state != null).setAutoCancel(state == null)
        if (state != null) builder.setProgress(state.total, state.done, false)
        else builder.setTimeoutAfter(30_000)
        try {
            manager.notify(NOTIFICATION, builder.build())
        } catch (_: SecurityException) {
            // Permission may have been revoked while the job was running.
        }
    }

    private companion object { const val NOTIFICATION = 2043 }
}
