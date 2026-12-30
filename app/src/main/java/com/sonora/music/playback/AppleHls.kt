package com.sonora.music.playback

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.sonora.music.api.AppleApiException
import com.sonora.music.api.AppleMusicApi
import com.sonora.music.api.ApplePlaybackMedia
import com.sonora.music.api.AppleResource
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.Track
import com.sonora.music.fairplay.NativeFairPlay
import com.sonora.music.fairplay.NativeFairPlayException
import com.sonora.music.transcode.AacAdtsDecryptor
import com.sonora.music.transcode.EncryptedPart
import com.sonora.music.transcode.LosslessOutputFormat
import com.sonora.music.transcode.LosslessTranscoder
import com.sonora.music.transcode.TranscodeCapabilities
import com.sonora.music.transcode.WidevineDecryptionSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.nio.ByteBuffer
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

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
    /** Catalog Adam ID that matches the selected HLS asset (may differ from the track's ID). */
    val licenseAdamId: String = "",
    val licenseIsLibrary: Boolean = false,
)

data class ProgressiveAsset(
    val url: String,
    val fileExtension: String,
    val quality: AudioQualityInfo = AudioQualityInfo(),
)

data class OfflinePrepared(
    val mainFile: File,
    val introFile: File?,
    val mainPssh: String,
    val introPssh: String?,
    val bytes: Long,
    val quality: AudioQualityInfo = AudioQualityInfo(),
    val fallbackNote: String? = null,
    /** Unpatched init segment (its tenc boxes still carry Apple's zero KIDs). */
    val rawInitFile: File? = null,
    /** Catalog Adam ID that matches the selected HLS asset (may differ from the track's ID). */
    val licenseAdamId: String = "",
    val licenseIsLibrary: Boolean = false,
)

/** A lossless file produced on-device by transcoding Apple's Widevine ALAC stream. */
data class TranscodedAudio(
    val file: File,
    val quality: AudioQualityInfo,
    val fallbackNote: String? = null,
)

open class FullPlaybackUnavailable(message: String) : Exception(message)

/** Apple only publishes FairPlay-keyed streams for this song, so Widevine needs a fallback. */
class FairPlayOnlyHlsAsset(
    message: String = "FairPlay-only track — sign in to Native FairPlay in Settings",
) : FullPlaybackUnavailable(message)

/** Thrown when Apple's Web API refuses to issue a Widevine license for ALAC lossless audio. */
class LosslessLicenseUnavailable(message: String, cause: Throwable? = null) : IOException(message, cause)

