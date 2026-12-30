package com.sonora.music.data

import android.net.Uri
import com.sonora.music.api.AppleMusicApi
import com.sonora.music.api.AppleResource
import com.sonora.music.api.AppleSubscription
import com.sonora.music.core.Album
import com.sonora.music.core.AlbumPopularTracks
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AppleSession
import com.sonora.music.core.Artist
import com.sonora.music.core.Playlist
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.SongCredits
import com.sonora.music.core.Track
import com.sonora.music.core.normalizePopularTrackTitle
import com.sonora.music.core.sortedWithPinned
import com.sonora.music.auth.SessionStore
import com.sonora.music.playback.RegionAvailabilityChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class HomeShelfItem(
    val album: Album? = null,
    val playlist: Playlist? = null,
)

@Serializable
data class HomeShelf(
    val id: String,
    val title: String,
    val items: List<HomeShelfItem> = emptyList(),
)

@Serializable
data class HomeData(
    val storefront: String,
    val topSongs: List<Track>,
    val topAlbums: List<Album>,
    val topPlaylists: List<Playlist>,
    val recentlyPlayed: List<Track> = emptyList(),
    val libraryPlaylists: List<Playlist> = emptyList(),
    val signedIn: Boolean = false,
    val shelves: List<HomeShelf> = emptyList(),
    val schemaVersion: Int = 0,
)

@Serializable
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

@Serializable
data class LibraryData(
    val playlists: List<Playlist> = emptyList(),
    val songs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
)

data class ArtistDetail(
    val artist: Artist,
    val topSongs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val genres: List<String> = emptyList(),
    val origin: String = "",
    val bornOrFormed: String = "",
    val bio: String = "",
)

data class ArtistSongsPage(
    val tracks: List<Track>,
    val nextOffset: Int,
    val hasMore: Boolean,
)

data class PlaylistEditResult(
    val syncedRemote: Boolean,
    val message: String,
)

data class PlaylistDeleteResult(
    val deletedRemote: Boolean,
    val message: String,
)

@Serializable
private data class PlaylistTrackCountMemoEntry(
    val count: Int,
    val lastModifiedDate: String = "",
    val fetchedAt: Long = 0L,
)

