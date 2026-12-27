package com.sonora.music.download

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Base64
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.DrmInitData
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionEventListener
import androidx.media3.exoplayer.drm.OfflineLicenseHelper
import com.sonora.music.api.AppleMusicApi
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.transcode.TranscodeCapabilities
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.data.MusicRepository
import com.sonora.music.data.toTrack
import com.sonora.music.lyrics.LyricsRepository
import com.sonora.music.playback.AppleHlsResolver
import com.sonora.music.playback.AppleWidevineDrmCallback
import com.sonora.music.playback.WidevineMediaDrm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

enum class DownloadStatus { QUEUED, RUNNING, FAILED }

data class DownloadProgress(
    val trackKey: String,
    val track: Track,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val message: String? = null,
)

data class LocalTrackFileInfo(
    val directoryPath: String,
    val mainFilePath: String,
    val totalBytes: Long,
    val audioBytes: Long,
    val segmentCount: Int,
    val fileCount: Int,
    val hasLyricsFile: Boolean,
    val hasCreditsFile: Boolean,
    val inspectedQuality: AudioQualityInfo?,
)

/**
 * Offline storage. First tries to save the full Widevine-encrypted HLS stream plus offline
 * Widevine licenses; if Apple won't issue durable offline licenses for this account, falls back
 * to saving the public preview clip and marks the download accordingly.
 */
