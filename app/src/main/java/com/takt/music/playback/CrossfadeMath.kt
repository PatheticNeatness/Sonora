package com.takt.music.playback

import androidx.media3.common.Player
import com.takt.music.core.MAX_CROSSFADE_SECONDS
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class CrossfadeUiState(
    val active: Boolean = false,
    /** Normalized [0f..1f] crossfade transition progress. */
    val progress: Float = 0f,
    val incomingTitle: String = "",
    val incomingArtist: String = "",
    val durationMs: Long = 0L,
)

/**
 * Equal-power crossfade gain pair (outgoing, incoming). Preserves constant perceived loudness
 * across the overlap since outGain^2 + inGain^2 == 1.
 */
internal fun equalPowerCrossfadeGains(progress: Float): Pair<Float, Float> {
    val p = progress.coerceIn(0f, 1f)
    val angle = p * (PI / 2.0)
    val outGain = cos(angle).toFloat().coerceIn(0f, 1f)
    val inGain = sin(angle).toFloat().coerceIn(0f, 1f)
    return outGain to inGain
}

/**
 * Computes the safe effective crossfade duration for a track, clamping to at most one-third of
 * the track length and disabling crossfade on very short tracks (< 6 s).
 */
internal fun effectiveCrossfadeDurationMs(
    requestedSeconds: Int,
    trackDurationMs: Long,
): Long {
    val clampedSec = requestedSeconds.coerceIn(0, MAX_CROSSFADE_SECONDS)
    if (clampedSec <= 0 || trackDurationMs < 6_000L) return 0L
    val requestedMs = clampedSec * 1_000L
    val maxAllowed = (trackDurationMs / 3L).coerceAtLeast(1_500L)
    return minOf(requestedMs, maxAllowed)
}

internal fun liveTailOutroStartMs(durationMs: Long): Long =
    maxOf(10_000L, (durationMs * 0.70).toLong(), durationMs - LIVE_OUTRO_WINDOW_MS)

/**
 * True when live PCM analysis has observed enough continuous silence or white noise in the outro
 * portion of a track to trigger an early transition to the next song, ignoring short endings that
 * only begin within the final [AudioTailAnalyzer.END_IGNORE_WINDOW_MS].
 */
internal fun shouldTriggerLiveTailCutoff(
    skipEnabled: Boolean,
    hasNext: Boolean,
    isPlaying: Boolean,
    durationMs: Long,
    positionMs: Long,
    elapsedSinceManualSeekMs: Long,
    liveTail: LiveTailSnapshot,
    holdMs: Long = LIVE_TAIL_CUTOFF_HOLD_MS,
): Boolean {
    if (!skipEnabled || !hasNext || !isPlaying) return false
    if (durationMs < AudioTailAnalyzer.MIN_TRACK_DURATION_FOR_TAIL_MS) return false
    if (elapsedSinceManualSeekMs < MANUAL_SEEK_GRACE_MS) return false
    val outroStartMs = liveTailOutroStartMs(durationMs)
    if (positionMs < outroStartMs) return false
    if (liveTail.kind == AudioTailKind.NONE || liveTail.consecutiveMs < holdMs) return false
    val tailStartMs = (positionMs - liveTail.consecutiveMs).coerceIn(0L, durationMs)
    return (durationMs - tailStartMs) >= AudioTailAnalyzer.END_IGNORE_WINDOW_MS
}

/**
 * Builds the progress-bar highlight overlay combining proactive local-file tail pre-scan results
 * and real-time PCM silence/white-noise detection, ignoring tails that only start in the final
 * [AudioTailAnalyzer.END_IGNORE_WINDOW_MS].
 */
internal fun computeTailNoiseOverlay(
    skipEnabled: Boolean,
    durationMs: Long,
    positionMs: Long,
    scannedTail: ScannedAudioTail?,
    liveTail: LiveTailSnapshot,
): TailNoiseOverlay {
    if (!skipEnabled || durationMs <= 0L) return TailNoiseOverlay()
    val durF = durationMs.toFloat().coerceAtLeast(1f)
    if (scannedTail != null &&
        scannedTail.kind != AudioTailKind.NONE &&
        scannedTail.tailStartMs < durationMs &&
        (durationMs - scannedTail.tailStartMs) >= AudioTailAnalyzer.END_IGNORE_WINDOW_MS
    ) {
        val startFrac = (scannedTail.tailStartMs.toFloat() / durF).coerceIn(0f, 0.995f)
        val inZone = positionMs >= scannedTail.tailStartMs - 150L
        return TailNoiseOverlay(
            startFraction = startFrac,
            endFraction = 1f,
            kind = scannedTail.kind,
            activeNow = inZone,
            preScanned = true,
        )
    }
    val outroZoneStart = liveTailOutroStartMs(durationMs)
    if (liveTail.kind != AudioTailKind.NONE &&
        liveTail.consecutiveMs >= LIVE_HIGHLIGHT_MIN_MS &&
        positionMs >= outroZoneStart
    ) {
        val startMs = (positionMs - liveTail.consecutiveMs).coerceIn(0L, durationMs)
        if ((durationMs - startMs) < AudioTailAnalyzer.END_IGNORE_WINDOW_MS) {
            return TailNoiseOverlay()
        }
        val startFrac = (startMs.toFloat() / durF).coerceIn(0f, 0.995f)
        return TailNoiseOverlay(
            startFraction = startFrac,
            endFraction = 1f,
            kind = liveTail.kind,
            activeNow = true,
            preScanned = false,
        )
    }
    return TailNoiseOverlay()
}

// A natural end completes the handoff. Pauses, focus loss and buffering cancel it.
internal fun canContinueFade(isPlaying: Boolean, playWhenReady: Boolean, state: Int): Boolean =
    playWhenReady && (isPlaying || state == Player.STATE_ENDED)

private const val LIVE_OUTRO_WINDOW_MS = 45_000L
internal const val LIVE_TAIL_CUTOFF_HOLD_MS = 4_500L
internal const val LIVE_HIGHLIGHT_MIN_MS = 1_500L
internal const val MANUAL_SEEK_GRACE_MS = 2_000L
internal const val MICRO_FADEOUT_MS = 480L
internal const val STANDBY_PREPARE_LEAD_MS = 10_000L
