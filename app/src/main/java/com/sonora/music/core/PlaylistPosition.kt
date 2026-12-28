package com.sonora.music.core

enum class PlaylistStart { PLAYING, LAST_POSITION, BEGINNING }

/** Track-relative rows survive changes in the number of banners above the playlist. */
internal data class PlaylistPosition(val row: Int, val offset: Int, val trackKey: String?) {
    fun resolve(tracks: List<Track>, headers: Int): Pair<Int, Int> {
        if (tracks.isEmpty() || row < -1) return 0 to 0
        if (row == -1) return (headers - 1).coerceAtLeast(0) to offset
        val matched = if (trackKey == null || tracks.getOrNull(row)?.stableKey == trackKey) row
            else tracks.indexOfFirst { it.stableKey == trackKey }.takeIf { it >= 0 } ?: row
        return headers + matched.coerceAtMost(tracks.lastIndex) to offset
    }
}

internal fun playlistStartPosition(
    mode: PlaylistStart,
    tracks: List<Track>,
    headers: Int,
    playing: Track?,
    saved: PlaylistPosition?,
): Pair<Int, Int> {
    if (mode == PlaylistStart.LAST_POSITION) return saved?.resolve(tracks, headers) ?: (0 to 0)
    if (mode != PlaylistStart.PLAYING || playing == null) return 0 to 0
    val index = tracks.indexOfFirst { it.matches(playing) }
    return if (index > 0) headers + index - 1 to 0 else 0 to 0
}
