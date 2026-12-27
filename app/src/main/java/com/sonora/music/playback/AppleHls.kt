package com.sonora.music.playback

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.sonora.music.api.AppleMusicApi
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.Base64

data class HlsVariant(
    val group: String,
    val uri: String,
    val bandwidthKbps: Int,
    val codecs: String = "",
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val isLossless: Boolean = false,
    val isHiRes: Boolean = false,
) {
    fun toQualityInfo(): AudioQualityInfo {
        val codecLabel = when {
            codecs.contains("alac", ignoreCase = true) || isLossless -> "ALAC"
            codecs.equals("mp4a.40.5", ignoreCase = true) || group.contains("-HE-", ignoreCase = true) -> "HE-AAC"
            codecs.startsWith("mp4a", ignoreCase = true) -> "AAC"
            codecs.contains("ec-3", ignoreCase = true) -> "Dolby Atmos"
            codecs.isNotBlank() -> codecs.uppercase()
            else -> "AAC"
        }
        return AudioQualityInfo(
            codec = codecLabel,
            bitrateKbps = bandwidthKbps,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            channels = 2,
            isLossless = isLossless,
            isHiRes = isHiRes,
            group = group,
        )
    }
}

data class PreparedFullStream(
    val mainUri: Uri,
    val introUri: Uri?,
    val mainPssh: String,
    val introPssh: String?,
    val quality: AudioQualityInfo = AudioQualityInfo(),
    val fallbackNote: String? = null,
)

data class OfflinePrepared(
    val mainFile: File,
    val introFile: File?,
    val mainPssh: String,
    val introPssh: String?,
    val bytes: Long,
    val quality: AudioQualityInfo = AudioQualityInfo(),
    val fallbackNote: String? = null,
)

class FullPlaybackUnavailable(message: String) : Exception(message)

/**
 * Resolves Apple Music's Widevine HLS stream for a catalog song and rewrites the playlist into
 * something Android's Media3 + device Widevine CDM can actually play.
 *
 * The research for this pipeline follows the publicly documented work of projects such as
 * myMusic (mytv-android/myMusic) and gamdl: Apple's HLS media playlist carries a Widevine PSSH,
 * an init segment whose tenc boxes have zero KIDs, and up to two key blocks (a prefetch key for
 * the intro and the content key for the rest). Media3 keeps one key session per playlist, so the
 * two blocks must be split into two local playlists that are concatenated at playback time.
 */
