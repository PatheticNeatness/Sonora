package com.sonora.music.download

import androidx.media3.common.C
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.core.downloadFor
import com.sonora.music.core.downloadIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

internal class OfflineLicenseFailure(cause: Throwable? = null) :
    IOException("Could not obtain the required offline license.", cause)

internal fun OfflineTrack.needsLicenseFor(account: Int) =
    requiresOnlineLicense && (track.libraryScope == null || track.libraryScope == account)

internal fun List<OfflineTrack>.pendingLicenses(tracks: List<Track>?, account: Int): List<OfflineTrack> {
    val candidates = if (tracks == null) this else {
        val index = downloadIndex()
        tracks.mapNotNull { index.downloadFor(it) }
    }
    return candidates.filter { it.needsLicenseFor(account) }.distinctBy { it.dirName }
}

/**
 * Widevine reports C.TIME_UNSET when a persistent license omits a duration policy (some legacy
 * Apple AAC tracks do), which means unrestricted rather than expired. A value of 0 means the
 * keys (or playback period) have actually expired.
 */
internal fun offlineLicenseExpired(licenseSeconds: Long, playbackSeconds: Long): Boolean {
    fun expired(seconds: Long) = seconds != C.TIME_UNSET && seconds <= 0L
    return expired(licenseSeconds) || expired(playbackSeconds)
}

internal data class LicenseReport(val requested: Int, val failed: Int)

/**
 * Register an entire pass before waiting for the device. Overlapping passes share each
 * directory's result, even a refusal. Cancellation leaves unfinished work for the other
 * caller. No result survives the last interested caller, so a later retry is always fresh.
 */
internal class LicenseChecks {
    private class Attempt(var users: Int = 0, var result: Result<Unit>? = null)
    private data class Key(val account: Int, val directory: String, val replaceAudio: Boolean)
    private val attempts = mutableMapOf<Key, Attempt>()
    private val device = Mutex()

    suspend fun <T> exclusive(block: suspend () -> T): T = device.withLock { block() }

    suspend fun run(
        entries: List<OfflineTrack>,
        account: Int,
        check: suspend (OfflineTrack) -> Unit,
        replaceAudio: Boolean = false,
        onStart: (OfflineTrack) -> Unit = {},
        onResult: (OfflineTrack, Result<Unit>) -> Unit = { _, _ -> },
    ): LicenseReport {
        val work = entries.distinctBy { it.dirName }.map { entry ->
            // Background retries cannot satisfy an explicit request for a new copy.
            val key = Key(account, entry.dirName, replaceAudio)
            val attempt = synchronized(attempts) { attempts.getOrPut(key) { Attempt() }.also { it.users++ } }
            Triple(entry, key, attempt)
        }
        var failed = 0
        try {
            for ((entry, _, attempt) in work) {
                currentCoroutineContext().ensureActive()
                val result = exclusive {
                    onStart(entry)
                    attempt.result ?: try {
                        Result.success(check(entry))
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        Result.failure<Unit>(error)
                    }.also { attempt.result = it }
                }
                if (result.isFailure) failed++
                onResult(entry, result)
            }
            return LicenseReport(work.size, failed)
        } finally {
            synchronized(attempts) {
                for ((_, key, attempt) in work) {
                    if (--attempt.users == 0) attempts.remove(key)
                }
            }
        }
    }
}

/** A new protected download cannot be committed with an absent main or intro license. */
internal suspend fun requireOfflineLicenses(
    main: String,
    intro: String?,
    acquire: suspend (String) -> String,
): Pair<String, String?> {
    suspend fun required(pssh: String): String {
        currentCoroutineContext().ensureActive()
        if (pssh.isBlank()) throw OfflineLicenseFailure()
        val id = try {
            acquire(pssh)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw OfflineLicenseFailure(error)
        }
        return id.takeIf { it.isNotBlank() } ?: throw OfflineLicenseFailure()
    }
    return required(main) to intro?.let { required(it) }
}

/** Save each issued license immediately so an intro failure doesn't lose the main license. */
internal suspend fun OfflineTrack.requestMissingLicenses(
    acquire: suspend (String) -> String,
    persist: (OfflineTrack) -> Unit,
) {
    if (!requiresOnlineLicense) return
    var saved = this
    if (mainKeySetId.isNullOrBlank()) {
        saved = saved.copy(mainKeySetId = acquire(requireNotNull(mainPssh)))
        persist(saved)
    }
    if (saved.requiresOnlineLicense) {
        currentCoroutineContext().ensureActive()
        persist(saved.copy(introKeySetId = acquire(requireNotNull(introPssh))))
    }
}

private const val LEGACY_NOTICE = "Full audio saved locally · brief license check needed on play"

/** Merge only license fields. The user may have edited the cover or replaced the download. */
internal fun List<OfflineTrack>.mergeLicenseUpdate(licensed: OfflineTrack): List<OfflineTrack> {
    val index = indexOfFirst { it.dirName == licensed.dirName }
    if (index < 0) throw IOException("Download removed")
    val current = this[index]
    val note = if (current.note == LEGACY_NOTICE) null else current.note?.removeSuffix(" · $LEGACY_NOTICE")
    val updated = current.copy(
        mainKeySetId = licensed.mainKeySetId,
        introKeySetId = licensed.introKeySetId,
        note = if (licensed.requiresOnlineLicense) current.note else note,
    )
    return toMutableList().apply { set(index, updated) }
}
