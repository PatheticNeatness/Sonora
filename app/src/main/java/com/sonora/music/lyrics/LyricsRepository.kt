package com.sonora.music.lyrics

import com.sonora.music.BuildConfig
import com.sonora.music.api.AppleMusicApi
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Collections

@Serializable
data class LyricLine(
    val startMs: Long = -1L,
    val endMs: Long = -1L,
    val text: String,
)

@Serializable
data class SongLyrics(
    val trackKey: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: String,
    val isOffline: Boolean = false,
)

@Serializable
private data class LrcLibResponse(
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null,
    val instrumental: Boolean = false,
)

/**
 * Loads time-synced or plain lyrics from:
 * 1) Offline song directory (`lyrics.json`) when downloaded
 * 2) In-memory cache
 * 3) Apple Music TTML (`syllable-lyrics` / `lyrics`) when signed in
 * 4) Public LRCLIB API fallback so lyrics work even when Apple has no TTML or while signed out
 */
class LyricsRepository(
    private val api: AppleMusicApi,
    private val http: OkHttpClient,
    private val sessionStore: SessionStore,
    private val prefs: AppPrefs,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val memoryCache: MutableMap<String, SongLyrics> =
        Collections.synchronizedMap(object : LinkedHashMap<String, SongLyrics>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongLyrics>?): Boolean =
                size > 48
        })

    suspend fun loadLyrics(track: Track, offlineDir: File? = null): SongLyrics? = withContext(Dispatchers.IO) {
        val key = track.stableKey
        if (offlineDir != null) {
            readOffline(offlineDir)?.let { saved ->
                memoryCache[key] = saved
                return@withContext saved
            }
        }
        memoryCache[key]?.let { return@withContext it }

        val fetched = fetchOnline(track) ?: return@withContext null
        memoryCache[key] = fetched
        // If the track is already downloaded offline without lyrics, persist them now too.
        if (offlineDir != null && offlineDir.exists()) {
            writeOffline(offlineDir, fetched)
        }
        fetched
    }

    /** Downloads and saves lyrics alongside an offline audio download. Never throws on missing lyrics. */
    suspend fun downloadForOffline(track: Track, targetDir: File): Boolean = withContext(Dispatchers.IO) {
        val lyrics = memoryCache[track.stableKey] ?: fetchOnline(track) ?: return@withContext false
        writeOffline(targetDir, lyrics.copy(isOffline = true))
    }

    private fun readOffline(dir: File): SongLyrics? {
        val file = File(dir, LYRICS_FILE_NAME)
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<SongLyrics>(file.readText()).copy(isOffline = true)
        }.getOrNull()?.takeIf { it.lines.isNotEmpty() }
    }

    private fun writeOffline(dir: File, lyrics: SongLyrics): Boolean = runCatching {
        dir.mkdirs()
        val file = File(dir, LYRICS_FILE_NAME)
        val temp = File(dir, "$LYRICS_FILE_NAME.tmp")
        temp.writeText(json.encodeToString(lyrics.copy(isOffline = true)))
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
        true
    }.getOrDefault(false)

    private suspend fun fetchOnline(track: Track): SongLyrics? {
        val key = track.stableKey
        val catalogId = track.playableCatalogId
        if (sessionStore.current != null && !catalogId.isNullOrBlank()) {
            val storefront = prefs.settings.value.preferredStorefront
                .takeIf { it.matches(Regex("^[a-z]{2}$")) }
                ?: sessionStore.current?.storefront?.takeIf { it.matches(Regex("^[a-z]{2}$")) }
                ?: track.storefront.ifBlank { "us" }
            val ttml = runCatching { api.songLyricsTtml(storefront, catalogId) }.getOrNull()
            if (!ttml.isNullOrBlank()) {
                val (lines, synced) = parseTtml(ttml)
                if (lines.isNotEmpty()) {
                    return SongLyrics(
                        trackKey = key,
                        lines = lines,
                        isSynced = synced,
                        source = "Apple Music",
                    )
                }
            }
        }
        return fetchFromLrcLib(track)
    }

    private fun fetchFromLrcLib(track: Track): SongLyrics? {
        val title = track.title.trim()
        val artist = track.artist.trim()
        if (title.isBlank() || artist.isBlank()) return null

        val getUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply {
                if (track.album.isNotBlank()) addQueryParameter("album_name", track.album.trim())
                if (track.durationMs > 1000L) addQueryParameter("duration", (track.durationMs / 1000L).toString())
            }
            .build()

        val exact = executeLrcLibGet(getUrl.toString())
        val match = exact ?: run {
            val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title)
                .addQueryParameter("artist_name", artist)
                .build()
            executeLrcLibSearch(searchUrl.toString())
        } ?: return null

        val syncedRaw = match.syncedLyrics?.takeIf { it.isNotBlank() }
        if (syncedRaw != null) {
            val parsed = parseLrc(syncedRaw)
            if (parsed.isNotEmpty()) {
                return SongLyrics(
                    trackKey = track.stableKey,
                    lines = parsed,
                    isSynced = true,
                    source = "LRCLIB",
                )
            }
        }
        val plainRaw = match.plainLyrics?.takeIf { it.isNotBlank() }
        if (plainRaw != null) {
            val lines = plainRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(text = it) }
            if (lines.isNotEmpty()) {
                return SongLyrics(
                    trackKey = track.stableKey,
                    lines = lines,
                    isSynced = false,
                    source = "LRCLIB",
                )
            }
        }
        return null
    }

    private fun executeLrcLibGet(url: String): LrcLibResponse? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LRCLIB_USER_AGENT)
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body.string()
            json.decodeFromString<LrcLibResponse>(body)
        }
    }.getOrNull()

    private fun executeLrcLibSearch(url: String): LrcLibResponse? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LRCLIB_USER_AGENT)
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body.string()
            val list = json.decodeFromString<List<LrcLibResponse>>(body)
            list.firstOrNull { !it.syncedLyrics.isNullOrBlank() }
                ?: list.firstOrNull { !it.plainLyrics.isNullOrBlank() }
        }
    }.getOrNull()

    companion object {
        const val LYRICS_FILE_NAME = "lyrics.json"
        private val LRCLIB_USER_AGENT = "Sonora/${BuildConfig.VERSION_NAME} (https://github.com/PatheticNeatness/Sonora)"

        private val P_TAG_REGEX = Regex("""<p\b([^>]*)>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val ATTR_REGEX = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
        private val TAG_STRIP_REGEX = Regex("""<[^>]+>""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

        fun parseTtml(ttml: String): Pair<List<LyricLine>, Boolean> {
            val result = mutableListOf<LyricLine>()
            var hasTiming = false
            for (match in P_TAG_REGEX.findAll(ttml)) {
                val attrsRaw = match.groupValues[1]
                val inner = match.groupValues[2]
                val attrs = ATTR_REGEX.findAll(attrsRaw).associate { m ->
                    m.groupValues[1] to (m.groups[2]?.value ?: m.groups[3]?.value.orEmpty())
                }
                val beginMs = attrs["begin"]?.let { parseTtmlTimestamp(it) } ?: -1L
                val endMs = attrs["end"]?.let { parseTtmlTimestamp(it) } ?: -1L
                val cleaned = decodeXmlEntities(
                    TAG_STRIP_REGEX.replace(inner, "")
                        .replace("\r", " ")
                        .replace("\n", " "),
                ).replace(WHITESPACE_REGEX, " ").trim()
                if (cleaned.isEmpty()) continue
                if (beginMs >= 0L) hasTiming = true
                result += LyricLine(startMs = beginMs, endMs = endMs, text = cleaned)
            }
            if (hasTiming) {
                result.sortBy { if (it.startMs >= 0L) it.startMs else Long.MAX_VALUE }
            }
            return result to hasTiming
        }

        fun parseTtmlTimestamp(raw: String): Long? {
            val value = raw.trim()
            if (value.isEmpty()) return null
            if (value.endsWith("ms", ignoreCase = true)) {
                return value.dropLast(2).toDoubleOrNull()?.toLong()
            }
            if (value.endsWith("s", ignoreCase = true)) {
                return value.dropLast(1).toDoubleOrNull()?.let { (it * 1000.0).toLong() }
            }
            val parts = value.split(':')
            return when (parts.size) {
                1 -> parts[0].toDoubleOrNull()?.let { (it * 1000.0).toLong() }
                2 -> {
                    val m = parts[0].toLongOrNull() ?: return null
                    val s = parts[1].toDoubleOrNull() ?: return null
                    (m * 60_000L) + (s * 1000.0).toLong()
                }
                3 -> {
                    val h = parts[0].toLongOrNull() ?: return null
                    val m = parts[1].toLongOrNull() ?: return null
                    val s = parts[2].toDoubleOrNull() ?: return null
                    (h * 3_600_000L) + (m * 60_000L) + (s * 1000.0).toLong()
                }
                else -> null
            }
        }

        fun parseLrc(lrc: String): List<LyricLine> {
            val rawEntries = mutableListOf<Pair<Long, String>>()
            for (line in lrc.lines()) {
                val matches = LRC_TAG_REGEX.findAll(line).toList()
                if (matches.isEmpty()) continue
                val text = LRC_TAG_REGEX.replace(line, "").trim()
                if (text.isEmpty()) continue
                for (m in matches) {
                    val min = m.groupValues[1].toLongOrNull() ?: continue
                    val sec = m.groupValues[2].toLongOrNull() ?: continue
                    val fracStr = m.groupValues[3]
                    val ms = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    rawEntries += (min * 60_000L + sec * 1000L + ms) to text
                }
            }
            rawEntries.sortBy { it.first }
            return rawEntries.mapIndexed { index, (startMs, text) ->
                val nextStart = rawEntries.getOrNull(index + 1)?.first ?: (startMs + 5000L)
                LyricLine(startMs = startMs, endMs = nextStart, text = text)
            }
        }

        fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
            if (lines.isEmpty()) return -1
            var active = -1
            for (i in lines.indices) {
                val start = lines[i].startMs
                if (start < 0L) continue
                if (start <= positionMs + 150L) {
                    active = i
                } else {
                    break
                }
            }
            return active
        }

        private fun decodeXmlEntities(text: String): String {
            var out = text
                .replace("&amp;", "&")
                .replace("&apos;", "'")
                .replace("&quot;", "\"")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
            out = Regex("""&#(\d+);""").replace(out) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
            }
            out = Regex("""&#x([0-9a-fA-F]+);""").replace(out) { m ->
                m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
            }
            return out
        }
    }
}
