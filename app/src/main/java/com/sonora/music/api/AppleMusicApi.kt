package com.sonora.music.api

import android.util.Log
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AlbumPopularTracks
import com.sonora.music.core.SongCreditContributor
import com.sonora.music.data.matchesRemovedPlaylistTrack
import com.sonora.music.core.SongCreditGroup
import com.sonora.music.core.Track
import com.sonora.music.core.normalizePopularTrackTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class ApplePlaybackMedia(
    val widevineHlsUrls: List<String> = emptyList(),
    val songId: String = "",
    val progressiveUrl: String? = null,
    val progressiveFileExtension: String = "",
    val progressiveBitrateKbps: Int = 0,
    val progressiveSampleRateHz: Int = 0,
)

/**
 * Thin client over the private web-player API at amp-api.music.apple.com.
 * Uses the developer JWT scraped from music.apple.com plus media-user-token for account routes.
 */
class AppleMusicApi(
    private val client: OkHttpClient,
    private val sessionStore: SessionStore,
    private val authManager: AppleAuthManager,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    companion object {
        private const val TAG = "SonoraApi"
        private const val TRACK_PAGE_LIMIT = 100

        /**
         * Parses Apple Music's `/v1/catalog/{storefront}/songs/{id}/credits` JSON payload into
         * categorized contributor lists. Tolerant of schema variations across storefronts.
         */
        fun parseSongCreditsJson(body: String): List<SongCreditGroup> = runCatching {
            val parser = Json { ignoreUnknownKeys = true; isLenient = true }
            val root = parser.parseToJsonElement(body).jsonObject
            val data = root["data"] as? JsonArray ?: return@runCatching emptyList()
            val groups = mutableListOf<SongCreditGroup>()
            for (elem in data) {
                val obj = elem as? JsonObject ?: continue
                val attrs = obj["attributes"] as? JsonObject
                val category = (attrs?.get("category") as? JsonPrimitive)?.contentOrNull
                    ?: (attrs?.get("title") as? JsonPrimitive)?.contentOrNull
                    ?: (attrs?.get("name") as? JsonPrimitive)?.contentOrNull
                    ?: "Credits"
                val rels = obj["relationships"] as? JsonObject
                val artistsRel = (rels?.get("credit-artists") as? JsonObject)
                    ?: (rels?.get("creditArtists") as? JsonObject)
                    ?: (rels?.get("artists") as? JsonObject)
                val artistItems = artistsRel?.get("data") as? JsonArray
                val contributors = mutableListOf<SongCreditContributor>()
                if (artistItems != null) {
                    for (artistElem in artistItems) {
                        val artistObj = artistElem as? JsonObject ?: continue
                        val artistAttrs = artistObj["attributes"] as? JsonObject ?: continue
                        val name = (artistAttrs["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                        if (name.isBlank()) continue
                        val roles = (artistAttrs["roleNames"] as? JsonArray)
                            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { r -> r.isNotBlank() } }
                            .orEmpty()
                        contributors += SongCreditContributor(name = name, roles = roles)
                    }
                }
                if (contributors.isNotEmpty()) {
                    groups += SongCreditGroup(category = category.trim(), contributors = contributors)
                }
            }
            groups
        }.getOrDefault(emptyList())

        /**
         * Parses Apple Music's `/v1/me/ratings/{songs|library-songs}` JSON response into an
         * ID -> rating value map (`1` = favorited/loved, `-1` = disliked).
         */
        fun parseSongRatingsJson(body: String): Map<String, Int> = runCatching {
            val parser = Json { ignoreUnknownKeys = true; isLenient = true }
            val root = parser.parseToJsonElement(body).jsonObject
            val data = root["data"] as? JsonArray ?: return@runCatching emptyMap()
            buildMap {
                for (elem in data) {
                    val obj = elem as? JsonObject ?: continue
                    val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val attrs = obj["attributes"] as? JsonObject ?: continue
                    val value = (attrs["value"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: continue
                    if (id.isNotBlank()) put(id, value)
                }
            }
        }.getOrDefault(emptyMap())

        private val SERIALIZED_DATA_REGEX = Regex(
            "<script[^>]*id=\"serialized-server-data\"[^>]*>(.+?)</script>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val TRACK_LOCKUP_ID_REGEX = Regex("track-lockup\\s*-\\s*\\d+\\s*-\\s*(\\d+)")

        /**
         * Parses Apple Music's public web album page (`music.apple.com/{storefront}/album/{id}`)
         * serialized server data for official popular track indicators (`showPopularityIndicator: true`).
         */
        fun parseAppleMusicWebPopularTracks(html: String): AlbumPopularTracks = runCatching {
            val match = SERIALIZED_DATA_REGEX.find(html) ?: return@runCatching AlbumPopularTracks()
            val payload = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (payload.isBlank()) return@runCatching AlbumPopularTracks()
            val parser = Json { ignoreUnknownKeys = true; isLenient = true }
            val root = parser.parseToJsonElement(payload)
            val catalogIds = mutableSetOf<String>()
            val discTrackKeys = mutableSetOf<String>()
            val normalizedTitles = mutableSetOf<String>()

            fun walk(element: JsonElement) {
                when (element) {
                    is JsonArray -> element.forEach(::walk)
                    is JsonObject -> {
                        val isPopular = (element["showPopularityIndicator"] as? JsonPrimitive)?.booleanOrNull == true
                        if (isPopular) {
                            val adamId = ((element["contentDescriptor"] as? JsonObject)
                                ?.get("identifiers") as? JsonObject)
                                ?.get("storeAdamID")
                                ?.let { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                                ?.takeIf { it.isNotBlank() }
                                ?: ((element["impressionMetrics"] as? JsonObject)
                                    ?.get("fields") as? JsonObject)
                                    ?.get("id")
                                    ?.let { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                                    ?.takeIf { it.isNotBlank() }
                                ?: (element["id"] as? JsonPrimitive)?.contentOrNull
                                    ?.let { TRACK_LOCKUP_ID_REGEX.find(it)?.groupValues?.getOrNull(1) }
                            if (!adamId.isNullOrBlank()) catalogIds += adamId

                            val trackNo = (element["trackNumber"] as? JsonPrimitive)?.intOrNull ?: 0
                            if (trackNo > 0) {
                                val discNo = ((element["discNumber"] as? JsonPrimitive)?.intOrNull ?: 1).coerceAtLeast(1)
                                discTrackKeys += "$discNo:$trackNo"
                            }
                            val title = (element["title"] as? JsonPrimitive)?.contentOrNull
                                ?: ((element["impressionMetrics"] as? JsonObject)
                                    ?.get("fields") as? JsonObject)
                                    ?.get("name")
                                    ?.let { (it as? JsonPrimitive)?.contentOrNull }
                            if (!title.isNullOrBlank()) {
                                val norm = normalizePopularTrackTitle(title)
                                if (norm.isNotBlank()) normalizedTitles += norm
                            }
                        }
                        element.values.forEach(::walk)
                    }
                    else -> Unit
                }
            }
            walk(root)
            AlbumPopularTracks(
                catalogIds = catalogIds,
                discTrackKeys = discTrackKeys,
                normalizedTitles = normalizedTitles,
            )
        }.getOrDefault(AlbumPopularTracks())
    }

    data class LibraryCollectionPage(
        val items: List<AppleResource>,
        val sortedByDateAddedDesc: Boolean,
    )

    suspend fun charts(storefront: String, type: String, limit: Int = 25): AppleChartsResponse {
        val body = get(
            "/v1/catalog/$storefront/charts",
            listOf("types" to type, "limit" to limit.coerceIn(1, 100).toString(), "extend" to "extendedAssetUrls"),
        )
        return json.decodeFromString(body)
    }

    suspend fun search(storefront: String, term: String, limit: Int = 15): AppleSearchResults {
        val body = get(
            "/v1/catalog/$storefront/search",
            listOf(
                "term" to term,
                "types" to "songs,albums,playlists,artists",
                "limit" to limit.coerceIn(1, 25).toString(),
                "extend" to "extendedAssetUrls",
            ),
        )
        return json.decodeFromString<AppleSearchResponse>(body).results
    }

    suspend fun catalogPlaylist(storefront: String, id: String): Pair<AppleResource, List<AppleResource>> {
        val body = get(
            "/v1/catalog/$storefront/playlists/$id",
            listOf("limit[tracks]" to TRACK_PAGE_LIMIT.toString(), "extend" to "extendedAssetUrls"),
        )
        val resource = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This playlist is not available in the selected storefront.")
        val tracks = collectPages(
            resource.trackPage(), TRACK_PAGE_LIMIT, relationship = true,
            fetch = { offset ->
                val nextBody = get(
                    "/v1/catalog/$storefront/playlists/$id/tracks",
                    listOf(
                        "limit" to TRACK_PAGE_LIMIT.toString(),
                        "offset" to offset.toString(),
                        "extend" to "extendedAssetUrls",
                    ),
                )
                json.decodeFromString<AppleResourceListResponse>(nextBody)
            },
        )
        return resource to tracks
    }

    suspend fun catalogAlbum(storefront: String, id: String): Pair<AppleResource, List<AppleResource>> {
        val body = try {
            get(
                "/v1/catalog/$storefront/albums/$id",
                listOf(
                    "include" to "artists",
                    "extend" to "extendedAssetUrls",
                    "extend[songs]" to "extendedAssetUrls",
                    "limit[tracks]" to "100",
                ),
            )
        } catch (err: AppleApiException) {
            if (err.statusCode != 400) throw err
            get(
                "/v1/catalog/$storefront/albums/$id",
                listOf(
                    "extend" to "extendedAssetUrls",
                    "extend[songs]" to "extendedAssetUrls",
                    "limit[tracks]" to "100",
                ),
            )
        }
        val resource = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This album is not available in the selected storefront.")
        return resource to albumTracks(resource, "/v1/catalog/$storefront/albums/$id/tracks", library = false)
    }

    /** Lightweight catalog album metadata fetch (without paging all track pages). */
    suspend fun catalogAlbumResource(storefront: String, id: String): AppleResource? {
        val cleanId = id.trim()
        if (cleanId.isBlank() || cleanId.startsWith("l.")) return null
        val body = try {
            get(
                "/v1/catalog/$storefront/albums/$cleanId",
                listOf("include" to "artists"),
            )
        } catch (err: AppleApiException) {
            if (err.statusCode == 404) return null
            if (err.statusCode != 400) throw err
            try {
                get("/v1/catalog/$storefront/albums/$cleanId", emptyList())
            } catch (fallbackErr: AppleApiException) {
                if (fallbackErr.statusCode == 404) return null
                throw fallbackErr
            }
        }
        return json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
    }

    /**
     * Fetches official Apple Music popular-track markers (`showPopularityIndicator`) for a
     * catalog album from Apple's public web album page. Returns empty on any network/parse error.
     */
    suspend fun catalogAlbumPopularTracks(storefront: String, catalogAlbumId: String): AlbumPopularTracks =
        withContext(Dispatchers.IO) {
            val cleanId = catalogAlbumId.trim()
            if (cleanId.isBlank() || cleanId.startsWith("l.")) return@withContext AlbumPopularTracks()
            val sf = storefront.trim().lowercase().ifBlank { "us" }
            runCatching {
                val req = Request.Builder()
                    .url("https://music.apple.com/$sf/album/$cleanId")
                    .header("User-Agent", AppleAuthManager.DESKTOP_UA)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use AlbumPopularTracks()
                    val html = resp.body?.string().orEmpty()
                    if (html.isBlank()) AlbumPopularTracks() else parseAppleMusicWebPopularTracks(html)
                }
            }.getOrDefault(AlbumPopularTracks())
        }

    /**
     * Resolves the official Apple Music catalog artist(s) linked to an album ID.
     * Returns an empty list if the album has no catalog artist relationship in this storefront.
     */
    suspend fun catalogAlbumArtists(storefront: String, albumId: String): List<AppleResource> {
        val cleanId = albumId.trim()
        if (cleanId.isBlank() || cleanId.startsWith("l.")) return emptyList()
        val body = try {
            get(
                path = "/v1/catalog/$storefront/albums/$cleanId/artists",
                params = listOf("limit" to "10"),
            )
        } catch (err: AppleApiException) {
            if (err.statusCode == 404) return emptyList()
            throw err
        }
        return json.decodeFromString<AppleResourceResponse>(body).data
    }

    /**
     * Resolves the official Apple Music catalog album(s) linked to a song ID.
     * Returns an empty list if unavailable in this storefront.
     */
    suspend fun catalogSongAlbums(storefront: String, songId: String): List<AppleResource> {
        val cleanId = songId.trim()
        if (cleanId.isBlank() || cleanId.startsWith("i.")) return emptyList()
        val body = try {
            get(
                path = "/v1/catalog/$storefront/songs/$cleanId/albums",
                params = listOf("limit" to "5"),
            )
        } catch (err: AppleApiException) {
            if (err.statusCode == 404) return emptyList()
            throw err
        }
        return json.decodeFromString<AppleResourceResponse>(body).data
    }

    suspend fun catalogArtist(storefront: String, id: String): Pair<AppleResource, List<AppleResource>> {
        val body = try {
            get(
                "/v1/catalog/$storefront/artists/$id",
                listOf("include" to "albums", "extend" to "artistBio,bornOrFormed,origin"),
            )
        } catch (err: AppleApiException) {
            if (err.statusCode == 400) {
                get("/v1/catalog/$storefront/artists/$id", listOf("include" to "albums"))
            } else {
                throw err
            }
        }
        val artist = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This artist is not available in the selected storefront.")
        val topSongs = runCatching {
            val topBody = get(
                "/v1/catalog/$storefront/artists/$id/view/top-songs",
                listOf("limit" to "25", "extend" to "extendedAssetUrls"),
            )
            json.decodeFromString<AppleResourceListResponse>(topBody).data
        }.getOrNull().orEmpty()
        return artist to topSongs
    }

    /**
     * Fetches a paginated slice of all catalog songs by an artist.
     * Returns `(songs, hasMore)` where `hasMore` indicates another page is available.
     */
    suspend fun catalogArtistSongs(
        storefront: String,
        id: String,
        offset: Int = 0,
        limit: Int = 100,
    ): Pair<List<AppleResource>, Boolean> {
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val body = get(
            "/v1/catalog/$storefront/artists/$id/songs",
            listOf(
                "limit" to safeLimit.toString(),
                "offset" to safeOffset.toString(),
                "extend" to "extendedAssetUrls",
            ),
        )
        val parsed = json.decodeFromString<AppleResourceListResponse>(body)
        return parsed.data to parsed.next.isNotBlank()
    }

    /**
     * Resolves the official Apple Music catalog artist(s) linked to a song ID.
     * Returns an empty list if the song has no catalog artist relationship in this storefront.
     */
    suspend fun catalogSongArtists(storefront: String, songId: String): List<AppleResource> {
        val cleanId = songId.trim()
        if (cleanId.isBlank() || cleanId.startsWith("i.")) return emptyList()
        val body = try {
            get(
                path = "/v1/catalog/$storefront/songs/$cleanId/artists",
                params = listOf("limit" to "10"),
            )
        } catch (err: AppleApiException) {
            if (err.statusCode == 404) return emptyList()
            throw err
        }
        return json.decodeFromString<AppleResourceResponse>(body).data
    }

    suspend fun libraryPlaylists(
        limit: Int = 100,
        maxPages: Int = Int.MAX_VALUE,
    ): LibraryCollectionPage =
        fetchLibraryCollection(
            path = "/v1/me/library/playlists",
            pageLimit = limit.coerceIn(1, 100),
            maxPages = maxPages,
        )

    /**
     * Library playlist list items omit `trackCount`; the tracks relationship reports the total
     * in `meta.total`, so one lightweight page request per playlist gives the real song count.
     */
    suspend fun libraryPlaylistTrackCount(id: String): Int {
        val body = get(
            "/v1/me/library/playlists/$id/tracks",
            listOf("limit" to "1"),
            requiresSession = true,
        )
        val decoded = json.decodeFromString<AppleResourceListResponse>(body)
        return maxOf(decoded.meta.total, decoded.data.size)
    }

    suspend fun librarySongs(limit: Int = 100): LibraryCollectionPage =
        fetchLibraryCollection(
            path = "/v1/me/library/songs",
            pageLimit = limit.coerceIn(1, 100),
            includeCatalog = true,
        )

    suspend fun libraryAlbums(limit: Int = 100): LibraryCollectionPage =
        fetchLibraryCollection(
            path = "/v1/me/library/albums",
            pageLimit = limit.coerceIn(1, 100),
            includeCatalog = true,
        )

    /**
     * Fetches a paginated library collection (songs, playlists, or albums) requesting Apple's
     * server-side Recently Added ordering (`sort=-dateAdded`) and the `dateAdded` attribute so
     * "Date Added" matches Apple Music's Recently Added order even for libraries with >100 items.
     * When [includeCatalog] is true, also asks for `include=catalog` so matched library items with
     * missing or placeholder cloud tags ("Unknown" / "Неизвестно") can fall back to catalog metadata.
     * Gracefully falls back if Apple's API rejects `sort`, `dateAdded`, or `include` on an endpoint.
     */
    private suspend fun fetchLibraryCollection(
        path: String,
        pageLimit: Int,
        maxPages: Int = Int.MAX_VALUE,
        includeCatalog: Boolean = false,
    ): LibraryCollectionPage {
        val baseStrategies = listOf(
            Triple(listOf("sort" to "-dateAdded", "extend" to "extendedAssetUrls,dateAdded,lastModifiedDate"), true, "sort+dates"),
            Triple(listOf("sort" to "-dateAdded", "extend" to "extendedAssetUrls,dateAdded"), true, "sort+dateAdded"),
            Triple(listOf("sort" to "-dateAdded", "extend" to "extendedAssetUrls"), true, "sort"),
            Triple(listOf("extend" to "extendedAssetUrls,dateAdded,lastModifiedDate"), false, "dates"),
            Triple(listOf("extend" to "extendedAssetUrls,dateAdded"), false, "dateAdded"),
            Triple(listOf("extend" to "extendedAssetUrls"), false, "basic"),
        )
        val strategies = if (includeCatalog) {
            baseStrategies.map { (params, sorted, tag) -> Triple(params + ("include" to "catalog"), sorted, "$tag+catalog") } +
                baseStrategies
        } else {
            baseStrategies
        }
        var chosenParams: List<Pair<String, String>> = listOf("extend" to "extendedAssetUrls")
        var sortedByDateAdded = false
        var firstResponse: AppleResourceListResponse? = null
        var lastError: Throwable? = null

        for ((extraParams, isSorted, _) in strategies) {
            val attempt = runCatching {
                val body = get(
                    path,
                    listOf("limit" to pageLimit.toString()) + extraParams,
                    requiresSession = true,
                )
                json.decodeFromString<AppleResourceListResponse>(body)
            }
            if (attempt.isSuccess) {
                firstResponse = attempt.getOrThrow()
                chosenParams = extraParams
                sortedByDateAdded = isSorted
                break
            }
            val err = attempt.exceptionOrNull()
            lastError = err
            // Only fall back to simpler query params on 400 Bad Request; propagate auth/network failures.
            if (err !is AppleApiException || err.statusCode != 400) {
                throw err ?: AppleApiException(500, "Could not load library.")
            }
        }

        val initial = firstResponse ?: throw (lastError ?: AppleApiException(500, "Could not load library."))
        val all = collectPages(initial, pageLimit, maxPages) { offset ->
            val body = get(
                path,
                listOf("limit" to pageLimit.toString(), "offset" to offset.toString()) + chosenParams,
                requiresSession = true,
            )
            json.decodeFromString<AppleResourceListResponse>(body)
        }
        return LibraryCollectionPage(items = all, sortedByDateAddedDesc = sortedByDateAdded)
    }

    /**
     * Apple's library playlist list often omits artwork for user-created playlists. Ask the
     * detail endpoint for the playlist cover, then fall back to the first track's album art.
     */
    suspend fun libraryPlaylistArtworkFallback(id: String): String? {
        val body = get(
            "/v1/me/library/playlists/$id",
            listOf(
                "include" to "tracks",
                "limit[tracks]" to "1",
                "extend" to "extendedAssetUrls",
            ),
            requiresSession = true,
        )
        val resource = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull() ?: return null
        return resource.attributes.artwork.url.takeIf { it.isNotBlank() }
            ?: resource.relationships.tracks.data.firstOrNull()?.attributes?.artwork?.url?.takeIf { it.isNotBlank() }
    }

    suspend fun libraryPlaylist(id: String): Pair<AppleResource, List<AppleResource>> {
        val attempts = listOf(
            Pair("extendedAssetUrls,dateAdded", true),
            Pair("extendedAssetUrls", true),
            Pair("extendedAssetUrls,dateAdded", false),
            Pair("extendedAssetUrls", false),
        )
        var trackExtend = "extendedAssetUrls"
        var includeCatalog = false
        var body: String? = null
        var lastErr: Throwable? = null
        for ((ext, withCatalog) in attempts) {
            val params = buildList {
                add("include" to "tracks")
                if (withCatalog) add("include[library-songs]" to "catalog")
                add("limit[tracks]" to TRACK_PAGE_LIMIT.toString())
                add("extend" to ext)
            }
            try {
                body = get("/v1/me/library/playlists/$id", params, requiresSession = true)
                trackExtend = ext
                includeCatalog = withCatalog
                break
            } catch (err: AppleApiException) {
                lastErr = err
                if (err.statusCode != 400) throw err
            }
        }
        val responseBody = body ?: throw (lastErr ?: AppleApiException(400, "Could not load library playlist."))
        val resource = json.decodeFromString<AppleResourceResponse>(responseBody).data.firstOrNull()
            ?: throw AppleApiException(404, "This library playlist could not be found.")
        val tracks = collectPages(
            resource.trackPage(), TRACK_PAGE_LIMIT, relationship = true,
            fetch = { offset ->
                val baseParams = listOf(
                    "limit" to TRACK_PAGE_LIMIT.toString(),
                    "offset" to offset.toString(),
                    "extend" to trackExtend,
                )
                val tracksBody = if (includeCatalog) {
                    try {
                        get(
                            "/v1/me/library/playlists/$id/tracks",
                            baseParams + ("include" to "catalog"),
                            requiresSession = true,
                        )
                    } catch (err: AppleApiException) {
                        if (err.statusCode != 400) throw err
                        includeCatalog = false
                        get("/v1/me/library/playlists/$id/tracks", baseParams, requiresSession = true)
                    }
                } else {
                    get("/v1/me/library/playlists/$id/tracks", baseParams, requiresSession = true)
                }
                json.decodeFromString<AppleResourceListResponse>(tracksBody)
            },
        )
        return resource to tracks
    }

    private suspend fun albumTracks(resource: AppleResource, path: String, library: Boolean): List<AppleResource> {
        var includeCatalog = library
        return collectPages(resource.trackPage(), TRACK_PAGE_LIMIT, relationship = true) { offset ->
            val params = listOf(
                "limit" to TRACK_PAGE_LIMIT.toString(),
                "offset" to offset.toString(),
                "extend" to "extendedAssetUrls",
            )
            val body = if (includeCatalog) {
                try {
                    get(path, params + ("include" to "catalog"), requiresSession = true)
                } catch (error: AppleApiException) {
                    if (error.statusCode != 400) throw error
                    includeCatalog = false
                    get(path, params, requiresSession = true)
                }
            } else {
                get(path, params, requiresSession = library)
            }
            json.decodeFromString<AppleResourceListResponse>(body)
        }
    }

    suspend fun libraryAlbum(id: String): Pair<AppleResource, List<AppleResource>> {
        val attempts = listOf(
            listOf(
                "include" to "tracks,catalog,artists",
                "include[library-songs]" to "catalog",
                "limit[tracks]" to "100",
                "extend" to "extendedAssetUrls",
            ),
            listOf(
                "include" to "tracks,catalog",
                "include[library-songs]" to "catalog",
                "limit[tracks]" to "100",
                "extend" to "extendedAssetUrls",
            ),
            listOf("include" to "tracks", "limit[tracks]" to "100", "extend" to "extendedAssetUrls"),
        )
        var body: String? = null
        var lastErr: Throwable? = null
        for (params in attempts) {
            try {
                body = get("/v1/me/library/albums/$id", params, requiresSession = true)
                break
            } catch (err: AppleApiException) {
                lastErr = err
                if (err.statusCode != 400) throw err
            }
        }
        val responseBody = body ?: throw (lastErr ?: AppleApiException(400, "Could not load library album."))
        val resource = json.decodeFromString<AppleResourceResponse>(responseBody).data.firstOrNull()
            ?: throw AppleApiException(404, "This library album could not be found.")
        return resource to albumTracks(resource, "/v1/me/library/albums/$id/tracks", library = true)
    }

    suspend fun recentlyPlayedTracks(limit: Int = 20): List<AppleResource> {
        val body = get(
            "/v1/me/recent/played/tracks",
            listOf("limit" to limit.coerceIn(1, 30).toString(), "extend" to "extendedAssetUrls"),
            requiresSession = true,
        )
        return json.decodeFromString<AppleResourceListResponse>(body).data
    }

    suspend fun listenNowRecommendations(): List<AppleRecommendation> {
        val offsetMinutes = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
        val sign = if (offsetMinutes >= 0) "+" else "-"
        val absoluteMinutes = kotlin.math.abs(offsetMinutes)
        val timezone = "%s%02d:%02d".format(java.util.Locale.US, sign, absoluteMinutes / 60, absoluteMinutes % 60)
        val body = get(
            "/v1/me/recommendations",
            listOf(
                "name" to "listen-now",
                "timezone" to timezone,
                "include[personal-recommendation]" to "primary-content",
                "types" to "albums,playlists,library-playlists,stations,artists",
                "art[url]" to "f",
                "platform" to "web",
                "limit[personal-recommendation]" to "20",
            ),
            requiresSession = true,
        )
        return json.decodeFromString<AppleRecommendationResponse>(body).data
    }

    suspend fun catalogSong(storefront: String, id: String): AppleResource? {
        val body = get(
            "/v1/catalog/$storefront/songs/$id",
            listOf("extend" to "extendedAssetUrls"),
        )
        return json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
    }

    /**
     * Returns every catalog entry with the same ISRC. Apple sometimes publishes the same recording
     * under several catalog IDs, and older editions can have FairPlay-only HLS playlists without a
     * Widevine key while a re-release of the same song has a Widevine-enabled asset.
     */
    suspend fun catalogSongsByIsrc(storefront: String, isrc: String): List<AppleResource> {
        val body = get(
            "/v1/catalog/$storefront/songs",
            listOf(
                "filter[isrc]" to isrc,
                "limit" to "25",
                "extend" to "extendedAssetUrls",
            ),
        )
        return json.decodeFromString<AppleResourceListResponse>(body).data
    }

    /**
     * Fetches catalog song details together with parent album metadata (recordLabel, copyright)
     * and available audio traits/variants. Gracefully falls back if Apple rejects `extend`.
     */
    suspend fun catalogSongDetails(storefront: String, id: String): AppleResource? {
        val body = try {
            get(
                "/v1/catalog/$storefront/songs/$id",
                listOf("include" to "albums", "extend" to "audioTraits,audioVariants"),
            )
        } catch (err: AppleApiException) {
            if (err.statusCode != 400) throw err
            get(
                "/v1/catalog/$storefront/songs/$id",
                listOf("include" to "albums"),
            )
        }
        return json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
    }

    /** Fetches detailed Apple Music track credits (performers, writers, producers, engineers). */
    suspend fun catalogSongCredits(storefront: String, id: String): List<SongCreditGroup> {
        val body = runCatching {
            get(
                "/v1/catalog/$storefront/songs/$id/credits",
                listOf("include" to "credit-artists"),
                requiresSession = sessionStore.current != null,
            )
        }.getOrNull() ?: return emptyList()
        return parseSongCreditsJson(body)
    }

    suspend fun playAssetUrl(catalogId: String): String? {
        val body = get(
            "/v1/play/assets",
            listOf(
                "id" to catalogId,
                "kind" to "song",
                "includeLicenseUrls" to "true",
                "hlsEncryption" to "CBC",
            ),
            requiresSession = true,
        )
        return json.decodeFromString<ApplePlayAssetsResponse>(body)
            .results.assets.firstOrNull()?.url?.takeIf { it.isNotBlank() }
    }

    /**
     * Legacy MZPlay webPlayback endpoint. Unlike the Enhanced HLS master, its `28:ctrp256`
     * asset carries Widevine AES-CTR keys (URI="data:;base64,[kid]"), which lets older or
     * FairPlay-only catalog items play through the device Widevine CDM.
     */
    suspend fun webPlaybackMedia(catalogId: String, isLibrary: Boolean): ApplePlaybackMedia =
        withContext(Dispatchers.IO) {
            val session = sessionStore.current ?: return@withContext ApplePlaybackMedia()
            val mediaToken = session.mediaUserToken.takeIf { it.isNotBlank() }
                ?: return@withContext ApplePlaybackMedia()
            val payload = if (isLibrary && catalogId.startsWith("i.")) {
                buildJsonObject {
                    put("universalLibraryId", catalogId)
                    put("isLibrary", true)
                }
            } else {
                buildJsonObject { put("salableAdamId", catalogId) }
            }.toString()
            var forceRefresh = false
            var authRefreshAttempt = 0
            var transientAttempt = 0
            while (true) {
                val developerToken = authManager.scrapeDeveloperToken(forceRefresh)
                val request = Request.Builder()
                    .url("https://play.music.apple.com/WebObjects/MZPlay.woa/wa/webPlayback")
                    .header("Authorization", "Bearer $developerToken")
                    .header("X-Apple-Music-User-Token", mediaToken)
                    .header("Origin", AppleAuthManager.WEB_ORIGIN)
                    .header("Referer", AppleAuthManager.WEB_ORIGIN + "/")
                    .header("User-Agent", AppleAuthManager.DESKTOP_UA)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                val (code, successful, body) = try {
                    client.newCall(request).execute().use { response ->
                        Triple(response.code, response.isSuccessful, response.body.string())
                    }
                } catch (error: IOException) {
                    if (transientAttempt < 2) {
                        transientAttempt++
                        delay(400L * transientAttempt)
                        continue
                    }
                    Log.w(TAG, "webPlayback I/O error for $catalogId: ${error.message}")
                    return@withContext ApplePlaybackMedia()
                }
                if (successful) {
                    val parsed = runCatching {
                        json.decodeFromString<AppleWebPlaybackResponse>(body)
                    }
                    val decodeError = parsed.exceptionOrNull()
                    if (decodeError != null) {
                        if (transientAttempt < 2) {
                            transientAttempt++
                            delay(400L * transientAttempt)
                            continue
                        }
                        Log.w(TAG, "webPlayback decode failed for $catalogId: ${decodeError.message}")
                    }
                    val firstSong = parsed.getOrNull()?.songList?.firstOrNull()
                    val songId = runCatching {
                        firstSong?.songId?.let { element ->
                            when (element) {
                                is kotlinx.serialization.json.JsonPrimitive -> element.contentOrNull
                                else -> element.toString().trim('"')
                            }
                        }
                    }.getOrNull().orEmpty().trim()
                    val assets = firstSong?.assets.orEmpty()
                        .filter { it.url.isNotBlank() }
                    val progressiveExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "alac", "aiff")
                    fun isProgressive(asset: AppleWebPlaybackAsset): Boolean {
                        val ext = asset.metadata.fileExtension.lowercase()
                        val path = asset.url.substringBefore('?').lowercase()
                        if (path.endsWith(".m3u8")) return false
                        if (ext in progressiveExtensions) return true
                        if (ext == "m4p") return false
                        return asset.flavor.isBlank()
                    }
                    val progressive = assets
                        .filter(::isProgressive)
                        .maxByOrNull { it.metadata.bitRate }
                    val hlsUrls = assets
                        .filter { asset ->
                            !isProgressive(asset) &&
                                (asset.flavor.contains(":ctr", ignoreCase = true) ||
                                    asset.flavor.isBlank())
                        }
                        .sortedBy { asset ->
                            when {
                                asset.flavor.startsWith("28:ctr") -> 0
                                asset.flavor.startsWith("32:ctr") -> 1
                                else -> 2
                            }
                        }
                        .map { it.url }
                        .distinct()
                    return@withContext ApplePlaybackMedia(
                        widevineHlsUrls = hlsUrls,
                        songId = songId,
                        progressiveUrl = progressive?.url,
                        progressiveFileExtension = progressive?.metadata?.fileExtension?.lowercase().orEmpty(),
                        progressiveBitrateKbps = progressive?.metadata?.bitRate ?: 0,
                        progressiveSampleRateHz = progressive?.metadata?.sampleRate ?: 0,
                    )
                }
                if (code == 401 && authRefreshAttempt == 0) {
                    authRefreshAttempt++
                    forceRefresh = true
                    continue
                }
                if ((code == 429 || code >= 500) && transientAttempt < 2) {
                    transientAttempt++
                    delay(400L * transientAttempt)
                    continue
                }
                Log.w(TAG, "webPlayback HTTP $code for catalogId=$catalogId")
                return@withContext ApplePlaybackMedia()
            }
            @Suppress("UNREACHABLE_CODE")
            ApplePlaybackMedia()
        }

    suspend fun songLyricsTtml(storefront: String, catalogId: String): String? {
        val endpoints = listOf(
            "/v1/catalog/$storefront/songs/$catalogId/syllable-lyrics",
            "/v1/catalog/$storefront/songs/$catalogId/lyrics",
        )
        for (path in endpoints) {
            val body = runCatching { get(path, requiresSession = true) }.getOrNull() ?: continue
            val ttml = extractTtmlFromLyricsResponse(body)
            if (!ttml.isNullOrBlank()) return ttml
        }
        return null
    }

    suspend fun addSongToLibrary(catalogId: String) {
        request(
            method = "POST",
            path = "/v1/me/library",
            params = listOf("ids[songs]" to catalogId),
            jsonBody = "",
            requiresSession = true,
        )
    }

    /**
     * Adds multiple catalog songs to the signed-in user's Apple Music library in chunks of 25.
     * Falls back to per-song requests if Apple rejects a batch (e.g. one unavailable ID).
     * Returns the number of catalog IDs successfully added.
     */
    suspend fun addSongsToLibrary(catalogIds: List<String>): Int {
        val clean = catalogIds.map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("i.") }
            .distinct()
        if (clean.isEmpty()) return 0
        var added = 0
        var firstError: Throwable? = null
        for (chunk in clean.chunked(25)) {
            val batchOk = try {
                request(
                    method = "POST",
                    path = "/v1/me/library",
                    params = listOf("ids[songs]" to chunk.joinToString(",")),
                    jsonBody = "",
                    requiresSession = true,
                )
                true
            } catch (err: AppleApiException) {
                if (err.statusCode != 400 || chunk.size == 1) throw err
                false
            }
            if (batchOk) {
                added += chunk.size
            } else {
                for (id in chunk) {
                    try {
                        addSongToLibrary(id)
                        added++
                    } catch (err: Throwable) {
                        if (firstError == null) firstError = err
                    }
                }
            }
        }
        if (added == 0 && firstError != null) throw firstError
        return added
    }

    /**
     * Reads Apple Music song ratings (`1` = favorited/loved, `-1` = disliked) in batches of up to 50.
     * Apple returns HTTP 404 when none of the requested IDs have a rating yet; those are treated as unrated.
     */
    suspend fun songRatings(ids: List<String>, library: Boolean = false): Map<String, Int> {
        val clean = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (clean.isEmpty()) return emptyMap()
        val endpoint = if (library) "/v1/me/ratings/library-songs" else "/v1/me/ratings/songs"
        val result = mutableMapOf<String, Int>()
        for (chunk in clean.chunked(50)) {
            val body = try {
                get(
                    path = endpoint,
                    params = listOf("ids" to chunk.joinToString(",")),
                    requiresSession = true,
                )
            } catch (err: AppleApiException) {
                if (err.statusCode == 404) continue else throw err
            }
            result.putAll(parseSongRatingsJson(body))
        }
        return result
    }

    /**
     * Marks or unmarks a track as Favorite (Loved) on Apple Music (`value = 1`), which also
     * syncs it with the user's "Favorite Songs" playlist across Apple Music clients.
     */
    suspend fun setSongFavorite(track: Track, favorited: Boolean) {
        val paths = buildList {
            track.playableCatalogId?.takeIf { it.isNotBlank() }?.let { add("/v1/me/ratings/songs/$it") }
            track.libraryId?.takeIf { it.isNotBlank() }?.let { add("/v1/me/ratings/library-songs/$it") }
        }
        if (paths.isEmpty()) {
            throw AppleApiException(400, "This song cannot be favorited on Apple Music.")
        }
        val payload = if (favorited) {
            buildJsonObject {
                put("type", "ratings")
                put("attributes", buildJsonObject { put("value", 1) })
            }.toString()
        } else null

        var lastNotFound: AppleApiException? = null
        for ((index, path) in paths.withIndex()) {
            try {
                request(
                    method = if (favorited) "PUT" else "DELETE",
                    path = path,
                    jsonBody = payload,
                    requiresSession = true,
                )
                return
            } catch (err: AppleApiException) {
                if (err.statusCode == 404) {
                    lastNotFound = err
                    if (index < paths.lastIndex) continue
                    // Unfavoriting a song with no rating on Apple's server is already in the desired state.
                    if (!favorited) return
                }
                throw err
            }
        }
        if (favorited && lastNotFound != null) throw lastNotFound
    }

    suspend fun removeSongFromLibrary(track: Track) {
        val libraryId = track.libraryId?.takeIf { it.isNotBlank() }
            ?: track.id.takeIf { track.isLibrary && it.startsWith("i.") }
            ?: throw AppleApiException(400, "This song is not in your library.")
        val collection = track.libraryEntityType
            ?.takeIf { it.startsWith("library-") }
            ?.removePrefix("library-")
            ?.takeIf { it.isNotBlank() }
            ?: "songs"
        request(
            method = "DELETE",
            path = "/v1/me/library/$collection/$libraryId",
            requiresSession = true,
        )
    }

    suspend fun createLibraryPlaylist(
        name: String,
        description: String = "",
        initialTracks: List<Track> = emptyList(),
    ): AppleResource? {
        val payload = buildJsonObject {
            put(
                "attributes",
                buildJsonObject {
                    put("name", name.trim())
                    if (description.isNotBlank()) put("description", description.trim())
                },
            )
            val trackRefs = initialTracks.mapNotNull { trackToAppleRef(it) }
            if (trackRefs.isNotEmpty()) {
                put(
                    "relationships",
                    buildJsonObject {
                        put(
                            "tracks",
                            buildJsonObject {
                                put("data", buildJsonArray { trackRefs.forEach { add(it) } })
                            },
                        )
                    },
                )
            }
        }.toString()
        val body = request(
            method = "POST",
            path = "/v1/me/library/playlists",
            jsonBody = payload,
            requiresSession = true,
        )
        return runCatching { json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull() }.getOrNull()
    }

    suspend fun addTracksToLibraryPlaylist(playlistId: String, tracks: List<Track>) {
        val refs = tracks.mapNotNull { trackToAppleRef(it) }
        if (refs.isEmpty()) throw AppleApiException(400, "No valid tracks to add.")
        val payload = buildJsonObject {
            put("data", buildJsonArray { refs.forEach { add(it) } })
        }.toString()
        request(
            method = "POST",
            path = "/v1/me/library/playlists/$playlistId/tracks",
            jsonBody = payload,
            requiresSession = true,
        )
    }

    suspend fun updateLibraryPlaylist(playlistId: String, name: String, description: String) {
        val payload = buildJsonObject {
            put(
                "attributes",
                buildJsonObject {
                    put("name", name.trim())
                    put("description", description.trim())
                },
            )
        }.toString()
        request(
            method = "PATCH",
            path = "/v1/me/library/playlists/$playlistId",
            jsonBody = payload,
            requiresSession = true,
        )
    }

    /**
     * Attempts to persist a reordered track sequence on Apple Music's web API using `PUT`
     * against the library playlist tracks relationship. Callers should fall back cleanly to
     * local override storage if Apple's API rejects the mutation (e.g. 400/403/405).
     */
    suspend fun reorderLibraryPlaylistTracks(playlistId: String, tracks: List<Track>) {
        val refs = tracks.mapNotNull { track ->
            val libId = track.libraryId?.takeIf { it.isNotBlank() }
            if (libId != null) {
                buildJsonObject {
                    put("id", libId)
                    put("type", track.libraryEntityType?.takeIf { it.startsWith("library-") } ?: "library-songs")
                }
            } else {
                trackToAppleRef(track)
            }
        }
        if (refs.isEmpty()) throw AppleApiException(400, "No valid tracks to reorder.")
        val payload = buildJsonObject {
            put("data", buildJsonArray { refs.forEach { add(it) } })
        }.toString()
        request(
            method = "PUT",
            path = "/v1/me/library/playlists/$playlistId/tracks",
            jsonBody = payload,
            requiresSession = true,
        )
    }

    suspend fun deleteLibraryPlaylist(playlistId: String) {
        request(
            method = "DELETE",
            path = "/v1/me/library/playlists/$playlistId",
            requiresSession = true,
        )
    }

    suspend fun removeTrackFromLibraryPlaylist(playlistId: String, track: Track) {
        val account = sessionStore.current?.mediaUserToken ?: throw AppleApiException(401, "Sign in again.")
        val target = if (!track.libraryId.isNullOrBlank()) {
            track.libraryId to (track.libraryEntityType?.takeIf { it.startsWith("library-") } ?: "library-songs")
        } else {
            // Resolve legacy catalog-only records without rewriting a possibly stale playlist.
            resolvePlaylistRemoval(libraryPlaylist(playlistId).second, track)
        }
        request(
            method = "DELETE",
            path = "/v1/me/library/playlists/$playlistId/tracks",
            params = listOf("ids[${target.second}]" to target.first, "mode" to "all"),
            requiresSession = true,
            expectedAccount = account,
        )
    }

    private fun trackToAppleRef(track: Track): JsonObject? {
        val catalogId = track.playableCatalogId
        return when {
            !catalogId.isNullOrBlank() -> buildJsonObject {
                put("id", catalogId)
                put("type", "songs")
            }
            !track.libraryId.isNullOrBlank() -> buildJsonObject {
                put("id", track.libraryId)
                put("type", "library-songs")
            }
            track.id.isNotBlank() -> buildJsonObject {
                put("id", track.id)
                put("type", if (track.isLibrary) "library-songs" else "songs")
            }
            else -> null
        }
    }

    private fun extractTtmlFromLyricsResponse(body: String): String? = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        val data = root["data"] as? JsonArray ?: return@runCatching null
        val first = data.firstOrNull()?.jsonObject ?: return@runCatching null
        val attrs = first["attributes"]?.jsonObject ?: return@runCatching null
        (attrs["ttml"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }.getOrNull()

    suspend fun accountSubscription(): AppleSubscription {
        val body = get(
            path = "/v1/me/account",
            params = listOf("meta" to "subscription"),
            requiresSession = true,
        )
        return json.decodeFromString<AppleAccountResponse>(body).meta.subscription
    }

    private suspend fun get(
        path: String,
        params: List<Pair<String, String>> = emptyList(),
        requiresSession: Boolean = false,
    ): String = request("GET", path, params, jsonBody = null, requiresSession = requiresSession)

    private suspend fun request(
        method: String,
        path: String,
        params: List<Pair<String, String>> = emptyList(),
        jsonBody: String? = null,
        requiresSession: Boolean = false,
        expectedAccount: String? = sessionStore.current?.mediaUserToken,
    ): String = withContext(Dispatchers.IO) {
        var forceRefresh = false
        var attempt = 0
        while (true) {
            val session = sessionStore.current
            requireSameAccount(expectedAccount, session?.mediaUserToken)
            if (requiresSession && session == null) {
                throw AppleApiException(401, "Sign in with your Apple ID to use this feature.")
            }
            val token = authManager.scrapeDeveloperToken(forceRefresh)

            val base = (AppleAuthManager.AMP_API + path).toHttpUrl()
            val urlBuilder = base.newBuilder()
            params.forEach { (key, value) -> urlBuilder.addQueryParameter(key, value) }
            val requestBuilder = Request.Builder()
                .url(urlBuilder.build())
                .header("Authorization", "Bearer $token")
                .header("Origin", AppleAuthManager.WEB_ORIGIN)
                .header("Referer", AppleAuthManager.WEB_ORIGIN + "/")
                .header("User-Agent", AppleAuthManager.DESKTOP_UA)
                .header("Accept", "application/json")
            session?.let {
                requestBuilder.header("Cookie", "media-user-token=${it.mediaUserToken}")
                if (requiresSession) {
                    requestBuilder.header("media-user-token", it.mediaUserToken)
                    requestBuilder.header("Music-User-Token", it.mediaUserToken)
                }
            }
            val mediaType = "application/json; charset=utf-8".toMediaType()
            when (method) {
                "GET" -> requestBuilder.get()
                "POST" -> requestBuilder.post((jsonBody ?: "").toRequestBody(mediaType))
                "PATCH" -> requestBuilder.patch((jsonBody ?: "{}").toRequestBody(mediaType))
                "PUT" -> requestBuilder.put((jsonBody ?: "{}").toRequestBody(mediaType))
                "DELETE" -> if (jsonBody != null) {
                    requestBuilder.delete(jsonBody.toRequestBody(mediaType))
                } else {
                    requestBuilder.delete()
                }
            }

            requireSameAccount(expectedAccount, sessionStore.current?.mediaUserToken)
            val result = client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body.string()
                Triple(response.code, response.isSuccessful, body)
            }
            val (code, successful, body) = result
            requireSameAccount(expectedAccount, sessionStore.current?.mediaUserToken)
            if (successful) return@withContext body

            if (code == 401 && attempt == 0) {
                attempt++
                forceRefresh = true
                continue
            }
            val message = parseErrorMessage(body, code, requiresSession)
            throw AppleApiException(code, message)
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    private fun parseErrorMessage(body: String, code: Int, requiresSession: Boolean): String {
        val parsed = runCatching {
            val envelope = json.decodeFromString<AppleErrorEnvelope>(body)
            envelope.errors.firstOrNull()?.let { error ->
                listOf(error.title, error.detail).filter { it.isNotBlank() }.distinct().joinToString(" — ")
            }
        }.getOrNull()
        if (!parsed.isNullOrBlank()) return parsed
        return when (code) {
            401 -> if (requiresSession) "Your Apple Music web session expired. Sign in again." else "Apple authorization failed."
            403 -> "Apple Music refused this request. Check that your Apple ID has an active subscription."
            404 -> "Apple Music could not find that item."
            429 -> "Apple Music is rate limiting requests. Try again in a moment."
            else -> "Apple Music request failed (HTTP $code)."
        }
    }
}

internal fun requireSameAccount(expected: String?, current: String?) {
    if (expected != current) throw AppleApiException(409, "Account changed. Please refresh.")
}

internal fun resolvePlaylistRemoval(resources: List<AppleResource>, track: Track): Pair<String, String> {
    val match = resources.singleOrNull { it.matchesRemovedPlaylistTrack(track) }
        ?: throw AppleApiException(409, "Cannot identify a unique song. Refresh the playlist.")
    if (match.id.isBlank() || match.type !in setOf("library-songs", "library-music-videos")) {
        throw AppleApiException(409, "Missing library reference. Refresh the playlist.")
    }
    return match.id to match.type
}
