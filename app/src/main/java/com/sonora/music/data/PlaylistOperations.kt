package com.sonora.music.data

import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** A failed or canceled request must never silently become a local edit. */
internal suspend fun applyPlaylistChange(
    localOnly: Boolean,
    remote: suspend () -> Unit,
    commit: suspend () -> Unit,
) {
    currentCoroutineContext().ensureActive()
    if (!localOnly) remote()
    currentCoroutineContext().ensureActive()
    commit()
}

internal suspend fun findContainingPlaylist(
    track: Track,
    playlists: List<Playlist>,
    cached: suspend (Playlist) -> List<Track>?,
    refresh: suspend () -> List<Playlist> = { playlists },
    load: suspend (Playlist) -> List<Track>,
): Playlist? {
    // A cached hit works offline. A miss cannot rule out edits or newly created playlists.
    for (playlist in playlists) {
        currentCoroutineContext().ensureActive()
        if (cached(playlist)?.any(track::matches) == true) return playlist
    }
    for (playlist in refresh()) {
        currentCoroutineContext().ensureActive()
        if (load(playlist).any(track::matches)) return playlist
    }
    return null
}
