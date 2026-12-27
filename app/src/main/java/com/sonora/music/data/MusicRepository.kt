package com.sonora.music.data

import com.sonora.music.api.AppleMusicApi
import com.sonora.music.api.AppleResource
import com.sonora.music.core.Album
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AppleSession
import com.sonora.music.core.Artist
import com.sonora.music.core.Playlist
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.Track
import com.sonora.music.auth.SessionStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class HomeData(
    val storefront: String,
    val topSongs: List<Track>,
    val topAlbums: List<Album>,
    val topPlaylists: List<Playlist>,
    val recentlyPlayed: List<Track> = emptyList(),
    val libraryPlaylists: List<Playlist> = emptyList(),
    val signedIn: Boolean = false,
)

data class ChartsData(
    val storefront: String,
    val songs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
)

data class SearchData(
    val songs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val artists: List<Artist> = emptyList(),
)

data class LibraryData(
    val playlists: List<Playlist> = emptyList(),
    val songs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
)

data class ArtistDetail(
    val artist: Artist,
    val topSongs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
)

class MusicRepository(
    private val api: AppleMusicApi,
    private val sessionStore: SessionStore,
    private val prefs: AppPrefs,
) {
    private data class CacheEntry<T>(val value: T, val at: Long)
    private val homeCache = mutableMapOf<String, CacheEntry<HomeData>>()
    private val chartsCache = mutableMapOf<String, CacheEntry<ChartsData>>()
    private val libraryCache = mutableMapOf<String, CacheEntry<LibraryData>>()
    private val releaseCache = mutableMapOf<String, CacheEntry<ReleaseDetail>>()
    private val playlistArtworkMemo = mutableMapOf<String, String>()
    private val cacheLock = Any()

    private fun sessionHash(): Int = sessionStore.current?.mediaUserToken?.hashCode() ?: 0
    private fun homeKey(): String = "${activeStorefront()}:${sessionHash()}"
    private fun libraryKey(): String = "${activeStorefront()}:${sessionHash()}"
    private fun releaseKey(kind: String, id: String, library: Boolean): String =
        "${activeStorefront()}:$kind:$library:$id:${if (library) sessionHash() else 0}"

    private fun fresh(entry: CacheEntry<*>?, ttl: Long): Boolean =
        entry != null && System.currentTimeMillis() - entry.at < ttl

    /** Fresh-or-stale cache snapshots so screens can paint cached content without a spinner. */
    fun peekHome(): HomeData? = synchronized(cacheLock) { homeCache[homeKey()]?.value }
    fun peekCharts(type: String): ChartsData? = synchronized(cacheLock) {
        chartsCache["${activeStorefront()}:$type"]?.value
    }
    fun peekLibrary(): LibraryData? = synchronized(cacheLock) { libraryCache[libraryKey()]?.value }
    fun peekPlaylist(id: String, library: Boolean): ReleaseDetail? = synchronized(cacheLock) {
        releaseCache[releaseKey("playlist", id, library)]?.value
    }
    fun peekAlbum(id: String, library: Boolean): ReleaseDetail? = synchronized(cacheLock) {
        releaseCache[releaseKey("album", id, library)]?.value
    }

    fun activeStorefront(): String {
        val preferred = prefs.settings.value.preferredStorefront
        if (preferred.matches(Regex("^[a-z]{2}$"))) return preferred
        return sessionStore.current?.storefront?.takeIf { it.matches(Regex("^[a-z]{2}$")) } ?: "us"
    }

    fun setStorefront(code: String) {
        prefs.setPreferredStorefront(code)
        synchronized(cacheLock) {
            homeCache.clear()
            chartsCache.clear()
            libraryCache.clear()
            releaseCache.clear()
            playlistArtworkMemo.clear()
        }
    }

    suspend fun loadHome(force: Boolean = false): HomeData {
        val session = sessionStore.current
        val storefront = activeStorefront()
        val key = homeKey()
        synchronized(cacheLock) {
            if (!force) {
                homeCache[key]?.takeIf { fresh(it, HOME_TTL) }?.let { return it.value }
            }
        }

        val data = supervisorScope {
            val songsDeferred = async { api.charts(storefront, "songs", 20) }
            val albumsDeferred = async { runCatching { api.charts(storefront, "albums", 12) }.getOrNull() }
            val playlistsDeferred = async { runCatching { api.charts(storefront, "playlists", 12) }.getOrNull() }
            val recentDeferred = if (session != null) {
                async { runCatching { api.recentlyPlayedTracks(16) }.getOrDefault(emptyList()) }
            } else null
            val libraryDeferred = if (session != null) {
                async { runCatching { api.libraryPlaylists(20) }.getOrDefault(emptyList()) }
            } else null

            val songs = songsDeferred.await().results.songs.firstOrNull()?.data.orEmpty()
                .mapNotNull { it.toTrack(storefront) }
            val albums = albumsDeferred.await()?.results?.albums?.firstOrNull()?.data.orEmpty()
                .mapNotNull { it.toAlbum(storefront) }
            val playlists = playlistsDeferred.await()?.results?.playlists?.firstOrNull()?.data.orEmpty()
                .mapNotNull { it.toPlaylist(storefront) }
            val recent = recentDeferred?.await().orEmpty().mapNotNull { it.toTrack(storefront) }
            val library = attachMissingPlaylistArtwork(
                libraryDeferred?.await().orEmpty().mapNotNull { it.toPlaylist(storefront) },
            )

            HomeData(
                storefront = storefront,
                topSongs = songs,
                topAlbums = albums,
                topPlaylists = playlists,
                recentlyPlayed = recent,
                libraryPlaylists = library,
                signedIn = session != null,
            )
        }
        synchronized(cacheLock) { homeCache[key] = CacheEntry(data, System.currentTimeMillis()) }
        return data
    }

    suspend fun loadCharts(type: String, force: Boolean = false): ChartsData {
        val storefront = activeStorefront()
        val key = "$storefront:$type"
        synchronized(cacheLock) {
            if (!force) {
                chartsCache[key]?.takeIf { fresh(it, CHARTS_TTL) }?.let { return it.value }
            }
        }
        val response = api.charts(storefront, type, 25)
        val results = response.results
        val data = when (type) {
            "songs" -> ChartsData(
                storefront = storefront,
                songs = results.songs.firstOrNull()?.data.orEmpty().mapNotNull { it.toTrack(storefront) },
            )
            "albums" -> ChartsData(
                storefront = storefront,
                albums = results.albums.firstOrNull()?.data.orEmpty().mapNotNull { it.toAlbum(storefront) },
            )
            else -> ChartsData(
                storefront = storefront,
                playlists = results.playlists.firstOrNull()?.data.orEmpty().mapNotNull { it.toPlaylist(storefront) },
            )
        }
        synchronized(cacheLock) { chartsCache[key] = CacheEntry(data, System.currentTimeMillis()) }
        return data
    }

    suspend fun search(term: String): SearchData {
        val storefront = activeStorefront()
        val results = api.search(storefront, term)
        return SearchData(
            songs = results.songs.data.mapNotNull { it.toTrack(storefront) },
            albums = results.albums.data.mapNotNull { it.toAlbum(storefront) },
            playlists = results.playlists.data.mapNotNull { it.toPlaylist(storefront) },
            artists = results.artists.data.mapNotNull { it.toArtist(storefront) },
        )
    }

    suspend fun loadLibrary(force: Boolean = false): LibraryData {
        val storefront = activeStorefront()
        val key = libraryKey()
        synchronized(cacheLock) {
            if (!force) {
                libraryCache[key]?.takeIf { fresh(it, LIBRARY_TTL) }?.let { return it.value }
            }
        }
        val data = coroutineScope {
            val playlistsDeferred = async { api.libraryPlaylists(50) }
            val songsDeferred = async { api.librarySongs(100) }
            val albumsDeferred = async { api.libraryAlbums(50) }
            val playlists = playlistsDeferred.await().mapNotNull { it.toPlaylist(storefront) }
            LibraryData(
                playlists = attachMissingPlaylistArtwork(playlists),
                songs = songsDeferred.await().mapNotNull { it.toTrack(storefront) },
                albums = albumsDeferred.await().mapNotNull { it.toAlbum(storefront) },
            )
        }
        synchronized(cacheLock) { libraryCache[key] = CacheEntry(data, System.currentTimeMillis()) }
        return data
    }

    /**
     * Library playlists created in Apple Music often come back from the list endpoint with no
     * artwork at all. Fetch a lightweight fallback (playlist cover or first track cover) for
     * those entries so they no longer show a blank placeholder forever.
     */
    private suspend fun attachMissingPlaylistArtwork(playlists: List<Playlist>): List<Playlist> {
        if (playlists.none { it.artworkUrl.isNullOrBlank() }) return playlists
        val gate = Semaphore(6)
        return coroutineScope {
            playlists.map { playlist ->
                if (!playlist.artworkUrl.isNullOrBlank()) {
                    async { playlist }
                } else {
                    async {
                        val memoKey = "${libraryKey()}:${playlist.id}"
                        val memo = synchronized(cacheLock) { playlistArtworkMemo[memoKey] }
                        val artwork = memo ?: gate.withPermit {
                            runCatching { api.libraryPlaylistArtworkFallback(playlist.id) }.getOrNull()
                        }
                        if (artwork.isNullOrBlank()) {
                            playlist
                        } else {
                            synchronized(cacheLock) { playlistArtworkMemo[memoKey] = artwork }
                            playlist.copy(artworkUrl = artwork)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun loadPlaylist(id: String, library: Boolean = false, force: Boolean = false): ReleaseDetail {
        val storefront = activeStorefront()
        val key = releaseKey("playlist", id, library)
        synchronized(cacheLock) {
            if (!force) {
                releaseCache[key]?.takeIf { fresh(it, RELEASE_TTL) }?.let { return it.value }
            }
        }
        val (resource, tracks) = if (library) api.libraryPlaylist(id) else api.catalogPlaylist(storefront, id)
        val playlist = resource.toPlaylist(storefront, library)
        val mappedTracks = tracks.mapNotNull { it.toTrack(storefront) }
        val detail = ReleaseDetail(
            id = id,
            title = playlist.title,
            artist = playlist.curator,
            artworkUrl = playlist.artworkUrl ?: mappedTracks.firstNotNullOfOrNull { it.artworkUrl },
            trackCount = maxOf(playlist.trackCount, mappedTracks.size),
            description = playlist.description,
            tracks = mappedTracks,
            isLibrary = library,
        )
        synchronized(cacheLock) { releaseCache[key] = CacheEntry(detail, System.currentTimeMillis()) }
        return detail
    }

    suspend fun loadAlbum(id: String, library: Boolean = false, force: Boolean = false): ReleaseDetail {
        val storefront = activeStorefront()
        val key = releaseKey("album", id, library)
        synchronized(cacheLock) {
            if (!force) {
                releaseCache[key]?.takeIf { fresh(it, RELEASE_TTL) }?.let { return it.value }
            }
        }
        val (resource, tracks) = if (library) api.libraryAlbum(id) else api.catalogAlbum(storefront, id)
        val album = resource.toAlbum(storefront, library) ?: Album(
            id = id,
            title = resource.attributes.name.ifBlank { "Untitled Album" },
            artist = resource.attributes.artistName.ifBlank { "Unknown Artist" },
            artworkUrl = resource.attributes.artwork.url.takeIf { it.isNotBlank() },
            storefront = storefront,
            isLibrary = library,
        )
        val mappedTracks = tracks.mapNotNull { it.toTrack(storefront) }
        val detail = ReleaseDetail(
            id = id,
            title = album.title,
            artist = album.artist,
            artworkUrl = album.artworkUrl ?: mappedTracks.firstNotNullOfOrNull { it.artworkUrl },
            trackCount = maxOf(album.trackCount, mappedTracks.size),
            releaseDate = album.releaseDate,
            genre = album.genre,
            tracks = mappedTracks,
            isLibrary = library,
        )
        synchronized(cacheLock) { releaseCache[key] = CacheEntry(detail, System.currentTimeMillis()) }
        return detail
    }

    suspend fun loadArtist(id: String): ArtistDetail {
        val storefront = activeStorefront()
        val (resource, topSongs) = api.catalogArtist(storefront, id)
        val artist = resource.toArtist(storefront)
        val albums = resource.relationships.albums.data.mapNotNull { it.toAlbum(storefront) }
        return ArtistDetail(
            artist = artist ?: Artist(id = id, name = resource.attributes.name, storefront = storefront),
            topSongs = topSongs.mapNotNull { it.toTrack(storefront) },
            albums = albums,
        )
    }

    companion object {
        const val HOME_TTL = 10 * 60 * 1000L
        const val CHARTS_TTL = 15 * 60 * 1000L
        const val LIBRARY_TTL = 15 * 60 * 1000L
        const val RELEASE_TTL = 15 * 60 * 1000L
        /** How often open playlist/library screens silently resync while visible. */
        const val SYNC_INTERVAL_MS = 5 * 60 * 1000L
    }
}

fun AppleResource.toTrack(storefront: String): Track? {
    if (id.isBlank() || attributes.name.isBlank()) return null
    val attr = attributes
    val isLibrary = type.startsWith("library-")
    val play = attr.playParams
    val catalogId = play.catalogId.takeIf { it.isNotBlank() && !it.startsWith("i.") }
        ?: play.id.takeIf { it.isNotBlank() && !it.startsWith("i.") && !isLibrary }
        ?: id.takeIf { !isLibrary && !it.startsWith("i.") }
    return Track(
        id = catalogId ?: id,
        title = attr.name.trim(),
        artist = attr.artistName.ifBlank { attr.albumArtistName }.trim().ifBlank { "Unknown Artist" },
        album = attr.albumName.trim(),
        albumId = attr.albumId?.takeIf { it.isNotBlank() },
        artworkUrl = attr.artwork.url.takeIf { it.isNotBlank() },
        durationMs = attr.durationInMillis,
        previewUrl = attr.previews.firstOrNull()?.url?.takeIf { it.isNotBlank() },
        storefront = storefront,
        isExplicit = attr.contentRating.equals("explicit", ignoreCase = true),
        trackNumber = attr.trackNumber ?: 0,
        discNumber = attr.discNumber ?: 0,
        enhancedHls = attr.extendedAssetUrls.enhancedHls.takeIf { it.isNotBlank() },
        appleMusicUrl = attr.url.takeIf { it.isNotBlank() },
        isLibrary = isLibrary,
        libraryId = id.takeIf { isLibrary },
        catalogId = catalogId,
    )
}

fun AppleResource.toAlbum(storefront: String, forceLibrary: Boolean = false): Album? {
    if (id.isBlank() || attributes.name.isBlank()) return null
    val attr = attributes
    return Album(
        id = id,
        title = attr.name.trim(),
        artist = attr.artistName.trim().ifBlank { "Unknown Artist" },
        artworkUrl = attr.artwork.url.takeIf { it.isNotBlank() },
        trackCount = attr.trackCount,
        releaseDate = attr.releaseDate,
        genre = attr.genreNames.firstOrNull().orEmpty(),
        storefront = storefront,
        isLibrary = forceLibrary || type.startsWith("library-"),
        isSingle = attr.isSingle == true,
    )
}

fun AppleResource.toPlaylist(storefront: String, forceLibrary: Boolean = false): Playlist {
    val attr = attributes
    val isLibrary = forceLibrary || type.startsWith("library-")
    return Playlist(
        id = id,
        title = attr.name.trim().ifBlank { "Untitled Playlist" },
        curator = attr.curatorName.trim().ifBlank { if (isLibrary) "Your Library" else "Apple Music" },
        artworkUrl = attr.artwork.url.takeIf { it.isNotBlank() },
        trackCount = attr.trackCount,
        description = attr.description.standard.ifBlank { attr.description.short }.trim(),
        storefront = storefront,
        isLibrary = isLibrary,
    )
}

fun AppleResource.toArtist(storefront: String): Artist? {
    if (id.isBlank() || attributes.name.isBlank()) return null
    return Artist(
        id = id,
        name = attributes.name.trim(),
        artworkUrl = attributes.artwork.url.takeIf { it.isNotBlank() },
        storefront = storefront,
    )
}
