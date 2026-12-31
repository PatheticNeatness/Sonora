package com.takt.music.download

import com.takt.music.core.AudioQuality
import com.takt.music.core.NetworkState
import com.takt.music.playback.FullPlaybackUnavailable
import com.takt.music.playback.LosslessLicenseUnavailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.IOException

private val transientHttp = Regex("""(?i)\bHTTP\s+(408|500|502|503|504)\b""")

internal fun isSocketInterruption(error: Throwable): Boolean =
    NetworkState.isNetworkFailure(error) || generateSequence(error) { it.cause }.take(8).any {
        it is java.net.SocketException ||
            it is java.net.ProtocolException && it.message.orEmpty().contains("unexpected end of stream", true)
    }

internal fun isTransferFailure(error: Throwable): Boolean =
    isSocketInterruption(error) || generateSequence(error) { it.cause }.take(8).any {
        transientHttp.containsMatchIn(it.message.orEmpty())
    }

/** Network faults retry the same operation. License requests can retry without copying the audio again. */
internal suspend fun <T> retryConnection(block: suspend () -> T): T {
    var retries = 0
    while (true) {
        currentCoroutineContext().ensureActive()
        try {
            return block()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            // A wrapped license failure already used its own retry budget.
            if (error is OfflineLicenseFailure || !isTransferFailure(error) || retries >= 2) throw error
            delay(if (retries++ == 0) 1000L else 3000L)
        }
    }
}

/** Try lower tiers only when the format or its persistent license is unavailable.
 * Disk, account and exhausted connection errors must not masquerade as quality problems. */
internal suspend fun <T> bestOfflineCopy(start: AudioQuality, attempt: suspend (AudioQuality) -> T): T {
    var failure: Exception? = null
    for (quality in AudioQuality.entries.take(start.ordinal + 1).asReversed()) {
        try {
            return retryConnection { attempt(quality) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            if (isTransferFailure(error)) throw error
            val unavailable = error is OfflineLicenseFailure || error is FullPlaybackUnavailable ||
                error is LosslessLicenseUnavailable
            if (!unavailable && (!quality.wantsLossless || error is IOException)) throw error
            if (failure == null || error is OfflineLicenseFailure) failure = error
        }
    }
    throw checkNotNull(failure)
}