class MusicRepository(
    private val api: AppleMusicApi,
    private val sessionStore: SessionStore,
    private val prefs: AppPrefs,
    val playlistOverrides: PlaylistOverridesStore,
    private val diskCache: MusicDiskCache? = null,
    private val regionAvailability: RegionAvailabilityChecker? = null,
) {
    private data class CacheEntry<T>(val value: T, val at: Long)
    private val homeCache = mutableMapOf<String, CacheEntry<HomeData>>()
    private val chartsCache = mutableMapOf<String, CacheEntry<ChartsData>>()
    private val libraryCache = mutableMapOf<String, CacheEntry<LibraryData>>()
    private val releaseCache = mutableMapOf<String, CacheEntry<ReleaseDetail>>()
    private val creditsCache = mutableMapOf<String, SongCredits>()
    private val playlistArtworkMemo = mutableMapOf<String, String>()
    private val playlistTrackCountMemo = mutableMapOf<String, PlaylistTrackCountMemoEntry>()
    private val trackArtistsCache = mutableMapOf<String, List<Artist>>()
    private val albumArtistsCache = mutableMapOf<String, List<Artist>>()
    private val catalogAlbumCache = mutableMapOf<String, Album>()
    private val albumPopularCache = mutableMapOf<String, CacheEntry<AlbumPopularTracks>>()
    private val cacheLock = Any()
    private val playlistRemovalLock = Mutex()
    private val favoritesRefreshLock = Mutex()
    private val _favoriteTrackKeys = MutableStateFlow<Set<String>>(emptySet())
    val favoriteTrackKeys: StateFlow<Set<String>> = _favoriteTrackKeys.asStateFlow()
    private var favoritesSessionHash: Int? = null
    private val checkedFavoriteKeys = mutableSetOf<String>()
    @Volatile
    private var favoritePlaylistsDirtyAt: Long = 0L
    private val creditsJson = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val creditsDiskCache = diskCache?.subCache("credits", maxFiles = 200)

    // First accessed on the repository's IO dispatcher, never during app construction.
    private val playlistMemos = lazy {
        diskCache?.read(ARTWORK_MEMO_KEY, MapSerializer(String.serializer(), String.serializer()))
            ?.value
            ?.let { saved -> synchronized(cacheLock) { playlistArtworkMemo.putAll(saved) } }
        diskCache?.read(TRACK_COUNT_MEMO_KEY, MapSerializer(String.serializer(), PlaylistTrackCountMemoEntry.serializer()))
            ?.value
            ?.let { saved -> synchronized(cacheLock) { playlistTrackCountMemo.putAll(saved) } }
        Unit
    }

    suspend fun accountSubscription(): AppleSubscription = api.accountSubscription()

    private fun sessionHash(): Int = sessionStore.current?.mediaUserToken?.hashCode() ?: 0
    private fun homeKey(): String = "${activeStorefront()}:${sessionHash()}"
    private fun libraryKey(): String = "${activeStorefront()}:${sessionHash()}"
    internal fun playlistPositionKey(playlist: Playlist): String =
        releaseKey("playlist", playlist.id, playlist.isLibrary)

    private suspend fun resolveRegionAvailability(
        tracks: List<Track>,
        storefront: String,
        onProgress: (Float) -> Unit = {},
    ): List<Track> {
        val checker = regionAvailability ?: run {
            onProgress(1f)
            return tracks
        }
        val candidates = tracks.count { it.regionUnavailable }
        if (candidates == 0) {
            onProgress(1f)
            return tracks
        }
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val gate = Semaphore(4)
        return coroutineScope {
            tracks.map { track ->
                if (!track.regionUnavailable) {
                    async { track }
                } else {
                    async {
                        val unavailable = gate.withPermit {
                            try {
                                checker.isRegionUnavailable(track, storefront)
                            } catch (cancel: kotlinx.coroutines.CancellationException) {
                                throw cancel
                            } catch (_: Throwable) {
                                false
                            } finally {
                                onProgress(done.incrementAndGet().toFloat() / candidates.toFloat())
                            }
                        }
                        track.copy(regionUnavailable = unavailable)
                    }
                }
            }.awaitAll()
        }
    }

    private fun releaseKey(kind: String, id: String, library: Boolean): String =
        "${activeStorefront()}:$kind:$library:$id:${if (library) sessionHash() else 0}"

    private fun fresh(entry: CacheEntry<*>?, ttl: Long, dirtyAfter: Long = 0L): Boolean =
        entry != null && entry.at >= dirtyAfter && System.currentTimeMillis() - entry.at < ttl

    /** Show the last snapshot before refreshing, including on an offline cold start. */
    suspend fun peekHome(): HomeData? = withContext(Dispatchers.IO) {
        val key = homeKey()
        val entry = getOrLoadHomeEntry(key) ?: return@withContext null
        entry.value.copy(libraryPlaylists = applyPlaylistOverrides(entry.value.libraryPlaylists))
    }

    suspend fun peekCharts(type: String): ChartsData? = withContext(Dispatchers.IO) {
        val key = "${activeStorefront()}:$type"
        getOrLoadChartsEntry(key)?.value
    }

    suspend fun peekLibrary(): LibraryData? = withContext(Dispatchers.IO) {
        val key = libraryKey()
        val entry = getOrLoadLibraryEntry(key) ?: return@withContext null
        entry.value.copy(playlists = applyPlaylistOverrides(entry.value.playlists))
    }

    suspend fun peekPlaylist(id: String, library: Boolean): ReleaseDetail? = withContext(Dispatchers.IO) {
        val key = releaseKey("playlist", id, library)
        val entry = getOrLoadReleaseEntry(key) ?: return@withContext null
        applyReleaseOverride(entry.value, id, library)
    }

    suspend fun lastLibrarySyncedAt(): Long? = withContext(Dispatchers.IO) {
        getOrLoadLibraryEntry(libraryKey())?.at
    }

    suspend fun lastPlaylistSyncedAt(id: String, library: Boolean): Long? = withContext(Dispatchers.IO) {
        getOrLoadReleaseEntry(releaseKey("playlist", id, library))?.at
    }

    suspend fun lastAlbumSyncedAt(id: String, library: Boolean): Long? = withContext(Dispatchers.IO) {
        getOrLoadReleaseEntry(releaseKey("album", id, library))?.at
    }

    suspend fun peekAlbum(id: String, library: Boolean): ReleaseDetail? = withContext(Dispatchers.IO) {
        val key = releaseKey("album", id, library)
        getOrLoadReleaseEntry(key)?.value
    }

    /**
     * Reads credits from memory, the offline folder or the disk cache without a network request.
     */
    suspend fun peekSongCredits(track: Track, offlineDir: File? = null): SongCredits? = withContext(Dispatchers.IO) {
        val key = track.stableKey
        if (key.isBlank()) return@withContext null
        synchronized(cacheLock) { creditsCache[key]?.let { return@withContext it } }
        if (offlineDir != null) {
            val localFile = File(offlineDir, CREDITS_FILE_NAME)
            if (localFile.exists()) {
                val parsed = runCatching { creditsJson.decodeFromString<SongCredits>(localFile.readText()) }.getOrNull()
                if (parsed != null) {
                    synchronized(cacheLock) { creditsCache[key] = parsed }
                    return@withContext parsed
                }
            }
        }
        val cached = creditsDiskCache?.read("credits_$key", SongCredits.serializer())?.value
            ?: diskCache?.read("credits_$key", SongCredits.serializer())?.value
        if (cached != null) {
            synchronized(cacheLock) { creditsCache[key] = cached }
            return@withContext cached
        }
        null
    }

    /**
     * Asynchronously fetches full song credits & release metadata from Apple Music, caches them
     * on disk, and writes `credits.json` inside [offlineDir] when provided so offline playback
     * keeps complete track credits available.
     */
    suspend fun fetchSongCredits(
        track: Track,
        offlineDir: File? = null,
        force: Boolean = false,
    ): SongCredits? = withContext(Dispatchers.IO) {
        val key = track.stableKey
        if (key.isBlank()) return@withContext null
        val existing = peekSongCredits(track, offlineDir)
        if (!force && existing != null) {
            // Ensure an offline folder also receives a copy if it was previously cached only in diskCache.
            if (offlineDir != null && offlineDir.exists()) {
                val localFile = File(offlineDir, CREDITS_FILE_NAME)
                if (!localFile.exists()) writeCreditsFile(localFile, existing)
            }
            return@withContext existing
        }
        val catalogId = track.playableCatalogId ?: return@withContext existing
        val storefront = track.storefront.takeIf { it.matches(Regex("^[a-z]{2}$")) } ?: activeStorefront()

        val fetched = supervisorScope {
            val detailsDeferred = async { runCatching { api.catalogSongDetails(storefront, catalogId) }.getOrNull() }
            val creditsDeferred = async { runCatching { api.catalogSongCredits(storefront, catalogId) }.getOrDefault(emptyList()) }
            val songRes = detailsDeferred.await()
            val groups = creditsDeferred.await()
            if (songRes == null && groups.isEmpty()) return@supervisorScope null

            val attr = songRes?.attributes
            val albumAttr = songRes?.relationships?.albums?.data?.firstOrNull()?.attributes
            val traits = (attr?.audioTraits.orEmpty() + attr?.audioVariants.orEmpty() +
                albumAttr?.audioTraits.orEmpty() + albumAttr?.audioVariants.orEmpty())
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()

            SongCredits(
                trackKey = key,
                title = attr?.name?.takeIf { it.isNotBlank() } ?: track.title,
                artist = attr?.artistName?.takeIf { it.isNotBlank() } ?: track.artist,
                album = attr?.albumName?.takeIf { it.isNotBlank() } ?: albumAttr?.name?.takeIf { it.isNotBlank() } ?: track.album,
                composer = attr?.composerName?.trim().orEmpty(),
                recordLabel = albumAttr?.recordLabel?.trim().orEmpty(),
                copyright = albumAttr?.copyright?.trim().orEmpty(),
                releaseDate = attr?.releaseDate?.takeIf { it.isNotBlank() } ?: albumAttr?.releaseDate.orEmpty(),
                genres = attr?.genreNames?.filter { it.isNotBlank() }
                    ?.ifEmpty { albumAttr?.genreNames?.filter { it.isNotBlank() }.orEmpty() }
                    .orEmpty(),
                isrc = attr?.isrc?.trim().orEmpty(),
                trackNumber = attr?.trackNumber ?: track.trackNumber,
                trackCount = albumAttr?.trackCount ?: 0,
                discNumber = attr?.discNumber ?: track.discNumber,
                attribution = attr?.attribution?.trim().orEmpty(),
                audioTraits = traits,
                hasLyrics = attr?.hasLyrics ?: false,
                hasTimeSyncedLyrics = attr?.hasTimeSyncedLyrics ?: false,
                creditGroups = groups,
                fetchedAt = System.currentTimeMillis(),
            )
        } ?: return@withContext existing

        synchronized(cacheLock) { creditsCache[key] = fetched }
        creditsDiskCache?.write("credits_$key", fetched, SongCredits.serializer())
        if (offlineDir != null && offlineDir.exists()) {
            writeCreditsFile(File(offlineDir, CREDITS_FILE_NAME), fetched)
        }
        fetched
    }

    private fun writeCreditsFile(target: File, credits: SongCredits) {
        try {
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeText(creditsJson.encodeToString(credits))
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun getOrLoadHomeEntry(key: String): CacheEntry<HomeData>? {
        synchronized(cacheLock) { homeCache[key]?.let { return it } }
        val loaded = diskCache?.read("home_$key", HomeData.serializer()) ?: return null
        val entry = CacheEntry(loaded.value, loaded.savedAt)
        synchronized(cacheLock) { homeCache[key] = entry }
        return entry
    }

    private fun getOrLoadChartsEntry(key: String): CacheEntry<ChartsData>? {
        synchronized(cacheLock) { chartsCache[key]?.let { return it } }
        val loaded = diskCache?.read("charts_$key", ChartsData.serializer()) ?: return null
        val entry = CacheEntry(loaded.value, loaded.savedAt)
        synchronized(cacheLock) { chartsCache[key] = entry }
        return entry
    }

    private fun getOrLoadLibraryEntry(key: String): CacheEntry<LibraryData>? {
        synchronized(cacheLock) { libraryCache[key]?.let { return it } }
        val loaded = diskCache?.read("library_v6_$key", LibraryData.serializer()) ?: return null
        val entry = CacheEntry(loaded.value, loaded.savedAt)
        synchronized(cacheLock) { libraryCache[key] = entry }
        return entry
    }

    private fun getOrLoadReleaseEntry(key: String): CacheEntry<ReleaseDetail>? {
        synchronized(cacheLock) { releaseCache[key]?.let { return it } }
        val loaded = diskCache?.read("release_v3_$key", ReleaseDetail.serializer()) ?: return null
        val entry = CacheEntry(loaded.value, loaded.savedAt)
        synchronized(cacheLock) { releaseCache[key] = entry }
        return entry
    }

    private fun applyReleaseOverride(detail: ReleaseDetail, id: String, library: Boolean): ReleaseDetail {
        val ov = playlistOverrides.overrideFor(id) ?: return detail
        val reorderedTracks = applyCustomTrackOrder(detail.tracks, ov.customTrackOrder)
        return if (library) {
            detail.copy(
                title = ov.title?.takeIf { it.isNotBlank() } ?: detail.title,
                description = ov.description ?: detail.description,
                artworkUrl = ov.coverUri?.takeIf { it.isNotBlank() } ?: detail.artworkUrl,
                tracks = reorderedTracks,
            )
        } else {
            detail.copy(tracks = reorderedTracks)
        }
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
            playlistTrackCountMemo.clear()
            trackArtistsCache.clear()
            albumArtistsCache.clear()
            catalogAlbumCache.clear()
            favoritesSessionHash = null
            checkedFavoriteKeys.clear()
            ensureFavoritesLoadedLocked(sessionHash())
        }
    }

    suspend fun loadHome(force: Boolean = false): HomeData = withContext(Dispatchers.IO) {
        val session = sessionStore.current
        val storefront = activeStorefront()
        val key = homeKey()
        if (!force) {
            getOrLoadHomeEntry(key)
                ?.takeIf { fresh(it, HOME_TTL) && it.value.schemaVersion >= HOME_SCHEMA_VERSION }
                ?.let {
                    return@withContext it.value.copy(libraryPlaylists = applyPlaylistOverrides(it.value.libraryPlaylists))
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
                async { runCatching { api.libraryPlaylists(limit = 20, maxPages = 1).items }.getOrDefault(emptyList()) }
            } else null
            val recommendationsDeferred = if (session != null) {
                async { runCatching { api.listenNowRecommendations() }.getOrDefault(emptyList()) }
            } else null

            val songs = songsDeferred.await().results.songs.firstOrNull()?.data.orEmpty()
                .mapNotNull { it.toTrack(storefront) }
            val albums = albumsDeferred.await()?.results?.albums?.firstOrNull()?.data.orEmpty()
                .mapNotNull { it.toAlbum(storefront) }
            val playlists = playlistsDeferred.await()?.results?.playlists?.firstOrNull()?.data.orEmpty()
                .mapNotNull { it.toPlaylist(storefront) }
            val recent = resolveRegionAvailability(
                recentDeferred?.await().orEmpty().mapNotNull { it.toTrack(storefront, libraryScope = sessionHash()) },
                storefront,
            )
            val library = applyPlaylistOverrides(
                attachMissingPlaylistArtwork(
                    libraryDeferred?.await().orEmpty().mapNotNull { it.toPlaylist(storefront) },
                ),
            )
            val shelves = recommendationsDeferred?.await().orEmpty().mapNotNull { rec ->
                val title = rec.attributes.title.stringForDisplay
                    .ifBlank { rec.attributes.title.standard }
                    .ifBlank { rec.attributes.title.short }
                    .ifBlank { rec.attributes.titleWithoutName.stringForDisplay }
                    .ifBlank { rec.attributes.titleWithoutName.standard }
                    .ifBlank { rec.attributes.titleWithoutName.short }
                    .trim()
                if (title.isBlank()) return@mapNotNull null
                val items = rec.relationships.contents.data.mapNotNull { resource ->
                    when (resource.type) {
                        "albums", "library-albums" ->
                            resource.toAlbum(storefront)?.let { HomeShelfItem(album = it) }
                        "playlists", "library-playlists" ->
                            HomeShelfItem(playlist = resource.toPlaylist(storefront))
                        else -> null
                    }
                }
                if (items.isEmpty()) null else HomeShelf(id = rec.id, title = title, items = items)
            }

            HomeData(
                storefront = storefront,
                topSongs = songs,
                topAlbums = albums,
                topPlaylists = playlists,
                recentlyPlayed = recent,
                libraryPlaylists = library,
                signedIn = session != null,
                shelves = shelves,
                schemaVersion = HOME_SCHEMA_VERSION,
            )
        }
        val now = System.currentTimeMillis()
        synchronized(cacheLock) { homeCache[key] = CacheEntry(data, now) }
        diskCache?.write("home_$key", data, HomeData.serializer(), now)
        data
    }

    suspend fun loadCharts(type: String, force: Boolean = false): ChartsData = withContext(Dispatchers.IO) {
        val storefront = activeStorefront()
        val key = "$storefront:$type"
        if (!force) {
            getOrLoadChartsEntry(key)?.takeIf { fresh(it, CHARTS_TTL) }?.let { return@withContext it.value }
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
        val now = System.currentTimeMillis()
        synchronized(cacheLock) { chartsCache[key] = CacheEntry(data, now) }
        diskCache?.write("charts_$key", data, ChartsData.serializer(), now)
        data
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

    suspend fun loadLibrary(
        force: Boolean = false,
        onProgress: (Float) -> Unit = {},
    ): LibraryData =
        loadLibraryInternal(
            force = force,
            forceRefreshUnstampedCounts = force,
            onProgress = onProgress,
        )

    fun sortPlaylistsForUser(playlists: List<Playlist>): List<Playlist> {
        val current = prefs.settings.value
        return playlists.sortedWithPinned(current.pinnedPlaylistIds, current.libraryPlaylistSort)
    }

    /**
     * Fetches only the current account's library playlists (`/v1/me/library/playlists`) without
     * reloading all library songs and albums, preserving cached track counts and fallback covers
     * and updating any cached [LibraryData] snapshot in place without resetting its TTL.
     */
    suspend fun loadLibraryPlaylists(): List<Playlist> = withContext(Dispatchers.IO) {
        playlistMemos.value
        val storefront = activeStorefront()
        val key = libraryKey()
        val cachedById = peekLibrary()?.playlists.orEmpty().associateBy { it.id }
        val page = api.libraryPlaylists(100)
        val fresh = page.items.mapIndexedNotNull { idx, res ->
            res.toPlaylist(
                storefront = storefront,
                forceLibrary = true,
                addedOrder = if (page.sortedByDateAddedDesc) idx else -1,
            )
        }
        val enriched = mergePlaylistsWithCachedMetadata(
            fresh = fresh,
            cachedById = cachedById,
            trackCountLookup = { id ->
                synchronized(cacheLock) { playlistTrackCountMemo["$key:$id"]?.count }
            },
            artworkLookup = { id ->
                synchronized(cacheLock) { playlistArtworkMemo["$key:$id"] }
            },
        )
        val finalPlaylists = applyPlaylistOverrides(enriched)
        val updatedEntry = synchronized(cacheLock) {
            val existing = libraryCache[key]
            if (existing != null) {
                val updated = existing.value.copy(playlists = finalPlaylists)
                libraryCache[key] = existing.copy(value = updated)
                updated to existing.at
            } else {
                null
            }
        }
        if (updatedEntry != null) {
            diskCache?.write("library_v6_$key", updatedEntry.first, LibraryData.serializer(), updatedEntry.second)
        }
        finalPlaylists
    }

    private suspend fun loadLibraryInternal(
        force: Boolean,
        forceRefreshUnstampedCounts: Boolean,
        onProgress: (Float) -> Unit = {},
    ): LibraryData = withContext(Dispatchers.IO) {
        playlistMemos.value
        val storefront = activeStorefront()
        val key = libraryKey()
        if (!force) {
            getOrLoadLibraryEntry(key)?.takeIf { fresh(it, LIBRARY_TTL, dirtyAfter = favoritePlaylistsDirtyAt) }?.let {
                onProgress(1f)
                return@withContext it.value.copy(playlists = applyPlaylistOverrides(it.value.playlists))
            }
        }
        onProgress(0.06f)
        val data = coroutineScope {
            val playlistsDeferred = async {
                val page = api.libraryPlaylists(100)
                onProgress(0.22f)
                val playlists = page.items.mapIndexedNotNull { idx, res ->
                    res.toPlaylist(storefront, addedOrder = if (page.sortedByDateAddedDesc) idx else -1)
                }
                val withCounts = attachPlaylistTrackCounts(
                    playlists = playlists,
                    forceRefreshUnstamped = forceRefreshUnstampedCounts,
                    onProgress = { p -> onProgress(0.22f + p * 0.30f) },
                )
                attachMissingPlaylistArtwork(
                    playlists = withCounts,
                    onProgress = { p -> onProgress(0.52f + p * 0.16f) },
                )
            }
            val songsDeferred = async { api.librarySongs(100) }
            val albumsDeferred = async { api.libraryAlbums(100) }
            val playlists = playlistsDeferred.await()
            val songsPage = songsDeferred.await()
            val albumsPage = albumsDeferred.await()
            onProgress(0.72f)
            val songs = resolveRegionAvailability(
                songsPage.items.mapIndexedNotNull { idx, res ->
                    res.toTrack(storefront, addedOrder = if (songsPage.sortedByDateAddedDesc) idx else -1, libraryScope = sessionHash())
                },
                storefront,
                onProgress = { p -> onProgress(0.72f + p * 0.24f) },
            )
            val albums = albumsPage.items.mapIndexedNotNull { idx, res ->
                res.toAlbum(storefront, addedOrder = if (albumsPage.sortedByDateAddedDesc) idx else -1)
            }
            LibraryData(
                playlists = applyPlaylistOverrides(playlists),
                songs = songs,
                albums = albums,
            )
        }
        val now = System.currentTimeMillis()
        synchronized(cacheLock) { libraryCache[key] = CacheEntry(data, now) }
        diskCache?.write("library_v6_$key", data, LibraryData.serializer(), now)
        onProgress(1f)
        data
    }

    /**
     * Library playlists created in Apple Music often come back from the list endpoint with no
     * artwork at all. Fetch a lightweight fallback (playlist cover or first track cover) for
     * those entries so they no longer show a blank placeholder forever.
     */
    private suspend fun attachMissingPlaylistArtwork(
        playlists: List<Playlist>,
        onProgress: (Float) -> Unit = {},
    ): List<Playlist> {
        val missingCount = playlists.count { it.artworkUrl.isNullOrBlank() }
        if (missingCount == 0) {
            onProgress(1f)
            return playlists
        }
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val gate = Semaphore(6)
        var memoChanged = false
        val enriched = coroutineScope {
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
                        onProgress(done.incrementAndGet().toFloat() / missingCount.toFloat())
                        if (artwork.isNullOrBlank()) {
                            playlist
                        } else {
                            if (memo == null) {
                                synchronized(cacheLock) { playlistArtworkMemo[memoKey] = artwork }
                                memoChanged = true
                            }
                            playlist.copy(artworkUrl = artwork)
                        }
                    }
                }
            }.awaitAll()
        }
        if (memoChanged) {
            val snapshot = synchronized(cacheLock) { playlistArtworkMemo.toMap() }
            diskCache?.write(ARTWORK_MEMO_KEY, snapshot, MapSerializer(String.serializer(), String.serializer()))
        }
        return enriched
    }

    /**
     * Apple's library playlist list omits trackCount, so backfill each playlist's real song
     * total from its tracks relationship metadata. Memoized per (playlist, lastModifiedDate)
     * so background cache verification every 45s does not fire an N+1 HTTP storm.
     */
    private suspend fun attachPlaylistTrackCounts(
        playlists: List<Playlist>,
        forceRefreshUnstamped: Boolean = false,
        onProgress: (Float) -> Unit = {},
    ): List<Playlist> {
        if (playlists.isEmpty()) {
            onProgress(1f)
            return playlists
        }
        val total = playlists.size
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val now = System.currentTimeMillis()
        val libKey = libraryKey()
        val gate = Semaphore(4)
        var memoChanged = false
        val enriched = coroutineScope {
            playlists.map { playlist ->
                async {
                    try {
                        if (playlist.id.isBlank()) return@async playlist
                        val memoKey = "$libKey:${playlist.id}"
                        val memo = synchronized(cacheLock) { playlistTrackCountMemo[memoKey] }
                        val canReuseMemo = memo != null && when {
                            playlist.lastModifiedDate.isNotBlank() && memo.lastModifiedDate == playlist.lastModifiedDate -> true
                            !forceRefreshUnstamped && (now - memo.fetchedAt) < TRACK_COUNT_MEMO_TTL -> true
                            else -> false
                        }
                        if (canReuseMemo) {
                            return@async playlist.copy(trackCount = memo.count)
                        }
                        val fetched = gate.withPermit {
                            runCatching { api.libraryPlaylistTrackCount(playlist.id) }.getOrNull()
                        }
                        if (fetched != null) {
                            val entry = PlaylistTrackCountMemoEntry(
                                count = fetched,
                                lastModifiedDate = playlist.lastModifiedDate,
                                fetchedAt = now,
                            )
                            synchronized(cacheLock) { playlistTrackCountMemo[memoKey] = entry }
                            memoChanged = true
                            playlist.copy(trackCount = fetched)
                        } else if (memo != null) {
                            playlist.copy(trackCount = memo.count)
                        } else {
                            playlist
                        }
                    } finally {
                        onProgress(done.incrementAndGet().toFloat() / total.toFloat())
                    }
                }
            }.awaitAll()
        }
        if (memoChanged) {
            val snapshot = synchronized(cacheLock) { playlistTrackCountMemo.toMap() }
            diskCache?.write(
                TRACK_COUNT_MEMO_KEY,
                snapshot,
                MapSerializer(String.serializer(), PlaylistTrackCountMemoEntry.serializer()),
            )
        }
        return enriched
    }

    suspend fun loadPlaylist(
        id: String,
        library: Boolean = false,
        force: Boolean = false,
        onProgress: (Float) -> Unit = {},
    ): ReleaseDetail = withContext(Dispatchers.IO) {
        val storefront = activeStorefront()
        val key = releaseKey("playlist", id, library)
        if (!force) {
            val dirtyAfter = if (library) favoritePlaylistsDirtyAt else 0L
            getOrLoadReleaseEntry(key)?.takeIf { fresh(it, RELEASE_TTL, dirtyAfter = dirtyAfter) }?.let {
                onProgress(1f)
                return@withContext applyReleaseOverride(it.value, id, library)
            }
        }
        fetchPlaylist(id, library, storefront, key, onProgress = onProgress)
    }

    private suspend fun fetchPlaylist(
        id: String,
        library: Boolean,
        storefront: String,
        key: String,
        searchTarget: Track? = null,
        onProgress: (Float) -> Unit = {},
    ): ReleaseDetail {
        onProgress(0.10f)
        val (resource, tracks) = if (library) api.libraryPlaylist(id) else api.catalogPlaylist(storefront, id)
        onProgress(0.35f)
        val playlist = applyPlaylistOverride(resource.toPlaylist(storefront, library))
        val rawTracks = tracks.mapNotNull { it.toTrack(storefront, libraryScope = sessionHash()) }
        // A search may visit hundreds of playlists. Skip region probing and cache writes for misses.
        if (searchTarget != null && rawTracks.none(searchTarget::matches)) {
            val resolvedCount = maxOf(playlist.trackCount.coerceAtLeast(0), rawTracks.size)
            onProgress(1f)
            return ReleaseDetail(
                id = id,
                title = playlist.title,
                artist = playlist.curator,
                artworkUrl = playlist.artworkUrl ?: rawTracks.firstNotNullOfOrNull { it.artworkUrl },
                trackCount = resolvedCount,
                description = playlist.description,
                tracks = rawTracks,
                isLibrary = library,
            )
        }
        val mappedTracks = resolveRegionAvailability(
            rawTracks,
            storefront,
            onProgress = { p -> onProgress(0.35f + p * 0.60f) },
        )
        val resolvedCount = maxOf(playlist.trackCount.coerceAtLeast(0), mappedTracks.size)
        val detail = ReleaseDetail(
            id = id,
            title = playlist.title,
            artist = playlist.curator,
            artworkUrl = playlist.artworkUrl ?: mappedTracks.firstNotNullOfOrNull { it.artworkUrl },
            trackCount = resolvedCount,
            description = playlist.description,
            tracks = applyCustomTrackOrder(mappedTracks, playlistOverrides.overrideFor(id)?.customTrackOrder),
            isLibrary = library,
        )
        if (library) playlistMemos.value
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            releaseCache[key] = CacheEntry(detail, now)
            if (library) {
                val memoKey = "${libraryKey()}:$id"
                val prev = playlistTrackCountMemo[memoKey]
                playlistTrackCountMemo[memoKey] = PlaylistTrackCountMemoEntry(
                    count = resolvedCount,
                    lastModifiedDate = playlist.lastModifiedDate.ifBlank { prev?.lastModifiedDate.orEmpty() },
                    fetchedAt = now,
                )
            }
        }
        diskCache?.write("release_v3_$key", detail, ReleaseDetail.serializer(), now)
        if (library) {
            val snapshot = synchronized(cacheLock) { playlistTrackCountMemo.toMap() }
            diskCache?.write(
                TRACK_COUNT_MEMO_KEY,
                snapshot,
                MapSerializer(String.serializer(), PlaylistTrackCountMemoEntry.serializer()),
            )
        }
        onProgress(1f)
        return detail
    }

    suspend fun addSongToLibrary(track: Track) = withContext(Dispatchers.IO) {
        val catalogId = track.playableCatalogId
            ?: throw IllegalStateException("Only catalog songs can be added to your library.")
        api.addSongToLibrary(catalogId)
        invalidateLibraryAfterAdditions()
    }

    /** Adds multiple catalog songs to the user's Apple Music library and invalidates library caches. */
    suspend fun addSongsToLibrary(tracks: List<Track>): Int = withContext(Dispatchers.IO) {
        val catalogIds = tracks.mapNotNull { it.playableCatalogId }.distinct()
        if (catalogIds.isEmpty()) {
            throw IllegalStateException("Only catalog songs can be added to your library.")
        }
        val added = api.addSongsToLibrary(catalogIds)
        if (added > 0) invalidateLibraryAfterAdditions()
        added
    }

    private fun invalidateLibraryAfterAdditions() {
        synchronized(cacheLock) {
            libraryCache.clear()
            releaseCache.keys.filter { it.contains(":album:true:") }.toList().forEach { releaseCache.remove(it) }
        }
        diskCache?.deleteByPrefix("library_")
        diskCache?.deleteContaining(":album:true:")
    }

    private fun ensureFavoritesLoadedLocked(hash: Int) {
        if (favoritesSessionHash == hash) return
        favoritesSessionHash = hash
        checkedFavoriteKeys.clear()
        if (hash == 0) {
            _favoriteTrackKeys.value = emptySet()
            return
        }
        val persisted = diskCache?.read("favorites_v1_$hash", SetSerializer(String.serializer()))?.value.orEmpty()
        _favoriteTrackKeys.value = persisted
    }

    /**
     * Fetches Apple Music favorite/loved status for [tracks] in batches and updates [favoriteTrackKeys].
     * Already-checked keys in the current session are skipped unless [force] is true.
     */
    suspend fun refreshSongFavorites(tracks: List<Track>, force: Boolean = false) = withContext(Dispatchers.IO) {
        val hash = sessionHash()
        if (hash == 0) {
            synchronized(cacheLock) { ensureFavoritesLoadedLocked(0) }
            return@withContext
        }
        if (tracks.isEmpty()) {
            synchronized(cacheLock) { ensureFavoritesLoadedLocked(hash) }
            return@withContext
        }
        favoritesRefreshLock.withLock {
            val toQuery = synchronized(cacheLock) {
                ensureFavoritesLoadedLocked(hash)
                tracks.distinctBy { it.stableKey }.filter { track ->
                    track.stableKey.isNotBlank() && (force || track.stableKey !in checkedFavoriteKeys)
                }
            }
            if (toQuery.isEmpty()) return@withLock

            val catalogIds = toQuery.mapNotNull { it.playableCatalogId }.distinct()
            val libraryOnlyIds = toQuery.filter { it.playableCatalogId == null }
                .mapNotNull { it.libraryId }
                .distinct()

            val catalogRatings = if (catalogIds.isNotEmpty()) {
                runCatching { api.songRatings(catalogIds, library = false) }.getOrNull()
            } else emptyMap()
            val libraryRatings = if (libraryOnlyIds.isNotEmpty()) {
                runCatching { api.songRatings(libraryOnlyIds, library = true) }.getOrNull()
            } else emptyMap()

            if (catalogRatings == null && libraryRatings == null) return@withLock

            val updated = synchronized(cacheLock) {
                if (sessionHash() != hash) return@synchronized null
                val next = _favoriteTrackKeys.value.toMutableSet()
                for (track in toQuery) {
                    val catId = track.playableCatalogId
                    val libId = track.libraryId
                    val rating = when {
                        catId != null && catalogRatings != null -> catalogRatings[catId]
                        catId == null && libId != null && libraryRatings != null -> libraryRatings[libId]
                        else -> continue
                    }
                    checkedFavoriteKeys += track.stableKey
                    if (rating == 1) next += track.stableKey else next -= track.stableKey
                }
                val finalSet = next.toSet()
                val changed = finalSet != _favoriteTrackKeys.value
                _favoriteTrackKeys.value = finalSet
                if (changed) finalSet else null
            }
            if (updated != null) {
                diskCache?.write("favorites_v1_$hash", updated, SetSerializer(String.serializer()))
            }
        }
    }

    /**
     * Marks or unmarks [track] as Favorite (Loved) on Apple Music, optimistically updating
     * [favoriteTrackKeys] and rolling back only this track's membership if the request fails.
     */
    suspend fun setSongFavorite(track: Track, favorited: Boolean): Boolean = withContext(Dispatchers.IO) {
        val hash = sessionHash()
        check(hash != 0) { "Sign in with your Apple ID to favorite songs." }
        val key = track.stableKey
        val wasFavorited = synchronized(cacheLock) {
            ensureFavoritesLoadedLocked(hash)
            val prev = _favoriteTrackKeys.value
            val existed = key in prev
            _favoriteTrackKeys.value = if (favorited) prev + key else prev - key
            existed
        }
        try {
            api.setSongFavorite(track, favorited)
            val persisted = synchronized(cacheLock) {
                if (sessionHash() != hash) return@synchronized null
                checkedFavoriteKeys += key
                val next = if (favorited) _favoriteTrackKeys.value + key else _favoriteTrackKeys.value - key
                _favoriteTrackKeys.value = next
                // Mark cached library & library playlists stale so Favorite Songs refreshes when
                // online while preserving offline disk snapshots if the device goes offline.
                favoritePlaylistsDirtyAt = System.currentTimeMillis()
                libraryCache.clear()
                releaseCache.keys.filter { it.contains(":playlist:true:") }.toList().forEach { releaseCache.remove(it) }
                next
            }
            if (persisted != null) {
                diskCache?.write("favorites_v1_$hash", persisted, SetSerializer(String.serializer()))
            }
            favorited
        } catch (error: Throwable) {
            synchronized(cacheLock) {
                if (sessionHash() == hash) {
                    _favoriteTrackKeys.value = applyFavoriteRollback(_favoriteTrackKeys.value, key, wasFavorited)
                }
            }
            throw error
        }
    }

    suspend fun removeSongFromLibrary(track: Track): Unit = withContext(Dispatchers.IO) {
        api.removeSongFromLibrary(track)
        synchronized(cacheLock) {
            libraryCache.clear()
            homeCache.clear()
            releaseCache.keys.removeAll { it.contains(":true:") }
            playlistTrackCountMemo.clear()
        }
        diskCache?.deleteByPrefix("library_")
        diskCache?.deleteByPrefix("home_")
        diskCache?.deleteContaining(":true:")
        diskCache?.deleteByPrefix(TRACK_COUNT_MEMO_KEY)
    }

    suspend fun createLibraryPlaylist(
        name: String,
        description: String = "",
        initialTrack: Track? = null,
        coverUri: Uri? = null,
    ): Playlist = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotBlank()) { "Playlist name cannot be empty." }
        val created = api.createLibraryPlaylist(
            name = trimmed,
            description = description.trim(),
            initialTracks = listOfNotNull(initialTrack),
        )
        val id = created?.id?.takeIf { it.isNotBlank() }
        if (id != null && coverUri != null) {
            playlistOverrides.saveCoverFromUri(id, coverUri)
        }
        synchronized(cacheLock) {
            libraryCache.clear()
            homeCache.clear()
        }
        diskCache?.deleteByPrefix("library_")
        diskCache?.deleteByPrefix("home_")
        val storefront = activeStorefront()
        val playlist = created?.toPlaylist(storefront, forceLibrary = true)
            ?: Playlist(
                id = id ?: "local-${System.currentTimeMillis()}",
                title = trimmed,
                curator = "Your Library",
                description = description.trim(),
                trackCount = if (initialTrack != null) 1 else 0,
                storefront = storefront,
                isLibrary = true,
            )
        applyPlaylistOverride(playlist)
    }

    suspend fun addTrackToLibraryPlaylist(playlistId: String, track: Track) = withContext(Dispatchers.IO) {
        api.addTracksToLibraryPlaylist(playlistId, listOf(track))
        invalidatePlaylistCaches(playlistId)
    }

    suspend fun editLibraryPlaylist(
        playlistId: String,
        name: String,
        description: String,
        coverUri: Uri? = null,
        clearCover: Boolean = false,
        localOnly: Boolean = false,
    ): PlaylistEditResult = withContext(Dispatchers.IO) {
        val trimmedName = name.trim()
        require(trimmedName.isNotBlank()) { "Playlist name cannot be empty." }
        val trimmedDesc = description.trim()

        var coverSaved = false
        applyPlaylistChange(localOnly, { api.updateLibraryPlaylist(playlistId, trimmedName, trimmedDesc) }) {
            if (localOnly) playlistOverrides.saveMetadataOverride(playlistId, trimmedName, trimmedDesc)
            else playlistOverrides.clearMetadataOverride(playlistId)
            if (!localOnly) invalidatePlaylistCaches(playlistId)
            if (clearCover) {
                playlistOverrides.clearCover(playlistId)
            } else if (coverUri != null) {
                coverSaved = playlistOverrides.saveCoverFromUri(playlistId, coverUri) != null
            }
        }
        val coverNote = when {
            coverSaved -> " Custom cover saved on this device."
            coverUri != null -> " Could not save the selected cover."
            clearCover -> " Cover reset."
            else -> ""
        }
        val message = if (localOnly) "Saved locally in Sonora." else "Playlist updated."
        PlaylistEditResult(!localOnly, message + coverNote)
    }

    suspend fun deleteLibraryPlaylist(playlistId: String, localOnly: Boolean = false): PlaylistDeleteResult = withContext(Dispatchers.IO) {
        applyPlaylistChange(localOnly, { api.deleteLibraryPlaylist(playlistId) }) {
            if (localOnly) playlistOverrides.hidePlaylist(playlistId)
            else playlistOverrides.removePlaylistData(playlistId)
            prefs.unpinPlaylist(playlistId)
            prefs.removePlaylistPositions(playlistId)
            if (!localOnly) invalidatePlaylistCaches(playlistId)
        }
        val message = if (localOnly) "Hidden in Sonora." else "Playlist deleted from Apple Music."
        PlaylistDeleteResult(!localOnly, message)
    }

    suspend fun removeTrackFromLibraryPlaylist(playlistId: String, track: Track): Boolean = withContext(Dispatchers.IO) {
        playlistRemovalLock.withLock {
            api.removeTrackFromLibraryPlaylist(playlistId, track)
            invalidatePlaylistCaches(playlistId)
        }
        true
    }

    /**
     * Reorders tracks in a playlist. For signed-in library playlists, attempts Apple Music cloud
     * sync first and falls back safely to a persistent local order override in [playlistOverrides]
     * if Apple rejects remote reordering (never destructively removing songs).
     */
    suspend fun reorderPlaylistTracks(
        playlistId: String,
        library: Boolean,
        orderedTracks: List<Track>,
    ): PlaylistEditResult = withContext(Dispatchers.IO) {
        val orderKeys = orderedTracks.map(::playlistTrackOrderKey)
        val syncedRemote = if (library && sessionStore.current != null) {
            runCatching { api.reorderLibraryPlaylistTracks(playlistId, orderedTracks) }.isSuccess
        } else {
            false
        }
        if (syncedRemote) {
            playlistOverrides.clearTrackOrderOverride(playlistId)
        } else {
            playlistOverrides.saveTrackOrderOverride(playlistId, orderKeys)
        }
        val key = releaseKey("playlist", playlistId, library)
        val now = System.currentTimeMillis()
        val updatedDetail = synchronized(cacheLock) {
            val existing = releaseCache[key]?.value
            if (existing != null) {
                val updated = existing.copy(tracks = orderedTracks)
                releaseCache[key] = CacheEntry(updated, now)
                updated
            } else {
                null
            }
        }
        if (updatedDetail != null) {
            diskCache?.write("release_v3_$key", updatedDetail, ReleaseDetail.serializer(), now)
        }
        PlaylistEditResult(
            syncedRemote = syncedRemote,
            message = if (syncedRemote) "Playlist order updated." else "Order saved in Sonora.",
        )
    }

    suspend fun clearPlaylistTrackOrderOverride(playlistId: String, library: Boolean) = withContext(Dispatchers.IO) {
        playlistOverrides.clearTrackOrderOverride(playlistId)
        invalidatePlaylistCaches(playlistId)
    }

    suspend fun restoreHiddenPlaylists() = withContext(Dispatchers.IO) {
        playlistOverrides.unhideAll()
        synchronized(cacheLock) {
            libraryCache.clear()
            homeCache.clear()
        }
        diskCache?.deleteByPrefix("library_")
        diskCache?.deleteByPrefix("home_")
    }

    /** Clears in-memory caches and reloads disk-backed memos after restoring a backup archive. */
    fun reloadMemoryCachesFromDisk() {
        synchronized(cacheLock) {
            homeCache.clear()
            chartsCache.clear()
            libraryCache.clear()
            releaseCache.clear()
            creditsCache.clear()
            playlistArtworkMemo.clear()
            playlistTrackCountMemo.clear()
            trackArtistsCache.clear()
            albumArtistsCache.clear()
            catalogAlbumCache.clear()
            favoritesSessionHash = null
            checkedFavoriteKeys.clear()
            ensureFavoritesLoadedLocked(sessionHash())
        }
        diskCache?.read(ARTWORK_MEMO_KEY, MapSerializer(String.serializer(), String.serializer()))
            ?.value
            ?.let { saved -> synchronized(cacheLock) { playlistArtworkMemo.putAll(saved) } }
        diskCache?.read(TRACK_COUNT_MEMO_KEY, MapSerializer(String.serializer(), PlaylistTrackCountMemoEntry.serializer()))
            ?.value
            ?.let { saved -> synchronized(cacheLock) { playlistTrackCountMemo.putAll(saved) } }
    }

    /** Prefer a cached hit, but only report absence after checking the current library. */
    suspend fun findTrackInLibraryPlaylists(track: Track): Playlist? = withContext(Dispatchers.IO) {
        check(sessionStore.current != null) { "Sign in to search playlists." }
        val storefront = activeStorefront()
        findContainingPlaylist(
            track, peekLibrary()?.playlists.orEmpty(),
            cached = { peekPlaylist(it.id, library = true)?.tracks },
            refresh = {
                // Fetch only playlist metadata, without the library's songs, artwork or albums.
                val current = api.libraryPlaylists().items.map { it.toPlaylist(storefront, forceLibrary = true) }
                applyPlaylistOverrides(current)
            },
            load = { playlist ->
                val key = releaseKey("playlist", playlist.id, library = true)
                fetchPlaylist(playlist.id, true, storefront, key, searchTarget = track).tracks
            },
        )
    }

    /**
     * Instantly reports membership for every library playlist that already has a cached track list
     * in memory or on disk, marking uncached playlists as [PlaylistMembership.CHECKING].
     */
    suspend fun cachedPlaylistMembership(
        track: Track,
        playlists: List<Playlist>,
    ): Map<String, PlaylistMembership> = withContext(Dispatchers.IO) {
        val result = LinkedHashMap<String, PlaylistMembership>(playlists.size)
        for (playlist in playlists) {
            val detail = peekPlaylist(playlist.id, library = true)
            result[playlist.id] = when {
                detail != null -> if (detail.tracks.any { track.matchesInPlaylist(it) }) {
                    PlaylistMembership.IN_PLAYLIST
                } else {
                    PlaylistMembership.NOT_IN_PLAYLIST
                }
                else -> PlaylistMembership.CHECKING
            }
        }
        result
    }

    /** Loads [playlistId] (using fresh cache when available) and checks whether it contains [track]. */
    suspend fun checkPlaylistContainsTrack(
        playlistId: String,
        track: Track,
    ): PlaylistMembership = withContext(Dispatchers.IO) {
        try {
            val detail = loadPlaylist(playlistId, library = true, force = false)
            if (detail.tracks.any { track.matchesInPlaylist(it) }) {
                PlaylistMembership.IN_PLAYLIST
            } else {
                PlaylistMembership.NOT_IN_PLAYLIST
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            PlaylistMembership.UNKNOWN
        }
    }

    private fun invalidatePlaylistCaches(playlistId: String) {
        playlistMemos.value
        val countSnapshot = synchronized(cacheLock) {
            libraryCache.clear()
            homeCache.clear()
            releaseCache.keys.filter { it.contains(":$playlistId:") }.toList().forEach { releaseCache.remove(it) }
            val removed = playlistTrackCountMemo.keys.filter { it.endsWith(":$playlistId") }.toList()
            removed.forEach { playlistTrackCountMemo.remove(it) }
            if (removed.isNotEmpty()) playlistTrackCountMemo.toMap() else null
        }
        if (countSnapshot != null) {
            diskCache?.write(
                TRACK_COUNT_MEMO_KEY,
                countSnapshot,
                MapSerializer(String.serializer(), PlaylistTrackCountMemoEntry.serializer()),
            )
        }
        diskCache?.deleteByPrefix("library_")
        diskCache?.deleteByPrefix("home_")
        diskCache?.deleteContaining(":$playlistId:")
    }

    private fun applyPlaylistOverrides(playlists: List<Playlist>): List<Playlist> =
        playlists.filterNot { playlistOverrides.isHidden(it.id) }.map { applyPlaylistOverride(it) }

    private fun applyPlaylistOverride(playlist: Playlist): Playlist {
        val ov = playlistOverrides.overrideFor(playlist.id) ?: return playlist
        return playlist.copy(
            title = ov.title?.takeIf { it.isNotBlank() } ?: playlist.title,
            description = ov.description ?: playlist.description,
            artworkUrl = ov.coverUri?.takeIf { it.isNotBlank() } ?: playlist.artworkUrl,
        )
    }

    suspend fun loadAlbum(
        id: String,
        library: Boolean = false,
        force: Boolean = false,
        onProgress: (Float) -> Unit = {},
    ): ReleaseDetail = withContext(Dispatchers.IO) {
        val storefront = activeStorefront()
        val key = releaseKey("album", id, library)
        if (!force) {
            getOrLoadReleaseEntry(key)?.takeIf { fresh(it, RELEASE_TTL) }?.let {
                onProgress(1f)
                return@withContext it.value
            }
        }
        onProgress(0.10f)
        val (resource, tracks) = if (library) api.libraryAlbum(id) else api.catalogAlbum(storefront, id)
        onProgress(0.40f)
        val album = resource.toAlbum(storefront, library) ?: Album(
            id = id,
            title = resource.attributes.name.ifBlank { "Untitled Album" },
            artist = resource.attributes.artistName.ifBlank { "Unknown Artist" },
            artworkUrl = resource.attributes.artwork.url.takeIf { it.isNotBlank() },
            storefront = storefront,
            isLibrary = library,
        )
        val mappedTracks = resolveRegionAvailability(
            tracks.mapNotNull { it.toTrack(storefront, libraryScope = sessionHash()) },
            storefront,
            onProgress = { p -> onProgress(0.40f + p * 0.55f) },
        )
        val detail = ReleaseDetail(
            id = id,
            title = album.title,
            artist = album.artist,
            artworkUrl = album.artworkUrl ?: mappedTracks.firstNotNullOfOrNull { it.artworkUrl },
            trackCount = maxOf(album.trackCount, mappedTracks.size),
            releaseDate = album.releaseDate,
            genre = album.genre,
            description = album.editorialNotes,
            tracks = mappedTracks,
            isLibrary = library,
            catalogId = album.catalogId,
            artistId = album.artistId ?: mappedTracks.firstNotNullOfOrNull { it.artistId },
            appleMusicUrl = album.appleMusicUrl,
            recordLabel = album.recordLabel,
            copyright = album.copyright,
            audioTraits = album.audioTraits,
            isExplicit = album.isExplicit,
            isSingle = album.isSingle,
            catalogTrackCount = album.catalogTrackCount,
        )
        val now = System.currentTimeMillis()
        synchronized(cacheLock) { releaseCache[key] = CacheEntry(detail, now) }
        diskCache?.write("release_v3_$key", detail, ReleaseDetail.serializer(), now)
        onProgress(1f)
        detail
    }

    suspend fun loadArtist(id: String): ArtistDetail {
        val storefront = activeStorefront()
        val (resource, topSongs) = api.catalogArtist(storefront, id)
        val artist = resource.toArtist(storefront)
        val albums = resource.relationships.albums.data.mapNotNull { it.toAlbum(storefront) }
        val attrs = resource.attributes
        val rawBio = attrs.artistBio.ifBlank {
            attrs.editorialNotes.standard.ifBlank { attrs.editorialNotes.short }
        }
        return ArtistDetail(
            artist = artist ?: Artist(id = id, name = attrs.name, storefront = storefront),
            topSongs = topSongs.mapNotNull { it.toTrack(storefront) },
            albums = albums,
            genres = attrs.genreNames.map { it.trim() }.filter { it.isNotBlank() && !it.equals("Music", ignoreCase = true) },
            origin = attrs.origin.trim(),
            bornOrFormed = attrs.bornOrFormed.trim(),
            bio = cleanAppleBio(rawBio),
        )
    }

    suspend fun loadArtistSongs(id: String, offset: Int = 0, limit: Int = 100): ArtistSongsPage {
        val storefront = activeStorefront()
        val (raw, hasMore) = api.catalogArtistSongs(storefront, id, offset = offset, limit = limit)
        val tracks = raw.mapNotNull { it.toTrack(storefront) }
        return ArtistSongsPage(
            tracks = tracks,
            nextOffset = offset + raw.size,
            hasMore = hasMore && raw.isNotEmpty(),
        )
    }

    /**
     * Resolves one or more Apple Music catalog [Artist] entries for [track].
     * Uses an embedded catalog artist ID first, then Apple's `/songs/{id}/artists` relationship
     * endpoint (which also returns all collaborators), and finally falls back to catalog artist
     * search for cloud-uploaded or region-mismatched tracks.
     */
    suspend fun resolveArtistsForTrack(track: Track): List<Artist> = withContext(Dispatchers.IO) {
        val storefront = activeStorefront()
        val cacheKey = "$storefront:${track.stableKey}:${track.artist}"
        synchronized(cacheLock) { trackArtistsCache[cacheKey]?.let { return@withContext it } }

        val directId = track.artistId?.takeIf { it.isNotBlank() && !it.startsWith("r.") }
        val catalogSongId = track.playableCatalogId

        val resolved: List<Artist> = buildList {
            if (catalogSongId != null) {
                val linked = runCatching { api.catalogSongArtists(storefront, catalogSongId) }
                    .getOrNull()
                    .orEmpty()
                    .mapNotNull { it.toArtist(storefront) }
                addAll(linked)
            }
            if (isEmpty() && directId != null) {
                add(Artist(id = directId, name = track.artist.trim().ifBlank { "Artist" }, storefront = storefront))
            }
            if (isEmpty()) {
                val candidates = extractArtistSearchCandidates(track.artist)
                for (candidate in candidates.take(3)) {
                    val searchRes = runCatching { api.search(storefront, candidate, limit = 8) }.getOrNull()
                        ?: continue
                    val matches = searchRes.artists.data.mapNotNull { it.toArtist(storefront) }
                    if (matches.isEmpty()) continue
                    val exact = matches.firstOrNull { it.name.equals(candidate, ignoreCase = true) }
                    val picked = exact ?: matches.firstOrNull {
                        it.name.contains(candidate, ignoreCase = true) ||
                            candidate.contains(it.name, ignoreCase = true)
                    } ?: matches.first()
                    add(picked)
                    if (exact != null || size >= 2) break
                }
            }
        }.distinctBy { it.id }

        if (resolved.isNotEmpty()) {
            synchronized(cacheLock) {
                if (trackArtistsCache.size > 120) trackArtistsCache.clear()
                trackArtistsCache[cacheKey] = resolved
            }
        }
        resolved
    }

    /**
     * Resolves the Apple Music catalog [Album] corresponding to [detail] (whether opened from
     * the user's library or catalog), using catalog IDs, embedded song relationships, and a
     * verified title+artist search fallback. Always returns an [Album] with `isLibrary = false`.
     */
    suspend fun resolveCatalogAlbum(detail: ReleaseDetail): Album? = withContext(Dispatchers.IO) {
        val storefront = activeStorefront()
        val cacheKey = "$storefront:${detail.isLibrary}:${detail.id}:${detail.catalogId.orEmpty()}"
        synchronized(cacheLock) { catalogAlbumCache[cacheKey]?.let { return@withContext it } }

        suspend fun fetchCatalogById(candidateId: String?): Album? {
            val clean = candidateId?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("l.") } ?: return null
            return runCatching { api.catalogAlbumResource(storefront, clean) }
                .getOrNull()
                ?.toAlbum(storefront, forceLibrary = false)
                ?.copy(isLibrary = false)
        }

        var resolved: Album? = if (!detail.isLibrary) {
            fetchCatalogById(detail.id) ?: Album(
                id = detail.id,
                title = detail.title,
                artist = detail.artist,
                artworkUrl = detail.artworkUrl,
                trackCount = detail.trackCount,
                releaseDate = detail.releaseDate,
                genre = detail.genre,
                storefront = storefront,
                isLibrary = false,
                isSingle = detail.isSingle,
                catalogId = detail.id,
                artistId = detail.artistId,
                appleMusicUrl = detail.appleMusicUrl,
                recordLabel = detail.recordLabel,
                copyright = detail.copyright,
                editorialNotes = detail.description,
                audioTraits = detail.audioTraits,
                isExplicit = detail.isExplicit,
            )
        } else {
            fetchCatalogById(detail.catalogId)
                ?: detail.tracks.firstNotNullOfOrNull { it.albumId?.takeIf { aid -> !aid.startsWith("l.") } }
                    ?.let { fetchCatalogById(it) }
                ?: run {
                    val songId = detail.tracks.firstNotNullOfOrNull { it.playableCatalogId }
                    val linked = songId?.let { id ->
                        runCatching { api.catalogSongAlbums(storefront, id) }.getOrNull()?.firstOrNull()
                    }
                    linked?.id?.let { fetchCatalogById(it) } ?: linked?.toAlbum(storefront, forceLibrary = false)?.copy(isLibrary = false)
                }
                ?: run {
                    // Fallback for older cached library albums saved before catalogId was stored.
                    val freshLib = runCatching { api.libraryAlbum(detail.id).first }.getOrNull()
                    val freshCatalogId = freshLib?.toAlbum(storefront, forceLibrary = true)?.catalogId
                    fetchCatalogById(freshCatalogId)
                }
                ?: run {
                    val cleanTitle = detail.title.takeIfMeaningful()
                    val cleanArtist = detail.artist.takeIfMeaningful()
                    if (cleanTitle == null) {
                        null
                    } else {
                        val term = listOfNotNull(cleanTitle, cleanArtist).joinToString(" ")
                        val candidates = runCatching { api.search(storefront, term, limit = 10) }
                            .getOrNull()
                            ?.albums
                            ?.data
                            .orEmpty()
                            .mapNotNull { it.toAlbum(storefront, forceLibrary = false)?.copy(isLibrary = false) }
                        val picked = candidates.firstOrNull { cand ->
                            cand.title.equals(cleanTitle, ignoreCase = true) &&
                                (cleanArtist == null || cand.artist.equals(cleanArtist, ignoreCase = true))
                        } ?: candidates.firstOrNull { cand ->
                            (cand.title.equals(cleanTitle, ignoreCase = true) ||
                                cand.title.contains(cleanTitle, ignoreCase = true) ||
                                cleanTitle.contains(cand.title, ignoreCase = true)) &&
                                (cleanArtist == null ||
                                    cand.artist.contains(cleanArtist, ignoreCase = true) ||
                                    cleanArtist.contains(cand.artist, ignoreCase = true))
                        }
                        picked?.id?.let { fetchCatalogById(it) } ?: picked
                    }
                }
        }

        if (resolved != null) {
            resolved = resolved.copy(isLibrary = false)
            synchronized(cacheLock) {
                if (catalogAlbumCache.size > 120) catalogAlbumCache.clear()
                catalogAlbumCache[cacheKey] = resolved
            }
        }
        resolved
    }

    /** Returns an external `music.apple.com` URL for [detail] if a catalog ID or URL is known. */
    fun albumAppleMusicUrl(detail: ReleaseDetail, catalogAlbum: Album? = null): String? {
        val explicit = catalogAlbum?.appleMusicUrl?.takeIf { it.isNotBlank() }
            ?: detail.appleMusicUrl?.takeIf { it.isNotBlank() }
        if (explicit != null) return explicit
        val catalogId = catalogAlbum?.catalogId?.takeIf { it.isNotBlank() && !it.startsWith("l.") }
            ?: catalogAlbum?.id?.takeIf { !catalogAlbum.isLibrary && it.isNotBlank() && !it.startsWith("l.") }
            ?: detail.catalogId?.takeIf { it.isNotBlank() && !it.startsWith("l.") }
            ?: detail.id.takeIf { !detail.isLibrary && it.isNotBlank() && !it.startsWith("l.") }
            ?: return null
        return "https://music.apple.com/${activeStorefront()}/album/$catalogId"
    }

    /**
     * Loads Apple Music's popular-track indicators for an album (both catalog and library albums),
     * cached in memory and on disk for [ALBUM_POPULAR_TTL]. Falls back to cross-referencing the
     * album artist's top songs if the public web page yields no explicit indicators.
     */
    suspend fun loadAlbumPopularTracks(detail: ReleaseDetail): AlbumPopularTracks = withContext(Dispatchers.IO) {
        val storefront = activeStorefront()
        val catalogId = detail.catalogId?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("l.") }
            ?: detail.id.trim().takeIf { !detail.isLibrary && it.isNotBlank() && !it.startsWith("l.") }
            ?: resolveCatalogAlbum(detail)?.let { resolved ->
                resolved.catalogId?.takeIf { it.isNotBlank() && !it.startsWith("l.") }
                    ?: resolved.id.takeIf { !resolved.isLibrary && it.isNotBlank() && !it.startsWith("l.") }
            }
            ?: return@withContext AlbumPopularTracks()

        val cacheKey = "${storefront}_$catalogId"
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            albumPopularCache[cacheKey]?.takeIf { now - it.at < ALBUM_POPULAR_TTL }?.let {
                return@withContext it.value
            }
        }
        diskCache?.read("album_popular_v1_$cacheKey", AlbumPopularTracks.serializer())
            ?.takeIf { now - it.savedAt < ALBUM_POPULAR_TTL }
            ?.let { diskEntry ->
                synchronized(cacheLock) {
                    if (albumPopularCache.size > 120) albumPopularCache.clear()
                    albumPopularCache[cacheKey] = CacheEntry(diskEntry.value, diskEntry.savedAt)
                }
                return@withContext diskEntry.value
            }

        var popular = api.catalogAlbumPopularTracks(storefront, catalogId)
        if (popular.isEmpty && detail.tracks.size > 1) {
            val artistId = detail.artistId?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("r.") }
                ?: detail.tracks.firstNotNullOfOrNull { it.artistId?.trim()?.takeIf { id -> id.isNotBlank() && !id.startsWith("r.") } }
            if (artistId != null) {
                val topSongs = runCatching { api.catalogArtist(storefront, artistId).second }
                    .getOrNull()
                    .orEmpty()
                    .mapNotNull { it.toTrack(storefront) }
                if (topSongs.isNotEmpty()) {
                    val topIds = topSongs.mapNotNull { it.playableCatalogId }.toSet()
                    val topTitles = topSongs.map { normalizePopularTrackTitle(it.title) }.filter { it.isNotBlank() }.toSet()
                    val matchedIds = mutableSetOf<String>()
                    val matchedDiscTracks = mutableSetOf<String>()
                    val matchedTitles = mutableSetOf<String>()
                    for (track in detail.tracks) {
                        val catId = track.playableCatalogId
                        val normTitle = normalizePopularTrackTitle(track.title)
                        if ((catId != null && catId in topIds) || (normTitle.isNotBlank() && normTitle in topTitles)) {
                            if (catId != null) matchedIds += catId
                            if (track.trackNumber > 0) {
                                matchedDiscTracks += "${track.discNumber.coerceAtLeast(1)}:${track.trackNumber}"
                            }
                            if (normTitle.isNotBlank()) matchedTitles += normTitle
                        }
                    }
                    popular = AlbumPopularTracks(
                        catalogIds = matchedIds,
                        discTrackKeys = matchedDiscTracks,
                        normalizedTitles = matchedTitles,
                    )
                }
            }
        }

        if (!popular.isEmpty) {
            synchronized(cacheLock) {
                if (albumPopularCache.size > 120) albumPopularCache.clear()
                albumPopularCache[cacheKey] = CacheEntry(popular, now)
            }
            diskCache?.write("album_popular_v1_$cacheKey", popular, AlbumPopularTracks.serializer(), now)
        }
        popular
    }

    /**
     * Resolves one or more Apple Music catalog [Artist] entries for [detail].
     * Prefers Apple's `/albums/{id}/artists` relationship, then falls back to embedded artist ID,
     * track artists, and catalog artist search.
     */
    suspend fun resolveArtistsForAlbum(detail: ReleaseDetail): List<Artist> = withContext(Dispatchers.IO) {
        val storefront = activeStorefront()
        val cacheKey = "$storefront:${detail.isLibrary}:${detail.id}:${detail.artist}"
        synchronized(cacheLock) { albumArtistsCache[cacheKey]?.let { return@withContext it } }

        val directAlbumCatalogId = detail.catalogId?.takeIf { it.isNotBlank() && !it.startsWith("l.") }
            ?: detail.id.takeIf { !detail.isLibrary && it.isNotBlank() && !it.startsWith("l.") }
            ?: detail.tracks.firstNotNullOfOrNull { it.albumId?.takeIf { aid -> !aid.startsWith("l.") } }

        val resolved: List<Artist> = buildList {
            if (directAlbumCatalogId != null) {
                val linked = runCatching { api.catalogAlbumArtists(storefront, directAlbumCatalogId) }
                    .getOrNull()
                    .orEmpty()
                    .mapNotNull { it.toArtist(storefront) }
                addAll(linked)
            }
            if (isEmpty() && detail.isLibrary && directAlbumCatalogId == null) {
                val catalogAlbum = runCatching { resolveCatalogAlbum(detail) }.getOrNull()
                val catalogId = catalogAlbum?.id?.takeIf { !it.startsWith("l.") }
                if (catalogId != null) {
                    val linked = runCatching { api.catalogAlbumArtists(storefront, catalogId) }
                        .getOrNull()
                        .orEmpty()
                        .mapNotNull { it.toArtist(storefront) }
                    addAll(linked)
                }
                if (isEmpty() && catalogAlbum?.artistId != null && !catalogAlbum.artistId.startsWith("r.")) {
                    add(
                        Artist(
                            id = catalogAlbum.artistId,
                            name = detail.artist.trim().ifBlank { catalogAlbum.artist }.ifBlank { "Artist" },
                            storefront = storefront,
                        ),
                    )
                }
            }
            if (isEmpty()) {
                val directArtistId = detail.artistId?.takeIf { it.isNotBlank() && !it.startsWith("r.") }
                if (directArtistId != null) {
                    add(Artist(id = directArtistId, name = detail.artist.trim().ifBlank { "Artist" }, storefront = storefront))
                }
            }
            if (isEmpty() && detail.tracks.isNotEmpty()) {
                val trackArtists = runCatching { resolveArtistsForTrack(detail.tracks.first()) }.getOrNull().orEmpty()
                val cleanAlbumArtist = detail.artist.takeIfMeaningful()
                if (cleanAlbumArtist != null) {
                    val matching = trackArtists.filter {
                        it.name.equals(cleanAlbumArtist, ignoreCase = true) ||
                            cleanAlbumArtist.contains(it.name, ignoreCase = true) ||
                            it.name.contains(cleanAlbumArtist, ignoreCase = true)
                    }
                    addAll(if (matching.isNotEmpty()) matching else trackArtists)
                } else {
                    addAll(trackArtists)
                }
            }
            if (isEmpty()) {
                val candidates = extractArtistSearchCandidates(detail.artist)
                for (candidate in candidates.take(3)) {
                    val searchRes = runCatching { api.search(storefront, candidate, limit = 8) }.getOrNull()
                        ?: continue
                    val matches = searchRes.artists.data.mapNotNull { it.toArtist(storefront) }
                    if (matches.isEmpty()) continue
                    val exact = matches.firstOrNull { it.name.equals(candidate, ignoreCase = true) }
                    val picked = exact ?: matches.firstOrNull {
                        it.name.contains(candidate, ignoreCase = true) ||
                            candidate.contains(it.name, ignoreCase = true)
                    } ?: matches.first()
                    add(picked)
                    if (exact != null || size >= 2) break
                }
            }
        }.distinctBy { it.id }

        if (resolved.isNotEmpty()) {
            synchronized(cacheLock) {
                if (albumArtistsCache.size > 120) albumArtistsCache.clear()
                albumArtistsCache[cacheKey] = resolved
            }
        }
        resolved
    }

    /**
     * Silently checks Apple Music if the cached snapshot is older than [maxAgeMs], merges remote
     * updates with local overrides, updates disk cache, and returns the new snapshot only if it
     * differs from what is currently cached. Never throws on transient network errors.
     */
    private fun storeReconciledHome(key: String, data: HomeData) {
        val now = System.currentTimeMillis()
        synchronized(cacheLock) { homeCache[key] = CacheEntry(data, now) }
        diskCache?.write("home_$key", data, HomeData.serializer(), now)
    }

    private fun storeReconciledLibrary(key: String, data: LibraryData) {
        val now = System.currentTimeMillis()
        synchronized(cacheLock) { libraryCache[key] = CacheEntry(data, now) }
        diskCache?.write("library_v6_$key", data, LibraryData.serializer(), now)
    }

    private fun storeReconciledRelease(key: String, detail: ReleaseDetail) {
        val now = System.currentTimeMillis()
        synchronized(cacheLock) { releaseCache[key] = CacheEntry(detail, now) }
        diskCache?.write("release_v3_$key", detail, ReleaseDetail.serializer(), now)
    }

    suspend fun verifyHomeIfStale(maxAgeMs: Long = VERIFY_INTERVAL_MS): HomeData? = withContext(Dispatchers.IO) {
        val key = homeKey()
        val existing = getOrLoadHomeEntry(key)
        if (existing != null && fresh(existing, maxAgeMs)) return@withContext null
        val freshData = runCatching { loadHome(force = true) }.getOrNull() ?: return@withContext null
        val reconciled = reconcileHome(existing?.value, freshData)
        if (reconciled != freshData) storeReconciledHome(key, reconciled)
        if (existing == null || !sameHomeForUi(existing.value, reconciled)) reconciled else null
    }

    suspend fun verifyLibraryIfStale(maxAgeMs: Long = VERIFY_INTERVAL_MS): LibraryData? = withContext(Dispatchers.IO) {
        if (sessionStore.current == null) return@withContext null
        val key = libraryKey()
        val existing = getOrLoadLibraryEntry(key)
        if (existing != null && fresh(existing, maxAgeMs)) return@withContext null
        val freshData = runCatching {
            loadLibraryInternal(force = true, forceRefreshUnstampedCounts = false)
        }.getOrNull() ?: return@withContext null
        val reconciled = reconcileLibrary(existing?.value, freshData)
        if (reconciled != freshData) storeReconciledLibrary(key, reconciled)
        if (existing == null || !sameLibraryForUi(existing.value, reconciled)) reconciled else null
    }

    suspend fun verifyPlaylistIfStale(
        id: String,
        library: Boolean,
        maxAgeMs: Long = VERIFY_INTERVAL_MS,
    ): ReleaseDetail? = withContext(Dispatchers.IO) {
        val key = releaseKey("playlist", id, library)
        val existing = getOrLoadReleaseEntry(key)
        if (existing != null && fresh(existing, maxAgeMs)) return@withContext null
        val freshData = runCatching { loadPlaylist(id, library, force = true) }.getOrNull() ?: return@withContext null
        val reconciled = reconcileReleaseDetail(existing?.value, freshData)
        if (reconciled != freshData) storeReconciledRelease(key, reconciled)
        if (existing == null || !sameReleaseForUi(existing.value, reconciled)) reconciled else null
    }

    suspend fun verifyAlbumIfStale(
        id: String,
        library: Boolean,
        maxAgeMs: Long = VERIFY_INTERVAL_MS,
    ): ReleaseDetail? = withContext(Dispatchers.IO) {
        val key = releaseKey("album", id, library)
        val existing = getOrLoadReleaseEntry(key)
        if (existing != null && fresh(existing, maxAgeMs)) return@withContext null
        val freshData = runCatching { loadAlbum(id, library, force = true) }.getOrNull() ?: return@withContext null
        val reconciled = reconcileReleaseDetail(existing?.value, freshData)
        if (reconciled != freshData) storeReconciledRelease(key, reconciled)
        if (existing == null || !sameReleaseForUi(existing.value, reconciled)) reconciled else null
    }

    companion object {
        private const val ARTWORK_MEMO_KEY = "playlist_artwork_memo"
        private const val TRACK_COUNT_MEMO_KEY = "playlist_track_count_memo"
        const val CREDITS_FILE_NAME = "credits.json"
        const val HOME_SCHEMA_VERSION = 2
        const val HOME_TTL = 15 * 60 * 1000L
        const val CHARTS_TTL = 30 * 60 * 1000L
        const val LIBRARY_TTL = 30 * 60 * 1000L
        const val RELEASE_TTL = 30 * 60 * 1000L
        const val ALBUM_POPULAR_TTL = 7L * 24 * 60 * 60 * 1000L
        const val TRACK_COUNT_MEMO_TTL = 15 * 60 * 1000L
        /** How often visible screens silently verify & merge cached playlists/songs with Apple Music. */
        const val VERIFY_INTERVAL_MS = 45 * 1000L
        /** Legacy fallback interval for chart screens. */
        const val SYNC_INTERVAL_MS = 5 * 60 * 1000L
    }
}

