package com.sonora.music.data

import com.sonora.music.core.Album
import com.sonora.music.core.Artist
import com.sonora.music.core.Playlist
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.Track

private val ARTWORK_SIZE_SUFFIX = Regex("""/(?:\{w\}x\{h\}|\d+x\d+)[^/]*$""")
private val HTTP_PREFIX = Regex("^http://", RegexOption.IGNORE_CASE)

/**
 * Returns a stable identity for an artwork URL.
 *
 * Apple Music artwork URLs frequently vary by host (`is1-ssl` / `is2-ssl`), size placeholder,
 * format segment, or locale query while still pointing at the exact same image. Local offline
 * covers use file/content URIs with a `?v=` cache-buster, where the query is meaningful, so those
 * are kept exactly as-is.
 */
internal fun artworkIdentity(url: String?): String? {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (raw.startsWith("file:", ignoreCase = true) || raw.startsWith("content:", ignoreCase = true)) {
        return raw
    }
    val normalized = HTTP_PREFIX.replace(raw, "https://")
    val withoutQuery = normalized.substringBefore('?').substringBefore('#')
    val marker = "/image/thumb/"
    val markerIndex = withoutQuery.indexOf(marker, ignoreCase = true)
    if (markerIndex >= 0) {
        val tail = withoutQuery.substring(markerIndex + marker.length)
        return ARTWORK_SIZE_SUFFIX.replace(tail, "")
    }
    return withoutQuery
}

internal fun sameArtworkUrl(a: String?, b: String?): Boolean {
    if (a == b) return true
    if (a.isNullOrBlank() || b.isNullOrBlank()) return false
    return artworkIdentity(a) == artworkIdentity(b)
}

private fun keepSimilarArtwork(old: String?, fresh: String?): String? =
    if (!old.isNullOrBlank() && !fresh.isNullOrBlank() && sameArtworkUrl(old, fresh)) old else fresh

private inline fun <T, K> reconcileList(
    old: List<T>,
    fresh: List<T>,
    keyOf: (T) -> K,
    reconcile: (T?, T) -> T,
): List<T> {
    if (old.isEmpty() || fresh.isEmpty()) return fresh
    val byKey = HashMap<K, T>(old.size)
    for (item in old) byKey.putIfAbsent(keyOf(item), item)
    return fresh.map { item -> reconcile(byKey[keyOf(item)], item) }
}

private fun reconcileTrack(old: Track?, fresh: Track): Track {
    val artwork = keepSimilarArtwork(old?.artworkUrl, fresh.artworkUrl)
    return if (artwork == fresh.artworkUrl) fresh else fresh.copy(artworkUrl = artwork)
}

private fun reconcileAlbum(old: Album?, fresh: Album): Album {
    val artwork = keepSimilarArtwork(old?.artworkUrl, fresh.artworkUrl)
    return if (artwork == fresh.artworkUrl) fresh else fresh.copy(artworkUrl = artwork)
}

private fun reconcilePlaylist(old: Playlist?, fresh: Playlist): Playlist {
    val artwork = keepSimilarArtwork(old?.artworkUrl, fresh.artworkUrl)
    val trackCount = if (fresh.trackCount < 0 && old != null && old.trackCount >= 0) {
        old.trackCount
    } else {
        fresh.trackCount
    }
    return if (artwork == fresh.artworkUrl && trackCount == fresh.trackCount) {
        fresh
    } else {
        fresh.copy(artworkUrl = artwork, trackCount = trackCount)
    }
}

private fun reconcileArtist(old: Artist?, fresh: Artist): Artist {
    val artwork = keepSimilarArtwork(old?.artworkUrl, fresh.artworkUrl)
    return if (artwork == fresh.artworkUrl) fresh else fresh.copy(artworkUrl = artwork)
}

private fun reconcileTracks(old: List<Track>, fresh: List<Track>): List<Track> =
    reconcileList(old, fresh, { it.stableKey }, ::reconcileTrack)

private fun reconcileAlbums(old: List<Album>, fresh: List<Album>): List<Album> =
    reconcileList(old, fresh, { it.id }, ::reconcileAlbum)

private fun reconcilePlaylists(old: List<Playlist>, fresh: List<Playlist>): List<Playlist> =
    reconcileList(old, fresh, { it.id }, ::reconcilePlaylist)

private fun reconcileArtists(old: List<Artist>, fresh: List<Artist>): List<Artist> =
    reconcileList(old, fresh, { it.id }, ::reconcileArtist)

private fun reconcileShelves(old: List<HomeShelf>, fresh: List<HomeShelf>): List<HomeShelf> {
    if (old.isEmpty() || fresh.isEmpty()) return fresh
    val oldById = HashMap<String, HomeShelf>(old.size)
    for (shelf in old) oldById.putIfAbsent(shelf.id, shelf)
    return fresh.map { shelf ->
        val oldShelf = oldById[shelf.id]
        if (oldShelf == null || oldShelf.items.isEmpty() || shelf.items.isEmpty()) {
            shelf
        } else {
            val oldAlbums = oldShelf.items.mapNotNull { it.album }.associateBy { it.id }
            val oldPlaylists = oldShelf.items.mapNotNull { it.playlist }.associateBy { it.id }
            shelf.copy(
                items = shelf.items.map { item ->
                    val album = item.album
                    val playlist = item.playlist
                    when {
                        album != null -> reconcileAlbum(oldAlbums[album.id], album).let { item.copy(album = it) }
                        playlist != null -> reconcilePlaylist(oldPlaylists[playlist.id], playlist).let { item.copy(playlist = it) }
                        else -> item
                    }
                },
            )
        }
    }
}

