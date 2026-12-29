package com.sonora.music.download

import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.core.downloadFor

internal data class DownloadPlan(val queued: Map<String, DownloadProgress>, val retried: Set<String>)

internal fun planDownloads(
    tracks: List<Track>,
    saved: Map<String, OfflineTrack>,
    active: Map<String, DownloadProgress>,
): DownloadPlan {
    val queued = mutableMapOf<String, DownloadProgress>()
    val retried = mutableSetOf<String>()
    val byLibrary = active.values.associateBy { it.track.libraryId }.toMutableMap()
    for (track in tracks) {
        val key = track.stableKey
        val entry = saved.downloadFor(track)
        if (track.regionUnavailable && entry == null) continue
        if (key.isBlank() || key in queued || (entry?.kind == OfflineKind.FULL && !entry.requiresOnlineLicense)) continue
        val existing = active[key] ?: track.libraryId?.let { byLibrary[it] }?.takeIf { it.track.matches(track) }
        if (existing != null && existing.status != DownloadStatus.FAILED) continue
        if (existing != null) retried += existing.trackKey
        val progress = DownloadProgress(key, track, DownloadStatus.QUEUED, 0f)
        queued[key] = progress
        track.libraryId?.let { byLibrary[it] = progress }
    }
    return DownloadPlan(queued, retried)
}

internal fun isQualityUpgrade(
    old: AudioQualityInfo?,
    new: AudioQualityInfo?,
): Boolean {
    if (old == null || new == null) return false
    if (old.isLossless != new.isLossless) return new.isLossless
    if (!old.isLossless) return old.effectiveBitrateKbps > 0 && new.effectiveBitrateKbps > old.effectiveBitrateKbps
    return new.sampleRateHz >= old.sampleRateHz && new.bitDepth >= old.bitDepth &&
        (new.sampleRateHz > old.sampleRateHz || new.bitDepth > old.bitDepth)
}
