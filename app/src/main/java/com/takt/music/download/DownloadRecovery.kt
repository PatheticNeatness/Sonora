package com.takt.music.download

import com.takt.music.core.OfflineTrack
import com.takt.music.core.Track
import com.takt.music.core.downloadFor
import com.takt.music.core.downloadIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

@Serializable
internal data class PendingDownload(val track: Track, val previousDir: String?, val account: Int?)

/** The committed index wins if Android killed the process between commit and queue cleanup. */
internal class DownloadQueueStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }

    fun restore(account: Int?, saved: List<OfflineTrack>): List<PendingDownload> {
        if (!file.exists()) return emptyList()
        val index = saved.downloadIndex()
        return json.decodeFromString<List<PendingDownload>>(file.readText()).filter {
            it.account == account && it.track.stableKey.isNotBlank() &&
                index.downloadFor(it.track)?.dirName == it.previousDir
        }.distinctBy { it.track.stableKey }
    }

    fun save(items: List<PendingDownload>) {
        if (items.isEmpty()) {
            Files.deleteIfExists(file.toPath())
            return
        }
        // Refresh signed stream URLs after a restart. Never persist session credentials.
        val temp = File(file.parentFile, file.name + ".tmp")
        try {
            temp.bufferedWriter().use { writer ->
                writer.write("[")
                items.forEachIndexed { index, item ->
                    if (index > 0) writer.write(",")
                    writer.write(json.encodeToString(item.copy(track = item.track.copy(enhancedHls = null))))
                }
                writer.write("]")
            }
            Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}

/** Pause the queue after a long outage instead of failing every remaining song. */
internal class DownloadConnection(
    private val online: () -> Boolean,
    private val validated: () -> Boolean,
    private val now: () -> Long,
) {
    suspend fun run(
        waiting: (Boolean) -> Unit,
        checkAccount: () -> Unit,
        pause: suspend () -> Unit,
        transfer: suspend () -> Unit,
    ) {
        var recoveries = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            checkAccount()
            if (!online() || (recoveries > 0 && !validated())) {
                waiting(true)
                var start = now()
                var onlineSince: Long? = null
                while (true) {
                    checkAccount()
                    // Some VPNs and private DNS setups never report VALIDATED.
                    val current = now()
                    if (online()) {
                        val since = onlineSince ?: current.also { onlineSince = it }
                        if (validated() || current - since >= 30_000L) break
                    } else {
                        onlineSince = null
                    }
                    if (current - start >= 15 * 60_000L) {
                        pause()
                        start = now()
                        onlineSince = null
                        continue
                    }
                    delay(3_000L)
                }
            }
            waiting(false)
            try {
                transfer()
                return
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                // A network switch may already be complete when the old socket fails.
                // Keep server, storage and license rejections on their existing budgets.
                if (!isTransferFailure(error) || recoveries >= 2) throw error
                if (online() && validated() && !isSocketInterruption(error)) throw error
                waiting(true)
                delay(if (recoveries++ == 0) 5_000L else 15_000L)
            }
        }
    }
}
