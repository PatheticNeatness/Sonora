package com.takt.music.download

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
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
import com.takt.music.api.AppleMusicApi
import com.takt.music.auth.AppleAuthManager
import com.takt.music.auth.SessionStore
import com.takt.music.core.AppPrefs
import com.takt.music.core.AudioQuality
import com.takt.music.core.AudioQualityInfo
import com.takt.music.transcode.TranscodeCapabilities
import com.takt.music.core.NetworkState
import com.takt.music.core.OfflineKind
import com.takt.music.core.OfflineTrack
import com.takt.music.core.downloadFor
import com.takt.music.core.downloadIndex
import com.takt.music.core.Track
import com.takt.music.core.artworkAt
import com.takt.music.data.MusicRepository
import com.takt.music.data.isApplePlaceholderText
import com.takt.music.data.takeIfMeaningful
import com.takt.music.data.toTrack
import com.takt.music.lyrics.LyricsRepository
import com.takt.music.playback.AppleHlsResolver
import com.takt.music.playback.AppleWidevineDrmCallback
import com.takt.music.playback.WidevineMediaDrm
import com.takt.music.playback.playbackLicenseId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    val licenseFailed: Boolean = false,
    val connectionFailed: Boolean = false,
    val waitingForNetwork: Boolean = false,
)

