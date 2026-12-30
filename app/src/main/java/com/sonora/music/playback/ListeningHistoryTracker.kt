package com.sonora.music.playback

import com.sonora.music.core.Track

/**
 * Tracks real elapsed playback time for the active track session so listens are recorded once
 * playback crosses the listening threshold (5 seconds, or half of very short tracks) without
 * counting rapid skips, loading errors, paused time, seeks, or lossless->AAC fallbacks twice.
 */
internal class ListeningHistoryTracker(
    private val minListenMs: Long = DEFAULT_MIN_LISTEN_MS,
    private val shortTrackMinMs: Long = SHORT_TRACK_MIN_MS,
    private val endedMinMs: Long = ENDED_MIN_LISTEN_MS,
    private val onListenRecorded: (Track, Long) -> Unit,
) {
    private var activeTrack: Track? = null
    private var activeDurationMs: Long = 0L
    private var accumulatedPlayMs: Long = 0L
    private var playingSinceElapsedMs: Long? = null
    private var recorded: Boolean = false

    fun startSession(track: Track, durationMs: Long, nowElapsedMs: Long) {
        activeTrack = track
        activeDurationMs = durationMs.coerceAtLeast(0L)
        accumulatedPlayMs = 0L
        playingSinceElapsedMs = null
        recorded = false
    }

    fun updateTrack(track: Track, durationMs: Long = 0L) {
        val current = activeTrack ?: return
        if (current.matches(track)) {
            activeTrack = track
            if (durationMs > 0L) activeDurationMs = durationMs
        }
    }

    fun onPlayingChanged(isPlaying: Boolean, nowElapsedMs: Long, wallClockMs: Long) {
        if (activeTrack == null) return
        if (isPlaying) {
            val since = playingSinceElapsedMs
            if (since == null) {
                playingSinceElapsedMs = nowElapsedMs
            } else {
                accumulatedPlayMs += (nowElapsedMs - since).coerceAtLeast(0L)
                playingSinceElapsedMs = nowElapsedMs
            }
            maybeRecord(wallClockMs)
        } else {
            flushElapsed(nowElapsedMs)
            playingSinceElapsedMs = null
            maybeRecord(wallClockMs)
        }
    }

    fun onTick(isPlaying: Boolean, durationMs: Long, nowElapsedMs: Long, wallClockMs: Long) {
        if (activeTrack == null) return
        if (durationMs > 0L) activeDurationMs = durationMs
        if (isPlaying) {
            val since = playingSinceElapsedMs
            if (since == null) {
                playingSinceElapsedMs = nowElapsedMs
            } else {
                accumulatedPlayMs += (nowElapsedMs - since).coerceAtLeast(0L)
                playingSinceElapsedMs = nowElapsedMs
            }
            maybeRecord(wallClockMs)
        } else if (playingSinceElapsedMs != null) {
            flushElapsed(nowElapsedMs)
            playingSinceElapsedMs = null
            maybeRecord(wallClockMs)
        }
    }

    fun onTrackEnded(nowElapsedMs: Long, wallClockMs: Long) {
        val track = activeTrack ?: return
        flushElapsed(nowElapsedMs)
        playingSinceElapsedMs = null
        if (!recorded && accumulatedPlayMs >= endedMinMs) {
            recorded = true
            onListenRecorded(track, wallClockMs)
        }
    }

    fun clear() {
        activeTrack = null
        activeDurationMs = 0L
        accumulatedPlayMs = 0L
        playingSinceElapsedMs = null
        recorded = false
    }

    private fun flushElapsed(nowElapsedMs: Long) {
        val since = playingSinceElapsedMs ?: return
        accumulatedPlayMs += (nowElapsedMs - since).coerceAtLeast(0L)
    }

    private fun maybeRecord(wallClockMs: Long) {
        val track = activeTrack ?: return
        if (recorded) return
        val threshold = effectiveThresholdMs()
        if (accumulatedPlayMs >= threshold) {
            recorded = true
            onListenRecorded(track, wallClockMs)
        }
    }

    private fun effectiveThresholdMs(): Long {
        val dur = activeDurationMs
        if (dur <= 0L) return minListenMs
        val half = dur / 2L
        val floor = shortTrackMinMs.coerceAtMost(dur)
        return minOf(minListenMs, half).coerceAtLeast(floor)
    }

    companion object {
        const val DEFAULT_MIN_LISTEN_MS = 5_000L
        const val SHORT_TRACK_MIN_MS = 2_000L
        const val ENDED_MIN_LISTEN_MS = 1_000L
    }
}
