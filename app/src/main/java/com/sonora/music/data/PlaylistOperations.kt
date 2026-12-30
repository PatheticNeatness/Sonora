package com.sonora.music.data

import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs

enum class PlaylistMembership {
    CHECKING,
    IN_PLAYLIST,
    NOT_IN_PLAYLIST,
    UNKNOWN,
}

/**
 * Matches [this] against a track inside a playlist, including uploaded cloud-library songs
 * whose playlist entry ID can differ from their library-song ID when neither has a catalog ID.
 */
internal fun Track.matchesInPlaylist(candidate: Track): Boolean {
    if (matches(candidate)) return true
    if (playableCatalogId == null && candidate.playableCatalogId == null) {
        val t1 = title.trim()
        val t2 = candidate.title.trim()
        val a1 = artist.trim()
        val a2 = candidate.artist.trim()
        if (t1.isNotEmpty() && t1.equals(t2, ignoreCase = true) &&
            a1.isNotEmpty() && a1.equals(a2, ignoreCase = true)
        ) {
            val album1 = album.trim()
            val album2 = candidate.album.trim()
            val albumOk = album1.isEmpty() || album2.isEmpty() || album1.equals(album2, ignoreCase = true)
            val durationOk = durationMs <= 0L || candidate.durationMs <= 0L ||
                abs(durationMs - candidate.durationMs) <= 2_500L
            if (albumOk && durationOk) return true
        }
    }
    return false
}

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
        if (cached(playlist)?.any(track::matchesInPlaylist) == true) return playlist
    }
    for (playlist in refresh()) {
        currentCoroutineContext().ensureActive()
        if (load(playlist).any(track::matchesInPlaylist)) return playlist
    }
    return null
}