private val APPLE_PLACEHOLDER_STRINGS: Set<String> = setOf(
    "unknown",
    "unknown artist",
    "unknown album",
    "unknown title",
    "unknown song",
    "unknown track",
    "untitled",
    "неизвестно",
    "неизвестный",
    "неизвестная",
    "неизвестный исполнитель",
    "неизвестный артист",
    "неизвестный альбом",
    "неизвестная композиция",
    "без названия",
    "inconnu",
    "inconnue",
    "artiste inconnu",
    "album inconnu",
    "sans titre",
    "알 수 없음",
    "알 수 없는 아티스트",
    "알 수 없는 앨범",
    "제목 없음",
)

fun isApplePlaceholderText(value: String?): Boolean {
    val normalized = value?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
    return normalized.isEmpty() || normalized in APPLE_PLACEHOLDER_STRINGS
}

fun String?.takeIfMeaningful(): String? =
    this?.trim()?.takeIf { it.isNotBlank() && !isApplePlaceholderText(it) }

internal fun AppleResource.matchesRemovedPlaylistTrack(track: Track): Boolean {
    val libraryId = track.libraryId?.takeIf { it.isNotBlank() }
    if (libraryId != null) return id == libraryId
    val catalogId = track.playableCatalogId?.takeIf { it.isNotBlank() }
    if (catalogId != null) {
        val resourceCatalogId = attributes.playParams.catalogId
            .takeIf { it.isNotBlank() && !it.startsWith("i.") }
            ?: relationships.catalog.data.firstOrNull()?.id
                ?.takeIf { it.isNotBlank() && !it.startsWith("i.") }
        if (resourceCatalogId == catalogId) return true
    }
    return id == track.id
}

