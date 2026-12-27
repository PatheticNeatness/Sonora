package com.sonora.music.api

import android.util.Log
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.SongCreditContributor
import com.sonora.music.core.SongCreditGroup
import com.sonora.music.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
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
        private const val MAX_TRACK_PAGES = 10
        private const val MAX_PLAYLIST_TRACKS = 1000
        private const val MAX_LIBRARY_SONG_PAGES = 10
        private const val MAX_LIBRARY_COLLECTION_PAGES = 5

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
        val tracks = loadRemainingTracks(
            initial = resource.relationships.tracks.data,
            trackCount = resource.attributes.trackCount,
            fetchPage = { offset ->
                val nextBody = get(
                    "/v1/catalog/$storefront/playlists/$id/tracks",
                    listOf(
                        "limit" to TRACK_PAGE_LIMIT.toString(),
                        "offset" to offset.toString(),
                        "extend" to "extendedAssetUrls",
                    ),
                )
                json.decodeFromString<AppleResourceListResponse>(nextBody).data
            },
        )
        return resource to tracks
    }

    suspend fun catalogAlbum(storefront: String, id: String): Pair<AppleResource, List<AppleResource>> {
        val body = get(
            "/v1/catalog/$storefront/albums/$id",
            listOf(
                "extend" to "extendedAssetUrls",
                "extend[songs]" to "extendedAssetUrls",
                "limit[tracks]" to "100",
            ),
        )
        val resource = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This album is not available in the selected storefront.")
        var tracks = resource.relationships.tracks.data
        if (tracks.isEmpty()) {
            val tracksBody = runCatching {
                get(
                    "/v1/catalog/$storefront/albums/$id/tracks",
                    listOf("limit" to "100", "extend" to "extendedAssetUrls"),
                )
            }.getOrNull()
            if (tracksBody != null) {
                tracks = json.decodeFromString<AppleResourceListResponse>(tracksBody).data
            }
        }
        return resource to tracks
    }

    suspend fun catalogArtist(storefront: String, id: String): Pair<AppleResource, List<AppleResource>> {
        val body = get(
            "/v1/catalog/$storefront/artists/$id",
            listOf("include" to "albums"),
        )
        val artist = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This artist is not available in the selected storefront.")
        val topSongs = runCatching {
            val topBody = get(
                "/v1/catalog/$storefront/artists/$id/view/top-songs",
                listOf("limit" to "20", "extend" to "extendedAssetUrls"),
            )
            json.decodeFromString<AppleResourceListResponse>(topBody).data
        }.getOrNull().orEmpty()
        return artist to topSongs
    }

    suspend fun libraryPlaylists(
        limit: Int = 100,
        maxPages: Int = MAX_LIBRARY_COLLECTION_PAGES,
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
            maxPages = MAX_LIBRARY_SONG_PAGES,
            includeCatalog = true,
        )

    suspend fun libraryAlbums(limit: Int = 100): LibraryCollectionPage =
        fetchLibraryCollection(
            path = "/v1/me/library/albums",
            pageLimit = limit.coerceIn(1, 100),
            maxPages = MAX_LIBRARY_COLLECTION_PAGES,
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
        maxPages: Int,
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
        val all = initial.data.toMutableList()
        var nextUrl = initial.next
        var offset = all.size
        var pages = 1

        while (pages < maxPages && (nextUrl.isNotBlank() || all.size >= pages * pageLimit)) {
            val pageResp = try {
                val body = get(
                    path,
                    listOf("limit" to pageLimit.toString(), "offset" to offset.toString()) + chosenParams,
                    requiresSession = true,
                )
                json.decodeFromString<AppleResourceListResponse>(body)
            } catch (_: Exception) {
                break
            }
            if (pageResp.data.isEmpty()) break
            all += pageResp.data
            offset += pageResp.data.size
            nextUrl = pageResp.next
            pages++
            if (pageResp.data.size < pageLimit && nextUrl.isBlank()) break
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
        val tracks = loadRemainingTracks(
            initial = resource.relationships.tracks.data,
            trackCount = maxOf(resource.attributes.trackCount, resource.relationships.tracks.meta.total),
            fetchPage = { offset ->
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
                json.decodeFromString<AppleResourceListResponse>(tracksBody).data
            },
        )
        return resource to tracks
    }

    /**
     * Apple now caps relationship track limits at 100. When the playlist is longer, keep
     * requesting pages of 100 from the /tracks relationship until a short page or an error
     * (Apple answers 404 "No related resources" past the end) ends the walk.
     */
    private suspend fun loadRemainingTracks(
        initial: List<AppleResource>,
        trackCount: Int,
        fetchPage: suspend (offset: Int) -> List<AppleResource>,
    ): List<AppleResource> {
        val tracks = initial.toMutableList()
        var offset = tracks.size
        var pages = 0
        val declaredCount = trackCount.takeIf { it > 0 }
        var moreExpected = when {
            tracks.isEmpty() -> declaredCount == null || declaredCount > 0
            declaredCount != null -> declaredCount > tracks.size
            else -> tracks.size >= TRACK_PAGE_LIMIT
        }
        while (moreExpected && pages < MAX_TRACK_PAGES && tracks.size < MAX_PLAYLIST_TRACKS) {
            val page = try {
                fetchPage(offset)
            } catch (_: Exception) {
                break
            }
            if (page.isEmpty()) break
            tracks += page
            offset += page.size
            pages++
            moreExpected = page.size >= TRACK_PAGE_LIMIT
        }
        return tracks
    }

    suspend fun libraryAlbum(id: String): Pair<AppleResource, List<AppleResource>> {
        val body = try {
            get(
                "/v1/me/library/albums/$id",
                listOf(
                    "include" to "tracks,catalog",
                    "include[library-songs]" to "catalog",
                    "limit[tracks]" to "100",
                    "extend" to "extendedAssetUrls",
                ),
                requiresSession = true,
            )
        } catch (err: AppleApiException) {
            if (err.statusCode != 400) throw err
            get(
                "/v1/me/library/albums/$id",
                listOf("include" to "tracks", "limit[tracks]" to "100", "extend" to "extendedAssetUrls"),
                requiresSession = true,
            )
        }
        val resource = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This library album could not be found.")
        var tracks = resource.relationships.tracks.data
        if (tracks.isEmpty()) {
            val tracksBody = runCatching {
                get(
                    "/v1/me/library/albums/$id/tracks",
                    listOf("limit" to "100", "include" to "catalog", "extend" to "extendedAssetUrls"),
                    requiresSession = true,
                )
            }.getOrNull() ?: runCatching {
                get(
                    "/v1/me/library/albums/$id/tracks",
                    listOf("limit" to "100", "extend" to "extendedAssetUrls"),
                    requiresSession = true,
                )
            }.getOrNull()
            if (tracksBody != null) {
                tracks = json.decodeFromString<AppleResourceListResponse>(tracksBody).data
            }
        }
        return resource to tracks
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

    suspend fun deleteLibraryPlaylist(playlistId: String) {
        request(
            method = "DELETE",
            path = "/v1/me/library/playlists/$playlistId",
            requiresSession = true,
        )
    }

    suspend fun removeTrackFromLibraryPlaylist(playlistId: String, track: Track) {
        val param = when {
            !track.libraryId.isNullOrBlank() -> "ids[library-songs]" to track.libraryId
            !track.playableCatalogId.isNullOrBlank() -> "ids[songs]" to track.playableCatalogId!!
            else -> "ids[library-songs]" to track.id
        }
        request(
            method = "DELETE",
            path = "/v1/me/library/playlists/$playlistId/tracks",
            params = listOf(param),
            requiresSession = true,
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
    ): String = withContext(Dispatchers.IO) {
        var forceRefresh = false
        var attempt = 0
        while (true) {
            val session = sessionStore.current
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
                "DELETE" -> if (jsonBody != null) {
                    requestBuilder.delete(jsonBody.toRequestBody(mediaType))
                } else {
                    requestBuilder.delete()
                }
            }

            val result = client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body.string()
                Triple(response.code, response.isSuccessful, body)
            }
            val (code, successful, body) = result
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
