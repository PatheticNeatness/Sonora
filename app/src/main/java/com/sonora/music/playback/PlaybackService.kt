package com.sonora.music.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.ConcatenatingMediaSource2
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sonora.music.MainActivity
import com.sonora.music.SonoraApp
import com.sonora.music.auth.AppleAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var sourceFactory: MediaSource.Factory
    private lateinit var audioAttributes: AudioAttributes
    private lateinit var container: com.sonora.music.AppContainer
    private var activeDeck: Deck? = null
    private var standbyDeck: Deck? = null
    private var mediaSession: MediaSession? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    @Volatile
    private var lastPcm: AudioProcessor.AudioFormat? = null
    @Volatile
    private var lastMediaVolume: Float = 1f
    private val drmLock = Any()
    private val drmManagers = LinkedHashMap<String, DrmSessionManager>(8, 0.75f, true)

    private var standbyTrackKey: String? = null
    private var standbyReady: Boolean = false
    private var standbyListener: Player.Listener? = null
    private var crossfadeJob: Job? = null
    private var fadeOutJob: Job? = null
    private var activeCrossfadeSwap: (() -> Unit)? = null
    private var activeCrossfadeDone: (() -> Unit)? = null

    private inner class Deck(
        val id: Int,
        val player: ExoPlayer,
        val processor: SoundEnhancementProcessor,
        val tailAnalyzer: AudioTailAnalyzer,
        val sessionPlayer: SessionForwardingPlayer,
    ) {
        @Volatile
        var lastPcm: AudioProcessor.AudioFormat? = null
        @Volatile
        var lastAudioOutput: PlaybackCoordinator.AudioOutput? = null
        @Volatile
        var supportsEffects: Boolean = false
    }

    private inner class SessionForwardingPlayer(
        exoPlayer: ExoPlayer,
    ) : ForwardingPlayer(exoPlayer) {
        private val sessionListeners = CopyOnWriteArraySet<Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            sessionListeners.add(listener)
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            sessionListeners.remove(listener)
            super.removeListener(listener)
        }

        fun notifyAvailableCommandsChanged() {
            val commands = availableCommands
            for (listener in sessionListeners) {
                try {
                    listener.onAvailableCommandsChanged(commands)
                } catch (_: Throwable) {
                }
            }
        }

        fun notifyRepeatModeChanged(mode: Int) {
            for (listener in sessionListeners) {
                try {
                    listener.onRepeatModeChanged(mode)
                } catch (_: Throwable) {
                }
            }
        }

        fun notifyShuffleModeChanged(enabled: Boolean) {
            for (listener in sessionListeners) {
                try {
                    listener.onShuffleModeEnabledChanged(enabled)
                } catch (_: Throwable) {
                }
            }
        }

        override fun getAvailableCommands(): Player.Commands {
            val baseCommands = super.getAvailableCommands()
            val playbackState = container.playback.state.value
            return baseCommands.buildUpon().apply {
                add(Player.COMMAND_SET_REPEAT_MODE)
                add(Player.COMMAND_SET_SHUFFLE_MODE)
                if (playbackState.hasNext) {
                    add(Player.COMMAND_SEEK_TO_NEXT)
                    add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                }
                if (playbackState.canGoBack(currentPosition)) {
                    add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                }
            }.build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            val playbackState = container.playback.state.value
            return when (command) {
                Player.COMMAND_SET_REPEAT_MODE, Player.COMMAND_SET_SHUFFLE_MODE -> true
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> playbackState.hasNext
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                    playbackState.canGoBack(currentPosition)
                else -> super.isCommandAvailable(command)
            }
        }

        override fun getRepeatMode(): Int = container.playback.state.value.repeatMode

        override fun setRepeatMode(repeatMode: Int) {
            // Never forward to exoPlayer.setRepeatMode; ExoPlayer holds one item and would
            // loop it forever instead of advancing PlaybackCoordinator's logical queue.
            container.playback.setRepeatMode(repeatMode)
        }

        override fun getShuffleModeEnabled(): Boolean = container.playback.state.value.shuffle

        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
            container.playback.setShuffleEnabled(shuffleModeEnabled)
        }

        override fun hasNextMediaItem(): Boolean = container.playback.state.value.hasNext

        override fun hasPreviousMediaItem(): Boolean =
            container.playback.state.value.canGoBack(currentPosition)

        override fun seekToNext() {
            container.playback.next()
        }

        override fun seekToNextMediaItem() {
            container.playback.next()
        }

        override fun seekToPrevious() {
            container.playback.previous()
        }

        override fun seekToPreviousMediaItem() {
            container.playback.previous()
        }
    }

    private fun refreshMixer() {
        configurePreferredOutputMixer(
            this@PlaybackService,
            lastPcm,
            bitPerfectAllowed = !container.prefs.settings.value.soundEnhancement.hasActiveProcessing,
        )
    }

    private fun createDeck(id: Int, handleAudioFocus: Boolean): Deck {
        lateinit var deck: Deck
        val processor = SoundEnhancementProcessor(
            container.prefs.settings.value.soundEnhancement.forOutput(container.playback.auroraRoutes.route.value)
        ).apply {
            mediaVolume = lastMediaVolume
        }
        val tailAnalyzer = AudioTailAnalyzer { snapshot ->
            if (activeDeck === deck) {
                container.playback.onLiveTailSnapshot(snapshot)
            }
        }.apply {
            enabled = handleAudioFocus && container.prefs.settings.value.skipTrailingSilenceAndNoise
        }
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParameters: Boolean,
            ): AudioSink? {
                val sink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                    .build()
                return EnhancementAudioSink(
                    sink = sink,
                    processor = processor,
                    tailAnalyzer = tailAnalyzer,
                    onFormatConfigured = { pcm ->
                        deck.lastPcm = pcm
                        if (activeDeck === deck) {
                            lastPcm = pcm
                            refreshMixer()
                        }
                    },
                    onSupportChanged = { supported ->
                        deck.supportsEffects = supported
                        if (activeDeck === deck) {
                            container.playback.supportsEffects.value = supported
                        }
                    },
                )
            }
        }
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sourceFactory)
            .setRenderersFactory(renderersFactory)
            .setAudioAttributes(audioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer.addAnalyticsListener(object : AnalyticsListener {
            // Media3 creates a separate config object for each release event. Android can
            // finish releasing the previous track after its replacement was initialized.
            private val tracks = mutableListOf<PlaybackCoordinator.AudioOutput>()

            private fun AudioSink.AudioTrackConfig.output() =
                PlaybackCoordinator.AudioOutput(encoding, sampleRate, channelConfig.countOneBits(), offload)

            override fun onAudioTrackInitialized(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig,
            ) {
                tracks.add(audioTrackConfig.output())
                val latest = tracks.last()
                deck.lastAudioOutput = latest
                if (activeDeck === deck) {
                    container.playback.audioOutput.value = latest
                }
            }

            override fun onAudioTrackReleased(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig,
            ) {
                tracks.remove(audioTrackConfig.output())
                val latest = tracks.lastOrNull()
                deck.lastAudioOutput = latest
                if (activeDeck === deck) {
                    container.playback.audioOutput.value = latest
                }
            }
        })
        deck = Deck(
            id = id,
            player = exoPlayer,
            processor = processor,
            tailAnalyzer = tailAnalyzer,
            sessionPlayer = SessionForwardingPlayer(exoPlayer),
        )
        // MediaSession commands and audio focus changes can bypass the in-app controls.
        exoPlayer.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (activeDeck !== deck || (crossfadeJob == null && fadeOutJob == null)) return
                if (!canContinueFade(player.isPlaying, player.playWhenReady, player.playbackState)) {
                    container.playback.onPlaybackInterrupted()
                }
            }
        })
        return deck
    }

    private fun ensureStandbyDeck(): Deck {
        standbyDeck?.let { return it }
        val nextId = if (activeDeck?.id == 1) 2 else 1
        return createDeck(nextId, handleAudioFocus = false).also { standbyDeck = it }
    }

    private fun detachStandbyListener() {
        val standby = standbyDeck ?: return
        standbyListener?.let { standby.player.removeListener(it) }
        standbyListener = null
    }

    private fun stopStandbyInternal() {
        detachStandbyListener()
        standbyTrackKey = null
        standbyReady = false
        standbyDeck?.let { deck ->
            deck.tailAnalyzer.enabled = false
            deck.tailAnalyzer.reset()
            try {
                deck.player.stop()
                deck.player.clearMediaItems()
                deck.player.volume = 1f
            } catch (_: Throwable) {
            }
        }
    }

    private fun performDeckSwap(
        outgoing: Deck,
        incoming: Deck,
        onBeforeSessionSwap: () -> Unit,
        onCompleted: () -> Unit,
    ) {
        detachStandbyListener()
        standbyTrackKey = null
        standbyReady = false
        activeCrossfadeSwap = null
        activeCrossfadeDone = null

        try {
            incoming.player.volume = 1f
            incoming.player.setAudioAttributes(audioAttributes, true)
            outgoing.player.setAudioAttributes(audioAttributes, false)
            outgoing.tailAnalyzer.enabled = false
            outgoing.tailAnalyzer.reset()
            outgoing.player.stop()
            outgoing.player.clearMediaItems()
            outgoing.player.volume = 1f
        } catch (_: Throwable) {
        }

        activeDeck = incoming
        standbyDeck = outgoing
        incoming.tailAnalyzer.enabled = container.prefs.settings.value.skipTrailingSilenceAndNoise
        lastPcm = incoming.lastPcm
        container.playback.supportsEffects.value = incoming.supportsEffects
        container.playback.audioOutput.value = incoming.lastAudioOutput
        refreshMixer()

        // Update PlaybackCoordinator state to the incoming track BEFORE transferring MediaSession
        // so subsequent track/format callbacks land on the new song cleanly.
        onBeforeSessionSwap()
        mediaSession?.setPlayer(incoming.sessionPlayer)
        incoming.sessionPlayer.notifyAvailableCommandsChanged()
        onCompleted()
    }

    private val crossfadeHost = object : PlaybackCoordinator.CrossfadeHost {
        override fun prepareStandby(
            trackKey: String,
            item: MediaItem,
            onReady: () -> Unit,
            onError: (String) -> Unit,
        ) {
            serviceScope.launch {
                val standby = ensureStandbyDeck()
                detachStandbyListener()
                standbyTrackKey = trackKey
                standbyReady = false
                standby.tailAnalyzer.enabled = false
                standby.tailAnalyzer.reset()

                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (standbyTrackKey != trackKey) return
                        if (playbackState == Player.STATE_READY && !standbyReady) {
                            standbyReady = true
                            onReady()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (standbyTrackKey != trackKey) return
                        standbyReady = false
                        standbyTrackKey = null
                        detachStandbyListener()
                        try {
                            standby.player.stop()
                            standby.player.clearMediaItems()
                        } catch (_: Throwable) {
                        }
                        onError(error.message ?: error.errorCodeName)
                    }
                }
                standbyListener = listener
                standby.player.addListener(listener)
                try {
                    standby.player.stop()
                    standby.player.clearMediaItems()
                } catch (_: Throwable) {
                }
                standby.player.volume = 0f
                standby.player.playWhenReady = false
                standby.player.setMediaItem(item)
                standby.player.prepare()
            }
        }

        override fun startCrossfade(
            trackKey: String,
            durationMs: Long,
            onProgress: (Float) -> Unit,
            onBeforeSessionSwap: () -> Unit,
            onCompleted: () -> Unit,
            onFallback: () -> Unit,
        ): Boolean {
            val outgoing = activeDeck ?: return false
            val incoming = standbyDeck ?: return false
            if (standbyTrackKey != trackKey || !standbyReady) return false
            if (!outgoing.player.isPlaying || incoming.player.playerError != null ||
                incoming.player.playbackState != Player.STATE_READY
            ) return false

            crossfadeJob?.cancel()
            fadeOutJob?.cancel()
            val safeDurationMs = durationMs.coerceIn(350L, 12_000L)
            activeCrossfadeSwap = onBeforeSessionSwap
            activeCrossfadeDone = onCompleted

            incoming.player.volume = 0f
            incoming.player.play()

            crossfadeJob = serviceScope.launch {
                val startPosition = incoming.player.currentPosition
                while (isActive) {
                    // Advance with decoded playback. Abandon a stalled overlap so the
                    // outgoing track stays audible and normal queue loading can retry.
                    val elapsed = incoming.player.currentPosition - startPosition
                    val p = (elapsed.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
                    val (outGain, inGain) = equalPowerCrossfadeGains(p)
                    outgoing.player.volume = outGain
                    incoming.player.volume = inGain
                    onProgress(p)

                    if (incoming.player.playerError != null || !incoming.player.playWhenReady ||
                        incoming.player.playbackState != Player.STATE_READY ||
                        incoming.player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                    ) {
                        stopStandbyInternal()
                        outgoing.player.volume = 1f
                        activeCrossfadeSwap = null
                        activeCrossfadeDone = null
                        crossfadeJob = null
                        onFallback()
                        return@launch
                    }
                    if (p >= 1f || outgoing.player.playbackState == Player.STATE_ENDED) {
                        break
                    }
                    delay(25L)
                }
                crossfadeJob = null
                performDeckSwap(
                    outgoing = outgoing,
                    incoming = incoming,
                    onBeforeSessionSwap = onBeforeSessionSwap,
                    onCompleted = onCompleted,
                )
            }
            return true
        }

        override fun fadeOutActive(durationMs: Long, onCompleted: () -> Unit) {
            val outgoing = activeDeck ?: run {
                onCompleted()
                return
            }
            if (!outgoing.player.isPlaying) {
                container.playback.onPlaybackInterrupted()
                return
            }
            fadeOutJob?.cancel()
            crossfadeJob?.cancel()
            crossfadeJob = null
            stopStandbyInternal()
            val safeDurationMs = durationMs.coerceIn(150L, 1_200L)
            fadeOutJob = serviceScope.launch {
                val startElapsed = SystemClock.elapsedRealtime()
                val startVol = outgoing.player.volume.coerceIn(0f, 1f)
                while (isActive) {
                    val p = ((SystemClock.elapsedRealtime() - startElapsed).toFloat() / safeDurationMs).coerceIn(0f, 1f)
                    val (outGain, _) = equalPowerCrossfadeGains(p)
                    outgoing.player.volume = startVol * outGain
                    if (p >= 1f || outgoing.player.playbackState == Player.STATE_ENDED) break
                    delay(20L)
                }
                fadeOutJob = null
                onCompleted()
            }
        }

        override fun completeCrossfadeNow(): Boolean {
            val job = crossfadeJob ?: return false
            val outgoing = activeDeck ?: return false
            val incoming = standbyDeck ?: return false
            if (!incoming.player.isPlaying) return false
            val swap = activeCrossfadeSwap ?: return false
            val done = activeCrossfadeDone ?: return false
            job.cancel()
            crossfadeJob = null
            performDeckSwap(outgoing, incoming, swap, done)
            return true
        }

        override fun cancelCrossfade() {
            crossfadeJob?.cancel()
            crossfadeJob = null
            fadeOutJob?.cancel()
            fadeOutJob = null
            activeCrossfadeSwap = null
            activeCrossfadeDone = null
            stopStandbyInternal()
            activeDeck?.let {
                try {
                    it.player.volume = 1f
                } catch (_: Throwable) {
                }
            }
        }

        override fun resetActiveVolume() {
            fadeOutJob?.cancel()
            fadeOutJob = null
            activeDeck?.let {
                try {
                    it.player.volume = 1f
                } catch (_: Throwable) {
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = (application as SonoraApp).container

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    refreshMixer()
                }

                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    refreshMixer()
                }
            }
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
            audioDeviceCallback = callback
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(AppleAuthManager.DESKTOP_UA)
            .setAllowCrossProtocolRedirects(true)
        val dataSourceFactory = SonoraDataSourceFactory(DefaultDataSource.Factory(this, httpFactory))
        val baseFactory = DefaultMediaSourceFactory(dataSourceFactory).apply {
            setDrmSessionManagerProvider(
                DrmSessionManagerProvider { mediaItem ->
                    val drm = mediaItem.localConfiguration?.drmConfiguration
                    if (drm?.scheme != C.WIDEVINE_UUID) {
                        return@DrmSessionManagerProvider DrmSessionManager.DRM_UNSUPPORTED
                    }
                    val licenseUri = drm.licenseUri?.toString().orEmpty()
                    val keySetId = drm.keySetId
                    val cacheKey = licenseUri + "|" + (keySetId?.let {
                        Base64.encodeToString(it, Base64.NO_WRAP)
                    } ?: "stream")
                    synchronized(drmLock) {
                        val existing = drmManagers[cacheKey]
                        if (existing != null) return@DrmSessionManagerProvider existing
                        val (adamId, pssh, isLibrary) =
                            if (licenseUri.isNotBlank()) {
                                AppleWidevineDrmCallback.parseLicenseUri(licenseUri)
                            } else Triple("", "", false)
                        val manager = DefaultDrmSessionManager.Builder()
                            // Intro and body can each carry a separate key; keep both sessions alive.
                            .setMultiSession(true)
                            .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, WidevineMediaDrm.PROVIDER)
                            .build(
                                AppleWidevineDrmCallback(
                                    sessionStore = container.sessionStore,
                                    authManager = container.authManager,
                                    httpClient = container.httpClient,
                                    adamId = adamId,
                                    pssh = pssh,
                                    isLibrary = isLibrary,
                                ),
                            )
                        if (keySetId != null) {
                            manager.setMode(DefaultDrmSessionManager.MODE_PLAYBACK, keySetId)
                        }
                        drmManagers[cacheKey] = manager
                        while (drmManagers.size > MAX_DRM_MANAGERS) {
                            val eldest = drmManagers.entries.iterator().next()
                            drmManagers.remove(eldest.key)
                            try {
                                eldest.value.release()
                            } catch (_: Throwable) {
                            }
                        }
                        manager as DrmSessionManager
                    }
                },
            )
        }
        sourceFactory = AppleIntroMediaSourceFactory(baseFactory)
        audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Poll only during playback with compensation selected. Never query Android on the audio thread.
        if (audioManager != null) serviceScope.launch {
            container.prefs.settings.map {
                val aurora = it.soundEnhancement.aurora
                aurora.enabled && aurora.tuning.lowVolumeCompensation
            }.distinctUntilChanged().combine(
                container.playback.state.map { it.isPlaying }.distinctUntilChanged(),
            ) { selected, playing -> selected && playing }.distinctUntilChanged().collectLatest { enabled ->
                if (!enabled) {
                    lastMediaVolume = 1f
                    activeDeck?.processor?.mediaVolume = 1f
                    standbyDeck?.processor?.mediaVolume = 1f
                    return@collectLatest
                }
                while (isActive) {
                    val volume = runCatching {
                        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                    }.getOrDefault(1f)
                    lastMediaVolume = volume
                    activeDeck?.processor?.mediaVolume = volume
                    standbyDeck?.processor?.mediaVolume = volume
                    delay(1000L)
                }
            }
        }
        val routes = container.playback.auroraRoutes
        serviceScope.launch {
            container.prefs.settings.map {
                val sound = it.soundEnhancement
                sound.aurora.enabled && sound.aurora.tuning.isV2 && !sound.compareDry
            }.distinctUntilChanged().combine(
                container.playback.state.map { it.isPlaying }.distinctUntilChanged(),
            ) { selected, playing -> selected && playing }.distinctUntilChanged().collectLatest { enabled ->
                container.playback.auroraReading.value = null
                if (!enabled) routes.route.value = null
                var tick = 0
                while (enabled && isActive) {
                    if (tick++ % 4 == 0) routes.refresh()
                    container.playback.auroraReading.value = activeDeck?.processor?.auroraReading
                    delay(250L)
                }
            }
        }
        val primary = createDeck(id = 1, handleAudioFocus = true)
        activeDeck = primary

        serviceScope.launch {
            container.prefs.settings
                .map { it.soundEnhancement }
                .combine(routes.route) { sound, route -> sound.forOutput(route) }
                .distinctUntilChanged()
                .collect { sound ->
                    activeDeck?.processor?.updateSettings(sound)
                    standbyDeck?.processor?.updateSettings(sound)
                    refreshMixer()
                }
        }
        serviceScope.launch {
            container.prefs.settings
                .map { it.skipTrailingSilenceAndNoise }
                .distinctUntilChanged()
                .collect { enabled ->
                    activeDeck?.tailAnalyzer?.enabled = enabled
                    standbyDeck?.tailAnalyzer?.enabled = false
                }
        }

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val session = MediaSession.Builder(this, primary.sessionPlayer)
            .setId("sonora_music")
            .setSessionActivity(openApp)
            .build()
        mediaSession = session
        container.playback.attachCrossfadeHost(crossfadeHost)

        serviceScope.launch {
            container.playback.state
                .map { Triple(it.hasNext, it.hasPrevious, it.positionMs > 3_000L) }
                .distinctUntilChanged()
                .collect {
                    activeDeck?.sessionPlayer?.notifyAvailableCommandsChanged()
                }
        }
        serviceScope.launch {
            container.playback.state
                .map { it.repeatMode }
                .distinctUntilChanged()
                .collect { mode ->
                    activeDeck?.sessionPlayer?.notifyRepeatModeChanged(mode)
                }
        }
        serviceScope.launch {
            container.playback.state
                .map { it.shuffle }
                .distinctUntilChanged()
                .collect { enabled ->
                    activeDeck?.sessionPlayer?.notifyShuffleModeChanged(enabled)
                }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val current = activeDeck?.player
        if (current == null || !current.playWhenReady || current.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        container.playback.auroraReading.value = null
        container.playback.auroraRoutes.route.value = null
        container.playback.attachCrossfadeHost(null)
        crossfadeJob?.cancel()
        crossfadeJob = null
        fadeOutJob?.cancel()
        fadeOutJob = null
        detachStandbyListener()
        audioDeviceCallback?.let { cb ->
            (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.unregisterAudioDeviceCallback(cb)
        }
        audioDeviceCallback = null
        clearPreferredOutputMixer(this)
        serviceScope.cancel()
        container.playback.audioOutput.value = null
        mediaSession?.let { session ->
            activeDeck?.let {
                try {
                    session.player.clearMediaItems()
                } catch (_: Exception) {
                }
            }
            try {
                session.release()
            } catch (_: Exception) {
            }
        }
        mediaSession = null
        activeDeck?.player?.release()
        activeDeck = null
        standbyDeck?.player?.release()
        standbyDeck = null
        synchronized(drmLock) {
            drmManagers.values.forEach {
                try {
                    it.release()
                } catch (_: Throwable) {
                }
            }
            drmManagers.clear()
        }
        super.onDestroy()
    }

    companion object {
        private const val MAX_DRM_MANAGERS = 4
    }
}

/**
 * Wraps the base source factory so a MediaItem carrying intro extras (URI + PSSH + optional offline
 * key set ID) is built as intro-source concatenated with the main source. Both use the same
 * per-item item identity so the player/notification treat the pair as one song.
 */
@OptIn(UnstableApi::class)
internal class AppleIntroMediaSourceFactory(
    private val base: MediaSource.Factory,
) : MediaSource.Factory {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val main = base.createMediaSource(mediaItem)
        val extras = mediaItem.mediaMetadata.extras
        val introUri = extras?.getString(AppleWidevineDrmCallback.EXTRA_INTRO_URI)?.takeIf { it.isNotBlank() }
            ?: return main
        val introPssh = extras.getString(AppleWidevineDrmCallback.EXTRA_INTRO_PSSH)?.takeIf { it.isNotBlank() }
            ?: return main
        val drm = mediaItem.localConfiguration?.drmConfiguration ?: return main
        if (drm.scheme != C.WIDEVINE_UUID) return main
        val licenseUri = drm.licenseUri?.toString().orEmpty()
        if (licenseUri.isBlank()) return main
        val (adamId, _, isLibrary) = AppleWidevineDrmCallback.parseLicenseUri(licenseUri)
        if (adamId.isBlank()) return main

        val introDrmBuilder = drm.buildUpon()
            .setLicenseUri(AppleWidevineDrmCallback.licenseUri(adamId, introPssh, isLibrary))
        val introKeySet = extras.getString(AppleWidevineDrmCallback.EXTRA_INTRO_KEYSET_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
        introDrmBuilder.setKeySetId(introKeySet)
        val introItem = mediaItem.buildUpon()
            .setUri(Uri.parse(introUri))
            .setMediaMetadata(MediaMetadata.Builder().build())
            .setDrmConfiguration(introDrmBuilder.build())
            .build()
        return ConcatenatingMediaSource2.Builder()
            .add(base.createMediaSource(introItem))
            .add(main)
            .setMediaItem(mediaItem)
            .build()
    }

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory = this

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory = this

    override fun getSupportedTypes(): IntArray = base.supportedTypes
}
