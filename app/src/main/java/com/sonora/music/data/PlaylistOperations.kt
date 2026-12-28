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
    cached: (Playlist) -> List<Track>?,
    load: suspend (Playlist) -> List<Track>,
): Playlist? {
    val missing = mutableListOf<Playlist>()
    for (playlist in playlists) {
        val tracks = cached(playlist)
        if (tracks == null) missing += playlist
        else if (tracks.any(track::matches)) return playlist
    }
    for (playlist in missing) {
        currentCoroutineContext().ensureActive()
        if (load(playlist).any(track::matches)) return playlist
    }
    return null
}
