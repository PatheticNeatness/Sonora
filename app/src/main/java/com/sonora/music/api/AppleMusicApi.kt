package com.sonora.music.api

import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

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

    private companion object {
        const val TRACK_PAGE_LIMIT = 100
        const val MAX_TRACK_PAGES = 10
        const val MAX_PLAYLIST_TRACKS = 1000
    }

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

    suspend fun libraryPlaylists(limit: Int = 50): List<AppleResource> {
        val body = get(
            "/v1/me/library/playlists",
            listOf("limit" to limit.coerceIn(1, 100).toString(), "extend" to "extendedAssetUrls"),
            requiresSession = true,
        )
        return json.decodeFromString<AppleResourceListResponse>(body).data
    }

    suspend fun librarySongs(limit: Int = 100): List<AppleResource> {
        val body = get(
            "/v1/me/library/songs",
            listOf("limit" to limit.coerceIn(1, 100).toString(), "extend" to "extendedAssetUrls"),
            requiresSession = true,
        )
        return json.decodeFromString<AppleResourceListResponse>(body).data
    }

    suspend fun libraryAlbums(limit: Int = 50): List<AppleResource> {
        val body = get(
            "/v1/me/library/albums",
            listOf("limit" to limit.coerceIn(1, 100).toString(), "extend" to "extendedAssetUrls"),
            requiresSession = true,
        )
        return json.decodeFromString<AppleResourceListResponse>(body).data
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
        val body = get(
            "/v1/me/library/playlists/$id",
            listOf(
                "include" to "tracks",
                "limit[tracks]" to TRACK_PAGE_LIMIT.toString(),
                "extend" to "extendedAssetUrls",
            ),
            requiresSession = true,
        )
        val resource = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This library playlist could not be found.")
        val tracks = loadRemainingTracks(
            initial = resource.relationships.tracks.data,
            trackCount = resource.attributes.trackCount,
            fetchPage = { offset ->
                val tracksBody = get(
                    "/v1/me/library/playlists/$id/tracks",
                    listOf(
                        "limit" to TRACK_PAGE_LIMIT.toString(),
                        "offset" to offset.toString(),
                        "extend" to "extendedAssetUrls",
                    ),
                    requiresSession = true,
                )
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
        val body = get(
            "/v1/me/library/albums/$id",
            listOf("include" to "tracks", "limit[tracks]" to "100", "extend" to "extendedAssetUrls"),
            requiresSession = true,
        )
        val resource = json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
            ?: throw AppleApiException(404, "This library album could not be found.")
        var tracks = resource.relationships.tracks.data
        if (tracks.isEmpty()) {
            val tracksBody = runCatching {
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

    suspend fun catalogSong(storefront: String, id: String): AppleResource? {
        val body = get(
            "/v1/catalog/$storefront/songs/$id",
            listOf("extend" to "extendedAssetUrls"),
        )
        return json.decodeFromString<AppleResourceResponse>(body).data.firstOrNull()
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

    private suspend fun get(
        path: String,
        params: List<Pair<String, String>> = emptyList(),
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
                if (requiresSession) requestBuilder.header("media-user-token", it.mediaUserToken)
            }

            val result = client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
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
