package com.sonora.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.sonora.music.api.AppleApiException
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.Album
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.transcode.TranscodeCapabilities
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.NetworkState
import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import com.sonora.music.core.artworkAt
import com.sonora.music.data.ListeningHistoryStore
import com.sonora.music.download.DownloadRepository
import com.google.common.util.concurrent.MoreExecutors
import com.sonora.music.ui.stringsFor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface PlaybackOrigin {
    data object None : PlaybackOrigin
    data class PlaylistOrigin(val playlist: Playlist) : PlaybackOrigin
    data class AlbumOrigin(val album: Album) : PlaybackOrigin
    data object LibrarySongsOrigin : PlaybackOrigin
    data class ChartsOrigin(val type: String) : PlaybackOrigin
    data object DownloadsOrigin : PlaybackOrigin
    data object HistoryOrigin : PlaybackOrigin
}

data class NowPlaying(
    val track: Track,
    val sourceLabel: String,
    val isPreview: Boolean = false,
    val isOffline: Boolean = false,
    val quality: AudioQualityInfo? = null,
)

data class PlaybackUiState(
    val nowPlaying: NowPlaying? = null,
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val origin: PlaybackOrigin = PlaybackOrigin.None,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLoading: Boolean = false,
    val loadingProgress: Float? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val shuffleOrder: List<Int> = emptyList(),
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val error: String? = null,
    val licenseConnectionError: Boolean = false,
    val notice: String? = null,
    val tailNoise: TailNoiseOverlay = TailNoiseOverlay(),
    val crossfade: CrossfadeUiState = CrossfadeUiState(),
) {
    private val cursor: Int get() = if (shuffle) shuffleOrder.indexOf(index) else index

    private fun adjacent(step: Int): Int? {
        val position = cursor
        if (position !in queue.indices) return null
        val target = position + step
        val next = when {
            target in queue.indices -> target
            repeatMode == Player.REPEAT_MODE_ALL -> Math.floorMod(target, queue.size)
            else -> return null
        }
        return if (shuffle) shuffleOrder[next] else next
    }

    internal fun adjacentPlayable(step: Int, canPlay: (Track) -> Boolean): Int? {
        val start = cursor
        if (start !in queue.indices || step == 0) return null
        val maxSteps = queue.size
        for (offset in 1..maxSteps) {
            val raw = start + step * offset
            val pos = when {
                raw in queue.indices -> raw
                repeatMode == Player.REPEAT_MODE_ALL -> Math.floorMod(raw, queue.size)
                else -> return null
            }
            if (pos == start && repeatMode != Player.REPEAT_MODE_ALL) return null
            val queueIndex = if (shuffle) shuffleOrder[pos] else pos
            if (canPlay(queue[queueIndex])) return queueIndex
            if (pos == start) return null
        }
        return null
    }

    val nextIndex: Int? get() = adjacent(1)
    val previousIndex: Int? get() = adjacent(-1)
    val hasNext: Boolean get() = nextIndex != null
    val hasPrevious: Boolean get() = canGoBack(positionMs)

    fun canGoBack(position: Long) = previousIndex != null || (nowPlaying != null && position > 3_000L)

    fun upcoming(limit: Int): List<Int> {
        val start = cursor + 1
        if (start !in queue.indices) return emptyList()
        return (start until minOf(start + limit, queue.size)).map { if (shuffle) shuffleOrder[it] else it }
    }

    fun withShuffle(enabled: Boolean): PlaybackUiState {
        val order = if (enabled && index in queue.indices) {
            listOf(index) + queue.indices.filter { it != index }.shuffled()
        } else emptyList()
        return copy(shuffle = enabled, shuffleOrder = order)
    }
}

internal fun savedPreview(entry: OfflineTrack?, file: (OfflineTrack) -> java.io.File?): java.io.File? =
    entry?.takeIf { it.kind == OfflineKind.PREVIEW }?.let(file)?.takeIf { it.isFile && it.length() > 0L }

/** Only an online license request may need to look up a library track in the catalog. */
internal suspend fun OfflineTrack.playbackLicenseId(
    requested: Track,
    lookup: suspend (Track, String, Boolean) -> String,
): String? {
    val id = licenseAdamId?.takeIf { it.isNotBlank() } ?: requested.streamableId ?: track.streamableId
        ?: return null
    return if (requiresOnlineLicense) lookup(requested, id, licenseIsLibrary ?: requested.isLibrary) else id
}

internal fun stopForLicenseConnectionError(drmFailure: Boolean, error: Throwable, online: Boolean): Boolean =
    drmFailure && (!online || NetworkState.isNetworkFailure(error))

/**
 * UI-facing playback controller. Owns the logical queue, resolves each track's Apple Music stream
 * into a MediaItem (full Widevine stream, offline copy, or preview fallback) and drives the Media3
 * MediaController bound to PlaybackService.
 */