fun AppleResource.toTrack(storefront: String, addedOrder: Int = -1, libraryScope: Int? = null): Track? {
    val attr = attributes
    val catalogRes = relationships.catalog.data.firstOrNull()
    val catalogAttr = catalogRes?.attributes
    val resolvedTitle = attr.name.takeIfMeaningful()
        ?: catalogAttr?.name.takeIfMeaningful()
        ?: attr.name.trim().ifBlank { catalogAttr?.name?.trim().orEmpty() }
    if (id.isBlank() || resolvedTitle.isBlank()) return null

    val isLibrary = type.startsWith("library-")
    val play = attr.playParams
    val catalogId = play.catalogId.takeIf { it.isNotBlank() && !it.startsWith("i.") }
        ?: catalogRes?.id?.takeIf { it.isNotBlank() && !it.startsWith("i.") }
        ?: play.id.takeIf { it.isNotBlank() && !it.startsWith("i.") && !isLibrary }
        ?: id.takeIf { !isLibrary && !it.startsWith("i.") }
    val resolvedArtist = attr.artistName.takeIfMeaningful()
        ?: attr.albumArtistName.takeIfMeaningful()
        ?: catalogAttr?.artistName.takeIfMeaningful()
        ?: catalogAttr?.albumArtistName.takeIfMeaningful()
        ?: attr.composerName.takeIfMeaningful()
        ?: catalogAttr?.composerName.takeIfMeaningful()
        ?: attr.artistName.trim().ifBlank { "Unknown Artist" }
    val resolvedArtistId = relationships.artists.data.firstOrNull()?.id?.takeIf { it.isNotBlank() && !it.startsWith("r.") }
        ?: catalogRes?.relationships?.artists?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() && !it.startsWith("r.") }
    val resolvedAlbum = attr.albumName.takeIfMeaningful()
        ?: catalogAttr?.albumName.takeIfMeaningful()
        ?: attr.albumName.trim()
    val resolvedArtwork = attr.artwork.url.takeIf { it.isNotBlank() }
        ?: catalogAttr?.artwork?.url?.takeIf { it.isNotBlank() }
    val resolvedPreview = attr.previews.firstOrNull()?.url?.takeIf { it.isNotBlank() }
        ?: catalogAttr?.previews?.firstOrNull()?.url?.takeIf { it.isNotBlank() }
    val resolvedHls = attr.extendedAssetUrls.enhancedHls.takeIf { it.isNotBlank() }
        ?: catalogAttr?.extendedAssetUrls?.enhancedHls?.takeIf { it.isNotBlank() }

    return Track(
        id = catalogId ?: id,
        title = resolvedTitle,
        artist = resolvedArtist,
        artistId = resolvedArtistId,
        album = resolvedAlbum,
        albumId = attr.albumId?.takeIf { it.isNotBlank() } ?: catalogAttr?.albumId?.takeIf { it.isNotBlank() },
        artworkUrl = resolvedArtwork,
        durationMs = attr.durationInMillis.takeIf { it > 0L } ?: (catalogAttr?.durationInMillis ?: 0L),
        previewUrl = resolvedPreview,
        storefront = storefront,
        isExplicit = attr.contentRating.equals("explicit", ignoreCase = true) ||
            catalogAttr?.contentRating.equals("explicit", ignoreCase = true),
        trackNumber = attr.trackNumber ?: catalogAttr?.trackNumber ?: 0,
        discNumber = attr.discNumber ?: catalogAttr?.discNumber ?: 0,
        enhancedHls = resolvedHls,
        appleMusicUrl = attr.url.takeIf { it.isNotBlank() } ?: catalogAttr?.url?.takeIf { it.isNotBlank() },
        isLibrary = isLibrary,
        libraryId = id.takeIf { isLibrary },
        libraryScope = libraryScope.takeIf { isLibrary },
        libraryEntityType = type.takeIf { isLibrary },
        regionUnavailable = isLibrary && catalogRes == null &&
            play.id.isBlank() && play.kind.isBlank() && play.catalogId.isBlank(),
        catalogId = catalogId,
        dateAdded = attr.dateAdded.ifBlank { attr.lastModifiedDate },
        addedOrder = addedOrder,
    )
}