internal fun reconcileHome(old: HomeData?, fresh: HomeData): HomeData {
    if (old == null) return fresh
    return fresh.copy(
        topSongs = reconcileTracks(old.topSongs, fresh.topSongs),
        topAlbums = reconcileAlbums(old.topAlbums, fresh.topAlbums),
        topPlaylists = reconcilePlaylists(old.topPlaylists, fresh.topPlaylists),
        recentlyPlayed = reconcileTracks(old.recentlyPlayed, fresh.recentlyPlayed),
        libraryPlaylists = reconcilePlaylists(old.libraryPlaylists, fresh.libraryPlaylists),
        shelves = reconcileShelves(old.shelves, fresh.shelves),
    )
}

internal fun reconcileLibrary(old: LibraryData?, fresh: LibraryData): LibraryData {
    if (old == null) return fresh
    return fresh.copy(
        playlists = reconcilePlaylists(old.playlists, fresh.playlists),
        songs = reconcileTracks(old.songs, fresh.songs),
        albums = reconcileAlbums(old.albums, fresh.albums),
    )
}

internal fun reconcileReleaseDetail(old: ReleaseDetail?, fresh: ReleaseDetail): ReleaseDetail {
    if (old == null) return fresh
    val artwork = keepSimilarArtwork(old.artworkUrl, fresh.artworkUrl)
    val tracks = reconcileTracks(old.tracks, fresh.tracks)
    return fresh.copy(artworkUrl = artwork, tracks = tracks)
}

private fun sameTrackForUi(a: Track, b: Track): Boolean {
    if (a == b) return true
    if (!sameArtworkUrl(a.artworkUrl, b.artworkUrl)) return false
    // Playback URLs can rotate query signatures between API reads without changing anything visible.
    return a.copy(artworkUrl = null, previewUrl = null, enhancedHls = null) ==
        b.copy(artworkUrl = null, previewUrl = null, enhancedHls = null)
}

private fun sameAlbumForUi(a: Album, b: Album): Boolean {
    if (a == b) return true
    if (!sameArtworkUrl(a.artworkUrl, b.artworkUrl)) return false
    return a.copy(artworkUrl = null) == b.copy(artworkUrl = null)
}

private fun samePlaylistForUi(a: Playlist, b: Playlist): Boolean {
    if (a == b) return true
    if (!sameArtworkUrl(a.artworkUrl, b.artworkUrl)) return false
    return a.copy(artworkUrl = null) == b.copy(artworkUrl = null)
}

private fun sameArtistForUi(a: Artist, b: Artist): Boolean {
    if (a == b) return true
    if (!sameArtworkUrl(a.artworkUrl, b.artworkUrl)) return false
    return a.copy(artworkUrl = null) == b.copy(artworkUrl = null)
}

private inline fun <T> sameList(a: List<T>, b: List<T>, eq: (T, T) -> Boolean): Boolean {
    if (a.size != b.size) return false
    for (index in a.indices) {
        if (!eq(a[index], b[index])) return false
    }
    return true
}

private fun sameShelfItemForUi(a: HomeShelfItem, b: HomeShelfItem): Boolean = when {
    a.album != null && b.album != null -> sameAlbumForUi(a.album, b.album)
    a.playlist != null && b.playlist != null -> samePlaylistForUi(a.playlist, b.playlist)
    else -> a == b
}

private fun sameShelfForUi(a: HomeShelf, b: HomeShelf): Boolean =
    a.id == b.id &&
        a.title == b.title &&
        sameList(a.items, b.items, ::sameShelfItemForUi)

internal fun sameHomeForUi(a: HomeData, b: HomeData): Boolean {
    if (a === b) return true
    if (a.storefront != b.storefront || a.signedIn != b.signedIn || a.schemaVersion != b.schemaVersion) {
        return false
    }
    return sameList(a.topSongs, b.topSongs, ::sameTrackForUi) &&
        sameList(a.topAlbums, b.topAlbums, ::sameAlbumForUi) &&
        sameList(a.topPlaylists, b.topPlaylists, ::samePlaylistForUi) &&
        sameList(a.recentlyPlayed, b.recentlyPlayed, ::sameTrackForUi) &&
        sameList(a.libraryPlaylists, b.libraryPlaylists, ::samePlaylistForUi) &&
        sameList(a.shelves, b.shelves, ::sameShelfForUi)
}

internal fun sameLibraryForUi(a: LibraryData, b: LibraryData): Boolean {
    if (a === b) return true
    return sameList(a.playlists, b.playlists, ::samePlaylistForUi) &&
        sameList(a.songs, b.songs, ::sameTrackForUi) &&
        sameList(a.albums, b.albums, ::sameAlbumForUi)
}

internal fun sameReleaseForUi(a: ReleaseDetail, b: ReleaseDetail): Boolean {
    if (a === b) return true
    if (a.id != b.id ||
        a.title != b.title ||
        a.artist != b.artist ||
        a.trackCount != b.trackCount ||
        a.releaseDate != b.releaseDate ||
        a.genre != b.genre ||
        a.description != b.description ||
        a.isLibrary != b.isLibrary ||
        a.catalogId != b.catalogId ||
        a.artistId != b.artistId ||
        a.appleMusicUrl != b.appleMusicUrl ||
        a.recordLabel != b.recordLabel ||
        a.copyright != b.copyright ||
        a.audioTraits != b.audioTraits ||
        a.isExplicit != b.isExplicit ||
        a.isSingle != b.isSingle ||
        a.catalogTrackCount != b.catalogTrackCount ||
        !sameArtworkUrl(a.artworkUrl, b.artworkUrl)
    ) {
        return false
    }
    return sameList(a.tracks, b.tracks, ::sameTrackForUi)
}