/** No catalog edition of the track exists in the signed-in account's native FairPlay storefront. */
class NativeCatalogUnavailable : Exception("Track is unavailable in the account storefront")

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
    private val authManager: AppleAuthManager,
    private val nativeFairPlay: NativeFairPlay,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    /** True when the bundled native FairPlay helper has a signed-in Apple ID. */
    val nativeFairPlaySignedIn: Boolean get() = nativeFairPlay.isSignedIn

    suspend fun refreshNativeFairPlaySignedIn(): Boolean {
        runCatching { nativeFairPlay.refresh() }
        return nativeFairPlay.isSignedIn
    }
    @Volatile
    private var rejectedAlacSessionHash: Int? = null
    private val nativeOnlineLocks = ConcurrentHashMap<String, Mutex>()
    private val nativePreferredAdamIds = ConcurrentHashMap<String, String>()
    private data class VariantResult(
        val playlistUrl: String,
        val playlistBody: String,
        val pssh: String,
        val quality: AudioQualityInfo,
        val adamId: String,
        val isLibrary: Boolean,
        val fallbackNote: String? = null,
    )

    private data class AssetCandidate(
        val url: String,
        val adamId: String,
        val isLibrary: Boolean,
    )

    private class ResolveState {
        var sawFairPlayOnly = false
    }

    private data class SegmentTask(
        val url: String,
        val range: Pair<Long, Long>?,
        val name: String,
    )

    private data class CachedWebPlayback(
        val fetchedAt: Long,
        val media: ApplePlaybackMedia,
    )

    private val webPlaybackCache = ConcurrentHashMap<String, CachedWebPlayback>()
    private val licenseCatalogIdCache = ConcurrentHashMap<String, String>()

    // Long progressive downloads must not inherit the API client's 45-second callTimeout.
    private val progressiveHttp: OkHttpClient by lazy {
        http.newBuilder()
            .callTimeout(10, TimeUnit.MINUTES)
            .readTimeout(20, TimeUnit.SECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun loadWebPlayback(catalogId: String, isLibrary: Boolean): ApplePlaybackMedia {
        val key = "$catalogId|$isLibrary"
        val now = System.currentTimeMillis()
        val cached = webPlaybackCache[key]
        if (cached != null && now - cached.fetchedAt < 5 * 60 * 1000L) return cached.media
        val media = api.webPlaybackMedia(catalogId, isLibrary)
        if (media.widevineHlsUrls.isNotEmpty() || media.progressiveUrl != null) {
            if (webPlaybackCache.size > 24) webPlaybackCache.clear()
            webPlaybackCache[key] = CachedWebPlayback(now, media)
        }
        return media
    }

    /**
     * Uploaded library files (personal iCloud Music Library uploads) are not served as HLS by
     * Apple's webPlayback endpoint; they come back as a plain progressive MP3/M4A asset.
     */
    suspend fun progressiveAsset(track: Track): ProgressiveAsset? = withContext(Dispatchers.IO) {
        val catalogId = track.streamableId ?: return@withContext null
        if (track.playableCatalogId != null || sessionStore.current == null) return@withContext null
        val media = runCatching {
            loadWebPlayback(catalogId, track.isLibrary || catalogId.startsWith("i."))
        }.getOrNull() ?: return@withContext null
        val url = media.progressiveUrl?.takeIf { it.isNotBlank() } ?: return@withContext null
        val ext = media.progressiveFileExtension.lowercase()
            .takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "audio"
        val codec = when (ext) {
            "mp3" -> "MP3"
            "m4a", "aac" -> "AAC"
            "flac" -> "FLAC"
            "wav" -> "WAV"
            "alac" -> "ALAC"
            "aiff" -> "AIFF"
            "audio" -> ""
            else -> ext.uppercase()
        }
        val lossless = codec == "FLAC" || codec == "WAV" || codec == "ALAC" || codec == "AIFF"
        val quality = AudioQualityInfo(
            codec = codec,
            bitrateKbps = media.progressiveBitrateKbps,
            sampleRateHz = media.progressiveSampleRateHz,
            channels = 2,
            isLossless = lossless,
            isHiRes = lossless && media.progressiveSampleRateHz > 48_000,
        )
        ProgressiveAsset(
            url = url,
            fileExtension = ext,
            quality = quality.takeIf { it.hasAnyInfo } ?: AudioQualityInfo(),
        )
    }

    private fun probeProgressiveSize(url: String): Long? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", AppleAuthManager.DESKTOP_UA)
            .header("Range", "bytes=0-0")
            .build()
        return try {
            progressiveHttp.newCall(request).execute().use { response ->
                if (response.code != 206) return null
                val range = response.header("Content-Range").orEmpty()
                Regex("/(\\d+)\\s*$").find(range)?.groupValues?.getOrNull(1)?.toLongOrNull()
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun downloadProgressiveParallel(
        url: String,
        temp: File,
        total: Long,
        onProgress: (Float, Long) -> Unit,
    ) = coroutineScope {
        val chunkSize = 512L * 1024
        val chunkCount = ((total + chunkSize - 1) / chunkSize).toInt()
        val workers = minOf(8, chunkCount)
        val nextChunk = AtomicInteger(0)
        RandomAccessFile(temp, "rw").use { it.setLength(total) }
        val downloaded = AtomicLong(0L)
        (0 until workers).map {
            async(Dispatchers.IO) {
                while (true) {
                    val index = nextChunk.getAndIncrement()
                    if (index >= chunkCount) break
                    val start = index.toLong() * chunkSize
                    val end = minOf(total - 1, start + chunkSize - 1)
                    var cursor = start
                    var attempt = 0
                    while (cursor <= end) {
                        try {
                            val request = Request.Builder()
                                .url(url)
                                .header("User-Agent", AppleAuthManager.DESKTOP_UA)
                                .header("Range", "bytes=$cursor-$end")
                                .build()
                            progressiveHttp.newCall(request).execute().use { response ->
                                if (response.code != 206) {
                                    throw IOException("Range download failed (HTTP ${response.code})")
                                }
                                val range = response.header("Content-Range").orEmpty()
                                val rangeStart = Regex("bytes\\s+(\\d+)-")
                                    .find(range)?.groupValues?.getOrNull(1)?.toLongOrNull()
                                if (rangeStart != null && rangeStart != cursor) {
                                    throw IOException("Range download started at $rangeStart instead of $cursor")
                                }
                                val body = response.body ?: throw IOException("Range download returned no content")
                                body.byteStream().use { input ->
                                    RandomAccessFile(temp, "rw").use { output ->
                                        output.seek(cursor)
                                        val buffer = ByteArray(64 * 1024)
                                        val deadline = System.nanoTime() + 20_000_000_000L
                                        while (cursor <= end) {
                                            if (System.nanoTime() > deadline) {
                                                throw IOException("Range download stalled")
                                            }
                                            val remaining = end - cursor + 1
                                            val read = input.read(
                                                buffer,
                                                0,
                                                minOf(buffer.size.toLong(), remaining).toInt(),
                                            )
                                            if (read < 0) break
                                            output.write(buffer, 0, read)
                                            cursor += read
                                            val done = downloaded.addAndGet(read.toLong())
                                            onProgress((done.toFloat() / total).coerceIn(0f, 1f), done)
                                        }
                                    }
                                }
                            }
                            if (cursor <= end) throw IOException("Range download ended early")
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (error: Throwable) {
                            attempt++
                            if (attempt >= 5) {
                                throw error as? IOException
                                    ?: IOException(error.message ?: "Range download failed", error)
                            }
                            // Bytes already written stay on disk; resume the remainder on a fresh connection.
                            delay(300L * attempt)
                        }
                    }
                }
            }
        }.awaitAll()
    }

    private fun downloadProgressiveSequential(
        url: String,
        temp: File,
        onProgress: (Float, Long) -> Unit,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", AppleAuthManager.DESKTOP_UA)
            .build()
        progressiveHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Audio download failed (HTTP ${response.code})")
            val body = response.body ?: throw IOException("Audio download returned no content")
            val total = body.contentLength()
            var downloaded = 0L
            body.byteStream().use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val fraction = if (total > 0L) {
                            (downloaded.toFloat() / total).coerceIn(0f, 1f)
                        } else 0f
                        onProgress(fraction, downloaded)
                    }
                }
            }
        }
    }

    suspend fun downloadProgressive(
        asset: ProgressiveAsset,
        outDir: File,
        onProgress: (Float, Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        outDir.mkdirs()
        val ext = asset.fileExtension.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "audio"
        val target = File(outDir, "audio.$ext")
        val temp = File(outDir, "audio.$ext.part")
        try {
            val total = probeProgressiveSize(asset.url)
            if (total != null && total >= 512L * 1024) {
                try {
                    downloadProgressiveParallel(asset.url, temp, total, onProgress)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Throwable) {
                    temp.delete()
                    Log.w(TAG, "Parallel audio download failed; retrying sequentially", error)
                    downloadProgressiveSequential(asset.url, temp, onProgress)
                }
            } else {
                downloadProgressiveSequential(asset.url, temp, onProgress)
            }
            if (temp.length() <= 0L) throw IOException("Downloaded audio file is empty")
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            target
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
    }

    /**
     * Apple's license endpoint rejects library-only IDs (for example `i.7PJ03vNt0bK9lpL`) with
     * status -1003. Resolve the matching numeric catalog song ID once and use it for licensing.
     */
    suspend fun resolveLicenseAdamId(track: Track, currentAdamId: String, isLibrary: Boolean): String {
        if (isNumericAdamId(currentAdamId)) return currentAdamId
        licenseCatalogIdCache[track.stableKey]?.let { return it }
        // webPlayback echoes the numeric catalog songId the returned assets belong to, which
        // is the ID Apple's license endpoint expects even when we requested a library ID.
        val playbackId = runCatching {
            loadWebPlayback(currentAdamId, isLibrary || currentAdamId.startsWith("i.")).songId
        }.getOrNull()?.takeIf { isNumericAdamId(it) }
        if (playbackId != null) {
            licenseCatalogIdCache[track.stableKey] = playbackId
            Log.i(TAG, "Resolved webPlayback catalog license id $playbackId for ${track.stableKey} (was $currentAdamId)")
            return playbackId
        }
        val storefronts = buildList {
            add(track.storefront.lowercase())
            add(prefs.settings.value.preferredStorefront.lowercase())
            add(sessionStore.current?.storefront.orEmpty().lowercase())
            add("us")
        }.filter { it.matches(Regex("^[a-z]{2}$")) }.distinct()
        val found = findCatalogLicenseAdamId(track, storefronts) ?: return currentAdamId
        licenseCatalogIdCache[track.stableKey] = found
        Log.i(TAG, "Resolved search catalog license id $found for ${track.stableKey} (was $currentAdamId)")
        return found
    }

    private fun isNumericAdamId(value: String): Boolean =
        value.isNotBlank() && value.all { it.isDigit() }

    private suspend fun findCatalogLicenseAdamId(track: Track, storefronts: List<String>): String? {
        if (sessionStore.current == null) return null
        val term = "${track.title} ${track.artist}".trim()
        if (term.isBlank()) return null
        val targetTitle = normalizedSongTitle(track.title)
        val found = coroutineScope {
            storefronts.take(4).map { sf ->
                async(Dispatchers.IO) {
                    runCatching { api.search(sf, term, limit = 25) }
                        .getOrNull()?.songs?.data.orEmpty()
                }
            }.awaitAll().flatten()
        }
        val targetDuration = track.durationMs
        val targetAlbum = normalizedSongTitle(track.album)
        return found
            .filter { it.id.isNotBlank() && isNumericAdamId(it.id) }
            .filter { resource ->
                val attr = resource.attributes
                normalizedSongTitle(attr.name) == targetTitle &&
                    attr.artistName.isNotBlank() && (
                        attr.artistName.equals(track.artist, ignoreCase = true) ||
                            attr.artistName.contains(track.artist, ignoreCase = true) ||
                            track.artist.contains(attr.artistName, ignoreCase = true)
                        ) &&
                    (targetDuration <= 0L ||
                        kotlin.math.abs(attr.durationInMillis - targetDuration) <= 5000L)
            }
            .sortedWith(
                compareBy(
                    { resource ->
                        if (targetDuration > 0L) {
                            kotlin.math.abs(resource.attributes.durationInMillis - targetDuration)
                        } else 0L
                    },
                    { resource ->
                        if (targetAlbum.isNotBlank() &&
                            normalizedSongTitle(resource.attributes.albumName) == targetAlbum
                        ) 0 else 1
                    },
                ),
            )
            .firstOrNull()?.id
    }

    suspend fun prepareOnline(
        track: Track,
        qualityOverride: AudioQuality? = null,
    ): PreparedFullStream = withContext(Dispatchers.IO) {
        val requested = qualityOverride ?: prefs.settings.value.streamingQuality
        val resolveState = ResolveState()
        val variant = resolveVariant(track, requested, resolveState) ?: throw if (resolveState.sawFairPlayOnly) {
            FairPlayOnlyHlsAsset()
        } else {
            FullPlaybackUnavailable("No Widevine HLS asset")
        }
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
        val mainPssh = widevinePssh(split.main) ?: variant.pssh
        val introPssh = split.intro?.let { widevinePssh(it) }
        val mainFile = File(workDir, "main.m3u8").apply { writeText(normalizeLegacyKeys(split.main)) }
        val introFile = split.intro?.let { File(workDir, "intro.m3u8").apply { writeText(normalizeLegacyKeys(it)) } }
        PreparedFullStream(
            mainUri = Uri.fromFile(mainFile),
            introUri = introFile?.let { Uri.fromFile(it) },
            mainPssh = mainPssh,
            introPssh = introPssh,
            quality = variant.quality,
            fallbackNote = variant.fallbackNote,
            licenseAdamId = variant.adamId,
            licenseIsLibrary = variant.isLibrary,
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
        excludedGroups: Set<String> = emptySet(),
        onProgress: (Float, Long) -> Unit = { _, _ -> },
    ): OfflinePrepared = withContext(Dispatchers.IO) {
        val requested = qualityOverride ?: prefs.settings.value.downloadQuality
        val resolveState = ResolveState()
        val variant = resolveVariant(track, requested, resolveState) ?: throw if (resolveState.sawFairPlayOnly) {
            FairPlayOnlyHlsAsset()
        } else {
            FullPlaybackUnavailable("No Widevine HLS asset")
        }
        if (variant.quality.group in excludedGroups) throw FullPlaybackUnavailable("Audio quality already attempted")
        downloadVariant(variant, workDir, onProgress)
    }

    /**
     * Downloads and transcodes Apple's Widevine ALAC stream into app storage for offline playback.
     * The HLS downloads live in a cache work directory; only the final FLAC/WAV lands in [outDir].
     */
    suspend fun downloadAndTranscode(
        track: Track,
        outDir: File,
        quality: AudioQuality,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): TranscodedAudio = withContext(Dispatchers.IO) {
        var nativeError: Throwable? = null
        if (nativeFairPlay.isSignedIn && TranscodeCapabilities.current().preferredOutput != null) {
            try {
                return@withContext transcodeNative(
                    track = track,
                    quality = quality,
                    outDir = outDir,
                    outBaseName = "audio",
                    progressFrom = 0f,
                    progressTo = 1f,
                    onProgress = onProgress,
                    isCancelled = isCancelled,
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                nativeError = error
                Log.w(
                    TAG,
                    "Native FairPlay download failed; trying Widevine path: ${error.message ?: error.javaClass.simpleName}",
                )
            }
        }
        try {
            val currentSessionHash = sessionStore.current?.mediaUserToken?.hashCode()
            if (currentSessionHash != null && rejectedAlacSessionHash == currentSessionHash) {
                throw LosslessLicenseUnavailable("Apple Web API does not issue Widevine keys for ALAC")
            }
            val resolveState = ResolveState()
            val variant = resolveVariant(track, quality, resolveState)
                ?: throw if (resolveState.sawFairPlayOnly) {
                    FairPlayOnlyHlsAsset("FairPlay-only track — Native FairPlay could not provide lossless audio")
                } else {
                    FullPlaybackUnavailable("No Widevine HLS asset")
                }
            if (!variant.quality.isLossless) {
                throw IOException(variant.fallbackNote ?: "Apple did not return a Widevine lossless stream")
            }
            // Verify Apple will actually grant a Widevine license for this ALAC stream BEFORE
            // downloading 30-50 MB of ALAC segments, preventing wasted data and double downloads.
            preflightLosslessLicense(
                track = track,
                mainPssh = variant.pssh,
                sessionHash = currentSessionHash,
                licenseAdamId = variant.adamId,
                licenseIsLibrary = variant.isLibrary,
            )
            val workDir = File(
                context.cacheDir,
                "transcode_work/${track.stableKey.safeName()}_${System.currentTimeMillis()}",
            ).apply {
                deleteRecursively()
                mkdirs()
            }
            try {
                val prepared = downloadVariant(variant, workDir) { fraction, _ ->
                    onProgress(fraction * 0.35f, "Downloading ALAC segments")
                }
                outDir.mkdirs()
                transcodePrepared(
                    track = track,
                    prepared = prepared,
                    workDir = workDir,
                    outDir = outDir,
                    outBaseName = "audio",
                    progressFrom = 0.35f,
                    progressTo = 1f,
                    onProgress = onProgress,
                    isCancelled = isCancelled,
                )
            } finally {
                runCatching { workDir.deleteRecursively() }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            val nativeFailure = nativeError
            if (nativeFailure != null) throw nativeLosslessFailure(nativeFailure, error)
            throw error
        }
    }

    /** Returns a previously transcoded online copy for this track + quality tier, if cached. */
    suspend fun cachedTranscoded(track: Track, quality: AudioQuality): TranscodedAudio? = withContext(Dispatchers.IO) {
        val dir = transcodedCacheDir()
        val metaFile = File(dir, "${transcodeCacheKey(track, quality)}.json")
        if (!metaFile.exists()) return@withContext null
        val meta = runCatching { json.decodeFromString<TranscodeCacheMeta>(metaFile.readText()) }.getOrNull()
            ?: return@withContext null
        val audio = File(dir, meta.file)
        if (!audio.exists() || audio.length() <= 0L) return@withContext null
        val now = System.currentTimeMillis()
        audio.setLastModified(now)
        metaFile.setLastModified(now)
        TranscodedAudio(audio, meta.quality, meta.fallbackNote)
    }

    /**
     * Resolves, downloads and transcodes the requested lossless variant on demand for streaming.
     * Returns null when Apple's master playlist has no Widevine ALAC variant for [quality] so the
     * caller can fall back to the normal AAC stream.
     */
    suspend fun transcodeOnline(
        track: Track,
        quality: AudioQuality,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
        onPlayableReady: ((TranscodedAudio) -> Unit)? = null,
    ): TranscodedAudio? = withContext(Dispatchers.IO) {
        var nativeError: Throwable? = null
        var nativeReady = false
        if (nativeFairPlay.isSignedIn && TranscodeCapabilities.current().preferredOutput != null) {
            try {
                return@withContext transcodeNativeOnline(
                    track = track,
                    quality = quality,
                    onProgress = onProgress,
                    isCancelled = isCancelled,
                    onPlayableReady = onPlayableReady?.let { callback ->
                        { audio ->
                            nativeReady = true
                            callback(audio)
                        }
                    },
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: NativeCatalogUnavailable) {
                throw error
            } catch (error: Throwable) {
                if (nativeReady) throw nativeLosslessFailure(error)
                Log.w(
                    TAG,
                    "Native FairPlay streaming transcode failed; retrying via native download: ${error.message ?: error.javaClass.simpleName}",
                )
                try {
                    val cacheDir = transcodedCacheDir()
                    val key = transcodeCacheKey(track, quality)
                    clearTranscodeCacheKey(key)
                    val fallback = transcodeNative(
                        track = track,
                        quality = quality,
                        outDir = cacheDir,
                        outBaseName = key,
                        progressFrom = 0f,
                        progressTo = 1f,
                        onProgress = onProgress,
                        isCancelled = isCancelled,
                    )
                    val meta = TranscodeCacheMeta(fallback.file.name, fallback.quality, fallback.fallbackNote)
                    runCatching { File(cacheDir, "$key.json").writeText(json.encodeToString(meta)) }
                    pruneTranscodeCache(cacheDir)
                    return@withContext fallback
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (downloadError: NativeCatalogUnavailable) {
                    throw downloadError
                } catch (downloadError: Throwable) {
                    val streamReason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
                    val downloadReason = downloadError.message?.takeIf { it.isNotBlank() }
                        ?: downloadError.javaClass.simpleName
                    nativeError = IOException(
                        "stream failed ($streamReason); download failed ($downloadReason)",
                        downloadError,
                    )
                }
            }
        }
        try {
            val currentSessionHash = sessionStore.current?.mediaUserToken?.hashCode()
            if (currentSessionHash != null && rejectedAlacSessionHash == currentSessionHash) {
                throw LosslessLicenseUnavailable("Apple Web API does not issue Widevine keys for ALAC")
            }
            val variant = resolveVariant(track, quality) ?: run {
                val nativeFailure = nativeError
                if (nativeFailure != null) throw nativeLosslessFailure(nativeFailure)
                return@withContext null
            }
            if (!variant.quality.isLossless) {
                val nativeFailure = nativeError
                if (nativeFailure != null) throw nativeLosslessFailure(nativeFailure)
                return@withContext null
            }
            preflightLosslessLicense(
                track = track,
                mainPssh = variant.pssh,
                sessionHash = currentSessionHash,
                licenseAdamId = variant.adamId,
                licenseIsLibrary = variant.isLibrary,
            )
            val cacheDir = transcodedCacheDir()
            val key = transcodeCacheKey(track, quality)
            val workDir = File(
                context.cacheDir,
                "transcode_work/${key}_${System.currentTimeMillis()}",
            ).apply {
                deleteRecursively()
                mkdirs()
            }
            try {
                val prepared = downloadVariant(variant, workDir) { fraction, _ ->
                    onProgress(fraction * 0.30f, "Downloading lossless…")
                }
                if (!prepared.quality.isLossless) {
                    val nativeFailure = nativeError
                    if (nativeFailure != null) throw nativeLosslessFailure(nativeFailure)
                    return@withContext null
                }
                val staging = File(workDir, "out").apply { mkdirs() }
                val result = transcodePrepared(
                    track = track,
                    prepared = prepared,
                    workDir = workDir,
                    outDir = staging,
                    outBaseName = "audio",
                    progressFrom = 0.30f,
                    progressTo = 1f,
                    onProgress = onProgress,
                    isCancelled = isCancelled,
                )
                clearTranscodeCacheKey(key)
                val finalFile = File(cacheDir, "$key.${result.file.extension}")
                if (!result.file.renameTo(finalFile)) {
                    result.file.copyTo(finalFile, overwrite = true)
                }
                val meta = TranscodeCacheMeta(finalFile.name, result.quality, result.fallbackNote)
                runCatching { File(cacheDir, "$key.json").writeText(json.encodeToString(meta)) }
                pruneTranscodeCache(cacheDir)
                TranscodedAudio(finalFile, result.quality, result.fallbackNote)
            } finally {
                runCatching { workDir.deleteRecursively() }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            val nativeFailure = nativeError
            if (nativeFailure != null) throw nativeLosslessFailure(nativeFailure, error)
            throw error
        }
    }

    private suspend fun transcodeNativeOnline(
        track: Track,
        quality: AudioQuality,
        onProgress: (Float, String) -> Unit,
        isCancelled: () -> Boolean,
        onPlayableReady: ((TranscodedAudio) -> Unit)? = null,
    ): TranscodedAudio {
        // Serialize concurrent streams for the same cache file so a cancelled stream finishes its
        // cleanup/deletion before a retry starts writing the same output path.
        val lock = nativeOnlineLocks.computeIfAbsent(transcodeCacheKey(track, quality)) { Mutex() }
        return lock.withLock {
            withNativeCatalogFallback(track) { adamId ->
                transcodeNativeOnlineLocked(
                    track = track,
                    adamId = adamId,
                    quality = quality,
                    onProgress = onProgress,
                    isCancelled = isCancelled,
                    onPlayableReady = onPlayableReady,
                )
            }
        }
    }

    private suspend fun transcodeNativeOnlineLocked(
        track: Track,
        adamId: String,
        quality: AudioQuality,
        onProgress: (Float, String) -> Unit,
        isCancelled: () -> Boolean,
        onPlayableReady: ((TranscodedAudio) -> Unit)? = null,
    ): TranscodedAudio = withContext(Dispatchers.IO) {
        val caps = TranscodeCapabilities.current()
        val preferred = caps.preferredOutput
            ?: throw LosslessLicenseUnavailable("No lossless output format is supported on this device")
        val cacheDir = transcodedCacheDir()
        val key = transcodeCacheKey(track, quality)
        clearTranscodeCacheKey(key)
        val transcoder = LosslessTranscoder(sessionStore, authManager, http)
        var progressiveFile: File? = null
        var registered = false
        var sourceQuality: AudioQualityInfo? = null
        var finalResult: com.sonora.music.transcode.TranscodedAudioResult? = null
        try {
            onProgress(0f, "Streaming native ALAC")
            nativeFairPlay.streamAlac(
                adamId = adamId,
                quality = quality,
                onMetadata = { meta ->
                    val lossless = meta.codec.contains("alac", ignoreCase = true) ||
                        meta.actualQuality.equals("lossless", ignoreCase = true) ||
                        meta.actualQuality.equals("hires", ignoreCase = true)
                    if (!lossless) {
                        throw NativeFairPlayException(
                            "Apple did not deliver ALAC for this track (${meta.codec.ifBlank { meta.actualQuality.ifBlank { "unknown" } }})",
                        )
                    }
                    sourceQuality = AudioQualityInfo(
                        codec = "ALAC",
                        bitrateKbps = meta.bitrateKbps,
                        sampleRateHz = meta.sampleRateHz,
                        bitDepth = meta.bitDepth,
                        channels = 2,
                        isLossless = true,
                        isHiRes = meta.isHiRes,
                        group = "native-fairplay",
                    )
                },
                onProgress = { fraction ->
                    if (!isCancelled()) {
                        onProgress(fraction.coerceIn(0f, 1f) * 0.35f, "Downloading native ALAC")
                    }
                },
                consume = { input ->
                    val sq = sourceQuality ?: throw NativeFairPlayException("Missing native ALAC stream metadata")
                    finalResult = transcoder.transcodeStreamingPlain(
                        sourceQuality = sq,
                        input = input,
                        outDir = cacheDir,
                        outBaseName = key,
                        preferredOutput = preferred,
                        expectedDurationMs = track.durationMs,
                        onProgress = { fraction, stage ->
                            if (!isCancelled()) {
                                onProgress(0.35f + 0.65f * fraction.coerceIn(0f, 1f), stage)
                            }
                        },
                        onPlayableReady = { partial ->
                            if (onPlayableReady != null) {
                                ProgressiveFileRegistry.register(partial.file)
                                registered = true
                                progressiveFile = partial.file
                                onPlayableReady(TranscodedAudio(partial.file, partial.quality, null))
                            }
                        },
                        isCancelled = isCancelled,
                    )
                },
            )
            val result = finalResult ?: throw IOException("Native FairPlay stream produced no audio")
            if (isCancelled()) throw CancellationException("Cancelled")
            if (registered) ProgressiveFileRegistry.markComplete(result.file)
            val meta = TranscodeCacheMeta(result.file.name, result.quality, null)
            runCatching { File(cacheDir, "$key.json").writeText(json.encodeToString(meta)) }
            pruneTranscodeCache(cacheDir)
            return@withContext TranscodedAudio(result.file, result.quality, null)
        } catch (error: Throwable) {
            val file = progressiveFile
            if (file != null) {
                if (registered) ProgressiveFileRegistry.markFailed(file, error.message)
                else runCatching { file.delete() }
            }
            throw error
        }
    }

    /**
     * Downloads a decrypted ALAC stream through the native FairPlay helper and converts it to
     * FLAC/WAV with the existing on-device transcoder.
     */
    private suspend fun transcodeNative(
        track: Track,
        quality: AudioQuality,
        outDir: File,
        outBaseName: String,
        progressFrom: Float,
        progressTo: Float,
        onProgress: (Float, String) -> Unit,
        isCancelled: () -> Boolean,
    ): TranscodedAudio = withContext(Dispatchers.IO) {
        withNativeCatalogFallback(track) { adamId ->
            transcodeNativeForId(
                track = track,
                adamId = adamId,
                quality = quality,
                outDir = outDir,
                outBaseName = outBaseName,
                progressFrom = progressFrom,
                progressTo = progressTo,
                onProgress = onProgress,
                isCancelled = isCancelled,
            )
        }
    }

    private suspend fun transcodeNativeForId(
        track: Track,
        adamId: String,
        quality: AudioQuality,
        outDir: File,
        outBaseName: String,
        progressFrom: Float,
        progressTo: Float,
        onProgress: (Float, String) -> Unit,
        isCancelled: () -> Boolean,
    ): TranscodedAudio = withContext(Dispatchers.IO) {
        val workDir = File(
            context.cacheDir,
            "transcode_work/native_${track.stableKey.safeName()}_${System.currentTimeMillis()}",
        ).apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            if (isCancelled()) throw CancellationException("Cancelled")
            onProgress(progressFrom, "Downloading native ALAC")
            val nativeFile = File(workDir, "native_alac.m4a")
            val native = nativeFairPlay.downloadAlac(adamId, quality, nativeFile) { fraction ->
                if (isCancelled()) throw CancellationException("Cancelled")
                val clamped = fraction.coerceIn(0f, 1f)
                onProgress(
                    progressFrom + (progressTo - progressFrom) * (clamped * 0.40f),
                    "Downloading native ALAC",
                )
            }
            if (isCancelled()) throw CancellationException("Cancelled")
            val sourceQuality = AudioQualityInfo(
                codec = "ALAC",
                bitrateKbps = native.bitrateKbps,
                sampleRateHz = native.sampleRateHz,
                bitDepth = native.bitDepth,
                channels = 2,
                isLossless = true,
                isHiRes = native.isHiRes,
                group = "native-fairplay",
            )
            val caps = TranscodeCapabilities.current()
            val transcoder = LosslessTranscoder(sessionStore, authManager, http)
            val result = transcoder.transcodePlain(
                sourceQuality = sourceQuality,
                parts = listOf(nativeFile),
                outDir = outDir,
                outBaseName = outBaseName,
                preferredOutput = caps.preferredOutput,
                onProgress = { fraction, stage ->
                    val mapped = progressFrom + (progressTo - progressFrom) *
                        (0.40f + 0.60f * fraction.coerceIn(0f, 1f))
                    onProgress(mapped, stage)
                },
                isCancelled = isCancelled,
            )
            TranscodedAudio(result.file, result.quality, fallbackNote = null)
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /**
     * Runs a Native FairPlay operation for the track's catalog ID. Some older library entries keep
     * a catalog ID that Apple's native FairPlay prepare endpoint no longer recognizes (HTTP 404 or
     * region unavailable) while a re-released edition of the same recording works. On failure,
     * search for that edition and retry before reporting the native error.
     */
    private suspend fun <T> withNativeCatalogFallback(track: Track, block: suspend (String) -> T): T {
        val accountStorefront = sessionStore.current?.storefront
            ?.lowercase()
            ?.takeIf { it.matches(Regex("^[a-z]{2}$")) }
        val primary = track.playableCatalogId
        val cached = nativePreferredAdamIds[track.stableKey]
        var lastError: Throwable? = null
        val tried = mutableListOf<String>()
        if (cached != null && cached != primary) {
            try {
                return block(cached)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                nativePreferredAdamIds.remove(track.stableKey, cached)
                lastError = error
                tried += cached
            }
        }
        // Native FairPlay resolves through the signed-in account's storefront, so only catalog
        // IDs from that storefront can be played by the helper.
        val primaryAvailable = when {
            primary == null || accountStorefront == null -> false
            track.storefront.equals(accountStorefront, ignoreCase = true) -> true
            else -> catalogSongAvailable(accountStorefront, primary)
        }
        if (primary != null && primaryAvailable && primary !in tried) {
            try {
                return block(primary)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                lastError = error
                tried += primary
            }
        }
        val alternates = if (lastError == null && primaryAvailable) {
            emptyList()
        } else {
            runCatching { findNativeAlternateCatalogIds(track, primary.orEmpty()) }
                .getOrDefault(emptyList())
                .filter { it !in tried }
        }
        for (id in alternates.take(4)) {
            try {
                val result = block(id)
                nativePreferredAdamIds[track.stableKey] = id
                Log.i(TAG, "Using alternate catalog edition $id for native FairPlay (${track.stableKey})")
                return result
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                Log.w(
                    TAG,
                    "Native FairPlay failed for alternate catalog edition $id: " +
                        (error.message ?: error.javaClass.simpleName),
                )
                lastError = error
            }
        }
        val failure = lastError
        if (failure == null) {
            Log.i(TAG, "Skipping native FairPlay; no catalog edition in ${accountStorefront ?: "account"} for ${track.stableKey}")
            throw NativeCatalogUnavailable()
        }
        throw failure
    }

    private suspend fun catalogSongAvailable(storefront: String, id: String): Boolean = try {
        api.catalogSong(storefront, id) != null
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: AppleApiException) {
        error.statusCode != 404
    } catch (_: Throwable) {
        true
    }

    private suspend fun findNativeAlternateCatalogIds(track: Track, primaryId: String): List<String> =
        withContext(Dispatchers.IO) {
            val storefront = sessionStore.current?.storefront
                ?.lowercase()
                ?.takeIf { it.matches(Regex("^[a-z]{2}$")) }
                ?: return@withContext emptyList()
            val direct = if (primaryId.isBlank()) {
                emptyList()
            } else {
                listOfNotNull(runCatching { api.catalogSong(storefront, primaryId) }.getOrNull())
            }
            val isrc = direct.firstOrNull { !it.attributes.isrc.isNullOrBlank() }?.attributes?.isrc
            var found: List<AppleResource> = if (isrc != null) {
                runCatching { api.catalogSongsByIsrc(storefront, isrc) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            if (found.isEmpty()) {
                val searched = runCatching {
                    api.search(storefront, "${track.title} ${track.artist}".trim(), limit = 25)
                }.getOrNull()?.songs?.data.orEmpty()
                found = searched.filter { resource ->
                    val attr = resource.attributes
                    val isrcMatch = isrc != null && attr.isrc.equals(isrc, ignoreCase = true)
                    val titleMatch = normalizedSongTitle(attr.name) == normalizedSongTitle(track.title) &&
                        (attr.artistName.equals(track.artist, ignoreCase = true) ||
                            attr.artistName.contains(track.artist, ignoreCase = true) ||
                            track.artist.contains(attr.artistName, ignoreCase = true)) &&
                        (track.durationMs <= 0L ||
                            kotlin.math.abs(attr.durationInMillis - track.durationMs) <= 5000L)
                    isrcMatch || titleMatch
                }
            }
            found.map { it.id }
                .filter { it.isNotBlank() && it != primaryId }
                .distinct()
        }

    private fun nativeLosslessFailure(nativeError: Throwable, cause: Throwable? = null): LosslessLicenseUnavailable {
        val reason = nativeError.message?.takeIf { it.isNotBlank() } ?: nativeError.javaClass.simpleName
        return LosslessLicenseUnavailable("Native FairPlay failed ($reason)", cause ?: nativeError)
    }

    @OptIn(UnstableApi::class)
    private fun preflightLosslessLicense(
        track: Track,
        mainPssh: String,
        sessionHash: Int?,
        licenseAdamId: String = "",
        licenseIsLibrary: Boolean = track.isLibrary,
    ) {
        val adamId = licenseAdamId.ifBlank { track.streamableId }
            ?: throw IOException("Not a streamable track")
        try {
            WidevineDecryptionSession.open(
                adamId = adamId,
                pssh = mainPssh,
                isLibrary = licenseIsLibrary,
                sessionStore = sessionStore,
                authManager = authManager,
                http = http,
            ).use { }
        } catch (error: Throwable) {
            val fullMsg = generateSequence(error) { it.cause }
                .mapNotNull { it.message }
                .joinToString(" ")
            if (fullMsg.contains("-1002")) {
                if (sessionHash != null) rejectedAlacSessionHash = sessionHash
                throw LosslessLicenseUnavailable(
                    "Apple Web API does not issue Widevine keys for ALAC (-1002)",
                    error,
                )
            }
            throw error
        }
    }

    private suspend fun transcodePrepared(
        track: Track,
        prepared: OfflinePrepared,
        workDir: File,
        outDir: File,
        outBaseName: String,
        progressFrom: Float,
        progressTo: Float,
        onProgress: (Float, String) -> Unit,
        isCancelled: () -> Boolean,
    ): TranscodedAudio = withContext(Dispatchers.IO) {
        val adamId = prepared.licenseAdamId.ifBlank { track.streamableId }
            ?: throw IOException("Not a streamable track")
        val parts = buildEncryptedParts(prepared, workDir)
        val transcoder = LosslessTranscoder(sessionStore, authManager, http)
        val result = transcoder.transcode(
            adamId = adamId,
            isLibrary = prepared.licenseIsLibrary,
            sourceQuality = prepared.quality,
            parts = parts,
            outDir = outDir,
            outBaseName = outBaseName,
            preferredOutput = TranscodeCapabilities.current().preferredOutput,
            onProgress = { fraction, stage ->
                val mapped = progressFrom + (progressTo - progressFrom) * fraction.coerceIn(0f, 1f)
                onProgress(mapped, stage)
            },
            isCancelled = isCancelled,
        )
        parts.forEach { runCatching { it.file.delete() } }
        TranscodedAudio(result.file, result.quality, prepared.fallbackNote)
    }

    /** Decrypts a Widevine AAC HLS download with a streaming license into a plain ADTS file. */
    suspend fun decryptOfflineAac(
        track: Track,
        prepared: OfflinePrepared,
        workDir: File,
        outDir: File,
        outBaseName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): TranscodedAudio = withContext(Dispatchers.IO) {
        val adamId = prepared.licenseAdamId.ifBlank { track.streamableId }
            ?: throw IOException("Not a streamable track")
        val parts = buildEncryptedParts(prepared, workDir)
        val decryptor = AacAdtsDecryptor(sessionStore, authManager, http)
        val result = decryptor.decrypt(
            adamId = adamId,
            isLibrary = prepared.licenseIsLibrary,
            parts = parts,
            outDir = outDir,
            outBaseName = outBaseName,
            onProgress = onProgress,
            isCancelled = isCancelled,
        )
        parts.forEach { runCatching { it.file.delete() } }
        TranscodedAudio(result.file, prepared.quality, prepared.fallbackNote)
    }

    private fun buildEncryptedParts(prepared: OfflinePrepared, workDir: File): List<EncryptedPart> {
        val rawInit = prepared.rawInitFile?.takeIf { it.exists() }?.readBytes()
            ?: throw IOException("Downloaded HLS init segment is missing")
        val mainKid = widevineKeyId(prepared.mainPssh)
            ?: throw IOException("Widevine PSSH has no key ID")
        val introKid = prepared.introPssh?.let { widevineKeyId(it) }
        val parts = mutableListOf<EncryptedPart>()

        fun addPart(playlistFile: File?, pssh: String?, kid: ByteArray?, name: String) {
            if (playlistFile == null || pssh == null || kid == null) return
            val segments = runCatching { playlistFile.readLines() }.getOrNull().orEmpty()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
            if (segments.isEmpty()) return
            val out = File(workDir, name)
            FileOutputStream(out).use { fos ->
                // Every tenc box in this per-part init gets the key ID this part's license uses.
                fos.write(patchInitSegmentKids(rawInit, listOf(kid)))
                for (segment in segments) {
                    val segFile = File(workDir, segment)
                    if (!segFile.exists()) throw IOException("Missing downloaded segment $segment")
                    segFile.inputStream().use { it.copyTo(fos, 256 * 1024) }
                }
            }
            parts += EncryptedPart(out, pssh)
        }

        addPart(prepared.introFile, prepared.introPssh, introKid, "part_intro.mp4")
        addPart(prepared.mainFile, prepared.mainPssh, mainKid, "part_main.mp4")
        if (parts.isEmpty()) throw IOException("No HLS media segments were downloaded")
        return parts
    }

    private fun transcodedCacheDir(): File = File(context.cacheDir, "transcoded").apply { mkdirs() }

    private fun transcodeCacheKey(track: Track, quality: AudioQuality): String =
        "${track.stableKey.safeName()}_${quality.name.lowercase()}"

    private fun clearTranscodeCacheKey(key: String) {
        val dir = transcodedCacheDir()
        dir.listFiles()?.filter { it.name.startsWith("$key.") }?.forEach { runCatching { it.delete() } }
    }

    private fun pruneTranscodeCache(dir: File) {
        runCatching {
            val now = System.currentTimeMillis()
            val maxAge = 7L * 24 * 60 * 60 * 1000
            dir.listFiles()?.filter { it.isFile && now - it.lastModified() > maxAge }?.forEach { it.delete() }
            val audio = dir.listFiles()?.filter { it.isFile && (it.extension == "flac" || it.extension == "wav") }
                ?: return
            val maxBytes = 600L * 1024 * 1024
            var total = audio.sumOf { it.length() }
            if (total > maxBytes) {
                for (file in audio.sortedBy { it.lastModified() }) {
                    if (total <= maxBytes * 3 / 4) break
                    val size = file.length()
                    val meta = File(dir, file.nameWithoutExtension + ".json")
                    val stale = runCatching {
                        val parsed = json.decodeFromString<TranscodeCacheMeta>(meta.readText())
                        parsed.file == file.name
                    }.getOrDefault(false)
                    if (file.delete()) total -= size
                    if (stale || !file.exists()) meta.delete()
                }
            }
        }
    }

    @Serializable
    private data class TranscodeCacheMeta(
        val file: String,
        val quality: AudioQualityInfo,
        val fallbackNote: String? = null,
    )

    private suspend fun downloadVariant(
        variant: VariantResult,
        workDir: File,
        onProgress: (Float, Long) -> Unit,
    ): OfflinePrepared {
        workDir.deleteRecursively()
        workDir.mkdirs()

        val rewritten = rewritePlaylist(variant.playlistBody, variant.playlistUrl)
        val kids = widevineKeyUris(rewritten).mapNotNull { widevineKeyId(it) }
        val initFile = downloadInitSegment(rewritten, kids, File(workDir, "init.mp4"))
        val split = splitAtSecondKeyBlock(rewritten)
        val totalSegments = countSegments(split.intro ?: "") + countSegments(split.main) + 1
        val doneSegments = AtomicInteger(0)
        val totalBytes = AtomicLong(initFile?.length() ?: 0L)
        val progressLock = Any()
        onProgress(0f, totalBytes.get())

        val segmentPermits = Semaphore(4)

        suspend fun localize(content: String, fileName: String, prefix: String): File {
            val lines = content.split("\r\n", "\n")
            val out = StringBuilder()
            var segmentIndex = 0
            var pendingRange: Pair<Long, Long?>? = null
            val nextOffsetByUrl = mutableMapOf<String, Long>()
            val tasks = mutableListOf<SegmentTask>()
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
                        pendingRange = null
                        val name = "${prefix}_%04d.m4s".format(segmentIndex++)
                        tasks += SegmentTask(url, resolvedRange, name)
                        out.append(name).append('\n')
                    }
                }
            }
            // Fetch several segments concurrently; Apple's CDN supports parallel range/segment requests.
            // Progress is still reported in a serialized callback so the UI never sees out-of-order jumps.
            coroutineScope {
                tasks.map { task ->
                    async(Dispatchers.IO) {
                        val bytes = segmentPermits.withPermit { fetchBytes(task.url, task.range) }
                        File(workDir, task.name).writeBytes(bytes)
                        synchronized(progressLock) {
                            val updatedBytes = totalBytes.addAndGet(bytes.size.toLong())
                            val updatedDone = doneSegments.incrementAndGet()
                            onProgress(
                                updatedDone.toFloat() / totalSegments.coerceAtLeast(1),
                                updatedBytes,
                            )
                        }
                    }
                }.awaitAll()
            }
            val file = File(workDir, fileName)
            file.writeText(out.toString())
            return file
        }

        // Intro and main are separate playlists, so their segment files must never share names.
        val mainFile = localize(normalizeLegacyKeys(split.main), "main.m3u8", "main")
        val introFile = split.intro?.let { localize(normalizeLegacyKeys(it), "intro.m3u8", "intro") }
        val mainPssh = widevinePssh(split.main) ?: variant.pssh
        val introPssh = split.intro?.let { widevinePssh(it) }

        return OfflinePrepared(
            mainFile = mainFile,
            introFile = introFile,
            mainPssh = mainPssh,
            introPssh = introPssh,
            bytes = totalBytes.get(),
            quality = variant.quality,
            fallbackNote = variant.fallbackNote,
            rawInitFile = File(workDir, "init_raw.mp4").takeIf { it.exists() },
            licenseAdamId = variant.adamId,
            licenseIsLibrary = variant.isLibrary,
        )
    }

    private suspend fun resolveVariant(
        track: Track,
        quality: AudioQuality,
        state: ResolveState = ResolveState(),
    ): VariantResult? {
        val catalogId = track.streamableId ?: return null
        val libraryOnly = track.playableCatalogId == null
        val storefronts = buildList {
            add(track.storefront.lowercase())
            add(prefs.settings.value.preferredStorefront.lowercase())
            add(sessionStore.current?.storefront.orEmpty().lowercase())
            add("us")
        }.filter { it.matches(Regex("^[a-z]{2}$")) }.distinct()
        var lookupStorefront = storefronts.firstOrNull() ?: "us"
        var refetchedResource: AppleResource? = null
        var remoteSourcesLoaded = sessionStore.current == null
        var candidates = buildList {
            track.enhancedHls?.takeIf { it.isNotBlank() }?.let {
                add(AssetCandidate(it, catalogId, track.isLibrary))
            }
        }
        // Fetch play/assets and the catalog song only when the inline asset is missing or
        // unusable. Most tracks already carry a working enhancedHls URL, so this avoids two
        // network round-trips before every download or stream starts.
        suspend fun loadRemoteCandidateSources() {
            if (remoteSourcesLoaded) return
            remoteSourcesLoaded = true
            if (sessionStore.current == null) return
            val (assetUrl, webPlaybackMedia) = coroutineScope {
                val assetDeferred = async {
                    if (libraryOnly) null
                    else runCatching { api.playAssetUrl(catalogId) }.getOrNull()
                }
                val webPlaybackDeferred = async {
                    runCatching {
                        loadWebPlayback(catalogId, track.isLibrary || libraryOnly)
                    }.getOrDefault(ApplePlaybackMedia())
                }
                if (!libraryOnly) {
                    for (sf in storefronts) {
                        val resource = runCatching { api.catalogSong(sf, catalogId) }.getOrNull() ?: continue
                        if (refetchedResource == null) {
                            refetchedResource = resource
                            lookupStorefront = sf
                        }
                        if (resource.attributes.isrc.isNotBlank() ||
                            resource.attributes.extendedAssetUrls.enhancedHls.isNotBlank()
                        ) {
                            refetchedResource = resource
                            lookupStorefront = sf
                            break
                        }
                    }
                }
                assetDeferred.await() to webPlaybackDeferred.await()
            }
            val isLibraryCandidate = track.isLibrary || libraryOnly
            val playbackAdamId = webPlaybackMedia.songId.takeIf { isNumericAdamId(it) } ?: catalogId
            if (playbackAdamId != catalogId) {
                Log.i(TAG, "webPlayback catalog id $playbackAdamId for ${track.stableKey} (requested $catalogId)")
            }
            val refetched = refetchedResource?.attributes?.extendedAssetUrls?.enhancedHls
                ?.takeIf { it.isNotBlank() }
            val extras = buildList {
                refetched?.let { add(AssetCandidate(it, catalogId, isLibraryCandidate)) }
                webPlaybackMedia.widevineHlsUrls.forEach { add(AssetCandidate(it, playbackAdamId, isLibraryCandidate)) }
                assetUrl?.let { add(AssetCandidate(it, catalogId, isLibraryCandidate)) }
            }
            if (extras.isNotEmpty()) {
                candidates = (candidates + extras).distinctBy { it.url }
            }
        }
        val caps = TranscodeCapabilities.current()
        val losslessAvailable = caps.losslessPlayable
        val nativeFairPlaySignedIn = nativeFairPlay.isSignedIn
        val effectiveQuality = quality.effectiveForDevice(losslessAvailable, nativeFairPlaySignedIn)
        val allowAlac = effectiveQuality.wantsLossless && losslessAvailable && nativeFairPlaySignedIn

        var aacFallback: VariantResult? = null
        var sawAnyAlacVariant = false
        var skippedLosslessNoWidevine = false
        var alternatesLoaded = false
        var candidateIndex = 0

        while (true) {
            if (candidateIndex >= candidates.size) {
                if (!remoteSourcesLoaded) {
                    val before = candidates.size
                    loadRemoteCandidateSources()
                    if (candidates.size > before) continue
                }
                // Some older albums only publish FairPlay-keyed HLS playlists. The same recording
                // (same ISRC) is often re-released under another catalog song ID with Widevine keys.
                // Only do this extra lookup when the track's own assets yielded no Widevine variant.
                if (alternatesLoaded || aacFallback != null) break
                alternatesLoaded = true
                val isrc = refetchedResource?.attributes?.isrc?.takeIf { it.isNotBlank() }
                val lookupStorefronts = (listOf(lookupStorefront) + storefronts).distinct()
                val alternates = mutableListOf<AppleResource>()
                if (sessionStore.current != null) {
                    if (isrc != null) {
                        // Query storefronts concurrently: on FairPlay-only catalog tracks this
                        // lookup used to hold downloads at 5% for several seconds.
                        val found = coroutineScope {
                            lookupStorefronts.map { sf ->
                                async(Dispatchers.IO) {
                                    val byIsrc = runCatching { api.catalogSongsByIsrc(sf, isrc) }
                                        .getOrDefault(emptyList())
                                    if (byIsrc.isNotEmpty()) {
                                        byIsrc
                                    } else {
                                        val searched = runCatching {
                                            api.search(sf, "${track.title} ${track.artist}".trim(), limit = 25)
                                        }.getOrNull()?.songs?.data.orEmpty()
                                        searched.filter {
                                            it.attributes.isrc.equals(isrc, ignoreCase = true)
                                        }
                                    }
                                }
                            }.awaitAll().flatten()
                        }
                        alternates += found
                    }
                    if (alternates.isEmpty()) {
                        val searchedAll = coroutineScope {
                            lookupStorefronts.map { sf ->
                                async(Dispatchers.IO) {
                                    runCatching {
                                        api.search(sf, "${track.title} ${track.artist}".trim(), limit = 25)
                                    }.getOrNull()?.songs?.data.orEmpty()
                                }
                            }.awaitAll().flatten()
                        }
                        alternates += searchedAll.filter { resource ->
                            val attr = resource.attributes
                            val isrcMatch = isrc != null && attr.isrc.equals(isrc, ignoreCase = true)
                            val titleMatch = normalizedSongTitle(attr.name) ==
                                normalizedSongTitle(track.title) &&
                                (attr.artistName.equals(track.artist, ignoreCase = true) ||
                                    attr.artistName.contains(track.artist, ignoreCase = true) ||
                                    track.artist.contains(attr.artistName, ignoreCase = true)) &&
                                (track.durationMs <= 0L ||
                                    kotlin.math.abs(attr.durationInMillis - track.durationMs) <= 5000L)
                            isrcMatch || titleMatch
                        }
                    }
                }
                val extras = alternates
                    .distinctBy { it.id }
                    .filter { it.id.isNotBlank() && it.id != catalogId }
                    .mapNotNull { resource ->
                        val url = resource.attributes.extendedAssetUrls.enhancedHls
                            .takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        AssetCandidate(url, resource.id, isLibrary = false)
                    }
                    .filterNot { extra -> candidates.any { it.url == extra.url } }
                    .distinctBy { it.url }
                Log.i(
                    TAG,
                    "No Widevine on primary assets for ${track.stableKey}; " +
                        "isrc=${isrc ?: "none"} storefronts=$lookupStorefronts alternates=${extras.map { it.adamId }}",
                )
                candidates = candidates + extras
                continue
            }
            val candidate = candidates[candidateIndex++]
            val masterUrl = candidate.url
            val master = runCatching { fetchText(masterUrl) }.getOrNull() ?: continue
            val variants = preferredVariants(master, quality = effectiveQuality, allowAlac = allowAlac)
            if (variants.isEmpty()) {
                val pssh = widevinePssh(master)
                if (pssh == null) {
                    if (hasFairPlayKey(master)) state.sawFairPlayOnly = true
                    continue
                }
                val licenseAdamId = resolveLicenseAdamId(track, candidate.adamId, candidate.isLibrary)
                val direct = VariantResult(
                    playlistUrl = masterUrl,
                    playlistBody = master,
                    pssh = pssh,
                    quality = AudioQualityInfo(codec = "AAC"),
                    adamId = licenseAdamId,
                    isLibrary = candidate.isLibrary,
                )
                if (!allowAlac) return direct
                if (aacFallback == null) aacFallback = direct
                continue
            }
            for (variant in variants.take(12)) {
                if (variant.isLossless) sawAnyAlacVariant = true
                // When we already captured a usable AAC fallback and still want ALAC, skip remaining AAC variants
                // in this manifest so we can check other candidate manifests for a Widevine ALAC stream first.
                if (allowAlac && !variant.isLossless && aacFallback != null) continue
                val playlistUrl = resolveUrl(masterUrl, variant.uri)
                val media = runCatching { fetchText(playlistUrl) }.getOrNull() ?: continue
                val pssh = widevinePssh(media)
                if (pssh == null) {
                    if (hasFairPlayKey(media)) state.sawFairPlayOnly = true
                    if (variant.isLossless) skippedLosslessNoWidevine = true
                    continue
                }
                if (variant.isLossless || !allowAlac) {
                    val note = if (quality.wantsLossless && !effectiveQuality.wantsLossless && !variant.isLossless) {
                        "Lossless playback unavailable on this device — using ${variant.toQualityInfo().shortTag()}"
                    } else null
                    if (candidate.adamId != catalogId) {
                        Log.i(
                            TAG,
                            "Using alternate catalog edition ${candidate.adamId} for ${track.stableKey} " +
                                "(${variant.toQualityInfo().group})",
                        )
                    }
                    val licenseAdamId = resolveLicenseAdamId(track, candidate.adamId, candidate.isLibrary)
                    return VariantResult(
                        playlistUrl = playlistUrl,
                        playlistBody = media,
                        pssh = pssh,
                        quality = variant.toQualityInfo(),
                        adamId = licenseAdamId,
                        isLibrary = candidate.isLibrary,
                        fallbackNote = note,
                    )
                }
                if (aacFallback == null) {
                    val licenseAdamId = resolveLicenseAdamId(track, candidate.adamId, candidate.isLibrary)
                    aacFallback = VariantResult(
                        playlistUrl = playlistUrl,
                        playlistBody = media,
                        pssh = pssh,
                        quality = variant.toQualityInfo(),
                        adamId = licenseAdamId,
                        isLibrary = candidate.isLibrary,
                    )
                }
            }
        }
        if (aacFallback == null) {
            Log.w(
                TAG,
                "No Widevine HLS variant for ${track.stableKey} (catalogId=$catalogId, " +
                    "storefront=$lookupStorefront, hasIsrc=${refetchedResource?.attributes?.isrc?.isNotBlank() == true}, " +
                    "candidates=${candidates.size})",
            )
        }
        return aacFallback?.let { fb ->
            val note = when {
                allowAlac && skippedLosslessNoWidevine ->
                    "ALAC stream is FairPlay-only (no Widevine key) — using ${fb.quality.shortTag()}"
                allowAlac && !sawAnyAlacVariant ->
                    "Apple offered no ALAC variant for this track — using ${fb.quality.shortTag()}"
                allowAlac ->
                    "No Widevine lossless stream available — using ${fb.quality.shortTag()}"
                else -> fb.fallbackNote
            }
            fb.copy(fallbackNote = note)
        }
    }

    private fun hasFairPlayKey(playlist: String): Boolean =
        playlist.contains("com.apple.streamingkeydelivery", ignoreCase = true) ||
            playlist.contains("skd://", ignoreCase = true)

    private fun normalizedSongTitle(raw: String): String {
        var value = raw.lowercase()
        value = value.replace(Regex("""\s*[\(\[]\s*(feat\.?|ft\.?|featuring|with)\b.*?[\)\]]"""), "")
        value = value.replace(Regex("""\s+-\s+.*$"""), "")
        return value.replace(Regex("""[^a-z0-9]"""), "")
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
            // Keep the original init (zero KIDs) so per-part transcoding can patch one KID at a time.
            File(outFile.parentFile, "init_raw.mp4").writeBytes(init)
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
        private val MEDIA_AUDIO = Regex("""#EXT-X-MEDIA:([^\r\n]+)""")
        private val ATTR = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")
        private val ALAC_GROUP = Regex("""audio-alac-stereo-(\d+)-(\d+)""", RegexOption.IGNORE_CASE)

        fun preferredVariants(
            master: String,
            quality: AudioQuality = AudioQuality.HIGH,
            allowAlac: Boolean = quality.wantsLossless,
        ): List<HlsVariant> {
            val fromStreamInf = STREAM_INF.findAll(master).mapNotNull { match ->
                val attrs = parseAttributeList(match.groupValues[1])
                val uri = match.groupValues[2].trim()
                if (uri.isBlank()) return@mapNotNull null
                val avgBandwidth = attrs["AVERAGE-BANDWIDTH"]?.toIntOrNull()
                val peakBandwidth = attrs["BANDWIDTH"]?.toIntOrNull() ?: 0
                val bandwidth = avgBandwidth ?: peakBandwidth
                val codecs = attrs["CODECS"].orEmpty()
                val rawGroup = attrs["AUDIO"].orEmpty()
                buildHlsVariant(rawGroup, uri, bandwidth, codecs, allowAlac)
            }.toList()

            val seenUris = fromStreamInf.mapTo(HashSet()) { it.uri }
            val fromMediaAudio = MEDIA_AUDIO.findAll(master).mapNotNull { match ->
                val attrs = parseAttributeList(match.groupValues[1])
                if (!attrs["TYPE"].equals("AUDIO", ignoreCase = true)) return@mapNotNull null
                val uri = attrs["URI"]?.trim().orEmpty()
                if (uri.isBlank() || uri in seenUris) return@mapNotNull null
                val rawGroup = attrs["GROUP-ID"].orEmpty()
                val codecs = attrs["CODECS"].orEmpty()
                val bandwidth = attrs["AVERAGE-BANDWIDTH"]?.toIntOrNull()
                    ?: attrs["BANDWIDTH"]?.toIntOrNull()
                    ?: 0
                buildHlsVariant(rawGroup, uri, bandwidth, codecs, allowAlac)
            }.toList()

            val parsed = fromStreamInf + fromMediaAudio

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

        private fun buildHlsVariant(
            rawGroup: String,
            uri: String,
            bandwidth: Int,
            codecs: String,
            allowAlac: Boolean,
        ): HlsVariant? {
            val isAlac = codecs.equals("alac", ignoreCase = true) ||
                rawGroup.startsWith("audio-alac-stereo", ignoreCase = true) ||
                rawGroup.contains("alac", ignoreCase = true)
            if (isAlac) {
                if (!allowAlac) return null
                val alacMatch = ALAC_GROUP.find(rawGroup)
                val sampleRate = alacMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 44_100
                val bitDepth = alacMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 16
                return HlsVariant(
                    group = rawGroup.ifBlank { "audio-alac-stereo-$sampleRate-$bitDepth" },
                    uri = uri,
                    bandwidthKbps = bandwidth / 1000,
                    codecs = codecs.ifBlank { "alac" },
                    sampleRateHz = sampleRate,
                    bitDepth = bitDepth,
                    isLossless = true,
                    isHiRes = sampleRate > 48_000,
                )
            }
            val group = rawGroup.takeIf { it.isNotBlank() } ?: when {
                bandwidth >= 200_000 -> "audio-stereo-256"
                bandwidth >= 100_000 -> "audio-stereo-128"
                else -> "audio-HE-stereo-64"
            }
            if (group !in AUDIO_GROUPS) return null
            val inferredKbps = group.substringAfter("stereo-", "").substringBefore("-binaural").toIntOrNull() ?: 0
            val bandwidthKbps = if (bandwidth > 0) bandwidth / 1000 else inferredKbps
            return HlsVariant(
                group = group,
                uri = uri,
                bandwidthKbps = bandwidthKbps,
                codecs = codecs,
                sampleRateHz = 44_100,
            )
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
                val uri = attrs["URI"]?.takeIf { it.isNotBlank() } ?: continue
                val keyFormat = attrs["KEYFORMAT"].orEmpty()
                val isWidevine = keyFormat == WIDEVINE_KEY_FORMAT ||
                    (keyFormat.isBlank() && uri.startsWith("data:") &&
                        uri.contains("base64,", ignoreCase = true))
                if (!isWidevine) continue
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

        private val WIDEVINE_SYSTEM_ID = byteArrayOf(
            0xed.toByte(), 0xef.toByte(), 0x8b.toByte(), 0xa9.toByte(),
            0x79, 0xd6.toByte(), 0x4a, 0xce.toByte(),
            0xa3.toByte(), 0xc8.toByte(), 0x27, 0xdc.toByte(),
            0xd5.toByte(), 0x1d, 0x21, 0xed.toByte(),
        )

        /** Wraps a raw 16-byte content KID into a version-0 Widevine PSSH box. */
        fun widevinePsshBoxFromKid(kid: ByteArray): ByteArray? {
            if (kid.size != 16) return null
            val psshDataSize = 2 + kid.size
            val boxSize = 32 + psshDataSize
            return ByteBuffer.allocate(boxSize).apply {
                putInt(boxSize)
                put("pssh".toByteArray(Charsets.US_ASCII))
                putInt(0)
                put(WIDEVINE_SYSTEM_ID)
                putInt(psshDataSize)
                put(0x12.toByte())
                put(0x10.toByte())
                put(kid)
            }.array()
        }

        /** Bytes passed to MediaDrm SchemeData: wraps Apple's legacy KID-only data URI.
         *  The original URI is kept untouched for Apple's license request "uri" field. */
        fun widevineInitData(psshUri: String): ByteArray? {
            val bytes = decodePsshBytes(psshUri) ?: return null
            return if (bytes.size == 16) widevinePsshBoxFromKid(bytes) else bytes
        }

        /**
         * Apple's legacy webPlayback AAC playlists use `METHOD=ISO-23001-7` with a raw KID in
         * `URI="data:;base64,..."`, which Media3's HlsPlaylistParser cannot parse. Rewrite those
         * lines to SAMPLE-AES-CTR + a real Widevine PSSH box generated from the same KID.
         * Equivalent Media3-compatible lines are left unchanged, so this is idempotent.
         */
        fun normalizeLegacyKeys(content: String): String {
            if (!content.contains("METHOD=ISO-23001-7", ignoreCase = true)) return content
            val separator = if (content.contains("\r\n")) "\r\n" else "\n"
            val endsWithNewline = content.endsWith("\n")
            var lines = content.split("\r\n", "\n")
            if (endsWithNewline && lines.isNotEmpty() && lines.last().isEmpty()) lines = lines.dropLast(1)
            val out = StringBuilder(content.length + 128)
            lines.forEachIndexed { index, line ->
                if (index > 0) out.append(separator)
                out.append(normalizeLegacyKeyLine(line))
            }
            if (endsWithNewline) out.append(separator)
            return out.toString()
        }

        private fun normalizeLegacyKeyLine(line: String): String {
            if (!line.startsWith("#EXT-X-KEY:")) return line
            val attrs = parseAttributeList(line.substringAfter("#EXT-X-KEY:"))
            if (!attrs["METHOD"].equals("ISO-23001-7", ignoreCase = true)) return line
            val uri = attrs["URI"]?.takeIf { it.isNotBlank() } ?: return line
            val payload = if (uri.contains("base64,", ignoreCase = true)) {
                uri.substringAfter("base64,", uri)
            } else {
                uri
            }
            val decoded = decodeBase64Loose(payload) ?: return line
            val psshBox = when {
                decoded.size == 16 -> widevinePsshBoxFromKid(decoded)
                isPsshBox(decoded) -> decoded
                else -> null
            } ?: return line
            val psshUri = "data:text/plain;base64," + Base64.getEncoder().encodeToString(psshBox)
            val iv = attrs["IV"]?.takeIf { it.isNotBlank() }
            return buildString {
                append("#EXT-X-KEY:METHOD=SAMPLE-AES-CTR,URI=\"").append(psshUri)
                append("\",KEYFORMAT=\"").append(WIDEVINE_KEY_FORMAT).append("\",KEYFORMATVERSIONS=\"1\"")
                if (iv != null) append(",IV=\"").append(iv).append("\"")
            }
        }

        private fun isPsshBox(bytes: ByteArray): Boolean =
            bytes.size >= 32 && bytes[4] == 'p'.code.toByte() && bytes[5] == 's'.code.toByte() &&
                bytes[6] == 's'.code.toByte() && bytes[7] == 'h'.code.toByte()

        fun widevineKeyId(psshUri: String): ByteArray? {
            val box = decodePsshBytes(psshUri) ?: return null
            if (box.size == 16) return box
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