data class ArtworkCandidate(
    val url: String,
    val title: String,
    val subtitle: String,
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
 * Stage new downloads until ready for offline playback. Older cloud-marked entries
 * keep their audio while missing licenses are retried.
 */
@androidx.annotation.OptIn(UnstableApi::class)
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
    private val indexStore = DownloadIndexStore(File(appContext.filesDir, "downloads.json"))
    private val _indexFailed = MutableStateFlow(false)
    val indexFailed = _indexFailed.asStateFlow()
    private val retryIndex = Channel<Unit>(Channel.CONFLATED)
    fun retryIndexLoad() { retryIndex.trySend(Unit) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private data class DownloadJob(val track: Track, val previous: OfflineTrack?, val account: Int?)
    private val queueStore = DownloadQueueStore(File(appContext.noBackupFilesDir, "pending-downloads.json"))
    private val queue = Channel<DownloadJob>(Channel.UNLIMITED)
    private val lock = Any()
    private val pending = linkedMapOf<String, DownloadJob>()
    private val saveQueue = Channel<Unit>(Channel.CONFLATED)
    private val enabled = MutableStateFlow(false)
    internal val workerEnabled = enabled.asStateFlow()
    private val connection = DownloadConnection(
        online = { NetworkState.isOnline(appContext) },
        validated = {
            val cm = appContext.getSystemService(ConnectivityManager::class.java)
            cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        },
        now = SystemClock::elapsedRealtime,
    )

    private fun queueLocked(job: DownloadJob) {
        pending[job.track.stableKey] = job
        queue.trySend(job)
    }

    private fun restoreQueue() {
        val restored = runCatching { queueStore.restore(currentAccount(), _downloads.value) }
            .onFailure { Log.w(TAG, "Cannot restore download queue", it) }.getOrDefault(emptyList())
        synchronized(lock) {
            val index = _downloads.value.downloadIndex()
            val progress = mutableMapOf<String, DownloadProgress>()
            for (item in restored) {
                val key = item.track.stableKey
                if (key in pending || item.account != currentAccount()) continue
                val old = index.downloadFor(item.track)
                if (old?.dirName != item.previousDir) continue
                queueLocked(DownloadJob(item.track, old, item.account))
                progress[key] = DownloadProgress(key, item.track, DownloadStatus.QUEUED)
            }
            _active.update { it + progress }
        }
        // One writer, independent of progress ticks and off the UI thread.
        scope.launch {
            for (signal in saveQueue) {
                val jobs = synchronized(lock) { pending.values.toList() }
                runCatching { queueStore.save(jobs.map { PendingDownload(it.track, it.previous?.dirName, it.account) }) }
                    .onFailure { Log.w(TAG, "Cannot checkpoint download queue", it) }
            }
        }
        saveQueue.trySend(Unit)
    }

    // An unrelated background license job must not start a restored download queue.
    internal fun startWorker() { enabled.value = true }

    internal fun pauseWorker() {
        enabled.value = false
        saveQueue.trySend(Unit)
    }

    /** Cancel a request without deleting a previous usable copy during an upgrade. */
    internal fun cancelPending(key: String) {
        val worker = synchronized(lock) {
            if (pending.remove(key) == null) return
            _active.update { it - key }
            saveQueue.trySend(Unit)
            activeWorkerJob.takeIf { activeWorkerTrack?.stableKey == key }
        }
        worker?.cancel()
    }

    internal fun resumePending() {
        if (indexReady.value && synchronized(lock) { pending.isNotEmpty() }) {
            DownloadForegroundService.ensureRunning(appContext)
            startWorker()
        }
    }

    private var activeWorkerTrack: Track? = null
    private var activeWorkerJob: Job? = null
    private val licenseChecks = LicenseChecks()
    private val licenseRequests = Mutex()

    // A failed read must leave the app usable for streaming and the retry UI.
    private val _initialScanComplete = MutableStateFlow(false)
    val initialScanComplete = _initialScanComplete.asStateFlow()
    private val _indexReady = MutableStateFlow(false)
    val indexReady = _indexReady.asStateFlow()
    private val _downloads = MutableStateFlow(emptyList<OfflineTrack>())
    val downloads: StateFlow<List<OfflineTrack>> = _downloads.asStateFlow()
    private val manualChecks = ManualLicenseChecks(
        appContext, licenseChecks, { _downloads.value }, ::currentAccount,
        { com.takt.music.ui.stringsFor(prefs.settings.value.language) }, ::replaceCloudCopy,
    )
    internal val licenseProgress = manualChecks.progress
    internal val licenseReports = manualChecks.reports

    private val _active = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val active: StateFlow<Map<String, DownloadProgress>> = _active.asStateFlow()

    init {
        scope.launch {
            val entries = awaitIndex()
            _downloads.value = entries.filter { entry ->
                val main = entry.mainFile
                main != null && File(File(offlineRoot, entry.dirName), main).isFile
            }.sortedByDescending { it.downloadedAt }
            runCatching { manualChecks.restore() }
                .onFailure { Log.w(TAG, "Could not restore pending license checks", it) }
            restoreQueue()
            _indexReady.value = true
            _initialScanComplete.value = true
            runCatching { recoverDownloads(offlineRoot, entries.mapTo(mutableSetOf()) { it.dirName }) }
                .onFailure { Log.w(TAG, "Could not clean up interrupted downloads", it) }
            for (job in queue) {
                workerEnabled.first { it }
                val (track, previous, account) = job
                val key = track.stableKey
                val worker = scope.async(start = CoroutineStart.LAZY) {
                    connection.run(
                        waiting = { waiting ->
                            updateActive(key) { it?.copy(status = DownloadStatus.RUNNING, waitingForNetwork = waiting) }
                        },
                        checkAccount = { if (account != currentAccount()) throw IOException("Account changed") },
                        pause = {
                            pauseWorker()
                            workerEnabled.first { it }
                        },
                    ) { process(track, previous, account) }
                }
                val accepted = synchronized(lock) {
                    if (pending[key] !== job) false else {
                        activeWorkerTrack = track
                        activeWorkerJob = worker
                        true
                    }
                }
                if (!accepted) {
                    worker.cancel()
                    continue
                }
                val error = runCatching { worker.await() }.exceptionOrNull()
                currentCoroutineContext().ensureActive()
                synchronized(lock) {
                    activeWorkerJob = null
                    activeWorkerTrack = null
                    // A removed job cannot consume a new request for the same song.
                    if (pending[key] === job) {
                        pending.remove(key)
                        if (error == null) {
                            _active.update { it - key }
                        } else {
                            Log.w(TAG, "Download failed for $key", error)
                            updateActive(key) { it?.copy(
                                status = DownloadStatus.FAILED,
                                waitingForNetwork = false,
                                message = error.friendlyMessage(),
                                licenseFailed = error is OfflineLicenseFailure && !isTransferFailure(error),
                                connectionFailed = isTransferFailure(error),
                            ) }
                        }
                        // Successful commits are also filtered by the index on restart.
                        if (error != null || pending.size % 32 == 0) saveQueue.trySend(Unit)
                    }
                }
            }
        }
        scope.launch {
            indexReady.first { it }
            combine(_downloads, sessionStore.session) { entries, session ->
                manualChecks.accountChanged()
                val account = session?.mediaUserToken?.hashCode()
                account != null && entries.any { it.needsLicenseFor(account) }
            }.distinctUntilChanged().collect { needed ->
                OfflineLicenseJobService.schedule(appContext, needed)
            }
        }
        scope.launch {
            // Backfill local covers & embedded tags for existing downloads.
            indexReady.first { it }
            delay(1800)
            enrichExistingOfflineMetadata()
            while (_active.value.values.any { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }) {
                delay(1500)
            }
            migrateExistingArtwork()
        }
    }

    fun readyFor(track: Track): OfflineTrack? =
        _downloads.value.firstOrNull { it.track.matches(track) }

    fun offlineFile(entry: OfflineTrack): File? {
        val name = entry.mainFile ?: return null
        return File(File(offlineRoot, entry.dirName), name).takeIf { it.exists() }
    }

    /** Rewrites legacy ISO-23001-7 key lines (raw KID data URI) into Media3-compatible keys. */
    suspend fun ensureOfflinePlaylist(entry: OfflineTrack) = withContext(Dispatchers.IO) {
        val dir = File(offlineRoot, entry.dirName)
        if (!dir.exists()) return@withContext
        listOfNotNull(entry.mainFile, entry.introFile).forEach { name ->
            if (!name.endsWith(".m3u8", ignoreCase = true)) return@forEach
            val file = File(dir, name)
            if (!file.isFile) return@forEach
            val text = runCatching { file.readText() }.getOrNull() ?: return@forEach
            val normalized = AppleHlsResolver.normalizeLegacyKeys(text)
            if (normalized != text) {
                val temp = File(file.parentFile, file.name + ".tmp")
                runCatching {
                    temp.writeText(normalized)
                    if (!temp.renameTo(file)) {
                        temp.copyTo(file, overwrite = true)
                        temp.delete()
                    }
                }.onFailure {
                    runCatching { temp.delete() }
                    Log.w(TAG, "Could not normalize playlist ${file.name} for ${entry.track.stableKey}: ${it.message}")
                }
            }
        }
    }

    fun offlineDirFor(track: Track): File? {
        val entry = readyFor(track) ?: return null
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
        enqueueAll(listOf(track))
    }

    /** Leave previews available until a replacement is safely indexed. */
    fun enqueueAll(tracks: List<Track>): Int {
        if (_indexFailed.value) {
            val message = com.takt.music.ui.stringsFor(prefs.settings.value.language).indexRecovery
            com.takt.music.ui.AppNoticeBus.show(message, long = true)
            return 0
        }
        val added = synchronized(lock) {
            val saved = _downloads.value.downloadIndex()
            val plan = planDownloads(tracks, saved, _active.value)
            if (plan.queued.isEmpty()) return 0
            _active.update { (it - plan.retried) + plan.queued }
            for (progress in plan.queued.values) {
                val previous = saved.downloadFor(progress.track)
                queueLocked(DownloadJob(progress.track, previous, currentAccount()))
            }
            plan.queued.size
        }
        saveQueue.trySend(Unit)
        DownloadForegroundService.ensureRunning(appContext)
        startWorker()
        return added
    }

    fun retry(track: Track) {
        val existing = readyFor(track)
        if (existing?.kind == OfflineKind.FULL && !existing.requiresOnlineLicense) upgrade(existing)
        else enqueue(track)
    }

    fun upgrade(entry: OfflineTrack) {
        synchronized(lock) {
            val account = currentAccount() ?: return
            val key = entry.track.stableKey
            if (readyFor(entry.track) != entry || entry.requiresOnlineLicense ||
                _active.value.values.any { it.track.matches(entry.track) && it.status != DownloadStatus.FAILED }
            ) return
            _active.update { it + (key to DownloadProgress(key, entry.track, DownloadStatus.QUEUED)) }
            queueLocked(DownloadJob(entry.track, entry, account))
        }
        saveQueue.trySend(Unit)
        DownloadForegroundService.ensureRunning(appContext)
        startWorker()
    }

    private fun currentAccount() = sessionStore.current?.mediaUserToken?.hashCode()

    private suspend fun repairDownload(entry: OfflineTrack) {
        val account = currentAccount() ?: throw IOException("Sign in to Apple Music")
        licenseChecks.run(listOf(entry), account, { replaceCloudCopy(it, account) }, replaceAudio = true) { _, result ->
            result.getOrThrow()
        }
    }

    private suspend fun replaceCloudCopy(entry: OfflineTrack, account: Int) {
        val saved = _downloads.value.firstOrNull { it.dirName == entry.dirName }
            ?: throw DownloadRemovedException()
        if (!saved.requiresOnlineLicense) return
        if (!saved.needsLicenseFor(account) || currentAccount() != account) throw IOException("Account changed")
        // Re-resolve the asset, just like removing and downloading it again, without deleting a usable copy.
        val fresh = saved.track.copy(enhancedHls = null)
        stageDownload(offlineRoot, { dir -> download(fresh, dir) }) { replacement ->
            if (currentAccount() != account) throw IOException("Account changed")
            commitDownload(replacement.copy(downloadedAt = saved.downloadedAt), saved)
            _active.update { map ->
                map.filterValues { it.status != DownloadStatus.FAILED || !it.track.matches(saved.track) }
            }
        }
    }

    /** A null filter selects all downloads. An empty playlist must select none. */
    internal suspend fun enqueueLicenseCheck(tracks: List<Track>?): LicenseEnqueueResult = withContext(Dispatchers.IO) {
        initialScanComplete.first { it }
        if (!indexReady.value) throw IOException("Downloads need recovery")
        manualChecks.enqueue(tracks)
    }

    /** Number of saved tracks in [tracks] whose offline license still needs an online repair. */
    fun pendingLicenseCount(tracks: List<Track>): Int {
        val account = currentAccount() ?: return 0
        return _downloads.value.pendingLicenses(tracks, account).size
    }

    internal suspend fun runManualChecks(): Boolean = withContext(Dispatchers.IO) {
        initialScanComplete.first { it }
        if (!indexReady.value) return@withContext false
        manualChecks.drain()
    }

    internal suspend fun checkMissingLicenses(): LicenseReport = withContext(Dispatchers.IO) {
        initialScanComplete.first { it }
        if (!indexReady.value) return@withContext LicenseReport(0, 0)
        val account = currentAccount() ?: return@withContext LicenseReport(0, 0)
        val pending = _downloads.value.pendingLicenses(null, account)
        // Rotate the starting point if Android stopped a long background pass.
        val prefs = appContext.getSharedPreferences("license_job", Context.MODE_PRIVATE)
        val resume = prefs.getString("next", null)
        val start = pending.indexOfFirst { it.dirName == resume }.coerceAtLeast(0)
        val ordered = if (start == 0) pending else pending.drop(start) + pending.take(start)
        var completed = 0
        licenseChecks.run(ordered, account, { retrySaved(it, account) }) { _, _ ->
            completed++
            prefs.edit().putString("next", ordered.getOrNull(completed)?.dirName).apply()
        }
    }

    private suspend fun retrySaved(entry: OfflineTrack, account: Int) {
        val saved = _downloads.value.firstOrNull { it.dirName == entry.dirName }
            ?: throw IOException("Download removed")
        if (!saved.requiresOnlineLicense) return
        if (!saved.needsLicenseFor(account) || currentAccount() != account) throw IOException("Account changed")
        if (!NetworkState.isOnline(appContext)) throw java.net.ConnectException("Offline")
        val id = saved.playbackLicenseId(saved.track, hls::resolveLicenseAdamId)
            ?: throw IOException("Missing license ID")
        val library = saved.licenseIsLibrary ?: saved.track.isLibrary
        try {
            saved.requestMissingLicenses(
                acquire = { pssh ->
                    currentCoroutineContext().ensureActive()
                    if (currentAccount() != account) throw IOException("Account changed")
                    try {
                        obtainLicense(id, pssh, library)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        throw OfflineLicenseFailure(error)
                    }
                },
                persist = { licensed ->
                    synchronized(lock) {
                        if (currentAccount() != account) throw IOException("Account changed")
                        val updated = _downloads.value.mergeLicenseUpdate(licensed)
                        writeIndex(updated)
                        _downloads.value = updated
                        if (!licensed.requiresOnlineLicense) {
                            _active.update { map ->
                                map.filterValues { it.status != DownloadStatus.FAILED || !it.track.matches(saved.track) }
                            }
                        }
                    }
                },
            )
        } catch (error: OfflineLicenseFailure) {
            // Apple's license server refuses persistent Widevine challenges for AAC streams.
            // Rebuild the cloud entry as a plain decrypted AAC file on Wi-Fi instead of failing forever.
            if (NetworkState.isMetered(appContext)) throw error
            replaceCloudCopy(saved, account)
        }
    }

    fun dismissError(trackKey: String) {
        _active.update { map ->
            if (map[trackKey]?.status == DownloadStatus.FAILED) map - trackKey else map
        }
    }

    fun remove(track: Track) {
        removeAll(listOf(track))
    }

    /** Removes all offline downloads (audio + lyrics) matching [tracks] and cancels matching queued/active jobs. */
    fun removeAll(tracks: List<Track>): Int {
        if (tracks.isEmpty()) return 0
        val (removedCount, trashDirs, jobToCancel) = synchronized(lock) {
            val saved = _downloads.value.downloadIndex()
            val matches = tracks.mapNotNull { saved.downloadFor(it) }.toSet()
            val activeKeysToCancel = _active.value.values
                .filter { progress -> tracks.any { it.matches(progress.track) } }
                .map { it.trackKey }
            if (matches.isNotEmpty()) saveQueue.trySend(Unit)
            if (activeKeysToCancel.isNotEmpty()) {
                activeKeysToCancel.forEach { pending.remove(it) }
                saveQueue.trySend(Unit)
                _active.update { it - activeKeysToCancel.toSet() }
            }
            val workerTrack = activeWorkerTrack
            val workerCancel = if (workerTrack != null && tracks.any { it.matches(workerTrack) }) {
                activeWorkerJob
            } else null
            if (matches.isEmpty()) {
                Triple(0, emptyList<File>(), workerCancel)
            } else {
                _downloads.value = _downloads.value.filterNot { it in matches }
                val trashed = matches.mapNotNull { moveToTrashLocked(it.dirName) }
                // Persist index immediately under lock so a sudden process kill never leaves stale entries.
                persistLocked()
                Triple(matches.size, trashed, workerCancel)
            }
        }
        jobToCancel?.cancel()
        if (trashDirs.isNotEmpty()) {
            scope.launch {
                for (dir in trashDirs) {
                    runCatching { dir.deleteRecursively() }
                }
            }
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

    fun offlineRootDir(): File = offlineRoot

    /**
     * Merges restored portable offline track entries into the download index safely under [lock].
     * Existing full offline copies are preserved; restored entries must have an existing main file.
     */
    suspend fun importOfflineEntries(restoredEntries: List<OfflineTrack>): Int {
        if (restoredEntries.isEmpty()) return 0
        indexReady.first { it }
        val (imported, trashDirs) = synchronized(lock) {
            var count = 0
            val current = _downloads.value.toMutableList()
            for (candidate in restoredEntries) {
                val main = candidate.mainFile?.takeIf { it.isNotBlank() } ?: continue
                val mainFile = File(File(offlineRoot, candidate.dirName), main)
                if (!mainFile.isFile || mainFile.length() <= 0L) continue
                val existingIdx = current.indexOfFirst { it.track.matches(candidate.track) }
                if (existingIdx >= 0) {
                    val existing = current[existingIdx]
                    if (existing.kind == OfflineKind.FULL && !existing.requiresOnlineLicense) continue
                    current[existingIdx] = candidate
                } else {
                    current += candidate
                }
                count++
            }
            if (count == 0) return 0
            val updated = current.sortedByDescending { it.downloadedAt }
            val replaced = indexStore.commitRestore(updated, _downloads)
            val trashed = replaced.mapNotNull { runCatching { moveToTrashLocked(it) }.getOrNull() }
            count to trashed
        }
        if (trashDirs.isNotEmpty()) {
            scope.launch {
                for (dir in trashDirs) {
                    runCatching { dir.deleteRecursively() }
                }
            }
        }
        return imported
    }

    private suspend fun process(track: Track, previous: OfflineTrack?, account: Int?) {
        if (account != currentAccount()) throw IOException("Account changed")
        val previewOnly = previous == null && account == null
        val key = track.stableKey
        if (track.regionUnavailable) {
            throw IOException(com.takt.music.ui.stringsFor(prefs.settings.value.language).notAvailableInRegion)
        }
        updateActive(key) { it?.copy(status = DownloadStatus.RUNNING, progress = 0.05f, message = "Preparing stream") }
        if (previous?.dirName != readyFor(track)?.dirName) {
            return
        }
        if (previous?.requiresOnlineLicense == true) {
            repairDownload(previous)
        } else {
            stageDownload(offlineRoot, { dir ->
                if (previewOnly) savePreview(track, key, dir) else download(track, dir)
            }) { entry ->
                if (account != currentAccount()) throw IOException("Account changed")
                if (previous?.kind == OfflineKind.FULL && !isQualityUpgrade(previous.quality, entry.quality)) {
                    throw IOException("No higher quality available. Kept the original download.")
                }
                commitDownload(entry, previous)
            }
        }
    }

    private suspend fun download(track: Track, dir: File): OfflineTrack {
        val key = track.stableKey
        val account = currentAccount() ?: throw IOException("Sign in to Apple Music")
        if (track.streamableId == null) throw IOException("Full download unavailable")
        val caps = TranscodeCapabilities.current()
        val requested = prefs.settings.value.downloadQuality.effectiveForDevice(
            caps.losslessPlayable, hls.nativeFairPlaySignedIn,
        )
        val declinedGroups = mutableSetOf<String>()
        var first = true
        return bestOfflineCopy(requested) { quality ->
            if (currentAccount() != account) throw IOException("Account changed")
            if (!NetworkState.isOnline(appContext)) throw java.net.ConnectException("Offline")
            if (!first) {
                if (!dir.deleteRecursively() || !dir.mkdirs()) throw IOException("Could not reset the temporary download")
            }
            first = false
            updateActive(key) { it?.copy(progress = 0.05f, message = quality.shortLabel) }
            val catalog = track.playableCatalogId != null
            val transcode = catalog && hls.nativeFairPlaySignedIn && quality.wantsLossless &&
                (caps.preferredOutput != null || (!caps.nativeAlacDecoder && caps.supportsLosslessTranscode))
            if (transcode) {
                saveTranscoded(track, key, dir, quality)
            } else {
                try {
                    saveFull(track, key, dir, quality, declinedGroups)
                } catch (error: com.takt.music.playback.FairPlayOnlyHlsAsset) {
                    if (!catalog || caps.preferredOutput == null ||
                        !(hls.nativeFairPlaySignedIn || hls.refreshNativeFairPlaySignedIn())
                    ) throw error
                    saveTranscoded(track, key, dir, AudioQuality.LOSSLESS, "FairPlay-only track — saved via Native FairPlay")
                }
            }
        }
    }

    private suspend fun saveFull(
        track: Track,
        key: String,
        dir: File,
        quality: AudioQuality,
        declinedGroups: MutableSet<String>,
    ): OfflineTrack {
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
            val artworkUri = cacheOfflineArtwork(track, dir)
            val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val entry = OfflineTrack(
                track = track,
                kind = OfflineKind.FULL,
                dirName = dir.name,
                mainFile = file.name,
                mainPssh = null,
                bytes = bytes,
                note = "Library upload — saved original audio",
                quality = progressive.quality.takeIf { it.hasAnyInfo },
                hasLyrics = hasLyrics,
                artworkUri = artworkUri,
                artworkQuality = if (artworkUri != null) OFFLINE_ARTWORK_SIZE else null,
            )
            return entry
        }
        val prepared = hls.downloadForOffline(
            track, dir, qualityOverride = quality, excludedGroups = declinedGroups,
        ) { fraction, _ ->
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

        if (!prepared.quality.isLossless) {
            // Apple's license server refuses persistent (OFFLINE) Widevine challenges for AAC
            // streams with errorCode -42585 / status -1021. Decrypt the HLS segments with a
            // streaming license instead and store a plain ADTS file that needs no license at all.
            updateActive(key) { it?.copy(progress = 0.86f, message = "Decrypting audio") }
            val result = hls.decryptOfflineAac(
                track = track,
                prepared = prepared,
                workDir = dir,
                outDir = dir,
                outBaseName = "audio",
                onProgress = { fraction, stage ->
                    updateActive(key) {
                        it?.copy(
                            progress = (0.86f + fraction * 0.09f).coerceIn(0.86f, 0.95f),
                            message = stage,
                        )
                    }
                },
            )
            updateActive(key) { it?.copy(progress = 0.95f, message = "Downloading lyrics & info") }
            val hasLyrics = runCatching { lyrics.downloadForOffline(track, dir) }.getOrDefault(false)
            runCatching { repo.fetchSongCredits(track, offlineDir = dir) }
            dir.listFiles()?.filter {
                it.isFile && it.name != result.file.name && it.name != "lyrics.json" &&
                    it.name != MusicRepository.CREDITS_FILE_NAME
            }?.forEach { runCatching { it.delete() } }
            val artworkUri = cacheOfflineArtwork(track, dir)
            return OfflineTrack(
                track = track,
                kind = OfflineKind.FULL,
                dirName = dir.name,
                mainFile = result.file.name,
                mainPssh = null,
                bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                note = prepared.fallbackNote,
                quality = result.quality.takeIf { it.hasAnyInfo },
                hasLyrics = hasLyrics,
                artworkUri = artworkUri,
                artworkQuality = if (artworkUri != null) OFFLINE_ARTWORK_SIZE else null,
            )
        }

        updateActive(key) { it?.copy(progress = 0.86f, message = "Acquiring offline license") }
        val (mainKeySetId, introKeySetId) = try {
            val intro = if (prepared.introFile != null) prepared.introPssh.orEmpty() else null
            requireOfflineLicenses(prepared.mainPssh, intro) { pssh ->
                obtainLicense(adamId, pssh, isLibrary)
            }
        } catch (error: OfflineLicenseFailure) {
            declinedGroups += prepared.quality.group
            throw error
        }

        updateActive(key) { it?.copy(progress = 0.95f, message = "Downloading lyrics & info") }
        val hasLyrics = runCatching { lyrics.downloadForOffline(track, dir) }.getOrDefault(false)
        // Save song credits alongside the offline track so "About song" works offline too.
        runCatching { repo.fetchSongCredits(track, offlineDir = dir) }

        val artworkUri = cacheOfflineArtwork(track, dir)
        val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val entry = OfflineTrack(
            track = track,
            kind = OfflineKind.FULL,
            dirName = dir.name,
            mainFile = prepared.mainFile.name,
            introFile = prepared.introFile?.name,
            mainPssh = prepared.mainPssh,
            introPssh = prepared.introPssh.takeIf { prepared.introFile != null },
            mainKeySetId = mainKeySetId,
            introKeySetId = introKeySetId,
            bytes = bytes,
            note = prepared.fallbackNote,
            quality = prepared.quality.takeIf { it.hasAnyInfo },
            hasLyrics = hasLyrics,
            licenseAdamId = prepared.licenseAdamId.takeIf { it.isNotBlank() },
            licenseIsLibrary = prepared.licenseIsLibrary,
            artworkUri = artworkUri,
            artworkQuality = if (artworkUri != null) OFFLINE_ARTWORK_SIZE else null,
        )
        return entry
    }

    private suspend fun saveTranscoded(
        track: Track,
        key: String,
        dir: File,
        quality: AudioQuality,
        extraNote: String? = null,
    ): OfflineTrack {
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
        val artworkUri = cacheOfflineArtwork(track, dir)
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
            artworkUri = artworkUri,
            artworkQuality = if (artworkUri != null) OFFLINE_ARTWORK_SIZE else null,
        )
        return entry
    }

    private suspend fun savePreview(track: Track, key: String, dir: File): OfflineTrack {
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
        val artworkUri = cacheOfflineArtwork(track, dir)
        val entry = OfflineTrack(
            track = track,
            kind = OfflineKind.PREVIEW,
            dirName = dir.name,
            mainFile = target.name,
            bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
            note = "Preview clip",
            hasLyrics = hasLyrics,
            artworkUri = artworkUri,
            artworkQuality = if (artworkUri != null) OFFLINE_ARTWORK_SIZE else null,
        )
        return entry
    }

    private suspend fun obtainLicense(adamId: String, pssh: String, isLibrary: Boolean): String =
        retryConnection { licenseRequests.withLock { acquireOfflineLicense(adamId, pssh, isLibrary) } }

    private suspend fun acquireOfflineLicense(adamId: String, pssh: String, isLibrary: Boolean): String {
        val psshBytes = AppleHlsResolver.widevineInitData(pssh)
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
            // Ask Media3 to restore the saved license before publishing the local copy.
            val remaining = helper.getLicenseDurationRemainingSec(keySetId)
            if (offlineLicenseExpired(remaining.first, remaining.second)) {
                throw IOException("Offline license or playback period already expired")
            }
            return Base64.encodeToString(keySetId, Base64.NO_WRAP)
        } finally {
            try {
                helper.release()
            } catch (error: Exception) {
                Log.w(TAG, "Could not release offline license helper", error)
            }
        }
    }

    /** Searches Apple Music for song/album covers matching this track's title, artist and album. */
    suspend fun findArtworkCandidates(track: Track): List<ArtworkCandidate> {
        val title = track.title.trim()
        val artist = track.artist.trim()
        val album = track.album.trim()
        val queries = buildList {
            add("$title $artist".trim())
            if (album.isNotBlank()) add("$album $artist".trim())
            if (album.isNotBlank() && album != title) add("$title $album".trim())
        }.filter { it.isNotBlank() }.distinct()

        val candidates = LinkedHashMap<String, ArtworkCandidate>()
        fun addCandidate(url: String?, titleText: String, subtitleText: String) {
            val cleaned = url?.trim().orEmpty()
            if (cleaned.isBlank()) return
            val key = cleaned.substringBefore("{w}").substringBefore("{h}")
            if (key !in candidates) {
                candidates[key] = ArtworkCandidate(
                    url = cleaned,
                    title = titleText.trim(),
                    subtitle = subtitleText.trim(),
                )
            }
        }

        var anySuccess = false
        var lastError: Throwable? = null
        for (query in queries) {
            try {
                val data = repo.search(query)
                anySuccess = true
                data.songs.forEach { song ->
                    addCandidate(
                        url = song.artworkUrl,
                        titleText = song.title,
                        subtitleText = listOf(song.artist, song.album).filter { it.isNotBlank() && it != song.artist }.joinToString(" · ").ifBlank { song.artist },
                    )
                }
                data.albums.forEach { resultAlbum ->
                    addCandidate(
                        url = resultAlbum.artworkUrl,
                        titleText = resultAlbum.title,
                        subtitleText = resultAlbum.artist,
                    )
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                lastError = error
            }
            if (candidates.size >= 18) break
        }
        if (!anySuccess && lastError != null) throw lastError
        return candidates.values.take(30).toList()
    }

    /** Downloads and saves a chosen cover into the offline track folder; returns the local file URI. */
    suspend fun applyCustomArtwork(track: Track, artworkUrl: String): String = withContext(Dispatchers.IO) {
        if (readyFor(track) == null) throw IOException("This song is not saved offline")
        val (bytes, extension) = fetchArtworkBytes(artworkUrl, OFFLINE_ARTWORK_SIZE)
        // Use a timestamped stem so Coil, Artwork, and ArtworkBackdrop's paletteCache immediately
        // recognize the replaced cover as a new URI while saveArtworkBytes cleans up the old file.
        val stem = "cover_${OFFLINE_ARTWORK_SIZE}_${System.currentTimeMillis()}"
        synchronized(lock) {
            val current = readyFor(track) ?: throw IOException("This song is not saved offline")
            val dir = File(offlineRoot, current.dirName)
            if (!dir.exists() && !dir.mkdirs()) throw IOException("Could not open the offline folder")
            val target = saveArtworkBytes(dir, bytes, extension, stem)
            val localUri = Uri.fromFile(target).toString()
            val totalBytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val updatedEntry = current.copy(
                artworkUri = localUri,
                artworkQuality = OFFLINE_ARTWORK_SIZE,
                bytes = totalBytes,
            )
            val updatedList = (_downloads.value.filterNot { it == current } + updatedEntry)
                .sortedByDescending { it.downloadedAt }
            writeIndex(updatedList)
            _downloads.value = updatedList
            localUri
        }
    }

    /**
     * Backfills missing local covers and upgrades older 600px covers to a resolution that stays
     * sharp in the fullscreen player.
     */
    private suspend fun migrateExistingArtwork() {
        val pending = _downloads.value.filter { entry ->
            entry.artworkQuality != OFFLINE_ARTWORK_SIZE && isRemoteArtworkUrl(entry.track.artworkUrl)
        }
        if (pending.isEmpty()) return
        for (batch in pending.chunked(6)) {
            if (!NetworkState.isOnline(appContext)) break
            val updates = coroutineScope {
                batch.map { entry ->
                    async(Dispatchers.IO) {
                        val localUri = migrateArtworkEntry(entry) ?: return@async null
                        entry.track.stableKey to localUri
                    }
                }.awaitAll().filterNotNull().toMap()
            }
            if (updates.isEmpty()) continue
            synchronized(lock) {
                val next = _downloads.value.map { entry ->
                    val localUri = updates[entry.track.stableKey] ?: return@map entry
                    val dir = File(offlineRoot, entry.dirName)
                    val totalBytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                    entry.copy(
                        artworkUri = localUri,
                        artworkQuality = OFFLINE_ARTWORK_SIZE,
                        bytes = totalBytes,
                    )
                }
                _downloads.value = next
                persistLocked()
            }
        }
    }

    private fun isRemoteArtworkUrl(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        if (value.isBlank()) return false
        if (value.startsWith("file:", ignoreCase = true) || value.startsWith("content:", ignoreCase = true)) return false
        return true
    }

    private fun localArtworkFile(uri: String?): File? {
        if (uri.isNullOrBlank()) return null
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return null
        if (!parsed.scheme.equals("file", ignoreCase = true)) return null
        return parsed.path?.let { File(it) }
    }

    private suspend fun migrateArtworkEntry(entry: OfflineTrack): String? {
        val key = entry.track.stableKey
        val dir = File(offlineRoot, entry.dirName)
        if (!dir.exists() || readyFor(entry.track) == null) return null
        val existing = entry.artworkUri
        if (!existing.isNullOrBlank()) {
            if (existing.startsWith("content:", ignoreCase = true)) return existing
            val local = localArtworkFile(existing)
            if (local != null && local.isFile) {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                runCatching { BitmapFactory.decodeFile(local.absolutePath, opts) }
                val maxDim = maxOf(opts.outWidth, opts.outHeight)
                if (maxDim >= 1000) return existing
            }
        }
        val raw = entry.track.artworkUrl?.trim().orEmpty()
        if (raw.isBlank() || !isRemoteArtworkUrl(raw)) return null
        val (bytes, extension) = try {
            fetchArtworkBytes(raw, OFFLINE_ARTWORK_SIZE)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            Log.w(TAG, "Could not migrate artwork for $key: ${error.message}")
            return null
        }
        // Hold [lock] across the existence check and write so deleting the download mid-fetch
        // can never resurrect an orphaned folder on disk.
        return synchronized(lock) {
            val current = _downloads.value.firstOrNull { it.track.stableKey == key } ?: return@synchronized null
            val currentDir = File(offlineRoot, current.dirName)
            if (!currentDir.exists()) return@synchronized null
            val target = saveArtworkBytes(currentDir, bytes, extension, "cover_$OFFLINE_ARTWORK_SIZE")
            Uri.fromFile(target).toString()
        }
    }

    private suspend fun cacheOfflineArtwork(track: Track, dir: File): String? {
        val raw = track.artworkUrl?.trim().orEmpty()
        if (raw.isBlank()) return null
        if (raw.startsWith("file:", ignoreCase = true) || raw.startsWith("content:", ignoreCase = true)) {
            return raw
        }
        return try {
            val (bytes, extension) = fetchArtworkBytes(raw, OFFLINE_ARTWORK_SIZE)
            val target = saveArtworkBytes(dir, bytes, extension, "cover_$OFFLINE_ARTWORK_SIZE")
            Uri.fromFile(target).toString()
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            Log.w(TAG, "Could not cache artwork for ${track.stableKey}: ${error.message}")
            null
        }
    }

    private suspend fun fetchArtworkBytes(artworkUrl: String, size: Int): Pair<ByteArray, String> = withContext(Dispatchers.IO) {
        val resolved = artworkAt(artworkUrl, size)
            ?: throw IOException("Artwork URL is empty")
        val request = Request.Builder()
            .url(resolved)
            .header("User-Agent", AppleAuthManager.DESKTOP_UA)
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Artwork download failed (HTTP ${response.code})")
            val body = response.body
            val bytes = body.bytes()
            if (bytes.isEmpty()) throw IOException("Artwork image was empty")
            if (bytes.size > 15 * 1024 * 1024) throw IOException("Artwork image is too large")
            val extension = when {
                bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                    bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> "png"
                bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                    bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                    bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                    bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte() -> "webp"
                else -> "jpg"
            }
            bytes to extension
        }
    }

    private fun saveArtworkBytes(
        dir: File,
        bytes: ByteArray,
        extension: String,
        stem: String = "cover",
    ): File {
        dir.mkdirs()
        val target = File(dir, "$stem.$extension")
        val temp = File(dir, "$stem.$extension.tmp")
        temp.writeBytes(bytes)
        dir.listFiles()?.forEach { file ->
            val coverFile = file.name.startsWith("cover.") || file.name.startsWith("cover_")
            if (file.isFile && coverFile && file != target && file != temp) {
                runCatching { file.delete() }
            }
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        return target
    }

    private fun enrichTrackFromLocalMetadata(entry: OfflineTrack): OfflineTrack {
        val track = entry.track
        val needsTitle = isApplePlaceholderText(track.title)
        val needsArtist = isApplePlaceholderText(track.artist)
        val needsAlbum = isApplePlaceholderText(track.album)
        if (!needsTitle && !needsArtist && !needsAlbum) return entry
        val file = offlineFile(entry)?.takeIf {
            it.isFile && !it.extension.equals("m3u8", ignoreCase = true)
        } ?: return entry
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val embeddedTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).takeIfMeaningful()
            val embeddedArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).takeIfMeaningful()
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST).takeIfMeaningful()
            val embeddedAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).takeIfMeaningful()
            val nextTrack = track.copy(
                title = if (needsTitle && embeddedTitle != null) embeddedTitle else track.title,
                artist = if (needsArtist && embeddedArtist != null) embeddedArtist else track.artist,
                album = if (needsAlbum && embeddedAlbum != null) embeddedAlbum else track.album,
            )
            if (nextTrack == track) entry else entry.copy(track = nextTrack)
        } catch (_: Exception) {
            entry
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun enrichExistingOfflineMetadata() {
        val snapshot = _downloads.value
        val candidates = snapshot.filter { entry ->
            isApplePlaceholderText(entry.track.title) ||
                isApplePlaceholderText(entry.track.artist) ||
                isApplePlaceholderText(entry.track.album)
        }
        if (candidates.isEmpty()) return
        val updatedByKey = mutableMapOf<String, Track>()
        for (entry in candidates) {
            val enriched = enrichTrackFromLocalMetadata(entry)
            if (enriched.track != entry.track) {
                updatedByKey[entry.track.stableKey] = enriched.track
            }
        }
        if (updatedByKey.isEmpty()) return
        synchronized(lock) {
            val next = _downloads.value.map { entry ->
                val enrichedTrack = updatedByKey[entry.track.stableKey] ?: return@map entry
                entry.copy(track = enrichedTrack)
            }
            _downloads.value = next
            persistLocked()
        }
    }

    private fun commitDownload(entry: OfflineTrack, previous: OfflineTrack?) {
        val enriched = enrichTrackFromLocalMetadata(entry)
        val trash = synchronized(lock) {
            val old = readyFor(entry.track)
            if (old?.dirName != previous?.dirName) throw IOException("Download changed. Please retry.")
            val replacing = old != null && old.dirName != entry.dirName
            val completed = if (old != null && replacing) {
                val dir = File(offlineRoot, entry.dirName)
                val oldCoverFile = localArtworkFile(old.artworkUri)
                val keepOldCover = shouldPreserveOldCover(old, enriched, oldCoverFile)
                val cover = preserveExtras(
                    File(offlineRoot, old.dirName),
                    dir,
                    if (keepOldCover) oldCoverFile else null,
                )
                enriched.copy(
                    artworkUri = cover?.let { Uri.fromFile(it).toString() } ?: enriched.artworkUri,
                    artworkQuality = if (cover != null) old.artworkQuality else enriched.artworkQuality,
                    hasLyrics = enriched.hasLyrics || File(dir, "lyrics.json").isFile,
                    bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                )
            } else enriched
            val updated = (_downloads.value.filterNot { it == old } + completed).sortedByDescending { it.downloadedAt }
            writeIndex(updated)
            _downloads.value = updated
            if (old != null && replacing) runCatching { moveToTrashLocked(old.dirName) }.getOrNull() else null
        }
        trash?.let { scope.launch { runCatching { it.deleteRecursively() } } }
    }

    private suspend fun awaitIndex(): List<OfflineTrack> {
        while (true) {
            try {
                return indexStore.load().also { _indexFailed.value = false }
            } catch (error: Exception) {
                Log.w(TAG, "Waiting for downloads index recovery", error)
                _indexFailed.value = true
                _initialScanComplete.value = true
                retryIndex.receive()
            }
        }
    }

    private fun writeIndex(entries: List<OfflineTrack>) = indexStore.save(entries)

    private fun persistLocked() {
        try {
            writeIndex(_downloads.value)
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

    private fun Throwable.friendlyMessage(): String =
        message?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: "Download failed"

    companion object {
        private const val TAG = "TaktDownload"
        const val OFFLINE_ARTWORK_SIZE = 1200
    }
}
