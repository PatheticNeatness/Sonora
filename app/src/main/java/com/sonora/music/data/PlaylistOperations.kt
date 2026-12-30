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

/**
 * Stable identity key used to persist custom playlist track ordering, preferring the playlist
 * entry's [Track.libraryId] so duplicate occurrences of the same song stay distinct.
 */
internal fun playlistTrackOrderKey(track: Track): String =
    track.libraryId?.takeIf { it.isNotBlank() } ?: track.stableKey

/** Moves the item at [fromIndex] to [toIndex], returning a new list without mutating the source. */
internal fun <T> List<T>.moveItem(fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in indices || toIndex !in indices) return this
    val copy = toMutableList()
    val moved = copy.removeAt(fromIndex)
    copy.add(toIndex, moved)
    return copy
}

/**
 * Applies a saved [customOrderKeys] sequence onto [tracks] safely:
 * - Duplicate songs are matched occurrence-by-occurrence via queues per key
 * - Tracks removed from the playlist are ignored
 * - Newly added tracks not yet present in [customOrderKeys] stay appended in their original order
 */
internal fun applyCustomTrackOrder(
    tracks: List<Track>,
    customOrderKeys: List<String>?,
): List<Track> {
    if (customOrderKeys.isNullOrEmpty() || tracks.size <= 1) return tracks
    val byPrimaryKey = LinkedHashMap<String, ArrayDeque<Track>>()
    val byStableKey = LinkedHashMap<String, ArrayDeque<Track>>()
    for (track in tracks) {
        byPrimaryKey.getOrPut(playlistTrackOrderKey(track)) { ArrayDeque() }.addLast(track)
        byStableKey.getOrPut(track.stableKey) { ArrayDeque() }.addLast(track)
    }
    val used = java.util.IdentityHashMap<Track, Boolean>(tracks.size)
    val ordered = ArrayList<Track>(tracks.size)

    fun takeUnused(queue: ArrayDeque<Track>?): Track? {
        if (queue == null) return null
        while (queue.isNotEmpty()) {
            val candidate = queue.removeFirst()
            if (used.put(candidate, true) == null) return candidate
        }
        return null
    }

    for (key in customOrderKeys) {
        val picked = takeUnused(byPrimaryKey[key]) ?: takeUnused(byStableKey[key])
        if (picked != null) ordered += picked
    }
    for (track in tracks) {
        if (used.put(track, true) == null) ordered += track
    }
    return ordered
}