class AppleHlsResolver(
    private val context: Context,
    private val api: AppleMusicApi,
    private val http: OkHttpClient,
    private val sessionStore: SessionStore,
    private val prefs: AppPrefs,
) {
    private data class VariantResult(
        val playlistUrl: String,
        val playlistBody: String,
        val pssh: String,
        val quality: AudioQualityInfo,
        val fallbackNote: String? = null,
    )

    suspend fun prepareOnline(
        track: Track,
        qualityOverride: AudioQuality? = null,
    ): PreparedFullStream = withContext(Dispatchers.IO) {
        val requested = qualityOverride ?: prefs.settings.value.streamingQuality
        val variant = resolveVariant(track, requested) ?: throw FullPlaybackUnavailable("No Widevine HLS asset")
        // Fresh directory per prepare: replaying a track must not delete files ExoPlayer is still reading.
        val playlistsRoot = File(context.cacheDir, "playlists").apply { mkdirs() }
        try {
            val cutoff = System.currentTimeMillis() - 2L * 24 * 60 * 60 * 1000
            playlistsRoot.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
        } catch (error: Exception) {
            Log.w(TAG, "Could not clean old playlist work directories", error)
        }
        val workDir = File(playlistsRoot, "${track.stableKey.safeName()}_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        val rewritten = rewritePlaylist(variant.playlistBody, variant.playlistUrl)
        val kids = widevineKeyUris(rewritten).mapNotNull { widevineKeyId(it) }
        val patched = patchInitSegment(rewritten, kids, File(workDir, "init.mp4"))
        val split = splitAtSecondKeyBlock(patched)
        val mainFile = File(workDir, "main.m3u8").apply { writeText(split.main) }
        val introFile = split.intro?.let { File(workDir, "intro.m3u8").apply { writeText(it) } }

        val mainPssh = widevinePssh(split.main) ?: variant.pssh
        val introPssh = split.intro?.let { widevinePssh(it) }
        PreparedFullStream(
            mainUri = Uri.fromFile(mainFile),
            introUri = introFile?.let { Uri.fromFile(it) },
            mainPssh = mainPssh,
            introPssh = introPssh,
            quality = variant.quality,
            fallbackNote = variant.fallbackNote,
        )
    }

    /**
     * Downloads the single Widevine variant into app-private storage and returns local playlists
     * plus both PSSH values. The caller still has to acquire offline Widevine licenses.
     */
    suspend fun downloadForOffline(
        track: Track,
        workDir: File,
        qualityOverride: AudioQuality? = null,
        onProgress: (Float, Long) -> Unit = { _, _ -> },
    ): OfflinePrepared = withContext(Dispatchers.IO) {
        val requested = qualityOverride ?: prefs.settings.value.downloadQuality
        val variant = resolveVariant(track, requested) ?: throw FullPlaybackUnavailable("No Widevine HLS asset")
        workDir.deleteRecursively()
        workDir.mkdirs()

        val rewritten = rewritePlaylist(variant.playlistBody, variant.playlistUrl)
        val kids = widevineKeyUris(rewritten).mapNotNull { widevineKeyId(it) }
        val initFile = downloadInitSegment(rewritten, kids, File(workDir, "init.mp4"))
        val split = splitAtSecondKeyBlock(rewritten)
        val totalSegments = countSegments(split.intro ?: "") + countSegments(split.main) + 1
        var doneSegments = 0
        var totalBytes = initFile?.length() ?: 0L
        onProgress(0f, totalBytes)

        suspend fun localize(content: String, fileName: String, prefix: String): Triple<File, String, Long> {
            val lines = content.split("\r\n", "\n")
            val out = StringBuilder()
            var segmentIndex = 0
            var pendingRange: Pair<Long, Long?>? = null
            val nextOffsetByUrl = mutableMapOf<String, Long>()
            var localBytes = 0L
            for (line in lines) {
                when {
                    line.startsWith("#EXT-X-MAP") -> {
                        if (initFile != null) {
                            out.append("#EXT-X-MAP:URI=\"init.mp4\"\n")
                        } else {
                            out.append(line).append('\n')
                        }
                    }
                    line.startsWith("#EXT-X-BYTERANGE") -> {
                        pendingRange = parseByteRangeSpec(line.substringAfter(":", ""))
                    }
                    line.isBlank() -> Unit
                    line.startsWith("#") -> out.append(line).append('\n')
                    else -> {
                        val url = resolveUrl(variant.playlistUrl, line.trim())
                        val resolvedRange = pendingRange?.let { (len, explicitOffset) ->
                            val offset = explicitOffset ?: nextOffsetByUrl[url] ?: 0L
                            nextOffsetByUrl[url] = offset + len
                            len to offset
                        }
                        val bytes = fetchBytes(url, resolvedRange)
                        pendingRange = null
                        val name = "${prefix}_%04d.m4s".format(segmentIndex++)
                        File(workDir, name).writeBytes(bytes)
                        localBytes += bytes.size
                        totalBytes += bytes.size
                        doneSegments++
                        onProgress(doneSegments.toFloat() / totalSegments.coerceAtLeast(1), totalBytes)
                        out.append(name).append('\n')
                    }
                }
            }
            val file = File(workDir, fileName)
            file.writeText(out.toString())
            return Triple(file, content, localBytes)
        }

        // Intro and main are separate playlists, so their segment files must never share names.
        val mainResult = localize(split.main, "main.m3u8", "main")
        val introResult = split.intro?.let { localize(it, "intro.m3u8", "intro") }
        val mainPssh = widevinePssh(split.main) ?: variant.pssh
        val introPssh = split.intro?.let { widevinePssh(it) }

        OfflinePrepared(
            mainFile = mainResult.first,
            introFile = introResult?.first,
            mainPssh = mainPssh,
            introPssh = introPssh,
            bytes = totalBytes,
            quality = variant.quality,
            fallbackNote = variant.fallbackNote,
        )
    }

    private suspend fun resolveVariant(track: Track, quality: AudioQuality): VariantResult? {
        val catalogId = track.playableCatalogId ?: return null
        val assetUrl = if (sessionStore.current != null) {
            runCatching { api.playAssetUrl(catalogId) }.getOrNull()
        } else null
        // A track's inline enhancedHls can be missing (older library rows) or FairPlay-only; a fresh
        // catalog song read is the last URL source before giving up.
        val refetched = if (sessionStore.current != null) {
            val preferred = prefs.settings.value.preferredStorefront
            val storefront = preferred.takeIf { it.matches(Regex("^[a-z]{2}$")) }
                ?: sessionStore.current?.storefront?.takeIf { it.matches(Regex("^[a-z]{2}$")) }
                ?: "us"
            runCatching {
                api.catalogSong(storefront, catalogId)?.attributes?.extendedAssetUrls?.enhancedHls
            }.getOrNull()?.takeIf { it.isNotBlank() }
        } else null
        val candidates = listOfNotNull(
            assetUrl,
            track.enhancedHls?.takeIf { it.isNotBlank() },
            refetched,
        ).distinct()
        val alacSupported = hasDeviceAlacDecoder()
        val effectiveQuality = quality.effectiveForDevice(alacSupported)
        val allowAlac = effectiveQuality.wantsLossless && alacSupported
        for (masterUrl in candidates) {
            val master = runCatching { fetchText(masterUrl) }.getOrNull() ?: continue
            val variants = preferredVariants(master, quality = effectiveQuality, allowAlac = allowAlac)
            if (variants.isEmpty()) {
                val media = master
                val pssh = widevinePssh(media) ?: continue
                return VariantResult(masterUrl, media, pssh, AudioQualityInfo(codec = "AAC"))
            }
            var skippedLosslessNoWidevine = false
            for (variant in variants.take(10)) {
                val playlistUrl = resolveUrl(masterUrl, variant.uri)
                val media = runCatching { fetchText(playlistUrl) }.getOrNull() ?: continue
                val pssh = widevinePssh(media)
                if (pssh == null) {
                    if (variant.isLossless) skippedLosslessNoWidevine = true
                    continue
                }
                val note = if (effectiveQuality.wantsLossless && !variant.isLossless && skippedLosslessNoWidevine) {
                    "Lossless stream has no Widevine key — using ${variant.toQualityInfo().shortTag()}"
                } else null
                return VariantResult(playlistUrl, media, pssh, variant.toQualityInfo(), note)
            }
        }
        return null
    }

    private fun patchInitSegment(playlist: String, kids: List<ByteArray>, outFile: File): String {
        val mapLine = playlist.lineSequence().firstOrNull { it.startsWith("#EXT-X-MAP") } ?: return playlist
        if (kids.isEmpty()) return playlist
        return runCatching {
            val attrs = parseAttributeList(mapLine.substringAfter(":", ""))
            val uri = attrs["URI"] ?: return playlist
            val range = attrs["BYTERANGE"]?.let { parseByteRange(it) }
            val init = fetchBytes(uri, range)
            outFile.writeBytes(patchInitSegmentKids(init, kids))
            val local = Uri.fromFile(outFile).toString()
            playlist.lineSequence().joinToString("\n") { line ->
                if (line.startsWith("#EXT-X-MAP")) "#EXT-X-MAP:URI=\"$local\"" else line
            } + if (playlist.endsWith("\n")) "\n" else ""
        }.getOrDefault(playlist)
    }

    private fun downloadInitSegment(playlist: String, kids: List<ByteArray>, outFile: File): File? {
        val mapLine = playlist.lineSequence().firstOrNull { it.startsWith("#EXT-X-MAP") } ?: return null
        return runCatching {
            val attrs = parseAttributeList(mapLine.substringAfter(":", ""))
            val uri = attrs["URI"] ?: return null
            val range = attrs["BYTERANGE"]?.let { parseByteRange(it) }
            val init = fetchBytes(uri, range)
            outFile.writeBytes(if (kids.isNotEmpty()) patchInitSegmentKids(init, kids) else init)
            outFile
        }.getOrNull()
    }

    private fun countSegments(playlist: String): Int =
        playlist.lineSequence().count { it.isNotBlank() && !it.startsWith("#") }

    private fun fetchText(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", AppleAuthManager.DESKTOP_UA)
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            return response.body?.string().orEmpty()
        }
    }

    private fun fetchBytes(url: String, range: Pair<Long, Long>?): ByteArray {
        var lastError: IOException? = null
        for (attempt in 0 until 3) {
            try {
                val builder = Request.Builder().url(url).header("User-Agent", AppleAuthManager.DESKTOP_UA)
                if (range != null) {
                    val (length, offset) = range
                    builder.header("Range", "bytes=$offset-${offset + length - 1}")
                }
                http.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = IOException("HTTP ${response.code} for $url")
                        if (response.code in 500..599 && attempt < 2) {
                            lastError = err
                        } else {
                            throw err
                        }
                    } else {
                        val bytes = response.body.bytes()
                        if (range != null && response.code == 200) {
                            val (length, offset) = range
                            val start = offset.coerceAtMost(bytes.size.toLong()).toInt()
                            val end = (offset + length).coerceAtMost(bytes.size.toLong()).toInt()
                            return bytes.copyOfRange(start, end)
                        }
                        return bytes
                    }
                }
            } catch (error: IOException) {
                lastError = error
                if (attempt == 2) throw error
            }
            Thread.sleep(if (attempt == 0) 300L else 800L)
        }
        throw lastError ?: IOException("Failed to fetch $url")
    }

    companion object {
        private const val TAG = "SonoraHls"
        val AUDIO_GROUPS = listOf(
            "audio-stereo-256",
            "audio-stereo-128",
            "audio-HE-stereo-64",
            "audio-stereo-256-binaural",
            "audio-stereo-128-binaural",
            "audio-HE-stereo-64-binaural",
        )

        const val WIDEVINE_KEY_FORMAT = "urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"

        /** Placeholder key that guards the prefetch init segment; not an actual content key. */
        const val WIDEVINE_DEFAULT_KEY_URI =
            "data:text/plain;base64,AAAAOHBzc2gAAAAA7e+LqXnWSs6jyCfc1R0h7QAAABgSEAAAAAAAAAAAczEvZTEgICBI88aJmwY="

        private val STREAM_INF = Regex("""#EXT-X-STREAM-INF:([^\n]*)\r?\n([^\r\n#]+)""")
        private val ATTR = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")
        private val ALAC_GROUP = Regex("""audio-alac-stereo-(\d+)-(\d+)""", RegexOption.IGNORE_CASE)

        @OptIn(UnstableApi::class)
        fun hasDeviceAlacDecoder(): Boolean = runCatching {
            MediaCodecUtil.getDecoderInfos(MimeTypes.AUDIO_ALAC, /* secure = */ false, /* tunneling = */ false)
                .isNotEmpty()
        }.getOrDefault(false)

        fun preferredVariants(
            master: String,
            quality: AudioQuality = AudioQuality.HIGH,
            allowAlac: Boolean = quality.wantsLossless,
        ): List<HlsVariant> {
            val parsed = STREAM_INF.findAll(master).mapNotNull { match ->
                val attrs = parseAttributeList(match.groupValues[1])
                val uri = match.groupValues[2].trim()
                if (uri.isBlank()) return@mapNotNull null
                val avgBandwidth = attrs["AVERAGE-BANDWIDTH"]?.toIntOrNull()
                val peakBandwidth = attrs["BANDWIDTH"]?.toIntOrNull() ?: 0
                val bandwidth = avgBandwidth ?: peakBandwidth
                val codecs = attrs["CODECS"].orEmpty()
                val rawGroup = attrs["AUDIO"].orEmpty()
                val isAlac = codecs.equals("alac", ignoreCase = true) ||
                    rawGroup.startsWith("audio-alac-stereo", ignoreCase = true)
                if (isAlac) {
                    if (!allowAlac) return@mapNotNull null
                    val alacMatch = ALAC_GROUP.find(rawGroup)
                    val sampleRate = alacMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 44_100
                    val bitDepth = alacMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 16
                    HlsVariant(
                        group = rawGroup.ifBlank { "audio-alac-stereo-$sampleRate-$bitDepth" },
                        uri = uri,
                        bandwidthKbps = bandwidth / 1000,
                        codecs = codecs.ifBlank { "alac" },
                        sampleRateHz = sampleRate,
                        bitDepth = bitDepth,
                        isLossless = true,
                        isHiRes = sampleRate > 48_000,
                    )
                } else {
                    val group = rawGroup.takeIf { it.isNotBlank() } ?: when {
                        bandwidth >= 200_000 -> "audio-stereo-256"
                        bandwidth >= 100_000 -> "audio-stereo-128"
                        else -> "audio-HE-stereo-64"
                    }
                    if (group !in AUDIO_GROUPS) return@mapNotNull null
                    HlsVariant(
                        group = group,
                        uri = uri,
                        bandwidthKbps = bandwidth / 1000,
                        codecs = codecs,
                        sampleRateHz = 44_100,
                    )
                }
            }.toList()

            val alacVariants = parsed.filter { it.isLossless }
            val aacVariants = parsed.filterNot { it.isLossless }
            val aacOrder = when (quality) {
                AudioQuality.LOW -> listOf(
                    "audio-HE-stereo-64",
                    "audio-stereo-128",
                    "audio-stereo-256",
                    "audio-HE-stereo-64-binaural",
                    "audio-stereo-128-binaural",
                    "audio-stereo-256-binaural",
                )
                AudioQuality.STANDARD -> listOf(
                    "audio-stereo-128",
                    "audio-HE-stereo-64",
                    "audio-stereo-256",
                    "audio-stereo-128-binaural",
                    "audio-HE-stereo-64-binaural",
                    "audio-stereo-256-binaural",
                )
                AudioQuality.HIGH, AudioQuality.LOSSLESS, AudioQuality.HI_RES_LOSSLESS -> AUDIO_GROUPS
            }
            val orderedAac = aacVariants.sortedBy { groupIndex(aacOrder, it.group) }
            val orderedAlac = when (quality) {
                AudioQuality.HI_RES_LOSSLESS -> alacVariants.sortedWith(
                    compareByDescending<HlsVariant> { it.sampleRateHz }
                        .thenByDescending { it.bitDepth }
                        .thenByDescending { it.bandwidthKbps },
                )
                AudioQuality.LOSSLESS -> {
                    val standardLossless = alacVariants.filter { it.sampleRateHz <= 48_000 }.sortedWith(
                        compareByDescending<HlsVariant> { it.sampleRateHz }
                            .thenByDescending { it.bitDepth }
                            .thenByDescending { it.bandwidthKbps },
                    )
                    val hiResFallback = alacVariants.filter { it.sampleRateHz > 48_000 }.sortedWith(
                        compareBy<HlsVariant> { it.sampleRateHz }.thenBy { it.bitDepth },
                    )
                    standardLossless + hiResFallback
                }
                else -> emptyList()
            }
            return orderedAlac + orderedAac
        }

        private fun groupIndex(order: List<String>, group: String): Int =
            order.indexOf(group).let { if (it < 0) order.size else it }

        fun parseAttributeList(text: String): Map<String, String> =
            ATTR.findAll(text).associate { match ->
                val value = match.groupValues[2].trim().removeSurrounding("\"")
                match.groupValues[1] to value
            }

        fun widevineKeyUris(mediaPlaylist: String): List<String> {
            val result = mutableListOf<String>()
            for (line in mediaPlaylist.lineSequence()) {
                if (!line.startsWith("#EXT-X-KEY:")) continue
                val attrs = parseAttributeList(line.substringAfter("#EXT-X-KEY:"))
                if (attrs["KEYFORMAT"] != WIDEVINE_KEY_FORMAT) continue
                val uri = attrs["URI"]?.takeIf { it.isNotBlank() } ?: continue
                if (uri !in result) result += uri
            }
            return result
        }

        fun widevinePssh(mediaPlaylist: String): String? {
            val keys = widevineKeyUris(mediaPlaylist)
            return keys.firstOrNull { it != WIDEVINE_DEFAULT_KEY_URI } ?: keys.lastOrNull()
        }

        fun decodePsshBytes(psshUri: String): ByteArray? {
            val base64 = psshUri.substringAfter("base64,", "")
            if (base64.isBlank()) return null
            return decodeBase64Loose(base64)
        }

        fun widevineKeyId(psshUri: String): ByteArray? {
            val box = decodePsshBytes(psshUri) ?: return null
            if (box.size < 28) return null
            var i = 28
            while (i + 18 <= box.size) {
                if (box[i] == 0x12.toByte() && box[i + 1] == 0x10.toByte()) {
                    return box.copyOfRange(i + 2, i + 18)
                }
                i++
            }
            return null
        }

        fun patchInitSegmentKids(init: ByteArray, kids: List<ByteArray>): ByteArray {
            if (kids.isEmpty() || kids.any { it.size != 16 }) return init
            val out = init.copyOf()
            val marker = "tenc".toByteArray()
            var i = 0
            var seen = 0
            while (i <= out.size - marker.size) {
                var matches = true
                for (j in marker.indices) {
                    if (out[i + j] != marker[j]) {
                        matches = false
                        break
                    }
                }
                if (matches) {
                    val kidAt = i + marker.size + 8
                    if (kidAt + 16 <= out.size) {
                        kids[minOf(seen, kids.lastIndex)].copyInto(out, kidAt)
                    }
                    seen++
                    i += marker.size
                } else {
                    i++
                }
            }
            return out
        }

        fun rewritePlaylist(content: String, playlistUrl: String): String {
            val base = runCatching { URI(playlistUrl) }.getOrNull() ?: return content
            val separator = if (content.contains("\r\n")) "\r\n" else "\n"
            val endsWithNewline = content.endsWith("\n")
            var lines = content.split("\r\n", "\n")
            if (endsWithNewline && lines.isNotEmpty() && lines.last().isEmpty()) lines = lines.dropLast(1)
            val out = StringBuilder(content.length + 64)
            lines.forEachIndexed { index, line ->
                if (index > 0) out.append(separator)
                val rewritten = when {
                    line.isBlank() -> line
                    !line.startsWith("#") -> resolveUrl(playlistUrl, line)
                    line.startsWith("#EXT-X-MAP") -> rewriteUriAttribute(line, base)
                    else -> line
                }
                out.append(rewritten)
            }
            if (endsWithNewline) out.append(separator)
            return out.toString()
        }

        data class Split(val intro: String?, val main: String)

        fun splitAtSecondKeyBlock(content: String): Split {
            val separator = if (content.contains("\r\n")) "\r\n" else "\n"
            val endsWithNewline = content.endsWith("\n")
            var lines = content.split("\r\n", "\n")
            if (endsWithNewline && lines.isNotEmpty() && lines.last().isEmpty()) lines = lines.dropLast(1)
            lines = lines.filterIndexed { index, line ->
                !(line.startsWith("#EXT-X-ENDLIST") && index == lines.lastIndex)
            }
            val keyStarts = lines.indices.filter { i ->
                lines[i].startsWith("#EXT-X-KEY") && (i == 0 || !lines[i - 1].startsWith("#EXT-X-KEY"))
            }
            val cut = keyStarts.getOrNull(1) ?: return Split(null, content)
            val headerEnd = keyStarts.first()
            val header = lines.subList(0, headerEnd)
            val mapLines = lines.subList(headerEnd, cut).filter { it.startsWith("#EXT-X-MAP") }
            fun join(parts: List<String>): String =
                (parts + "#EXT-X-ENDLIST").joinToString(separator) + if (endsWithNewline) separator else ""
            val intro = join(header + lines.subList(headerEnd, cut))
            val main = join(header + mapLines + lines.subList(cut, lines.size))
            return Split(intro, main)
        }

        fun parseByteRange(value: String): Pair<Long, Long>? {
            val spec = parseByteRangeSpec(value) ?: return null
            return spec.first to (spec.second ?: 0L)
        }

        fun parseByteRangeSpec(value: String): Pair<Long, Long?>? {
            val parts = value.trim().removeSurrounding("\"").split('@')
            val length = parts.getOrNull(0)?.toLongOrNull() ?: return null
            val offset = parts.getOrNull(1)?.toLongOrNull()
            return length to offset
        }

        private fun rewriteUriAttribute(line: String, base: URI): String =
            Regex("""URI="([^"]+)"""").replace(line) { match ->
                val value = match.groupValues[1]
                if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(value)) match.value
                else "URI=\"${runCatching { base.resolve(value.trim()).toString() }.getOrDefault(value)}\""
            }

        private fun resolveUrl(baseUrl: String, reference: String): String {
            if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(reference)) return reference
            return runCatching { URI(baseUrl).resolve(reference.trim()).toString() }.getOrDefault(reference)
        }

        private fun decodeBase64Loose(value: String): ByteArray? {
            val clean = value.filterNot { it.isWhitespace() }
            val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
            return runCatching { Base64.getDecoder().decode(padded) }.getOrNull()
                ?: runCatching { Base64.getUrlDecoder().decode(padded) }.getOrNull()
        }

        private fun String.safeName(): String = replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
    }
}
