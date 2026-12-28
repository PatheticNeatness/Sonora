package com.sonora.music.core

/** Also index library IDs, so a change in catalog metadata won't orphan the saved audio. */
internal val Track.scopedLibraryKey: String?
    get() = libraryId?.let { "$libraryScope:$it" }

internal fun List<OfflineTrack>.downloadIndex(): Map<String, OfflineTrack> = buildMap {
    for (entry in this@downloadIndex) {
        putIfAbsent(entry.track.stableKey, entry)
        entry.track.scopedLibraryKey?.let { putIfAbsent(it, entry) }
        entry.track.libraryId?.let { putIfAbsent(it, entry) }
    }
}

internal fun Map<String, OfflineTrack>.downloadFor(track: Track): OfflineTrack? =
    get(track.stableKey)?.takeIf { it.track.matches(track) }
        ?: track.scopedLibraryKey?.let { get(it) }?.takeIf { it.track.matches(track) }
        ?: track.libraryId?.let { get(it) }?.takeIf { it.track.matches(track) }