fun AppleResource.toAlbum(storefront: String, forceLibrary: Boolean = false, addedOrder: Int = -1): Album? {
    val attr = attributes
    val catalogRes = relationships.catalog.data.firstOrNull()
    val catalogAttr = catalogRes?.attributes
    val resolvedTitle = attr.name.takeIfMeaningful()
        ?: catalogAttr?.name.takeIfMeaningful()
        ?: attr.name.trim().ifBlank { catalogAttr?.name?.trim().orEmpty() }
    if (id.isBlank() || resolvedTitle.isBlank()) return null
    val isLibrary = forceLibrary || type.startsWith("library-")
    val resolvedArtist = attr.artistName.takeIfMeaningful()
        ?: attr.albumArtistName.takeIfMeaningful()
        ?: catalogAttr?.artistName.takeIfMeaningful()
        ?: attr.artistName.trim().ifBlank { "Unknown Artist" }
    val resolvedArtwork = attr.artwork.url.takeIf { it.isNotBlank() }
        ?: catalogAttr?.artwork?.url?.takeIf { it.isNotBlank() }
    val resolvedCatalogId = attr.playParams.catalogId.takeIf { it.isNotBlank() && !it.startsWith("l.") }
        ?: catalogRes?.id?.takeIf { it.isNotBlank() && !it.startsWith("l.") }
        ?: id.takeIf { !isLibrary && !it.startsWith("l.") }
    val resolvedArtistId = relationships.artists.data.firstOrNull()?.id?.takeIf { it.isNotBlank() && !it.startsWith("r.") }
        ?: catalogRes?.relationships?.artists?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() && !it.startsWith("r.") }
    val resolvedUrl = attr.url.takeIf { it.isNotBlank() }
        ?: catalogAttr?.url?.takeIf { it.isNotBlank() }
    val resolvedNotes = cleanAppleBio(
        attr.editorialNotes.standard.ifBlank { attr.editorialNotes.short }
            .ifBlank { catalogAttr?.editorialNotes?.standard.orEmpty() }
            .ifBlank { catalogAttr?.editorialNotes?.short.orEmpty() },
    )
    val resolvedTraits = buildList {
        addAll(attr.audioTraits)
        addAll(attr.audioVariants)
        if (catalogAttr != null) {
            addAll(catalogAttr.audioTraits)
            addAll(catalogAttr.audioVariants)
        }
    }.map { it.trim().lowercase(java.util.Locale.ROOT) }
        .filter { it.isNotBlank() }
        .distinct()
    return Album(
        id = id,
        title = resolvedTitle,
        artist = resolvedArtist,
        artworkUrl = resolvedArtwork,
        trackCount = attr.trackCount.takeIf { it > 0 } ?: (catalogAttr?.trackCount ?: 0),
        releaseDate = attr.releaseDate.ifBlank { catalogAttr?.releaseDate.orEmpty() },
        genre = attr.genreNames.firstOrNull() ?: catalogAttr?.genreNames?.firstOrNull().orEmpty(),
        storefront = storefront,
        isLibrary = isLibrary,
        isSingle = attr.isSingle ?: (catalogAttr?.isSingle == true),
        dateAdded = attr.dateAdded.ifBlank { attr.lastModifiedDate },
        addedOrder = addedOrder,
        catalogId = resolvedCatalogId,
        artistId = resolvedArtistId,
        appleMusicUrl = resolvedUrl,
        recordLabel = attr.recordLabel.ifBlank { catalogAttr?.recordLabel.orEmpty() }.trim(),
        copyright = attr.copyright.ifBlank { catalogAttr?.copyright.orEmpty() }.trim(),
        editorialNotes = resolvedNotes,
        audioTraits = resolvedTraits,
        isExplicit = attr.contentRating.equals("explicit", ignoreCase = true) ||
            catalogAttr?.contentRating.equals("explicit", ignoreCase = true),
        catalogTrackCount = catalogAttr?.trackCount?.takeIf { it > 0 }
            ?: if (!isLibrary) attr.trackCount.coerceAtLeast(0) else 0,
    )
}

