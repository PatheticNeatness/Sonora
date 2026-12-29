package com.sonora.music.playback

import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.Track
import com.sonora.music.data.MusicDiskCache
import com.sonora.music.transcode.WidevineDecryptionSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import okhttp3.OkHttpClient

/**
 * Settles whether a library-only song (blank playParams, no catalog relationship) is actually
 * blocked in the current region.
 *
 * Metadata alone cannot tell the difference: some deleted/region-locked uploads still resolve to
 * a catalog HLS asset, and only Apple's license endpoint rejects Widevine for some of them.
 * So we resolve the same stream the player would use and ask Apple for a license once, then cache
 * the verdict so list refreshes stay cheap.
 */
class RegionAvailabilityChecker(
    private val hls: AppleHlsResolver,
    private val sessionStore: SessionStore,
    private val authManager: AppleAuthManager,
    private val httpClient: OkHttpClient,
    diskCache: MusicDiskCache? = null,
) {
    @Serializable
    private data class Verdict(val unavailable: Boolean, val checkedAt: Long)

    private val lock = Mutex()
    private val verdicts = mutableMapOf<String, Verdict>()
    private val undecidedUntil = mutableMapOf<String, Long>()
    private var loaded = false
    private val disk = diskCache?.subCache("region_verdicts", maxFiles = 1)
    private val verdictsSerializer = MapSerializer(String.serializer(), Verdict.serializer())

    suspend fun isRegionUnavailable(track: Track, storefront: String): Boolean = withContext(Dispatchers.IO) {
        val session = sessionStore.current ?: return@withContext false
        val key = "${track.libraryId ?: track.id}|${storefront.lowercase()}|${session.mediaUserToken.hashCode()}"
        val now = System.currentTimeMillis()
        val cachedState = lock.withLock {
            loadLocked()
            val verdict = verdicts[key]?.takeIf { now - it.checkedAt < VERDICT_TTL_MS }
            if (verdict != null) {
                verdict.unavailable
            } else {
                val backoff = undecidedUntil[key]
                if (backoff != null && now < backoff) false else null
            }
        }
        if (cachedState != null) return@withContext cachedState

        val unavailable = probe(track)
        if (unavailable == null) {
            // Back off undecided probes (offline, timeouts, uploaded local files) so 45-second
            // background cache verification does not re-probe them continuously.
            lock.withLock {
                undecidedUntil[key] = System.currentTimeMillis() + UNDECIDED_RETRY_MS
                if (undecidedUntil.size > MAX_VERDICTS) {
                    val cutoff = System.currentTimeMillis()
                    undecidedUntil.entries.removeAll { it.value <= cutoff }
                }
            }
            return@withContext false
        }
        lock.withLock {
            loadLocked()
            undecidedUntil.remove(key)
            verdicts[key] = Verdict(unavailable, System.currentTimeMillis())
            persistLocked()
        }
        unavailable
    }

    /** Returns true/false for a definite verdict, or null when the check could not decide. */
    private suspend fun probe(track: Track): Boolean? {
        val stream = try {
            hls.prepareOnline(track, qualityOverride = AudioQuality.HIGH)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            return when {
                error is FullPlaybackUnavailable &&
                    error !is FairPlayOnlyHlsAsset &&
                    error.message?.contains("No Widevine HLS asset") == true -> true
                else -> null
            }
        }
        return try {
            WidevineDecryptionSession.open(
                adamId = stream.licenseAdamId,
                pssh = stream.mainPssh,
                isLibrary = stream.licenseIsLibrary,
                sessionStore = sessionStore,
                authManager = authManager,
                http = httpClient,
            ).use { false }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            if (isRegionLicenseRejection(error)) true else null
        }
    }

    private fun isRegionLicenseRejection(error: Throwable): Boolean {
        var current: Throwable? = error
        val seen = mutableSetOf<Throwable>()
        while (current != null && seen.add(current)) {
            val message = current.message.orEmpty()
            if (message.contains("-1002") || message.contains("rejected Widevine license", ignoreCase = true)) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        val saved = disk?.read(VERDICTS_KEY, verdictsSerializer)?.value ?: return
        val cutoff = System.currentTimeMillis() - VERDICT_TTL_MS
        verdicts.putAll(saved.filterValues { it.checkedAt >= cutoff })
    }

    private fun persistLocked() {
        val cutoff = System.currentTimeMillis() - VERDICT_TTL_MS
        verdicts.entries.removeAll { it.value.checkedAt < cutoff }
        if (verdicts.size > MAX_VERDICTS) {
            val excess = verdicts.size - MAX_VERDICTS
            verdicts.entries
                .sortedBy { it.value.checkedAt }
                .take(excess)
                .map { it.key }
                .forEach { verdicts.remove(it) }
        }
        disk?.write(VERDICTS_KEY, verdicts.toMap(), verdictsSerializer)
    }

    companion object {
        private const val VERDICTS_KEY = "verdicts_v1"
        private const val VERDICT_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val UNDECIDED_RETRY_MS = 10L * 60 * 1000
        private const val MAX_VERDICTS = 2000
    }
}