@UnstableApi
class DownloadRepository(
    context: Context,
    private val http: OkHttpClient,
    private val api: AppleMusicApi,
    private val sessionStore: SessionStore,
    private val authManager: AppleAuthManager,
    private val hls: AppleHlsResolver,
    private val prefs: AppPrefs,
    private val lyrics: LyricsRepository,
    private val repo: MusicRepository,
) {
    private val appContext = context.applicationContext
    private val offlineRoot = File(appContext.filesDir, "offline")
    private val indexFile = File(appContext.filesDir, "downloads.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Track>(Channel.UNLIMITED)
    private val lock = Any()

    private val _downloads = MutableStateFlow(loadDownloads())
    val downloads: StateFlow<List<OfflineTrack>> = _downloads.asStateFlow()

    private val _active = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val active: StateFlow<Map<String, DownloadProgress>> = _active.asStateFlow()

    init {
        scope.launch {
            offlineRoot.listFiles()?.forEach { file ->
                if (file.name.startsWith(".trash_")) runCatching { file.deleteRecursively() }
            }
            for (track in queue) {
                runCatching { process(track) }
                    .onFailure { error ->
                        Log.w(TAG, "Download failed for ${track.stableKey}: ${error.message}", error)
                        updateActive(track.stableKey) { current ->
                            (current ?: DownloadProgress(track.stableKey, track, DownloadStatus.RUNNING)).copy(
                                status = DownloadStatus.FAILED,
                                message = error.friendlyMessage(),
                            )
                        }
                    }
            }
        }
    }

    fun readyFor(trackKey: String): OfflineTrack? =
        _downloads.value.firstOrNull { it.track.stableKey == trackKey }

    fun offlineFile(entry: OfflineTrack): File? {
        val name = entry.mainFile ?: return null
        return File(File(offlineRoot, entry.dirName), name).takeIf { it.exists() }
    }

    fun offlineDirFor(trackKey: String): File? {
        val entry = readyFor(trackKey) ?: return null
        return File(offlineRoot, entry.dirName).takeIf { it.exists() }
    }

    /** Inspects the downloaded track's local files & container audio metadata completely offline. */
    fun inspectLocalFile(entry: OfflineTrack): LocalTrackFileInfo? {
        val dir = File(offlineRoot, entry.dirName)
        if (!dir.exists()) return null
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        val totalBytes = files.sumOf { it.length() }
        val audioBytes = files
            .filter {
                it.name.endsWith(".m4s") || it.name.endsWith(".mp4") || it.name.endsWith(".m4a") ||
                    it.name.endsWith(".mp3") || it.name.endsWith(".aac") ||
                    it.name.endsWith(".flac") || it.name.endsWith(".wav")
            }
            .sumOf { it.length() }
        val segmentCount = files.count { it.name.endsWith(".m4s") }
        val mainPath = entry.mainFile?.let { File(dir, it).absolutePath } ?: dir.absolutePath
        val hasLyricsFile = File(dir, "lyrics.json").exists()
        val hasCreditsFile = File(dir, MusicRepository.CREDITS_FILE_NAME).exists()

        val probeFile = listOf(
            entry.mainFile?.takeIf {
                it.endsWith(".m4a") || it.endsWith(".mp4") || it.endsWith(".mp3") ||
                    it.endsWith(".aac") || it.endsWith(".flac") || it.endsWith(".wav")
            }?.let { File(dir, it) },
            File(dir, "init.mp4"),
            files.firstOrNull { it.name.endsWith(".m4a") || it.name.endsWith(".mp4") },
        ).firstOrNull { it != null && it.exists() }
        val extracted = probeFile?.let { probeAudioContainer(it) }
        val mergedQuality = mergeAudioQuality(entry.quality, extracted)

        return LocalTrackFileInfo(
            directoryPath = dir.absolutePath,
            mainFilePath = mainPath,
            totalBytes = totalBytes,
            audioBytes = audioBytes,
            segmentCount = segmentCount,
            fileCount = files.size,
            hasLyricsFile = hasLyricsFile,
            hasCreditsFile = hasCreditsFile,
            inspectedQuality = mergedQuality,
        )
    }

    private fun probeAudioContainer(file: File): AudioQualityInfo? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("audio/")) continue
                val codec = when {
                    mime.contains("alac", ignoreCase = true) -> "ALAC"
                    mime.contains("flac", ignoreCase = true) -> "FLAC"
                    mime.contains("mp4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "AAC"
                    mime.contains("eac3", ignoreCase = true) || mime.contains("ec-3", ignoreCase = true) -> "Dolby Atmos"
                    mime.contains("opus", ignoreCase = true) -> "Opus"
                    else -> mime.removePrefix("audio/").uppercase()
                }
                val sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0
                val channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0
                val rawBitrate = if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) fmt.getInteger(MediaFormat.KEY_BIT_RATE) else 0
                val kbps = if (rawBitrate > 0) (rawBitrate + 500) / 1000 else 0
                val isLossless = codec == "ALAC" || codec == "FLAC"
                return AudioQualityInfo(
                    codec = codec,
                    bitrateKbps = kbps,
                    sampleRateHz = sampleRate,
                    channels = channels,
                    isLossless = isLossless,
                    isHiRes = isLossless && sampleRate > 48_000,
                ).takeIf { it.hasAnyInfo }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun mergeAudioQuality(saved: AudioQualityInfo?, probed: AudioQualityInfo?): AudioQualityInfo? {
        if (saved == null || !saved.hasAnyInfo) return probed
        if (probed == null || !probed.hasAnyInfo) return saved
        return saved.copy(
            codec = saved.codec.ifBlank { probed.codec },
            bitrateKbps = if (saved.bitrateKbps > 0) saved.bitrateKbps else probed.bitrateKbps,
            sampleRateHz = if (saved.sampleRateHz > 0) saved.sampleRateHz else probed.sampleRateHz,
            channels = if (saved.channels > 0) saved.channels else probed.channels,
        )
    }

    fun enqueue(track: Track) {
        val key = track.stableKey
        if (key.isBlank()) return
        var trash: File? = null
        val shouldStart = synchronized(lock) {
            val existing = _active.value[key]
            if (existing != null && existing.status != DownloadStatus.FAILED) return@synchronized false
            val offline = _downloads.value.firstOrNull { it.track.stableKey == key }
            if (offline != null) {
                if (offline.kind == OfflineKind.FULL) return@synchronized false
                // Upgrading a preview clip to the full song: detach the preview before queueing.
                trash = detachPreviewLocked(key)
            }
            _active.update { it + (key to DownloadProgress(key, track, DownloadStatus.QUEUED, 0f)) }
            queue.trySend(track)
            true
        }
        trash?.let { dir -> scope.launch { runCatching { dir.deleteRecursively() } } }
        if (shouldStart) DownloadForegroundService.ensureRunning(appContext)
    }

    /** Enqueues all tracks in [tracks] that are not already downloaded or in progress. Returns newly queued count. */
    fun enqueueAll(tracks: List<Track>): Int {
        var added = 0
        val seen = HashSet<String>()
        val trashDirs = mutableListOf<File>()
        synchronized(lock) {
            for (track in tracks) {
                val key = track.stableKey
                if (key.isBlank() || !seen.add(key)) continue
                val existing = _active.value[key]
                if (existing != null && existing.status != DownloadStatus.FAILED) continue
                val offline = _downloads.value.firstOrNull { it.track.stableKey == key }
                if (offline != null) {
                    if (offline.kind == OfflineKind.FULL) continue
                    // Preview entries get upgraded to the full download.
                    detachPreviewLocked(key)?.let { trashDirs += it }
                }
                _active.update { it + (key to DownloadProgress(key, track, DownloadStatus.QUEUED, 0f)) }
                queue.trySend(track)
                added++
            }
        }
        if (trashDirs.isNotEmpty()) {
            scope.launch {
                for (dir in trashDirs) runCatching { dir.deleteRecursively() }
            }
        }
        if (added > 0) DownloadForegroundService.ensureRunning(appContext)
        return added
    }

    /** Must be called while holding [lock]. Removes a preview entry so it can be replaced by a full download. */
    private fun detachPreviewLocked(key: String): File? {
        val preview = _downloads.value.firstOrNull {
            it.track.stableKey == key && it.kind == OfflineKind.PREVIEW
        } ?: return null
        _downloads.value = _downloads.value.filterNot { it.track.stableKey == key }
        val trash = moveToTrashLocked(preview.dirName)
        persistLocked()
        return trash
    }

    fun retry(track: Track) {
        val key = track.stableKey
        if (_active.value[key]?.status == DownloadStatus.FAILED) {
            _active.update { it - key }
        }
        enqueue(track)
    }

    fun dismissError(trackKey: String) {
        _active.update { map ->
            if (map[trackKey]?.status == DownloadStatus.FAILED) map - trackKey else map
        }
    }

    fun remove(trackKey: String) {
        val trashDir = synchronized(lock) {
            val match = _downloads.value.firstOrNull { it.track.stableKey == trackKey } ?: return
            _downloads.value = _downloads.value.filterNot { it.track.stableKey == trackKey }
            moveToTrashLocked(match.dirName)
        }
        scope.launch {
            trashDir?.let { runCatching { it.deleteRecursively() } }
            synchronized(lock) { persistLocked() }
        }
    }

    /** Removes all offline downloads (audio + lyrics) matching [tracks]. Returns how many were removed. */
    fun removeAll(tracks: List<Track>): Int {
        val keys = tracks.map { it.stableKey }.filter { it.isNotBlank() }.toSet()
        if (keys.isEmpty()) return 0
        val (removedCount, trashDirs) = synchronized(lock) {
            val matches = _downloads.value.filter { it.track.stableKey in keys }
            if (matches.isEmpty()) return 0
            _downloads.value = _downloads.value.filterNot { it.track.stableKey in keys }
            matches.size to matches.mapNotNull { moveToTrashLocked(it.dirName) }
        }
        scope.launch {
            for (dir in trashDirs) {
                runCatching { dir.deleteRecursively() }
            }
            synchronized(lock) { persistLocked() }
        }
        return removedCount
    }

    /**
     * Atomically detaches the track directory under [lock] before async deletion so a rapid
     * remove-then-redownload cannot race with `deleteRecursively()` on the same path.
     */
    private fun moveToTrashLocked(dirName: String): File? {
        val src = File(offlineRoot, dirName)
        if (!src.exists()) return null
        val trash = File(offlineRoot, ".trash_${dirName}_${System.nanoTime()}")
        return if (src.renameTo(trash)) {
            trash
        } else {
            // Fallback: delete synchronously while holding lock if rename fails across filesystems.
            runCatching { src.deleteRecursively() }
            null
        }
    }

    fun totalDownloadedBytes(): Long = _downloads.value.sumOf { it.bytes }

    private suspend fun process(track: Track) {
        val key = track.stableKey
        updateActive(key) { it?.copy(status = DownloadStatus.RUNNING, progress = 0.05f, message = "Preparing stream") }
        val dir = File(offlineRoot, safeDirName(key))
        dir.deleteRecursively()
        dir.mkdirs()

        var note: String? = null
        val fullError: Throwable? = if (sessionStore.current != null && track.streamableId != null) {
            val requestedQuality = prefs.settings.value.downloadQuality
            val caps = TranscodeCapabilities.current()
            val effectiveQuality = requestedQuality.effectiveForDevice(
                caps.losslessPlayable,
                hls.nativeFairPlaySignedIn,
            )
            val isCatalogTrack = track.playableCatalogId != null
            val nativeTranscode = isCatalogTrack && hls.nativeFairPlaySignedIn && caps.preferredOutput != null
            val transcodeLossless = isCatalogTrack && hls.nativeFairPlaySignedIn && effectiveQuality.wantsLossless &&
                (nativeTranscode || (!caps.nativeAlacDecoder && caps.supportsLosslessTranscode))
            val primaryAttempt = runCatching {
                if (transcodeLossless) {
                    saveTranscoded(track, key, dir, requestedQuality)
                } else {
                    saveFull(track, key, dir, effectiveQuality)
                }
            }
            val primaryError = primaryAttempt.exceptionOrNull()
            var fairPlayDownloadFallback = primaryAttempt.isFailure &&
                primaryError is com.sonora.music.playback.FairPlayOnlyHlsAsset &&
                !transcodeLossless &&
                caps.preferredOutput != null &&
                nativeTranscode
            if (primaryAttempt.isFailure &&
                primaryError is com.sonora.music.playback.FairPlayOnlyHlsAsset &&
                !transcodeLossless &&
                caps.preferredOutput != null &&
                !fairPlayDownloadFallback
            ) {
                fairPlayDownloadFallback = runCatching { hls.refreshNativeFairPlaySignedIn() }
                    .getOrDefault(false)
            }
            if (fairPlayDownloadFallback) {
                dir.deleteRecursively()
                dir.mkdirs()
                runCatching {
                    saveTranscoded(
                        track = track,
                        key = key,
                        dir = dir,
                        quality = AudioQuality.LOSSLESS,
                        extraNote = "FairPlay-only track — saved via Native FairPlay",
                    )
                }.onFailure { error ->
                    dir.deleteRecursively()
                    dir.mkdirs()
                    note = "FairPlay-only track — Native FairPlay failed (${error.friendlyMessage()})"
                }.exceptionOrNull()
            } else if (primaryAttempt.isFailure && effectiveQuality.wantsLossless) {
                dir.deleteRecursively()
                dir.mkdirs()
                val err = primaryAttempt.exceptionOrNull()
                val losslessErr = err?.friendlyMessage()
                val fallbackNote = if (err is com.sonora.music.playback.LosslessLicenseUnavailable) {
                    val reason = err.message.orEmpty()
                    if (reason.startsWith("Apple Web API does not issue Widevine keys for ALAC")) {
                        "Apple Web API does not issue Widevine keys for ALAC — saved AAC 256 kbps"
                    } else {
                        "${reason.ifBlank { "Lossless license unavailable" }} — saved AAC 256 kbps"
                    }
                } else {
                    "Lossless unavailable (${losslessErr ?: "fallback"}) — saved AAC 256 kbps"
                }
                runCatching {
                    saveFull(
                        track = track,
                        key = key,
                        dir = dir,
                        quality = AudioQuality.HIGH,
                        extraNote = fallbackNote,
                    )
                }.onFailure { error ->
                    dir.deleteRecursively()
                    dir.mkdirs()
                    note = error.friendlyMessage()
                }.exceptionOrNull()
            } else {
                primaryAttempt.onFailure { error ->
                    dir.deleteRecursively()
                    dir.mkdirs()
                    note = error.friendlyMessage()
                }.exceptionOrNull()
            }
        } else {
            null
        }

        if (fullError == null && readyFor(key) == null) {
            // saveFull failed silently only if it returned without adding (should not happen)
        }
        if (readyFor(key) != null) {
            updateActive(key) { it?.copy(progress = 1f) }
            _active.update { it - key }
            return
        }

        val previewError = runCatching { savePreview(track, key, dir, note) }.exceptionOrNull()
        if (previewError != null) {
            dir.deleteRecursively()
            val detail = previewError.friendlyMessage()
            throw IOException(if (note.isNullOrBlank()) detail else "$detail (full download: $note)")
        }
        updateActive(key) { it?.copy(progress = 1f) }
        _active.update { it - key }
    }

    private suspend fun saveFull(
        track: Track,
        key: String,
        dir: File,
        quality: AudioQuality,
        extraNote: String? = null,
    ) {
        // Uploaded library files are only available as a progressive MP3/M4A asset, not HLS.
        val progressive = hls.progressiveAsset(track)
        if (progressive != null) {
            updateActive(key) { it?.copy(progress = 0.05f, message = "Downloading audio") }
            val file = hls.downloadProgressive(progressive, dir) { fraction, _ ->
                updateActive(key) {
                    it?.copy(
                        progress = (0.05f + fraction * 0.80f).coerceIn(0.05f, 0.85f),
                        message = "Downloading audio",
                    )
                }
            }
            updateActive(key) { it?.copy(progress = 0.93f, message = "Downloading lyrics & info") }
            val hasLyrics = runCatching { lyrics.downloadForOffline(track, dir) }.getOrDefault(false)
            runCatching { repo.fetchSongCredits(track, offlineDir = dir) }
            val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val entry = OfflineTrack(
                track = track,
                kind = OfflineKind.FULL,
                dirName = dir.name,
                mainFile = file.name,
                mainPssh = null,
                bytes = bytes,
                note = listOfNotNull(extraNote, "Library upload — saved original audio")
                    .joinToString(" · ")
                    .takeIf { it.isNotBlank() },
                quality = progressive.quality.takeIf { it.hasAnyInfo },
                hasLyrics = hasLyrics,
            )
            addOrReplace(entry)
            return
        }
        val prepared = hls.downloadForOffline(track, dir, qualityOverride = quality) { fraction, _ ->
            updateActive(key) {
                it?.copy(
                    progress = (fraction * 0.82f).coerceIn(0.05f, 0.82f),
                    message = "Downloading audio",
                )
            }
        }
        val adamId = prepared.licenseAdamId.ifBlank { track.streamableId }
            ?: throw IOException("Not a streamable track")
        val isLibrary = prepared.licenseIsLibrary

        updateActive(key) { it?.copy(progress = 0.86f, message = "Acquiring offline license") }
        val mainLicenseAttempt = runCatching {
            acquireOfflineLicense(adamId, prepared.mainPssh, isLibrary)
        }
        val mainKeySetId = mainLicenseAttempt.getOrNull()
        // If Apple's web playback endpoint refuses persistent offline Widevine licenses, keep the
        // full-length downloaded HLS segments and lyrics on disk rather than discarding them for
        // a 90-second preview clip. PlaybackService reads all audio locally and only performs a
        // tiny license handshake when playing.
        var introDropped = false
        val introKeySetId = if (mainKeySetId != null && prepared.introFile != null && !prepared.introPssh.isNullOrBlank()) {
            updateActive(key) { it?.copy(progress = 0.91f, message = "Acquiring intro license") }
            runCatching { acquireOfflineLicense(adamId, prepared.introPssh, isLibrary) }
                .onFailure {
                    Log.w(TAG, "Intro offline license unavailable for $key: ${it.message}")
                    introDropped = true
                }
                .getOrNull()
        } else null

        if (mainKeySetId == null) {
            Log.w(
                TAG,
                "Persistent offline Widevine license unavailable for $key (${mainLicenseAttempt.exceptionOrNull()?.message}); keeping full local audio",
            )
        }

        updateActive(key) { it?.copy(progress = 0.95f, message = "Downloading lyrics & info") }
        val hasLyrics = runCatching { lyrics.downloadForOffline(track, dir) }.getOrDefault(false)
        // Save song credits alongside the offline track so "About song" works offline too.
        runCatching { repo.fetchSongCredits(track, offlineDir = dir) }

        val keepIntro = prepared.introFile != null && (mainKeySetId == null || introKeySetId != null)
        val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val combinedNote = listOfNotNull(
            extraNote,
            prepared.fallbackNote,
            if (mainKeySetId == null) "Full audio saved locally · brief license check needed on play" else null,
            if (introDropped) "Saved without the intro prefetch section (intro license unavailable)" else null,
        ).joinToString(" · ").takeIf { it.isNotBlank() }
        val entry = OfflineTrack(
            track = track,
            kind = OfflineKind.FULL,
            dirName = dir.name,
            mainFile = prepared.mainFile.name,
            introFile = if (keepIntro) prepared.introFile?.name else null,
            mainPssh = prepared.mainPssh,
            introPssh = if (keepIntro) prepared.introPssh else null,
            mainKeySetId = mainKeySetId,
            introKeySetId = if (keepIntro) introKeySetId else null,
            bytes = bytes,
            note = combinedNote,
            quality = prepared.quality.takeIf { it.hasAnyInfo },
            hasLyrics = hasLyrics,
            licenseAdamId = prepared.licenseAdamId.takeIf { it.isNotBlank() },
            licenseIsLibrary = prepared.licenseIsLibrary,
        )
        addOrReplace(entry)
    }

    private suspend fun saveTranscoded(
        track: Track,
        key: String,
        dir: File,
        quality: AudioQuality,
        extraNote: String? = null,
    ) {
        updateActive(key) { it?.copy(progress = 0.08f, message = "Downloading lossless") }
        val result = hls.downloadAndTranscode(
            track = track,
            outDir = dir,
            quality = quality,
            onProgress = { fraction, stage ->
                updateActive(key) {
                    it?.copy(
                        progress = (0.05f + fraction * 0.85f).coerceIn(0.05f, 0.90f),
                        message = stage,
                    )
                }
            },
        )
        updateActive(key) { it?.copy(progress = 0.93f, message = "Downloading lyrics & info") }
        val hasLyrics = runCatching { lyrics.downloadForOffline(track, dir) }.getOrDefault(false)
        runCatching { repo.fetchSongCredits(track, offlineDir = dir) }
        dir.listFiles()?.filter {
            it.isFile && it.name != result.file.name && it.name != "lyrics.json" && it.name != MusicRepository.CREDITS_FILE_NAME
        }?.forEach { runCatching { it.delete() } }
        val entry = OfflineTrack(
            track = track,
            kind = OfflineKind.FULL,
            dirName = dir.name,
            mainFile = result.file.name,
            bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
            note = listOfNotNull(extraNote, result.fallbackNote)
                .joinToString(" · ")
                .takeIf { it.isNotBlank() },
            quality = result.quality.takeIf { it.hasAnyInfo },
            hasLyrics = hasLyrics,
        )
        addOrReplace(entry)
    }

    private suspend fun savePreview(track: Track, key: String, dir: File, note: String?) {
        var previewUrl = track.previewUrl
        if (previewUrl.isNullOrBlank()) {
            val catalogId = track.playableCatalogId
            if (catalogId != null) {
                val storefront = track.storefront.ifBlank { "us" }
                previewUrl = api.catalogSong(storefront, catalogId)
                    ?.toTrack(storefront)?.previewUrl
            }
        }
        if (previewUrl.isNullOrBlank()) throw IOException("No preview clip is available for this track")

        val target = File(dir, "preview.m4a")
        val temp = File(dir, "preview.m4a.part")
        val request = Request.Builder()
            .url(previewUrl)
            .header("User-Agent", AppleAuthManager.DESKTOP_UA)
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Preview download failed (HTTP ${response.code})")
            val body = response.body ?: throw IOException("Preview download returned no content")
            val total = body.contentLength()
            var downloaded = 0L
            body.byteStream().use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val fraction = if (total > 0) downloaded.toFloat() / total else 0.5f
                        updateActive(key) {
                            it?.copy(
                                progress = (fraction * 0.9f).coerceIn(0.05f, 0.9f),
                                message = "Downloading preview",
                            )
                        }
                    }
                }
            }
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        val hasLyrics = runCatching { lyrics.downloadForOffline(track, dir) }.getOrDefault(false)
        runCatching { repo.fetchSongCredits(track, offlineDir = dir) }
        val entry = OfflineTrack(
            track = track,
            kind = OfflineKind.PREVIEW,
            dirName = dir.name,
            mainFile = target.name,
            bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
            note = note?.let { "Preview clip — $it" } ?: "Preview clip",
            hasLyrics = hasLyrics,
        )
        addOrReplace(entry)
    }

    private suspend fun acquireOfflineLicense(adamId: String, pssh: String, isLibrary: Boolean): String {
        val psshBytes = AppleHlsResolver.decodePsshBytes(pssh)
            ?: throw IOException("Invalid PSSH in playlist")
        val callback = AppleWidevineDrmCallback(sessionStore, authManager, adamId, pssh, isLibrary, http)
        val schemeData = DrmInitData.SchemeData(C.WIDEVINE_UUID, MimeTypes.VIDEO_MP4, psshBytes)
        val format = Format.Builder().setDrmInitData(DrmInitData(schemeData)).build()
        val manager = DefaultDrmSessionManager.Builder()
            .setMultiSession(false)
            .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, WidevineMediaDrm.PROVIDER)
            .build(callback)
        val helper = OfflineLicenseHelper(manager, DrmSessionEventListener.EventDispatcher())
        try {
            val keySetId = helper.downloadLicense(format)
            if (keySetId.isEmpty()) throw IOException("Widevine returned an empty offline key set")
            return Base64.encodeToString(keySetId, Base64.NO_WRAP)
        } finally {
            try {
                helper.release()
            } catch (error: Exception) {
                Log.w(TAG, "Could not release offline license helper", error)
            }
        }
    }

    private fun addOrReplace(entry: OfflineTrack) {
        synchronized(lock) {
            val key = entry.track.stableKey
            val updated = _downloads.value.filterNot { it.track.stableKey == key } + entry
            _downloads.value = updated.sortedByDescending { it.downloadedAt }
            persistLocked()
        }
    }

    private fun loadDownloads(): List<OfflineTrack> {
        if (!indexFile.exists()) return emptyList()
        val parsed = runCatching { json.decodeFromString<List<OfflineTrack>>(indexFile.readText()) }
            .getOrDefault(emptyList())
        return parsed.filter { entry ->
            val main = entry.mainFile
            main != null && File(File(offlineRoot, entry.dirName), main).exists()
        }.sortedByDescending { it.downloadedAt }
    }

    private fun persistLocked() {
        try {
            indexFile.parentFile?.mkdirs()
            val temp = File(indexFile.parentFile, indexFile.name + ".tmp")
            temp.writeText(json.encodeToString(_downloads.value))
            if (!temp.renameTo(indexFile)) {
                temp.copyTo(indexFile, overwrite = true)
                temp.delete()
            }
        } catch (error: Exception) {
            Log.w(TAG, "Could not persist downloads index", error)
        }
    }

    private fun updateActive(key: String, transform: (DownloadProgress?) -> DownloadProgress?) {
        _active.update { map ->
            val next = transform(map[key])
            if (next == null) map - key else map + (key to next)
        }
    }

    private fun safeDirName(key: String): String {
        val cleaned = key.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        return cleaned.ifBlank { "track_${key.hashCode().toUInt()}" }
    }

    private fun Throwable.friendlyMessage(): String =
        message?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: "Download failed"

    companion object {
        private const val TAG = "SonoraDownload"
    }
}