@OptIn(UnstableApi::class)
class PlaybackCoordinator(
    context: Context,
    private val sessionStore: SessionStore,
    private val hls: AppleHlsResolver,
    private val downloads: DownloadRepository,
    private val prefs: AppPrefs,
    private val listeningHistory: ListeningHistoryStore? = null,
) {
    private val appContext = context.applicationContext
    internal val auroraRoutes = AuroraRoutes(appContext)
    internal val auroraReading = MutableStateFlow<AuroraReading?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackUiState())
    internal data class AudioOutput(val encoding: Int, val rate: Int, val channels: Int, val offload: Boolean)
    internal interface CrossfadeHost {
        fun prepareStandby(trackKey: String, item: MediaItem, onReady: () -> Unit, onError: (String) -> Unit)
        fun startCrossfade(
            trackKey: String,
            durationMs: Long,
            onProgress: (Float) -> Unit,
            onBeforeSessionSwap: () -> Unit,
            onCompleted: () -> Unit,
            onFallback: () -> Unit,
        ): Boolean
        fun fadeOutActive(durationMs: Long, onCompleted: () -> Unit)
        fun completeCrossfadeNow(): Boolean
        fun cancelCrossfade()
        fun resetActiveVolume()
    }
    internal val supportsEffects = MutableStateFlow(false)
    internal val audioOutput = MutableStateFlow<AudioOutput?>(null)
    internal val audioSettings get() = prefs.settings

    internal fun selectAurora(selected: Boolean) {
        prefs.setSound(audioSettings.value.soundEnhancement.selectAurora(selected))
    }

    internal fun selectAuroraVersion(v2: Boolean) {
        val current = audioSettings.value.soundEnhancement
        val nextAurora = if (current.aurora.tuning.isV2 == v2) current.aurora else current.aurora.switchVersion()
        prefs.setSound(current.copy(aurora = nextAurora.copy(enabled = true), compareDry = false))
    }

    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    @Volatile
    private var crossfadeHost: CrossfadeHost? = null

    internal fun attachCrossfadeHost(host: CrossfadeHost?) {
        crossfadeHost = host
    }

    // List rows only need track and play/pause changes, not position updates.
    val activeTrack = state.map { it.nowPlaying?.track?.stableKey to it.isPlaying }
        .stateIn(scope, SharingStarted.Eagerly, null to false)
    val currentSong = state.map { it.nowPlaying }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private var controller: MediaController? = null
    private val connected = CompletableDeferred<MediaController>()
    private var generation = 0L
    private var loadedFullOnlineKey: String? = null
    private var loadedFullOnlineLossless: Boolean = false
    private var loadedOfflineKey: String? = null
    private var activeLoadJob: Job? = null
    private var progressiveJob: Job? = null
    private var progressiveFailedTrackKey: String? = null
    private var progressiveFailure: String? = null
    private var pendingSeekMs: Long? = null
    private var pendingSeekAtElapsed: Long = 0L
    private var pendingSeekRetryUsed: Boolean = false
    private val pendingSeekActive = MutableStateFlow(false)
    private val listenTracker = ListeningHistoryTracker { track, playedAt ->
        listeningHistory?.recordListen(track, playedAt)
    }

    private data class PreparedNext(
        val queueIndex: Int,
        val track: Track,
        val resolved: Resolved,
        var standbyReady: Boolean = false,
    )

    private var tailScanJob: Job? = null
    private var scannedTail: ScannedAudioTail? = null
    private var scannedTailTrackKey: String? = null
    private var currentLocalFile: File? = null
    private var liveTail: LiveTailSnapshot = LiveTailSnapshot()
    private var lastManualSeekAtElapsed: Long = 0L
    private var standbyResolveJob: Job? = null
    private var preparedNext: PreparedNext? = null
    private var standbyFailedKey: String? = null
    private var transitionInProgress: Boolean = false

    internal fun onLiveTailSnapshot(snapshot: LiveTailSnapshot) {
        scope.launch {
            liveTail = snapshot
            val current = _state.value
            if (transitionInProgress || current.isLoading || current.nowPlaying == null) return@launch
            refreshTailOverlay(current.positionMs, current.durationMs)
            evaluateTransitions(current.positionMs, current.durationMs, SystemClock.elapsedRealtime())
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            listenTracker.onPlayingChanged(isPlaying, SystemClock.elapsedRealtime(), System.currentTimeMillis())
            _state.update { it.copy(isPlaying = isPlaying, isBuffering = if (isPlaying) false else it.isBuffering) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    val duration = controller?.duration?.takeIf { it > 0L }
                    if (duration != null) {
                        _state.value.nowPlaying?.track?.let { listenTracker.updateTrack(it, duration) }
                    }
                    _state.update { it.copy(isBuffering = false, durationMs = duration ?: it.durationMs) }
                }
                Player.STATE_ENDED -> {
                    if (transitionInProgress) return
                    listenTracker.onTrackEnded(SystemClock.elapsedRealtime(), System.currentTimeMillis())
                    _state.update { it.copy(isBuffering = false, isPlaying = false) }
                    scope.launch { handleEnded() }
                }
                Player.STATE_IDLE -> _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val detected = extractAudioQuality(tracks) ?: return
            _state.update { current ->
                val now = current.nowPlaying ?: return@update current
                current.copy(nowPlaying = now.copy(quality = mergeQualityInfo(now.quality, detected)))
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Player error ${error.errorCodeName}: ${error.message}", error)
            pendingSeekMs = null
            pendingSeekRetryUsed = false
            pendingSeekActive.value = false
            val now = _state.value.nowPlaying
            val activeMediaId = controller?.currentMediaItem?.mediaId
            if (now != null && (
                    (activeMediaId != null && activeMediaId != now.track.stableKey) ||
                        (_state.value.isLoading && activeMediaId == null)
                    )
            ) {
                // A stale error from the previous track arrived while the next one was resolving.
                Log.d(TAG, "Ignoring stale player error for $activeMediaId (now ${now.track.stableKey})")
                return
            }
            if (now != null && loadedOfflineKey == now.track.stableKey && now.isOffline && !now.isPreview) {
                val track = now.track
                // Switching to a network preview cannot repair a failed online license check.
                if (stopForLicenseConnectionError(error.errorCodeNameStartsWithDrm(), error, isNetworkAvailable())) {
                    showLicenseConnectionError(track)
                    return
                }
                loadedOfflineKey = null
                launchTrackedLoad { fallbackAfterOfflineError(track, friendlyError(error)) }
                return
            }
            if (now != null) {
                if (loadedFullOnlineKey == now.track.stableKey && loadedFullOnlineLossless && !now.isPreview) {
                    loadedFullOnlineLossless = false
                    val track = now.track
                    val detail = rootMessage(error)
                    launchTrackedLoad { fallbackFromLosslessToHigh(track, detail) }
                    return
                }
                // Any failure while on the full stream (DRM, license HTTP, HLS segment, decoder)
                // falls back to the playable preview clip rather than leaving playback dead-ended.
                val canFallback = loadedFullOnlineKey != null &&
                    loadedFullOnlineKey == now.track.stableKey &&
                    !now.isPreview &&
                    (previewFile(now.track) != null || !now.track.previewUrl.isNullOrBlank())
                if (canFallback) {
                    loadedFullOnlineKey = null
                    loadedFullOnlineLossless = false
                    val track = now.track
                    val detail = rootMessage(error)
                    launchTrackedLoad { fallbackToPreview(track, detail) }
                    return
                }
            }
            loadedFullOnlineKey = null
            loadedFullOnlineLossless = false
            loadedOfflineKey = null
            listenTracker.onPlayingChanged(false, SystemClock.elapsedRealtime(), System.currentTimeMillis())
            _state.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    isLoading = false,
                    error = friendlyError(error),
                )
            }
        }
    }

    init {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { c ->
                    controller = c
                    c.addListener(playerListener)
                    connected.complete(c)
                }.onFailure { error ->
                    Log.e(TAG, "Could not connect to playback service", error)
                    if (!connected.isCompleted) connected.completeExceptionally(error)
                    _state.update {
                        it.copy(error = "Playback service unavailable: ${rootMessage(error)}")
                    }
                }
            },
            MoreExecutors.directExecutor(),
        )
        scope.launch {
            kotlinx.coroutines.flow.combine(
                _state.map { it.isPlaying || it.isBuffering }.distinctUntilChanged(),
                pendingSeekActive,
            ) { activePlayback, seeking -> activePlayback || seeking }
                .distinctUntilChanged()
                .collectLatest { shouldPoll ->
                    if (!shouldPoll) return@collectLatest
                    while (isActive) {
                        val s = prefs.settings.value
                        val fastPoll = transitionInProgress ||
                            s.crossfadeSeconds > 0 ||
                            s.skipTrailingSilenceAndNoise
                        delay(if (fastPoll) 200L else 500L)
                        val c = controller ?: continue
                        val nowElapsed = SystemClock.elapsedRealtime()
                        val rawPosition = c.currentPosition.coerceAtLeast(0L)
                        var reportedPosition = rawPosition
                        val pending = pendingSeekMs
                        if (pending != null) {
                            if (kotlin.math.abs(rawPosition - pending) <= 600L) {
                                pendingSeekMs = null
                                pendingSeekActive.value = false
                            } else {
                                val elapsed = nowElapsed - pendingSeekAtElapsed
                                if (elapsed > 900L && !pendingSeekRetryUsed) {
                                    pendingSeekRetryUsed = true
                                    pendingSeekAtElapsed = nowElapsed
                                    runCatching { c.seekTo(pending) }
                                }
                                if (elapsed > 10000L) {
                                    pendingSeekMs = null
                                    pendingSeekActive.value = false
                                } else {
                                    reportedPosition = pending
                                }
                            }
                        }
                        val duration = c.duration.takeIf { it > 0L }
                        listenTracker.onTick(c.isPlaying, duration ?: 0L, nowElapsed, System.currentTimeMillis())
                        val resolvedDuration = duration ?: _state.value.durationMs
                        _state.update { current ->
                            if (!c.isPlaying && !current.isBuffering && pendingSeekMs == null) {
                                current
                            } else {
                                current.copy(positionMs = reportedPosition, durationMs = resolvedDuration)
                            }
                        }
                        if (c.isPlaying && pendingSeekMs == null && !transitionInProgress) {
                            refreshTailOverlay(reportedPosition, resolvedDuration)
                            evaluateTransitions(reportedPosition, resolvedDuration, nowElapsed)
                        }
                    }
                }
        }
        scope.launch {
            prefs.settings
                .map { it.skipTrailingSilenceAndNoise }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (!enabled) {
                        clearTailAnalysisState()
                    } else {
                        val now = _state.value.nowPlaying?.track
                        val localFile = currentLocalFile
                        if (now != null && localFile != null) {
                            startLocalTailScan(now, localFile, _state.value.durationMs)
                        }
                    }
                }
        }
    }

    private fun isPlayableTrack(track: Track): Boolean =
        !track.regionUnavailable || downloads.readyFor(track) != null

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int,
        origin: PlaybackOrigin = PlaybackOrigin.None,
    ) {
        if (tracks.isEmpty()) return
        val requested = startIndex.coerceIn(0, tracks.lastIndex)
        val index = if (isPlayableTrack(tracks[requested])) {
            requested
        } else {
            val forward = (requested + 1 until tracks.size).firstOrNull { isPlayableTrack(tracks[it]) }
            val backward = (0 until requested).firstOrNull { isPlayableTrack(tracks[it]) }
            forward ?: backward ?: requested
        }
        _state.update {
            it.copy(queue = tracks, index = index, origin = origin, error = null, notice = null, positionMs = 0L)
                .withShuffle(it.shuffle)
        }
        loadIndex(index)
    }

    fun playTrack(
        track: Track,
        contextQueue: List<Track>? = null,
        origin: PlaybackOrigin = PlaybackOrigin.None,
    ) {
        val queue = contextQueue?.takeIf { list -> list.isNotEmpty() && list.any { it.matches(track) } }
            ?: listOf(track)
        val index = queue.indexOfFirst { it.matches(track) }.coerceAtLeast(0)
        playQueue(queue, index, origin = origin)
    }

    fun playFromQueue(index: Int) {
        if (index !in _state.value.queue.indices) return
        loadIndex(index)
    }

    fun togglePlayPause() {
        val c = controller
        val current = _state.value
        if (c == null) return
        if (current.isLoading) return
        if (current.nowPlaying == null) {
            if (current.queue.isNotEmpty()) {
                loadIndex(current.index.coerceAtLeast(0))
            }
            return
        }
        if (current.nowPlaying.isOffline && !current.nowPlaying.isPreview &&
            (c.currentMediaItem == null || c.playerError != null || current.licenseConnectionError)
        ) {
            loadIndex(current.index)
            return
        }
        if (c.isPlaying) {
            if (transitionInProgress) cancelTransitions()
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) {
                val track = current.nowPlaying.track
                val dur = current.durationMs.takeIf { it > 0L } ?: track.durationMs
                listenTracker.startSession(track, dur, SystemClock.elapsedRealtime())
                c.seekTo(0L)
            }
            crossfadeHost?.resetActiveVolume()
            c.play()
        }
    }

    fun next() {
        if (transitionInProgress && crossfadeHost?.completeCrossfadeNow() == true) {
            return
        }
        cancelTransitions()
        _state.value.adjacentPlayable(1, ::isPlayableTrack)?.let(::loadIndex)
    }

    fun previous() {
        val current = _state.value
        val c = controller
        if (transitionInProgress) cancelTransitions()
        if (c != null && c.currentPosition > 3_000L && current.nowPlaying != null) {
            seekTo(0L)
            return
        }
        current.adjacentPlayable(-1, ::isPlayableTrack)?.let(::loadIndex)
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val duration = _state.value.durationMs.takeIf { it > 0L } ?: c.duration.coerceAtLeast(0L)
        val target = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        val nowElapsed = SystemClock.elapsedRealtime()
        lastManualSeekAtElapsed = nowElapsed
        if (transitionInProgress) cancelTransitions()
        liveTail = LiveTailSnapshot()
        pendingSeekMs = target
        pendingSeekAtElapsed = nowElapsed
        pendingSeekRetryUsed = false
        pendingSeekActive.value = true
        c.seekTo(target)
        _state.update { it.copy(positionMs = target) }
        refreshTailOverlay(target, duration)
    }

    /** Updates the artwork shown for a track after the offline cover was changed. */
    fun updateTrackArtwork(track: Track, artworkUrl: String) {
        _state.update { current ->
            val queue = current.queue.map { candidate ->
                if (candidate.matches(track)) candidate.copy(artworkUrl = artworkUrl) else candidate
            }
            val now = current.nowPlaying?.let { playing ->
                if (playing.track.matches(track)) {
                    playing.copy(track = playing.track.copy(artworkUrl = artworkUrl))
                } else {
                    playing
                }
            }
            current.copy(queue = queue, nowPlaying = now)
        }
    }

    fun updateTrackArtwork(trackKey: String, artworkUrl: String) {
        _state.update { current ->
            val queue = current.queue.map { track ->
                if (track.stableKey == trackKey) track.copy(artworkUrl = artworkUrl) else track
            }
            val now = current.nowPlaying?.let { playing ->
                if (playing.track.stableKey == trackKey) {
                    playing.copy(track = playing.track.copy(artworkUrl = artworkUrl))
                } else {
                    playing
                }
            }
            current.copy(queue = queue, nowPlaying = now)
        }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        if (_state.value.shuffle != enabled) {
            _state.update { it.withShuffle(enabled) }
            invalidateStandbyIfNextChanged()
        }
    }

    fun toggleShuffle() {
        _state.update { it.withShuffle(!it.shuffle) }
        invalidateStandbyIfNextChanged()
    }

    fun setRepeatMode(mode: Int) {
        val normalized = when (mode) {
            Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL -> mode
            else -> Player.REPEAT_MODE_OFF
        }
        // Keep ExoPlayer's own repeat mode OFF because it holds a single MediaItem; logical repeat
        // is driven in handleEnded()/nextIndex so queue advancement always works.
        if (_state.value.repeatMode != normalized) {
            _state.update { it.copy(repeatMode = normalized) }
            invalidateStandbyIfNextChanged()
        }
    }

    fun cycleRepeat() {
        val next = when (_state.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        setRepeatMode(next)
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null, licenseConnectionError = false) }
    }

    /** Stops active playback and clears the current track & queue (closing the miniplayer). */
    fun stopAndClear() {
        ++generation
        activeLoadJob?.cancel()
        activeLoadJob = null
        stopProgressiveJob()
        cancelTransitions()
        clearTailAnalysisState()
        currentLocalFile = null
        val c = controller
        if (c != null) {
            try {
                c.stop()
            } catch (_: Throwable) {
            }
            try {
                c.clearMediaItems()
            } catch (_: Throwable) {
            }
        }
        loadedFullOnlineKey = null
        loadedFullOnlineLossless = false
        loadedOfflineKey = null
        pendingSeekMs = null
        pendingSeekRetryUsed = false
        pendingSeekActive.value = false
        listenTracker.clear()
        _state.update { current ->
            PlaybackUiState(
                shuffle = current.shuffle,
                repeatMode = current.repeatMode,
            )
        }
    }

    private fun showLicenseConnectionError(track: Track) {
        _state.update {
            it.copy(
                isLoading = false, isBuffering = false, isPlaying = false, loadingProgress = null,
                nowPlaying = it.nowPlaying?.takeIf { now -> now.isOffline }
                    ?: NowPlaying(offlineAwareTrack(track), "Downloaded", isOffline = true),
                error = null, notice = null, licenseConnectionError = true,
            )
        }
    }

    private suspend fun awaitController(): MediaController = connected.await()

    private fun loadIndex(index: Int) {
        val snapshot = _state.value
        if (index !in snapshot.queue.indices) return
        val track = snapshot.queue[index]
        val token = ++generation
        activeLoadJob?.cancel()
        activeLoadJob = null
        stopProgressiveJob()
        cancelTransitions()
        clearTailAnalysisState()
        currentLocalFile = null
        crossfadeHost?.resetActiveVolume()
        val c = controller
        if (c != null) {
            runCatching { c.stop() }
            runCatching { c.clearMediaItems() }
        }
        loadedFullOnlineKey = null
        loadedFullOnlineLossless = false
        loadedOfflineKey = null
        pendingSeekMs = null
        pendingSeekRetryUsed = false
        pendingSeekActive.value = false
        listenTracker.clear()
        _state.update {
            it.copy(
                index = index,
                isLoading = true,
                isBuffering = true,
                isPlaying = false,
                loadingProgress = null,
                error = null,
                licenseConnectionError = false,
                notice = null,
                positionMs = 0L,
                durationMs = track.durationMs,
                nowPlaying = NowPlaying(offlineAwareTrack(track), "Preparing…"),
                tailNoise = TailNoiseOverlay(),
                crossfade = CrossfadeUiState(),
            )
        }
        activeLoadJob = scope.launch { playIndex(index, token) }
    }

    private fun launchTrackedLoad(block: suspend () -> Unit) {
        activeLoadJob?.cancel()
        activeLoadJob = scope.launch { block() }
    }

    private fun stopProgressiveJob() {
        progressiveJob?.cancel()
        progressiveJob = null
        progressiveFailedTrackKey = null
        progressiveFailure = null
    }

    private suspend fun playIndex(index: Int, myGeneration: Long) {
        downloads.initialScanComplete.first { it }
        val snapshot = _state.value
        if (index !in snapshot.queue.indices) return
        val track = snapshot.queue[index]
        if (downloads.readyFor(track)?.requiresOnlineLicense == true && !isNetworkAvailable()) {
            showLicenseConnectionError(track)
            return
        }
        val resolved = try {
            resolve(track)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            if (myGeneration == generation) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = false,
                        loadingProgress = null,
                        nowPlaying = NowPlaying(offlineAwareTrack(track), "Unavailable"),
                        error = friendlyError(error),
                    )
                }
            }
            return
        }
        if (myGeneration != generation) return
        val c = try {
            awaitController()
        } catch (error: Throwable) {
            if (myGeneration == generation) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = false,
                        loadingProgress = null,
                        error = "Playback service unavailable: ${rootMessage(error)}",
                    )
                }
            }
            return
        }
        if (myGeneration != generation) return
        val displayTrack = offlineAwareTrack(track)
        currentLocalFile = resolved.localFile
        listenTracker.startSession(displayTrack, track.durationMs, SystemClock.elapsedRealtime())
        crossfadeHost?.resetActiveVolume()
        c.setMediaItem(resolved.item)
        c.prepare()
        c.play()
        loadedFullOnlineKey = if (resolved.usedFullOnline) track.stableKey else null
        loadedFullOnlineLossless = resolved.usedFullOnline && resolved.quality?.isLossless == true
        loadedOfflineKey = if (resolved.isOffline && !resolved.isPreview) track.stableKey else null
        _state.update {
            it.copy(
                isLoading = false,
                loadingProgress = null,
                nowPlaying = NowPlaying(
                    track = displayTrack,
                    sourceLabel = resolved.sourceLabel,
                    isPreview = resolved.isPreview,
                    isOffline = resolved.isOffline,
                    quality = resolved.quality,
                ),
                notice = resolved.notice,
            )
        }
        if (prefs.settings.value.skipTrailingSilenceAndNoise && resolved.localFile != null) {
            startLocalTailScan(displayTrack, resolved.localFile, track.durationMs)
        }
    }

    private fun clearTailAnalysisState() {
        tailScanJob?.cancel()
        tailScanJob = null
        scannedTail = null
        scannedTailTrackKey = null
        liveTail = LiveTailSnapshot()
        if (_state.value.tailNoise != TailNoiseOverlay()) {
            _state.update { it.copy(tailNoise = TailNoiseOverlay()) }
        }
    }

    private fun startLocalTailScan(track: Track, file: File, knownDurationMs: Long) {
        tailScanJob?.cancel()
        scannedTail = null
        scannedTailTrackKey = null
        val trackKey = track.stableKey
        val scanGen = generation
        tailScanJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                scanLocalAudioTail(file, knownDurationMs)
            }
            if (scanGen != generation) return@launch
            if (_state.value.nowPlaying?.track?.stableKey != trackKey) return@launch
            scannedTail = result
            scannedTailTrackKey = trackKey
            val current = _state.value
            refreshTailOverlay(current.positionMs, result?.durationMs?.takeIf { it > 0L } ?: current.durationMs)
        }
    }

    private fun refreshTailOverlay(positionMs: Long, durationMs: Long) {
        val current = _state.value
        val activeKey = current.nowPlaying?.track?.stableKey
        val activeScan = if (activeKey != null && activeKey == scannedTailTrackKey) scannedTail else null
        val overlay = computeTailNoiseOverlay(
            skipEnabled = prefs.settings.value.skipTrailingSilenceAndNoise,
            durationMs = durationMs,
            positionMs = positionMs,
            scannedTail = activeScan,
            liveTail = liveTail,
        )
        if (current.tailNoise != overlay) {
            _state.update { it.copy(tailNoise = overlay) }
        }
    }

    internal fun onPlaybackInterrupted() {
        if (transitionInProgress) cancelTransitions()
    }

    private fun cancelTransitions() {
        transitionInProgress = false
        standbyResolveJob?.cancel()
        standbyResolveJob = null
        preparedNext = null
        standbyFailedKey = null
        crossfadeHost?.cancelCrossfade()
        if (_state.value.crossfade.active) {
            _state.update { it.copy(crossfade = CrossfadeUiState()) }
        }
    }

    private fun invalidateStandbyIfNextChanged() {
        if (transitionInProgress) return
        val nextIdx = _state.value.adjacentPlayable(1, ::isPlayableTrack)
        val nextTrack = nextIdx?.let { _state.value.queue.getOrNull(it) }
        if (preparedNext != null && preparedNext?.track?.stableKey != nextTrack?.stableKey) {
            standbyResolveJob?.cancel()
            standbyResolveJob = null
            preparedNext = null
            standbyFailedKey = null
            crossfadeHost?.cancelCrossfade()
        }
    }

    private fun ensureStandbyPrepared(nextIndex: Int) {
        val host = crossfadeHost ?: return
        val nextTrack = _state.value.queue.getOrNull(nextIndex) ?: return
        val nextKey = nextTrack.stableKey
        if (preparedNext?.track?.stableKey == nextKey && preparedNext?.queueIndex == nextIndex) return
        if (standbyFailedKey == nextKey) return
        if (standbyResolveJob?.isActive == true) return
        if (downloads.readyFor(nextTrack)?.requiresOnlineLicense == true && !isNetworkAvailable()) return

        val genAtStart = generation
        standbyResolveJob = scope.launch {
            val resolved = try {
                resolve(nextTrack, forStandby = true)
            } catch (_: Throwable) {
                null
            }
            if (genAtStart != generation || transitionInProgress) return@launch
            // Standby resolution skips some full-track paths. Defer any preview to normal loading.
            if (resolved == null || resolved.isPreview) {
                standbyFailedKey = nextKey
                return@launch
            }
            val prep = PreparedNext(queueIndex = nextIndex, track = nextTrack, resolved = resolved)
            preparedNext = prep
            host.prepareStandby(
                trackKey = nextKey,
                item = resolved.item,
                onReady = {
                    if (preparedNext === prep) prep.standbyReady = true
                },
                onError = {
                    if (preparedNext === prep) {
                        preparedNext = null
                        standbyFailedKey = nextKey
                    }
                },
            )
        }
    }

    private fun evaluateTransitions(positionMs: Long, durationMs: Long, nowElapsed: Long) {
        if (transitionInProgress) return
        val current = _state.value
        val currentTrack = current.nowPlaying?.track ?: return
        if (!current.isPlaying || current.isLoading || current.isBuffering || durationMs <= 0L) return
        if (current.repeatMode == Player.REPEAT_MODE_ONE) return
        val nextIndex = current.adjacentPlayable(1, ::isPlayableTrack) ?: return
        val nextTrack = current.queue.getOrNull(nextIndex) ?: return

        val settings = prefs.settings.value
        val crossfadeMs = effectiveCrossfadeDurationMs(settings.crossfadeSeconds, durationMs)
        val skipNoise = settings.skipTrailingSilenceAndNoise
        if (crossfadeMs <= 0L && !skipNoise) return

        val activeScan = if (skipNoise && scannedTailTrackKey == currentTrack.stableKey) scannedTail else null
        val effectiveEndMs = activeScan?.tailStartMs?.coerceAtMost(durationMs) ?: durationMs

        val shouldPrepare = positionMs >= (effectiveEndMs - crossfadeMs - STANDBY_PREPARE_LEAD_MS) ||
            (skipNoise && activeScan == null && positionMs >= maxOf(durationMs - 30_000L, (durationMs * 0.65).toLong()))
        if (shouldPrepare) {
            ensureStandbyPrepared(nextIndex)
        }

        val elapsedSinceSeek = nowElapsed - lastManualSeekAtElapsed
        val readyPrep = preparedNext?.takeIf {
            it.standbyReady && it.queueIndex == nextIndex && it.track.stableKey == nextTrack.stableKey
        }

        // 1) Scheduled crossfade window (ending at true musical end if tail pre-scan found noise/silence).
        if (crossfadeMs > 0L && elapsedSinceSeek >= MANUAL_SEEK_GRACE_MS) {
            val triggerAt = (effectiveEndMs - crossfadeMs).coerceAtLeast(3_000L)
            if (positionMs >= triggerAt) {
                val fadeMs = if (activeScan != null) {
                    crossfadeMs
                } else {
                    minOf(crossfadeMs, (durationMs - positionMs).coerceAtLeast(800L))
                }
                if (readyPrep != null) {
                    beginCrossfadeTo(readyPrep, fadeMs)
                    return
                }
                if (activeScan != null && positionMs >= activeScan.tailStartMs) {
                    beginMicroFadeAdvance(nextIndex)
                    return
                }
            }
        }

        // 2) Pre-scanned silence/white-noise tail cutoff when crossfade is off.
        if (crossfadeMs == 0L && skipNoise && activeScan != null &&
            elapsedSinceSeek >= MANUAL_SEEK_GRACE_MS && positionMs >= activeScan.tailStartMs
        ) {
            if (readyPrep != null) {
                beginCrossfadeTo(readyPrep, MICRO_FADEOUT_MS)
            } else {
                beginMicroFadeAdvance(nextIndex)
            }
            return
        }

        // 3) Live real-time PCM silence/white-noise cutoff (covers online & DRM streams too).
        if (activeScan == null && shouldTriggerLiveTailCutoff(
                skipEnabled = skipNoise,
                hasNext = true,
                isPlaying = current.isPlaying,
                durationMs = durationMs,
                positionMs = positionMs,
                elapsedSinceManualSeekMs = elapsedSinceSeek,
                liveTail = liveTail,
            )
        ) {
            val fadeMs = if (crossfadeMs > 0L) {
                minOf(crossfadeMs, (durationMs - positionMs).coerceAtLeast(1_500L), 4_000L)
            } else {
                MICRO_FADEOUT_MS
            }
            if (readyPrep != null) {
                beginCrossfadeTo(readyPrep, fadeMs)
            } else {
                beginMicroFadeAdvance(nextIndex)
            }
        }
    }

    private fun beginCrossfadeTo(prep: PreparedNext, durationMs: Long) {
        val host = crossfadeHost ?: return
        if (transitionInProgress) return
        transitionInProgress = true
        val incomingTrack = offlineAwareTrack(prep.track)
        val genAtStart = generation
        val started = host.startCrossfade(
            trackKey = prep.track.stableKey,
            durationMs = durationMs,
            onProgress = { progress ->
                if (genAtStart != generation || !transitionInProgress) return@startCrossfade
                _state.update {
                    it.copy(
                        crossfade = CrossfadeUiState(
                            active = true,
                            progress = progress,
                            incomingTitle = incomingTrack.title,
                            incomingArtist = incomingTrack.artist,
                            durationMs = durationMs,
                        ),
                    )
                }
            },
            onBeforeSessionSwap = {
                if (genAtStart != generation) return@startCrossfade
                listenTracker.onTrackEnded(SystemClock.elapsedRealtime(), System.currentTimeMillis())
                listenTracker.startSession(incomingTrack, incomingTrack.durationMs, SystemClock.elapsedRealtime())
                preparedNext = null
                standbyFailedKey = null
                standbyResolveJob?.cancel()
                standbyResolveJob = null
                clearTailAnalysisState()
                currentLocalFile = prep.resolved.localFile
                loadedFullOnlineKey = if (prep.resolved.usedFullOnline) prep.track.stableKey else null
                loadedFullOnlineLossless = prep.resolved.usedFullOnline && prep.resolved.quality?.isLossless == true
                loadedOfflineKey = if (prep.resolved.isOffline && !prep.resolved.isPreview) prep.track.stableKey else null
                _state.update {
                    it.copy(
                        index = prep.queueIndex,
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = true,
                        loadingProgress = null,
                        error = null,
                        licenseConnectionError = false,
                        notice = prep.resolved.notice,
                        positionMs = 0L,
                        durationMs = incomingTrack.durationMs,
                        nowPlaying = NowPlaying(
                            track = incomingTrack,
                            sourceLabel = prep.resolved.sourceLabel,
                            isPreview = prep.resolved.isPreview,
                            isOffline = prep.resolved.isOffline,
                            quality = prep.resolved.quality,
                        ),
                        tailNoise = TailNoiseOverlay(),
                        crossfade = CrossfadeUiState(),
                    )
                }
            },
            onCompleted = {
                transitionInProgress = false
                if (genAtStart == generation &&
                    prefs.settings.value.skipTrailingSilenceAndNoise &&
                    prep.resolved.localFile != null
                ) {
                    startLocalTailScan(incomingTrack, prep.resolved.localFile, incomingTrack.durationMs)
                }
            },
            onFallback = {
                transitionInProgress = false
                preparedNext = null
                standbyFailedKey = prep.track.stableKey
                _state.update { it.copy(crossfade = CrossfadeUiState()) }
                // The normal end callback is ignored while an overlap owns the transition.
                if (genAtStart == generation && controller?.playbackState == Player.STATE_ENDED) {
                    scope.launch { handleEnded() }
                }
            },
        )
        if (!started) {
            transitionInProgress = false
        }
    }

    private fun beginMicroFadeAdvance(nextIndex: Int) {
        if (transitionInProgress) return
        val host = crossfadeHost
        if (host == null) {
            loadIndex(nextIndex)
            return
        }
        transitionInProgress = true
        val genAtStart = generation
        host.fadeOutActive(MICRO_FADEOUT_MS) {
            transitionInProgress = false
            if (genAtStart == generation) {
                loadIndex(nextIndex)
            }
        }
    }

    private suspend fun fallbackFromLosslessToHigh(track: Track, detail: String) {
        val myGeneration = ++generation
        stopProgressiveJob()
        _state.update { it.copy(isLoading = true, isBuffering = true, loadingProgress = null, error = null) }
        val resolved = try {
            resolve(track, ignoreOffline = true, qualityOverride = AudioQuality.HIGH)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            if (myGeneration == generation) {
                if (previewFile(track) != null || !track.previewUrl.isNullOrBlank()) {
                    fallbackToPreview(track, detail)
                } else {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isBuffering = false,
                            isPlaying = false,
                            nowPlaying = NowPlaying(offlineAwareTrack(track), "Unavailable"),
                            error = friendlyError(error),
                        )
                    }
                }
            }
            return
        }
        if (myGeneration != generation) return
        val c = try {
            awaitController()
        } catch (error: Throwable) {
            if (myGeneration == generation) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = false,
                        error = "Playback service unavailable: ${rootMessage(error)}",
                    )
                }
            }
            return
        }
        if (myGeneration != generation) return
        c.setMediaItem(resolved.item)
        c.prepare()
        c.play()
        loadedFullOnlineKey = if (resolved.usedFullOnline) track.stableKey else null
        loadedFullOnlineLossless = false
        loadedOfflineKey = null
        _state.update {
            it.copy(
                isLoading = false,
                nowPlaying = NowPlaying(
                    track = offlineAwareTrack(track),
                    sourceLabel = resolved.sourceLabel,
                    isPreview = resolved.isPreview,
                    isOffline = resolved.isOffline,
                    quality = resolved.quality,
                ),
                notice = resolved.notice ?: "Lossless stream failed ($detail) — playing ${resolved.quality?.shortTag() ?: resolved.sourceLabel}",
            )
        }
    }

    private suspend fun fallbackAfterOfflineError(track: Track, detail: String) {
        val myGeneration = ++generation
        stopProgressiveJob()
        _state.update { it.copy(isLoading = true, isBuffering = true, loadingProgress = null, error = null) }
        val resolved = try {
            resolve(track, ignoreOffline = true)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            if (myGeneration == generation) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = false,
                        nowPlaying = NowPlaying(offlineAwareTrack(track), "Unavailable"),
                        error = friendlyError(error),
                    )
                }
            }
            return
        }
        if (myGeneration != generation) return
        val c = try {
            awaitController()
        } catch (error: Throwable) {
            if (myGeneration == generation) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = false,
                        error = "Playback service unavailable: ${rootMessage(error)}",
                    )
                }
            }
            return
        }
        if (myGeneration != generation) return
        c.setMediaItem(resolved.item)
        c.prepare()
        c.play()
        loadedFullOnlineKey = if (resolved.usedFullOnline) track.stableKey else null
        loadedFullOnlineLossless = resolved.usedFullOnline && resolved.quality?.isLossless == true
        loadedOfflineKey = null
        _state.update {
            it.copy(
                isLoading = false,
                nowPlaying = NowPlaying(
                    track = offlineAwareTrack(track),
                    sourceLabel = resolved.sourceLabel,
                    isPreview = resolved.isPreview,
                    isOffline = resolved.isOffline,
                    quality = resolved.quality,
                ),
                notice = "Offline playback failed ($detail) — using ${resolved.sourceLabel.lowercase()}",
            )
        }
    }

    private fun previewFile(track: Track) = savedPreview(downloads.readyFor(track), downloads::offlineFile)

    private suspend fun fallbackToPreview(track: Track, detail: String) {
        val local = previewFile(track)
        val uri = local?.let(Uri::fromFile) ?: track.previewUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (uri == null) {
            _state.update { it.copy(isPlaying = false, isBuffering = false, isLoading = false, error = detail) }
            return
        }
        val myGeneration = ++generation
        stopProgressiveJob()
        _state.update { it.copy(isLoading = true, isBuffering = true, loadingProgress = null, error = null) }
        val item = buildMediaItem(track, uri)
        val c = try {
            awaitController()
        } catch (error: Throwable) {
            if (myGeneration == generation) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = false,
                        error = "Playback service unavailable: ${rootMessage(error)}",
                    )
                }
            }
            return
        }
        if (myGeneration != generation) return
        loadedFullOnlineKey = null
        loadedOfflineKey = null
        c.setMediaItem(item)
        c.prepare()
        c.play()
        _state.update {
            it.copy(
                isLoading = false,
                nowPlaying = NowPlaying(
                    offlineAwareTrack(track), if (local != null) "Offline preview" else "Preview clip",
                    isPreview = true, isOffline = local != null,
                ),
                notice = "Full playback failed ($detail) — playing preview clip",
            )
        }
    }

    private suspend fun handleEnded() {
        val current = _state.value
        if (current.queue.isEmpty()) return
        if (progressiveFailedTrackKey != null &&
            current.nowPlaying?.track?.stableKey == progressiveFailedTrackKey
        ) {
            val message = progressiveFailure ?: "Native FairPlay stream ended early"
            progressiveFailedTrackKey = null
            progressiveFailure = null
            _state.update { it.copy(isPlaying = false, isBuffering = false, error = message) }
            return
        }
        if (current.repeatMode == Player.REPEAT_MODE_ONE) {
            val c = controller
            if (c != null) {
                current.nowPlaying?.track?.let { repeatedTrack ->
                    val dur = current.durationMs.takeIf { it > 0L } ?: repeatedTrack.durationMs
                    listenTracker.startSession(repeatedTrack, dur, SystemClock.elapsedRealtime())
                }
                c.seekTo(0L)
                c.prepare()
                c.play()
            }
            return
        }
        val next = current.adjacentPlayable(1, ::isPlayableTrack)
        if (next != null) loadIndex(next)
        else _state.update { it.copy(isPlaying = false) }
    }

    private data class Resolved(
        val item: MediaItem,
        val sourceLabel: String,
        val isPreview: Boolean = false,
        val isOffline: Boolean = false,
        val usedFullOnline: Boolean = false,
        val quality: AudioQualityInfo? = null,
        val notice: String? = null,
        val localFile: File? = null,
    )

    private suspend fun resolve(
        track: Track,
        ignoreOffline: Boolean = false,
        qualityOverride: AudioQuality? = null,
        forStandby: Boolean = false,
    ): Resolved {
        if (track.regionUnavailable && downloads.readyFor(track) == null) {
            throw IOException(stringsFor(prefs.settings.value.language).notAvailableInRegion)
        }
        var savedPreviewFile: java.io.File? = null
        val offline = downloads.readyFor(track)?.takeUnless { ignoreOffline && it.kind == OfflineKind.FULL }
        if (offline != null) {
            downloads.ensureOfflinePlaylist(offline)
            val file = downloads.offlineFile(offline)
            if (file != null) {
                if (offline.kind == OfflineKind.PREVIEW) {
                    // A saved preview shouldn't permanently block full streaming. When signed in
                    // and online, try the full stream first and keep this preview as the fallback.
                    val canTryFull = sessionStore.current != null &&
                        track.streamableId != null &&
                        isNetworkAvailable()
                    if (!canTryFull) {
                        return Resolved(
                            item = buildMediaItem(track, Uri.fromFile(file)),
                            sourceLabel = "Offline preview",
                            isPreview = true,
                            isOffline = true,
                            quality = offline.quality,
                        )
                    }
                    savedPreviewFile = file
                } else {
                val mainPssh = offline.mainPssh
                if (mainPssh.isNullOrBlank()) {
                    // Plain local download (on-device FLAC/WAV transcode or uploaded progressive file).
                    return Resolved(
                        item = buildMediaItem(track, Uri.fromFile(file)),
                        sourceLabel = "Offline",
                        isOffline = true,
                        quality = offline.quality,
                        localFile = file,
                    )
                }
                val mainKeySet = offline.mainKeySetId?.takeIf { it.isNotBlank() }?.let { decodeBase64(it) }
                val licenseIsLibrary = offline.licenseIsLibrary ?: track.isLibrary
                val adamId = offline.playbackLicenseId(track, hls::resolveLicenseAdamId)
                if (adamId != null) {
                    val drmBuilder = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                        .setLicenseUri(AppleWidevineDrmCallback.licenseUri(adamId, mainPssh, licenseIsLibrary))
                    if (mainKeySet != null) {
                        drmBuilder.setKeySetId(mainKeySet)
                    }
                    val drm = drmBuilder.build()
                    val extras = Bundle().apply {
                        offline.introFile?.let {
                            putString(
                                AppleWidevineDrmCallback.EXTRA_INTRO_URI,
                                Uri.fromFile(java.io.File(file.parentFile, it)).toString(),
                            )
                        }
                        offline.introPssh?.let { putString(AppleWidevineDrmCallback.EXTRA_INTRO_PSSH, it) }
                        offline.introKeySetId?.let { putString(AppleWidevineDrmCallback.EXTRA_INTRO_KEYSET_ID, it) }
                    }
                    return Resolved(
                        item = buildMediaItem(track, Uri.fromFile(file), drm, extras),
                        sourceLabel = if (offline.requiresOnlineLicense) "Downloaded" else "Offline",
                        isOffline = true,
                        quality = offline.quality,
                    )
                }
                }
            }
        }

        val session = sessionStore.current
        val catalogId = track.streamableId
        if (session != null && catalogId != null) {
            val requested = qualityOverride ?: prefs.settings.value.streamingQuality
            if (track.playableCatalogId == null) {
                val progressive = runCatching { hls.progressiveAsset(track) }.getOrNull()
                if (progressive != null) {
                    return Resolved(
                        item = buildMediaItem(track, Uri.parse(progressive.url)),
                        sourceLabel = "Streaming",
                        usedFullOnline = true,
                        quality = progressive.quality.takeIf { it.hasAnyInfo },
                    )
                }
            }
            val caps = TranscodeCapabilities.current()
            var extraNote: String? = null
            var streamQualityOverride: AudioQuality? = qualityOverride
            var nativeAttempted = false
            var nativeCatalogUnavailable = false
            var nativeInitialError: Throwable? = null
            val nativeTranscode = hls.nativeFairPlaySignedIn && caps.preferredOutput != null
            val canTranscodeLossless = hls.nativeFairPlaySignedIn &&
                (nativeTranscode || (!caps.nativeAlacDecoder && caps.supportsLosslessTranscode))
            if (qualityOverride == null && requested.wantsLossless && canTranscodeLossless) {
                nativeAttempted = true
                if (caps.preferredOutput != null || caps.supportsLosslessTranscode) {
                    val cached = runCatching { hls.cachedTranscoded(track, requested) }.getOrNull()
                    if (cached != null) {
                        return Resolved(
                            item = buildMediaItem(track, Uri.fromFile(cached.file)),
                            sourceLabel = "Streaming",
                            usedFullOnline = true,
                            quality = cached.quality,
                            notice = cached.fallbackNote,
                            localFile = cached.file,
                        )
                    }
                    if (forStandby) {
                        throw kotlinx.coroutines.CancellationException("Standby skips uncached progressive transcode")
                    }
                    val genAtStart = generation
                    val updateProgress: (Float, String) -> Unit = { fraction, stage ->
                        if (generation == genAtStart) {
                            val clamped = fraction.coerceIn(0f, 1f)
                            val percent = (clamped * 100f).toInt().coerceIn(0, 100)
                            _state.update { current ->
                                val now = current.nowPlaying
                                if (current.isLoading && now != null && now.track.stableKey == track.stableKey) {
                                    current.copy(
                                        loadingProgress = clamped,
                                        nowPlaying = now.copy(sourceLabel = "$stage $percent%"),
                                    )
                                } else current
                            }
                        }
                    }
                    val ready = CompletableDeferred<TranscodedAudio?>()
                    stopProgressiveJob()
                    val streamJob = scope.launch {
                        try {
                            val finalAudio = hls.transcodeOnline(
                                track = track,
                                quality = requested,
                                onProgress = updateProgress,
                                isCancelled = { generation != genAtStart },
                                onPlayableReady = { audio ->
                                    if (generation == genAtStart && !ready.isCompleted) ready.complete(audio)
                                },
                            )
                            if (!ready.isCompleted) ready.complete(finalAudio)
                        } catch (cancel: kotlinx.coroutines.CancellationException) {
                            if (!ready.isCompleted) ready.completeExceptionally(cancel)
                        } catch (error: Throwable) {
                            if (!ready.isCompleted) {
                                ready.completeExceptionally(error)
                            } else if (generation == genAtStart) {
                                val detail = shortReason(error)
                                progressiveFailedTrackKey = track.stableKey
                                progressiveFailure = "Native FairPlay stream ended early ($detail)"
                                _state.update { current ->
                                    val now = current.nowPlaying
                                    if (now != null && now.track.stableKey == track.stableKey) {
                                        current.copy(notice = progressiveFailure)
                                    } else current
                                }
                            }
                        }
                    }
                    progressiveJob = streamJob
                    val transcoded = try {
                        ready.await()
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (error: Throwable) {
                        if (error is NativeCatalogUnavailable) {
                            nativeCatalogUnavailable = true
                            Log.i(TAG, "Skipping lossless transcode; track is outside the native account storefront")
                        } else {
                            nativeInitialError = error
                            Log.w(TAG, "Lossless transcode failed; falling back to AAC", error)
                            extraNote = if (error is LosslessLicenseUnavailable) {
                                val reason = error.message.orEmpty()
                                if (reason.startsWith("Apple Web API does not issue Widevine keys for ALAC")) {
                                    "Apple Web API does not issue Widevine keys for ALAC — playing AAC 256 kbps"
                                } else {
                                    "${reason.ifBlank { "Lossless license unavailable" }} — playing AAC 256 kbps"
                                }
                            } else {
                                "Lossless transcode failed (${shortReason(error)}) — playing AAC 256 kbps"
                            }
                        }
                        streamQualityOverride = AudioQuality.HIGH
                        null
                    }
                    if (generation != genAtStart) throw kotlinx.coroutines.CancellationException("Superseded")
                    if (transcoded != null) {
                        return Resolved(
                            item = buildMediaItem(track, Uri.fromFile(transcoded.file)),
                            sourceLabel = "Streaming",
                            usedFullOnline = true,
                            quality = transcoded.quality,
                            notice = transcoded.fallbackNote,
                        )
                    }
                    if (extraNote == null && !nativeCatalogUnavailable) {
                        extraNote = "Apple offered no Widevine ALAC stream — playing AAC 256 kbps"
                        streamQualityOverride = AudioQuality.HIGH
                    }
                } else {
                    extraNote = "Lossless transcode is not supported on this device — using AAC 256 kbps"
                    streamQualityOverride = AudioQuality.HIGH
                }
            }
            val prepared = runCatching { hls.prepareOnline(track, qualityOverride = streamQualityOverride) }
            val stream = prepared.getOrNull()
            if (stream != null) {
                val drm = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                    .setLicenseUri(
                        AppleWidevineDrmCallback.licenseUri(
                            stream.licenseAdamId.ifBlank { catalogId },
                            stream.mainPssh,
                            stream.licenseIsLibrary,
                        ),
                    )
                    .build()
                val extras = Bundle().apply {
                    stream.introUri?.let { putString(AppleWidevineDrmCallback.EXTRA_INTRO_URI, it.toString()) }
                    stream.introPssh?.let { putString(AppleWidevineDrmCallback.EXTRA_INTRO_PSSH, it) }
                }
                return Resolved(
                    item = buildMediaItem(track, stream.mainUri, drm, extras),
                    sourceLabel = "Streaming",
                    usedFullOnline = true,
                    quality = stream.quality.takeIf { it.hasAnyInfo },
                    notice = listOfNotNull(extraNote, stream.fallbackNote).takeIf { it.isNotEmpty() }?.joinToString(" · "),
                )
            }
            val preparedError = prepared.exceptionOrNull()
            var fairPlayFailureReason: String? = null
            var fallbackNativeSignedIn = hls.nativeFairPlaySignedIn
            if (!fallbackNativeSignedIn &&
                preparedError is FairPlayOnlyHlsAsset &&
                !nativeAttempted &&
                caps.preferredOutput != null
            ) {
                fallbackNativeSignedIn = runCatching { hls.refreshNativeFairPlaySignedIn() }
                    .getOrDefault(false)
            }
            if (preparedError is FairPlayOnlyHlsAsset &&
                !forStandby &&
                !nativeAttempted &&
                fallbackNativeSignedIn &&
                caps.preferredOutput != null
            ) {
                val genAtStart = generation
                val updateProgress: (Float, String) -> Unit = { fraction, stage ->
                    if (generation == genAtStart) {
                        val clamped = fraction.coerceIn(0f, 1f)
                        val percent = (clamped * 100f).toInt().coerceIn(0, 100)
                        _state.update { current ->
                            val now = current.nowPlaying
                            if (current.isLoading && now != null && now.track.stableKey == track.stableKey) {
                                current.copy(
                                    loadingProgress = clamped,
                                    nowPlaying = now.copy(sourceLabel = "$stage $percent%"),
                                )
                            } else current
                        }
                    }
                }
                val fallbackAttempt = runCatching {
                    hls.transcodeOnline(
                        track = track,
                        quality = AudioQuality.LOSSLESS,
                        onProgress = updateProgress,
                        isCancelled = { generation != genAtStart },
                    )
                }
                if (generation != genAtStart) throw kotlinx.coroutines.CancellationException("Superseded")
                val transcoded = fallbackAttempt.getOrNull()
                if (transcoded != null) {
                    return Resolved(
                        item = buildMediaItem(track, Uri.fromFile(transcoded.file)),
                        sourceLabel = "Streaming",
                        usedFullOnline = true,
                        quality = transcoded.quality,
                        notice = listOfNotNull(
                            "FairPlay-only track — playing via Native FairPlay",
                            transcoded.fallbackNote,
                        ).joinToString(" · "),
                    )
                }
                fallbackAttempt.exceptionOrNull()?.let { error ->
                    Log.w(TAG, "Native FairPlay fallback failed for FairPlay-only track", error)
                    fairPlayFailureReason = "FairPlay-only track — Native FairPlay failed (${shortReason(error)})"
                }
            }
            val reason = fairPlayFailureReason
                ?: when {
                    preparedError is FairPlayOnlyHlsAsset &&
                        nativeAttempted &&
                        nativeInitialError != null ->
                        "FairPlay-only track — Native FairPlay failed (${shortReason(nativeInitialError)})"
                    preparedError is FairPlayOnlyHlsAsset &&
                        hls.nativeFairPlaySignedIn &&
                        caps.preferredOutput == null ->
                        "FairPlay-only track — no supported lossless audio output on this device"
                    else -> preparedError?.let { shortReason(it) }
                        ?: "Apple did not return a Widevine stream"
                }
            val savedPreview = savedPreviewFile
            if (savedPreview != null) {
                return Resolved(
                    item = buildMediaItem(track, Uri.fromFile(savedPreview)),
                    sourceLabel = "Offline preview",
                    isPreview = true,
                    isOffline = true,
                    notice = "Full stream unavailable ($reason) — playing saved preview clip",
                )
            }
            if (!track.previewUrl.isNullOrBlank()) {
                return Resolved(
                    item = buildMediaItem(track, Uri.parse(track.previewUrl)),
                    sourceLabel = "Preview clip",
                    isPreview = true,
                    notice = "Full stream unavailable ($reason) — playing preview clip",
                )
            }
            throw IOException(reason)
        }

        if (!track.previewUrl.isNullOrBlank()) {
            return Resolved(
                item = buildMediaItem(track, Uri.parse(track.previewUrl)),
                sourceLabel = if (session == null) "Preview clip · sign in for full tracks" else "Preview clip",
                isPreview = true,
                notice = if (session == null) "Sign in with your Apple ID to stream full tracks." else null,
            )
        }
        throw IOException(
            if (session == null) "Sign in with your Apple ID to stream full tracks."
            else "Apple did not return a playable stream for this track.",
        )
    }

    private fun isNetworkAvailable(): Boolean = NetworkState.isOnline(appContext)

    private fun offlineAwareTrack(track: Track): Track {
        val artwork = downloads.readyFor(track)?.displayArtworkUrl
        return if (!artwork.isNullOrBlank() && artwork != track.artworkUrl) {
            track.copy(artworkUrl = artwork)
        } else {
            track
        }
    }

    private fun buildMediaItem(
        track: Track,
        uri: Uri,
        drm: MediaItem.DrmConfiguration? = null,
        extras: Bundle? = null,
    ): MediaItem {
        val displayTrack = offlineAwareTrack(track)
        val metadata = MediaMetadata.Builder().apply {
            setTitle(displayTrack.title)
            setArtist(displayTrack.artist)
            if (displayTrack.album.isNotBlank()) setAlbumTitle(displayTrack.album)
            artworkAt(displayTrack.artworkUrl, 600)?.let { setArtworkUri(Uri.parse(it)) }
            if (extras != null) setExtras(extras)
        }.build()
        val builder = MediaItem.Builder()
            .setMediaId(track.stableKey)
            .setUri(uri)
            .setMediaMetadata(metadata)
        if (drm != null) builder.setDrmConfiguration(drm)
        return builder.build()
    }

    private fun decodeBase64(value: String): ByteArray? =
        runCatching { Base64.decode(value, Base64.DEFAULT) }.getOrNull()

    private fun friendlyError(error: Throwable): String {
        val detail = rootMessage(error)
        return when {
            error is AppleApiException && error.statusCode == 401 -> error.message ?: "Sign in with your Apple ID again."
            error.errorCodeNameStartsWithDrm() -> "Apple Widevine playback failed: $detail"
            else -> detail
        }
    }

    private fun Throwable.errorCodeNameStartsWithDrm(): Boolean =
        this is PlaybackException && errorCodeName.startsWith("ERROR_CODE_DRM")

    private fun rootMessage(error: Throwable): String {
        val nativeMessage = (error as? LosslessLicenseUnavailable)?.message
        if (nativeMessage != null && nativeMessage.startsWith("Native FairPlay failed (")) {
            return nativeMessage.take(220)
        }
        var current: Throwable? = error
        var message: String? = null
        while (current != null) {
            val text = current.message?.lineSequence()?.firstOrNull()?.trim()
            if (!text.isNullOrBlank() && text != "null") message = text
            current = current.cause
        }
        return (message ?: error.javaClass.simpleName).take(220)
    }

    private fun shortReason(error: Throwable): String = rootMessage(error).take(90)

    private fun extractAudioQuality(tracks: Tracks): AudioQualityInfo? {
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO || !group.isSelected) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val format = group.getTrackFormat(i)
                return formatToQualityInfo(format)
            }
        }
        return null
    }

    private fun formatToQualityInfo(format: Format): AudioQualityInfo? {
        val mime = format.sampleMimeType.orEmpty()
        val codecs = format.codecs.orEmpty()
        val codecLabel = when {
            mime == MimeTypes.AUDIO_ALAC || codecs.contains("alac", ignoreCase = true) -> "ALAC"
            mime == MimeTypes.AUDIO_FLAC || codecs.contains("flac", ignoreCase = true) -> "FLAC"
            codecs.equals("mp4a.40.5", ignoreCase = true) -> "HE-AAC"
            mime == MimeTypes.AUDIO_AAC || codecs.startsWith("mp4a", ignoreCase = true) -> "AAC"
            mime == MimeTypes.AUDIO_E_AC3 || mime == MimeTypes.AUDIO_E_AC3_JOC -> "Dolby Atmos"
            mime == MimeTypes.AUDIO_MPEG -> "MP3"
            mime == MimeTypes.AUDIO_OPUS -> "Opus"
            mime.startsWith("audio/") -> mime.removePrefix("audio/").uppercase()
            else -> ""
        }
        val rawBitrate = when {
            format.averageBitrate > 0 -> format.averageBitrate
            format.bitrate > 0 -> format.bitrate
            format.peakBitrate > 0 -> format.peakBitrate
            else -> 0
        }
        val kbps = if (rawBitrate > 0) (rawBitrate + 500) / 1000 else 0
        val sampleRate = format.sampleRate.takeIf { it > 0 } ?: 0
        val channels = format.channelCount.takeIf { it > 0 } ?: 0
        val bitDepth = when (format.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> 16
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
            else -> 0
        }
        val isLossless = codecLabel == "ALAC" || codecLabel == "FLAC"
        val info = AudioQualityInfo(
            codec = codecLabel,
            bitrateKbps = kbps,
            sampleRateHz = sampleRate,
            bitDepth = bitDepth,
            channels = channels,
            isLossless = isLossless,
            isHiRes = isLossless && sampleRate > 48_000,
        )
        return info.takeIf { it.hasAnyInfo }
    }

    private fun mergeQualityInfo(existing: AudioQualityInfo?, detected: AudioQualityInfo): AudioQualityInfo {
        if (existing == null || !existing.hasAnyInfo) return detected
        val sampleRate = detected.sampleRateHz.takeIf { it > 0 } ?: existing.sampleRateHz
        val bitDepth = existing.bitDepth.takeIf { it > 0 } ?: detected.bitDepth
        val bitrate = detected.bitrateKbps.takeIf { it > 0 } ?: existing.bitrateKbps
        val codec = existing.codec.takeIf { it.isNotBlank() } ?: detected.codec
        val channels = detected.channels.takeIf { it > 0 } ?: existing.channels
        val isLossless = existing.isLossless || detected.isLossless
        return existing.copy(
            codec = codec,
            bitrateKbps = bitrate,
            sampleRateHz = sampleRate,
            bitDepth = bitDepth,
            channels = channels,
            isLossless = isLossless,
            isHiRes = existing.isHiRes || (isLossless && sampleRate > 48_000),
            transcoded = existing.transcoded,
            sourceCodec = existing.sourceCodec,
            sourceBitDepth = existing.sourceBitDepth,
            sourceSampleRateHz = existing.sourceSampleRateHz,
            sourceBitrateKbps = existing.sourceBitrateKbps,
        )
    }

    companion object {
        private const val TAG = "SonoraPlayback"
    }
}