fun AppleResource.toPlaylist(storefront: String, forceLibrary: Boolean = false, addedOrder: Int = -1): Playlist {
    val attr = attributes
    val isLibrary = forceLibrary || type.startsWith("library-")
    val resolvedTrackCount = when {
        attr.trackCount > 0 -> attr.trackCount
        isLibrary -> -1
        else -> 0
    }
    return Playlist(
        id = id,
        title = attr.name.trim().ifBlank { "Untitled Playlist" },
        curator = attr.curatorName.trim().ifBlank { if (isLibrary) "Your Library" else "Apple Music" },
        artworkUrl = attr.artwork.url.takeIf { it.isNotBlank() },
        trackCount = resolvedTrackCount,
        description = attr.description.standard.ifBlank { attr.description.short }.trim(),
        storefront = storefront,
        isLibrary = isLibrary,
        dateAdded = attr.dateAdded.ifBlank { attr.lastModifiedDate },
        lastModifiedDate = attr.lastModifiedDate.ifBlank { attr.dateAdded },
        addedOrder = addedOrder,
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

internal fun applyFavoriteRollback(
    current: Set<String>,
    key: String,
    wasFavorited: Boolean,
): Set<String> = if (wasFavorited) current + key else current - key

internal fun mergePlaylistsWithCachedMetadata(
    fresh: List<Playlist>,
    cachedById: Map<String, Playlist>,
    trackCountLookup: (String) -> Int?,
    artworkLookup: (String) -> String?,
): List<Playlist> = fresh.map { playlist ->
    val cached = cachedById[playlist.id]
    val resolvedCount = when {
        playlist.trackCount >= 0 -> playlist.trackCount
        cached != null && cached.trackCount >= 0 -> cached.trackCount
        else -> trackCountLookup(playlist.id) ?: playlist.trackCount
    }
    val resolvedArtwork = playlist.artworkUrl?.takeIf { it.isNotBlank() }
        ?: cached?.artworkUrl?.takeIf { it.isNotBlank() }
        ?: artworkLookup(playlist.id)?.takeIf { it.isNotBlank() }
    playlist.copy(
        trackCount = resolvedCount,
        artworkUrl = resolvedArtwork,
    )
}

/**
 * Extracts clean catalog search terms from a track's artist credit string, supporting
 * collaborations (`A & B`, `A, B`, `A feat. B`) while ignoring placeholder names.
 */
internal fun extractArtistSearchCandidates(rawArtist: String): List<String> {
    val clean = rawArtist.takeIfMeaningful() ?: return emptyList()
    val withoutFeat = clean
        .replace(Regex("\\s*[(\\[](?:feat\\.?|ft\\.?|featuring|with)\\s+[^)\\]]+[)\\]]", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s+(?:feat\\.?|ft\\.?|featuring)\\s+.*$", RegexOption.IGNORE_CASE), "")
        .trim()
    val splitParts = withoutFeat
        .split(Regex("\\s*(?:,|&|;|\\bx\\b|\\b×\\b|\\bvs\\.?\\b)\\s*", RegexOption.IGNORE_CASE))
        .map { it.trim() }
        .filter { it.takeIfMeaningful() != null }
    return buildList {
        if (withoutFeat.takeIfMeaningful() != null) add(withoutFeat)
        splitParts.forEach { add(it) }
        add(clean)
    }.distinctBy { it.lowercase() }
}

/**
 * Strips Apple Music's HTML editorial markup (`<p>`, `<br>`, `<i>`, entities) into clean
 * readable plain text paragraphs for the Artist bio card.
 */
internal fun cleanAppleBio(raw: String): String {
    if (raw.isBlank()) return ""
    val withBreaks = raw
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("</p\\s*>", RegexOption.IGNORE_CASE), "\n\n")
        .replace(Regex("<[^>]+>"), "")
    val decoded = withBreaks
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace("&mdash;", "—")
        .replace("&ndash;", "–")
        .replace("&rsquo;", "’")
        .replace("&lsquo;", "‘")
        .replace("&rdquo;", "”")
        .replace("&ldquo;", "“")
    return decoded
        .lines()
        .joinToString("\n") { it.trim().replace(Regex("[ \\t]{2,}"), " ") }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}
