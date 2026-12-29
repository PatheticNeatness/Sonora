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
import android.util.Base64
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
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
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.source.ConcatenatingMediaSource2
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MediaSourceFactory
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sonora.music.SonoraApp
import com.sonora.music.MainActivity
import com.sonora.music.auth.AppleAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    @Volatile
    private var lastSampleRateHz: Int = 0
    private val drmLock = Any()
    private val drmManagers = LinkedHashMap<String, DrmSessionManager>(8, 0.75f, true)

    override fun onCreate() {
        super.onCreate()
        val container = (application as SonoraApp).container
        val enhancementProcessor = SoundEnhancementProcessor(container.prefs.settings.value.soundEnhancement)
        serviceScope.launch {
            container.prefs.settings
                .map { it.soundEnhancement }
                .distinctUntilChanged()
                .collect { sound ->
                    enhancementProcessor.updateSettings(sound)
                    val rate = lastSampleRateHz
                    if (rate > 0) {
                        configurePreferredOutputMixer(
                            context = this@PlaybackService,
                            desiredSampleRate = rate,
                            bitPerfectAllowed = !sound.hasActiveProcessing,
                        )
                    }
                }
        }
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    val rate = lastSampleRateHz
                    if (rate > 0) {
                        configurePreferredOutputMixer(
                            context = this@PlaybackService,
                            desiredSampleRate = rate,
                            bitPerfectAllowed = !container.prefs.settings.value.soundEnhancement.hasActiveProcessing,
                        )
                    }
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
                            runCatching { eldest.value.release() }
                        }
                        manager as DrmSessionManager
                    }
                },
            )
        }
        val sourceFactory = AppleIntroMediaSourceFactory(baseFactory)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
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
                    processor = enhancementProcessor,
                    onFormatConfigured = { sampleRateHz ->
                        lastSampleRateHz = sampleRateHz
                        configurePreferredOutputMixer(
                            context = this@PlaybackService,
                            desiredSampleRate = sampleRateHz,
                            bitPerfectAllowed = !container.prefs.settings.value.soundEnhancement.hasActiveProcessing,
                        )
                    },
                    onSupportChanged = { supported ->
                        container.playback.supportsEffects.value = supported
                    },
                )
            }
        }
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sourceFactory)
            .setRenderersFactory(renderersFactory)
            .setAudioAttributes(audioAttributes, true)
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
                container.playback.audioOutput.value = tracks.last()
            }

            override fun onAudioTrackReleased(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig,
            ) {
                tracks.remove(audioTrackConfig.output())
                container.playback.audioOutput.value = tracks.lastOrNull()
            }
        })
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sessionListeners = CopyOnWriteArraySet<Player.Listener>()
        val sessionPlayer = object : ForwardingPlayer(exoPlayer) {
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
                    runCatching { listener.onAvailableCommandsChanged(commands) }
                }
            }

            fun notifyRepeatModeChanged(mode: Int) {
                for (listener in sessionListeners) {
                    runCatching { listener.onRepeatModeChanged(mode) }
                }
            }

            fun notifyShuffleModeChanged(enabled: Boolean) {
                for (listener in sessionListeners) {
                    runCatching { listener.onShuffleModeEnabledChanged(enabled) }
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
        val session = MediaSession.Builder(this, sessionPlayer)
            .setId("sonora_music")
            .setSessionActivity(openApp)
            .build()
        player = exoPlayer
        mediaSession = session
        serviceScope.launch {
            container.playback.state
                .map { Triple(it.hasNext, it.hasPrevious, it.positionMs > 3_000L) }
                .distinctUntilChanged()
                .collect {
                    sessionPlayer.notifyAvailableCommandsChanged()
                }
        }
        serviceScope.launch {
            container.playback.state
                .map { it.repeatMode }
                .distinctUntilChanged()
                .collect { mode ->
                    sessionPlayer.notifyRepeatModeChanged(mode)
                }
        }
        serviceScope.launch {
            container.playback.state
                .map { it.shuffle }
                .distinctUntilChanged()
                .collect { enabled ->
                    sessionPlayer.notifyShuffleModeChanged(enabled)
                }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val current = player
        if (current == null || !current.playWhenReady || current.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        audioDeviceCallback?.let { cb ->
            (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.unregisterAudioDeviceCallback(cb)
        }
        audioDeviceCallback = null
        clearPreferredOutputMixer(this)
        serviceScope.cancel()
        (application as SonoraApp).container.playback.audioOutput.value = null
        mediaSession?.let { session ->
            player?.let {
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
        player?.release()
        player = null
        synchronized(drmLock) {
            drmManagers.values.forEach { runCatching { it.release() } }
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
